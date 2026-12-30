package be.sgl.backend.activity.web

import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.activity.domain.entity.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.repository.ActivityRepository
import be.sgl.backend.activity.web.dto.CreateOrUpdateActivityRequestTestMother.activityRequest
import be.sgl.backend.organization.domain.entity.BranchTestMother.branch
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.util.IntegrationTest
import be.sgl.backend.shared.util.PersistedUsers
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.json.JsonMapper

@IntegrationTest
class ActivityControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var jsonMapper: JsonMapper
    @Autowired
    private lateinit var activityRepository: ActivityRepository
    @Autowired
    private lateinit var branchRepository: BranchRepository
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var roleRepository: RoleRepository
    @Autowired
    private lateinit var userRoleRepository: UserRoleRepository

    private val users by lazy { PersistedUsers(userRepository, roleRepository, userRoleRepository) }
    private val activityIds = mutableListOf<Int>()
    private val branchIds = mutableListOf<Int>()

    @AfterEach
    fun cleanUp() {
        activityRepository.deleteAllById(activityIds)
        users.deleteAll()
        branchRepository.deleteAllById(branchIds)
    }

    @Test
    fun `should return restrictions with their branch when an activity is fetched`() {
        // given
        val branch = branchRepository.save(branch().id(null).name("Kapoenen").image("kapoenen.png").build()).also { branchIds += it.id!! }
        val restriction = activityRestriction().id(null).branchId(branch.id!!).name("weekend").build()
        val activity = activityRepository.save(activity().id(null).restrictions(restriction).build()).also { activityIds += it.id!! }

        // when
        val result = mockMvc.perform(get("/activities/${activity.id}"))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(activity.id))
            .andExpect(jsonPath("$.restrictions.length()").value(1))
            .andExpect(jsonPath("$.restrictions[0].name").value(restriction.name))
            .andExpect(jsonPath("$.restrictions[0].branch.id").value(branch.id))
            .andExpect(jsonPath("$.restrictions[0].branch.name").value(branch.name))
            .andExpect(jsonPath("$.restrictions[0].branch.image").value(branch.image))
            .andExpect(jsonPath("$.restrictions[0].branch.length()").value(3))
    }

    @Test
    fun `should reject the activity when a restriction names an unknown branch`() {
        // given
        users.admin(ADMIN)
        val activityCount = activityRepository.count()
        val request = activityRequest().restrictions(activityRestriction().id(null).branchId(UNKNOWN_BRANCH).build()).build()

        // when
        val result = mockMvc.perform(post("/activities")
            .with(jwt().jwt { it.subject(ADMIN) })
            .contentType(APPLICATION_JSON)
            .content(jsonMapper.writeValueAsString(request)))

        // then
        result.andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value(containsString("Unknown branch")))
        assertThat(activityRepository.count()).isEqualTo(activityCount)
    }

    companion object {
        private const val ADMIN = "activity-admin"
        private const val UNKNOWN_BRANCH = Int.MAX_VALUE
    }
}
