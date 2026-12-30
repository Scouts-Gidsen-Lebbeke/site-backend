package be.sgl.backend.membership.web

import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.membership.domain.entity.MembershipPeriodTestMother.membershipPeriod
import be.sgl.backend.membership.domain.entity.MembershipRestrictionTestMother.membershipRestriction
import be.sgl.backend.membership.domain.repository.MembershipPeriodRepository
import be.sgl.backend.organization.domain.entity.BranchTestMother.branch
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.util.IntegrationTest
import be.sgl.backend.shared.util.PersistedUsers
import org.assertj.core.api.Assertions.assertThat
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

@IntegrationTest
class MembershipPeriodControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var periodRepository: MembershipPeriodRepository
    @Autowired
    private lateinit var branchRepository: BranchRepository
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var roleRepository: RoleRepository
    @Autowired
    private lateinit var userRoleRepository: UserRoleRepository

    private val users by lazy { PersistedUsers(userRepository, roleRepository, userRoleRepository) }

    @AfterEach
    fun cleanUp() {
        periodRepository.deleteAll()
        users.deleteAll()
        branchRepository.deleteAll()
    }

    @Test
    fun `should return period with restriction branches`() {
        // given
        val branch = branchRepository.save(branch().id(null).name("Kapoenen").image("kapoenen.png").build())
        val restriction = membershipRestriction().id(null).branchId(branch.id!!).registrationLimit(LIMIT).build()
        val period = periodRepository.save(membershipPeriod().id(null).restrictions(restriction).build())

        // when
        val result = mockMvc.perform(get("/memberships/periods/${period.id}"))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(period.id))
            .andExpect(jsonPath("$.restrictions.length()").value(1))
            .andExpect(jsonPath("$.restrictions[0].branch.id").value(branch.id))
            .andExpect(jsonPath("$.restrictions[0].branch.name").value(branch.name))
            .andExpect(jsonPath("$.restrictions[0].branch.image").value(branch.image))
            .andExpect(jsonPath("$.restrictions[0].branch.length()").value(3))
            .andExpect(jsonPath("$.restrictions[0].alternativeLimit").value(LIMIT))
    }

    @Test
    fun `should refuse period creation for non admin`() {
        // given
        users.withoutRoles(MEMBER)
        val request = """{"start":"2030-09-01","end":"2031-08-31","price":100.0,"reductionFactor":3.0,"siblingReduction":0.0,"restrictions":[]}"""

        // when
        val result = mockMvc.perform(post("/memberships/periods")
            .contentType(APPLICATION_JSON)
            .content(request)
            .with(jwt().jwt { it.subject(MEMBER) }))

        // then
        result.andExpect(status().isForbidden)
        assertThat(periodRepository.count()).isZero()
    }

    companion object {
        private const val MEMBER = "member"
        private const val LIMIT = 20
    }
}
