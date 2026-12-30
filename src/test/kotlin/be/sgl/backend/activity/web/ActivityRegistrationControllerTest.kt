package be.sgl.backend.activity.web

import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.repository.ActivityRepository
import be.sgl.backend.organization.domain.entity.BranchTestMother.branch
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.config.CustomUserDetailsTestMother.userDetails
import be.sgl.backend.shared.util.IntegrationTest
import be.sgl.backend.shared.util.PersistedUsers
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user as loggedInAs
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@IntegrationTest
class ActivityRegistrationControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var registrationRepository: ActivityRegistrationRepository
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

    private val cleanUps = mutableListOf<() -> Unit>()

    @AfterEach
    fun cleanUp() {
        cleanUps.reversed().forEach { it() }
        cleanUps.clear()
    }

    private fun persistedRegistration(): ActivityRegistration {
        val branch = branchRepository.save(branch().id(null).name("Welpen").image("welpen.png").build())
            .also { cleanUps += { branchRepository.deleteById(it.id!!) } }
        val member = userRepository.save(user().id(null).username(MEMBER).build())
            .also { cleanUps += { userRepository.deleteById(it.id!!) } }
        val activity = activityRepository.save(activity().id(null).name("Zomerkamp")
            .restrictions(activityRestriction().id(null).branchId(branch.id!!).build()).build())
            .also { cleanUps += { activityRepository.deleteById(it.id!!) } }
        return registrationRepository.save(activityRegistration().id(null).paid().price(PRICE)
            .activity(activity).restriction(activity.restrictions.single()).userId(member.id!!).build())
            .also { cleanUps += { registrationRepository.deleteById(it.id!!) } }
    }

    @Test
    fun `should return only the payment status when the confirmation token is known`() {
        // given
        val registration = persistedRegistration()

        // when
        val result = mockMvc.perform(get("/activities/registrations/${registration.confirmationToken}"))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(3))
            .andExpect(jsonPath("$.description").value(registration.getDescription()))
            .andExpect(jsonPath("$.price").value(PRICE))
            .andExpect(jsonPath("$.paid").value(true))
    }

    @Test
    fun `should not find the registration when it is looked up by its numeric id`() {
        // given
        val registration = persistedRegistration()

        // when
        val result = mockMvc.perform(get("/activities/registrations/${registration.id}"))

        // then
        result.andExpect(status().isNotFound)
    }

    @Test
    fun `should list registrations with user, restriction branch and activity when staff asks for them`() {
        // given
        val users = PersistedUsers(userRepository, roleRepository, userRoleRepository)
        cleanUps += { users.deleteAll() }
        users.admin(STAFF)
        val registration = persistedRegistration()
        val activity = registration.subscribable
        val branch = branchRepository.findById(registration.restriction.branchId).orElseThrow()

        // when
        val result = mockMvc.perform(get("/activities/${activity.id}/registrations").with(jwt().jwt { it.subject(STAFF) }))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value(registration.id))
            .andExpect(jsonPath("$[0].user.username").value(MEMBER))
            .andExpect(jsonPath("$[0].user.level").value("GUEST"))
            .andExpect(jsonPath("$[0].restriction.branch.id").value(branch.id))
            .andExpect(jsonPath("$[0].restriction.branch.name").value(branch.name))
            .andExpect(jsonPath("$[0].restriction.branch.image").value(branch.image))
            .andExpect(jsonPath("$[0].subscribable.id").value(activity.id))
            .andExpect(jsonPath("$[0].subscribable.name").value(activity.name))
            .andExpect(jsonPath("$[0].price").value(PRICE))
            .andExpect(jsonPath("$[0].paid").value(true))
    }

    @Test
    fun `should refuse the registration list when the user has no role`() {
        // given
        val registration = persistedRegistration()

        // when
        val result = mockMvc.perform(get("/activities/${registration.subscribable.id}/registrations").with(jwt().jwt { it.subject(MEMBER) }))

        // then
        result.andExpect(status().isForbidden)
    }

    @ParameterizedTest
    @ValueSource(strings = ["certificate", "payment"])
    fun `should hide the registration when it belongs to another user`(resource: String) {
        // given
        val registration = persistedRegistration()
        val otherUser = userRepository.save(user().id(null).username(OTHER_MEMBER).build())
        cleanUps += { userRepository.deleteById(otherUser.id!!) }

        // when
        val result = mockMvc.perform(get("/activities/registrations/${registration.id}/$resource").with(loggedInAs(userDetails().username(OTHER_MEMBER).build())))

        // then
        result.andExpect(status().isNotFound)
    }

    companion object {
        private const val OTHER_MEMBER = "other-activity-member"
        private const val STAFF = "registration-staff"
        private const val MEMBER = "activity-member"
        private const val PRICE = 35.0
    }
}
