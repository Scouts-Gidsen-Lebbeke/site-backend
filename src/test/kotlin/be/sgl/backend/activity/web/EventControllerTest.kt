package be.sgl.backend.activity.web

import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.activity.web.dto.CreateOrUpdateEventRequestTestMother.eventRequest
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.util.IntegrationTest
import be.sgl.backend.shared.util.PersistedUsers
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.json.JsonMapper

@IntegrationTest
class EventControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var jsonMapper: JsonMapper
    @Autowired
    private lateinit var eventRepository: EventRepository
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var roleRepository: RoleRepository
    @Autowired
    private lateinit var userRoleRepository: UserRoleRepository

    private val users by lazy { PersistedUsers(userRepository, roleRepository, userRoleRepository) }

    @AfterEach
    fun cleanUp() {
        eventRepository.deleteAll()
        users.deleteAll()
    }

    private fun postEvent(username: String): ResultActions {
        val request = jsonMapper.writeValueAsString(eventRequest().build())
        return mockMvc.perform(post("/events").contentType(APPLICATION_JSON).content(request).with(jwt().jwt { it.subject(username) }))
    }

    @Test
    fun `should create an event without address when it takes place at the scout grounds`() {
        // given
        users.admin(STAFF)

        // when
        val result = postEvent(STAFF)

        // then
        result.andExpect(status().isCreated).andExpect(jsonPath("$.address").isEmpty)
    }

    @Test
    fun `should refuse to create an event when the user has no role`() {
        // given
        users.withoutRoles(MEMBER)

        // when
        val result = postEvent(MEMBER)

        // then
        result.andExpect(status().isForbidden)
    }

    companion object {
        private const val STAFF = "event-staff"
        private const val MEMBER = "event-member"
    }
}
