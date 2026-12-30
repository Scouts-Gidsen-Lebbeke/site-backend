package be.sgl.backend.belcotax.web

import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.belcotax.domain.SubmissionStatus.AWAITING_LOGIN
import be.sgl.backend.belcotax.domain.SubmissionStatus.FAILED
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmissionTestMother.submission
import be.sgl.backend.belcotax.domain.repository.BelcotaxSubmissionRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.config.CustomUserDetailsTestMother.userDetails
import be.sgl.backend.shared.util.IntegrationTest
import be.sgl.backend.shared.util.PersistedUsers
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.mock.web.MockMultipartFile
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.web.util.UriComponentsBuilder
import tools.jackson.databind.json.JsonMapper

@IntegrationTest
class BelcotaxSubmissionControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var roleRepository: RoleRepository
    @Autowired
    private lateinit var userRoleRepository: UserRoleRepository
    @Autowired
    private lateinit var submissionRepository: BelcotaxSubmissionRepository

    private val persistedUsers by lazy { PersistedUsers(userRepository, roleRepository, userRoleRepository) }

    @BeforeEach
    fun setUp() {
        persistedUsers.admin("admin")
        persistedUsers.withoutRoles("member")
    }

    @AfterEach
    fun tearDown() {
        submissionRepository.deleteAll()
        persistedUsers.deleteAll()
    }

    @Test
    fun `should show the accepted submission when the login is finished`() {
        // given
        val state = startSubmission("ACCEPTED")

        // when
        val callback = mockMvc.perform(get("/belcotax/oauth/callback").param("state", state).param("code", "secretCode"))

        // then
        val id = submissionRepository.findAll().single().id
        callback.andExpect(status().isFound).andExpect(redirectedUrl("https://site.test/belcotax?submission=$id"))
        mockMvc.perform(get("/belcotax/submissions/$id").with(user("admin")))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("ACCEPTED"))
            .andExpect(jsonPath("$.year").value(2026))
            .andExpect(jsonPath("$.ficheCount").value(1))
            .andExpect(jsonPath("$.loginRequired").value(false))
            .andExpect(content().string(not(containsString("secret"))))
            .andExpect(content().string(not(containsString(state))))
    }

    @Test
    fun `should show the problems when belcotax rejects the submission`() {
        // given
        val state = startSubmission("REJECTED")
        mockMvc.perform(get("/belcotax/oauth/callback").param("state", state).param("code", "secretCode"))
        val id = submissionRepository.findAll().single().id

        // when
        val result = mockMvc.perform(get("/belcotax/submissions/$id").with(user("admin")))

        // then
        result.andExpect(jsonPath("$.status").value("REJECTED")).andExpect(jsonPath("$.problems[0].message").value("message"))
        mockMvc.perform(get("/belcotax/submissions").with(user("admin")))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].problems[0].key").value("key"))
    }

    @Test
    fun `should submit once when the callback is opened twice`() {
        // given
        val state = startSubmission("IN_PROGRESS")
        mockMvc.perform(get("/belcotax/oauth/callback").param("state", state).param("code", "code"))
        val bulkId = submissionRepository.findAll().single().bulkId

        // when
        val second = mockMvc.perform(get("/belcotax/oauth/callback").param("state", state).param("code", "code"))

        // then
        second.andExpect(status().isFound).andExpect(redirectedUrl("https://site.test/belcotax?error=login"))
        assertThat(submissionRepository.findAll().single().bulkId).isEqualTo(bulkId)
    }

    @Test
    fun `should return to the site when the callback has no parameters`() {
        // when
        val callback = mockMvc.perform(get("/belcotax/oauth/callback"))

        // then
        callback.andExpect(status().isFound).andExpect(redirectedUrl("https://site.test/belcotax?error=login"))
    }

    @Test
    fun `should show a readable message when the login is cancelled`() {
        // given
        val state = startSubmission("ACCEPTED")
        mockMvc.perform(get("/belcotax/oauth/callback").param("state", state).param("error", "access_denied"))

        // when
        val result = mockMvc.perform(get("/belcotax/submissions").with(user("admin")))

        // then
        result.andExpect(jsonPath("$[0].status").value(FAILED.name))
            .andExpect(jsonPath("$[0].message").value(containsString("geannuleerd")))
    }

    @Test
    fun `should check the status again when the admin logs in for an existing submission`() {
        // given
        val id = submissionRepository.save(submission().id(null).received("ACCEPTED-1").build()).id!!
        mockMvc.perform(get("/belcotax/submissions/$id").with(user("admin"))).andExpect(jsonPath("$.loginRequired").value(true))
        val state = mockMvc.perform(post("/belcotax/submissions/$id/login").with(user("admin"))).andReturn().response.contentAsString.state()

        // when
        mockMvc.perform(get("/belcotax/oauth/callback").param("state", state).param("code", "code"))

        // then
        mockMvc.perform(get("/belcotax/submissions/$id").with(user("admin"))).andExpect(jsonPath("$.status").value("ACCEPTED"))
        assertThat(submissionRepository.findById(id).get().bulkId).isEqualTo("ACCEPTED-1")
    }

    @Test
    fun `should refuse to start when another submission is being sent`() {
        // given
        submissionRepository.save(submission().id(null).build().apply { sending() })

        // when
        val result = mockMvc.perform(testSubmission("ACCEPTED").with(user("admin")))

        // then
        result.andExpect(status().isBadRequest).andExpect(content().string(containsString("2026")))
        assertThat(submissionRepository.count()).isEqualTo(1)
    }

    @Test
    fun `should refuse member data when the environment is acceptance`() {
        // when
        val result = mockMvc.perform(post("/belcotax/submissions").param("year", "2026").with(user("admin")))

        // then
        result.andExpect(status().isBadRequest)
        assertThat(submissionRepository.count()).isZero()
    }

    @Test
    fun `should not find a submission when it does not exist`() {
        // when
        val result = mockMvc.perform(get("/belcotax/submissions/0").with(user("admin")))

        // then
        result.andExpect(status().isNotFound)
    }

    @ParameterizedTest
    @CsvSource("POST,/belcotax/submissions", "GET,/belcotax/submissions", "GET,/belcotax/submissions/1", "POST,/belcotax/submissions/1/login")
    fun `should refuse access when the user is not an admin`(method: String, path: String) {
        // when
        val result = mockMvc.perform(request(HttpMethod.valueOf(method), path).with(user("member")))

        // then
        result.andExpect(status().isForbidden)
    }

    @Test
    fun `should refuse a test file when the user is not an admin`() {
        // when
        val result = mockMvc.perform(testSubmission("ACCEPTED").with(user("member")))

        // then
        result.andExpect(status().isForbidden)
        assertThat(submissionRepository.count()).isZero()
    }

    private fun startSubmission(expectedStatus: String): String {
        val response = mockMvc.perform(testSubmission(expectedStatus).with(user("admin"))).andExpect(status().isOk).andReturn().response
        assertThat(submissionRepository.findAll().single().status).isEqualTo(AWAITING_LOGIN)
        return response.contentAsString.state()
    }

    private fun testSubmission(expectedStatus: String) = multipart("/belcotax/submissions/test")
        .file(MockMultipartFile("file", """{"${'$'}s":"urn:f:d:2026:86:9","k":"$expectedStatus"}""".toByteArray()))
        .param("enterpriseNumber", "0800342347")

    private fun String.state(): String {
        val loginUrl = JsonMapper().readTree(this).get("loginUrl").asString()
        return UriComponentsBuilder.fromUriString(loginUrl).build().queryParams.getFirst("state")!!
    }

    private fun user(username: String) = userDetails().username(username).build()
        .let { authentication(UsernamePasswordAuthenticationToken(it, null, it.authorities)) }
}
