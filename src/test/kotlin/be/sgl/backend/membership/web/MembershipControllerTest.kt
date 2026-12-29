package be.sgl.backend.membership.web

import be.sgl.backend.access.domain.UserRoleRepository
import be.sgl.backend.membership.domain.Membership
import be.sgl.backend.membership.domain.MembershipPeriod
import be.sgl.backend.membership.domain.MembershipPeriodRepository
import be.sgl.backend.membership.domain.MembershipPeriodTestMother.membershipPeriod
import be.sgl.backend.membership.domain.MembershipRepository
import be.sgl.backend.membership.domain.MembershipTestMother.membership
import be.sgl.backend.organization.domain.Branch
import be.sgl.backend.organization.domain.BranchRepository
import be.sgl.backend.organization.domain.BranchTestMother.branch
import be.sgl.backend.organization.domain.RoleRepository
import be.sgl.backend.people.domain.User
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.people.domain.UserTestMother.user
import be.sgl.backend.shared.util.IntegrationTest
import be.sgl.backend.shared.util.PersistedUsers
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.LocalDate

@IntegrationTest
class MembershipControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var membershipRepository: MembershipRepository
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
        membershipRepository.deleteAll()
        periodRepository.deleteAll()
        users.deleteAll()
        branchRepository.deleteAll()
    }

    private fun persistedPeriod(): MembershipPeriod {
        val today = LocalDate.now()
        return periodRepository.save(membershipPeriod().id(null).start(today.minusDays(1)).end(today.plusYears(1)).build())
    }

    private fun persistedBranch(name: String) = branchRepository.save(branch().id(null).name(name).image("$name.png").build())

    private fun persistedMember(username: String) = userRepository.save(user().id(null).username(username).firstName("Pieter").build())

    private fun persistedMembership(period: MembershipPeriod, branch: Branch, member: User): Membership {
        return membershipRepository.save(membership().id(null).paid().price(PRICE).period(period).branchId(branch.id!!).userId(member.id!!).build())
    }

    @Test
    fun `should return membership with period branch and user when getting by id`() {
        // given
        val period = persistedPeriod()
        val branch = persistedBranch("Kapoenen")
        val member = persistedMember("member-by-id")
        val membership = persistedMembership(period, branch, member)

        // when
        val result = mockMvc.perform(get("/memberships/${membership.id}"))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(membership.id))
            .andExpect(jsonPath("$.period.id").value(period.id))
            .andExpect(jsonPath("$.period.start").value(period.start.toString()))
            .andExpect(jsonPath("$.period.end").value(period.end.toString()))
            .andExpect(jsonPath("$.branch.id").value(branch.id))
            .andExpect(jsonPath("$.branch.name").value(branch.name))
            .andExpect(jsonPath("$.branch.image").value(branch.image))
            .andExpect(jsonPath("$.branch.length()").value(3))
            .andExpect(jsonPath("$.user.username").value(member.username))
            .andExpect(jsonPath("$.user.firstName").value(member.firstName))
            .andExpect(jsonPath("$.user.name").value(member.name))
            .andExpect(jsonPath("$.user.email").value(member.email))
            .andExpect(jsonPath("$.user.level").exists())
            .andExpect(jsonPath("$.user.hasReduction").value(member.hasReduction))
            .andExpect(jsonPath("$.price").value(PRICE))
            .andExpect(jsonPath("$.paid").value(true))
            .andExpect(jsonPath("$.createdDate").exists())
    }

    @Test
    fun `should list current memberships of branch for staff`() {
        // given
        users.admin(STAFF)
        val period = persistedPeriod()
        val branch = persistedBranch("Kapoenen")
        val otherBranch = persistedBranch("Welpen")
        val member = persistedMember("member-of-branch")
        val membership = persistedMembership(period, branch, member)
        persistedMembership(period, otherBranch, persistedMember("member-of-other-branch"))

        // when
        val result = mockMvc.perform(get("/memberships/branch/${branch.id}").with(jwt().jwt { it.subject(STAFF) }))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value(membership.id))
            .andExpect(jsonPath("$[0].branch.name").value(branch.name))
            .andExpect(jsonPath("$[0].user.username").value(member.username))
    }

    @Test
    fun `should refuse branch listing for user without role`() {
        // given
        users.withoutRoles(MEMBER)
        val branch = persistedBranch("Kapoenen")

        // when
        val result = mockMvc.perform(get("/memberships/branch/${branch.id}").with(jwt().jwt { it.subject(MEMBER) }))

        // then
        result.andExpect(status().isForbidden)
    }

    companion object {
        private const val STAFF = "staff"
        private const val MEMBER = "member"
        private const val PRICE = 45.0
    }
}
