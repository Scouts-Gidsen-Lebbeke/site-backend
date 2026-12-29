package be.sgl.backend.activity.web

import be.sgl.backend.activity.domain.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.ActivityRepository
import be.sgl.backend.activity.domain.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.activity.domain.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.RegistrationTestMother.activityRegistration
import be.sgl.backend.organization.domain.BranchRepository
import be.sgl.backend.organization.domain.BranchTestMother.branch
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.people.domain.UserTestMother.user
import be.sgl.backend.shared.util.IntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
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

    private val cleanUps = mutableListOf<() -> Unit>()

    @AfterEach
    fun cleanUp() {
        cleanUps.reversed().forEach { it() }
        cleanUps.clear()
    }

    @Test
    fun `should return the registration with user, restriction branch and activity when a registration is fetched`() {
        // given
        val branch = branchRepository.save(branch().id(null).name("Welpen").image("welpen.png").build())
            .also { cleanUps += { branchRepository.deleteById(it.id!!) } }
        val member = userRepository.save(user().id(null).username("activity-member").build())
            .also { cleanUps += { userRepository.deleteById(it.id!!) } }
        val activity = activityRepository.save(activity().id(null).name("Zomerkamp")
            .restrictions(activityRestriction().id(null).branchId(branch.id!!).build()).build())
            .also { cleanUps += { activityRepository.deleteById(it.id!!) } }
        val registration = registrationRepository.save(activityRegistration().id(null).paid().price(PRICE)
            .activity(activity).restriction(activity.restrictions.single()).userId(member.id!!).build())
            .also { cleanUps += { registrationRepository.deleteById(it.id!!) } }

        // when
        val result = mockMvc.perform(get("/activities/registrations/${registration.id}"))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(registration.id))
            .andExpect(jsonPath("$.user.username").value(member.username))
            .andExpect(jsonPath("$.user.level").value("GUEST"))
            .andExpect(jsonPath("$.restriction.branch.id").value(branch.id))
            .andExpect(jsonPath("$.restriction.branch.name").value(branch.name))
            .andExpect(jsonPath("$.restriction.branch.image").value(branch.image))
            .andExpect(jsonPath("$.subscribable.id").value(activity.id))
            .andExpect(jsonPath("$.subscribable.name").value(activity.name))
            .andExpect(jsonPath("$.price").value(PRICE))
            .andExpect(jsonPath("$.paid").value(true))
    }

    companion object {
        private const val PRICE = 35.0
    }
}
