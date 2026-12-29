package be.sgl.backend.membership.web

import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.membership.domain.entity.MembershipPeriod
import be.sgl.backend.membership.domain.entity.MembershipPeriodTestMother.membershipPeriod
import be.sgl.backend.membership.domain.entity.MembershipTestMother.membership
import be.sgl.backend.membership.domain.repository.MembershipPeriodRepository
import be.sgl.backend.membership.domain.repository.MembershipRepository
import be.sgl.backend.organization.domain.entity.Branch
import be.sgl.backend.organization.domain.entity.BranchTestMother.branch
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.entity.User
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.config.CustomUserDetailsTestMother.userDetails
import be.sgl.backend.shared.util.IntegrationTest
import be.sgl.backend.shared.util.PersistedUsers
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user as loggedInAs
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
    fun `should return only the payment status when the confirmation token is known`() {
        // given
        val membership = persistedMembership(persistedPeriod(), persistedBranch("Kapoenen"), persistedMember("member-by-token"))

        // when
        val result = mockMvc.perform(get("/memberships/${membership.confirmationToken}"))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(3))
            .andExpect(jsonPath("$.description").value(membership.getDescription()))
            .andExpect(jsonPath("$.price").value(PRICE))
            .andExpect(jsonPath("$.paid").value(true))
    }

    @Test
    fun `should not find the membership when it is looked up by its numeric id`() {
        // given
        val membership = persistedMembership(persistedPeriod(), persistedBranch("Kapoenen"), persistedMember("member-by-id"))

        // when
        val result = mockMvc.perform(get("/memberships/${membership.id}"))

        // then
        result.andExpect(status().isNotFound)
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
            .andExpect(jsonPath("$[0].period.id").value(period.id))
            .andExpect(jsonPath("$[0].period.start").value(period.start.toString()))
            .andExpect(jsonPath("$[0].period.end").value(period.end.toString()))
            .andExpect(jsonPath("$[0].branch.id").value(branch.id))
            .andExpect(jsonPath("$[0].branch.name").value(branch.name))
            .andExpect(jsonPath("$[0].branch.image").value(branch.image))
            .andExpect(jsonPath("$[0].branch.length()").value(3))
            .andExpect(jsonPath("$[0].user.username").value(member.username))
            .andExpect(jsonPath("$[0].user.firstName").value(member.firstName))
            .andExpect(jsonPath("$[0].user.name").value(member.name))
            .andExpect(jsonPath("$[0].user.email").value(member.email))
            .andExpect(jsonPath("$[0].user.level").exists())
            .andExpect(jsonPath("$[0].user.hasReduction").value(member.hasReduction))
            .andExpect(jsonPath("$[0].price").value(PRICE))
            .andExpect(jsonPath("$[0].paid").value(true))
            .andExpect(jsonPath("$[0].createdDate").exists())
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

    @Test
    fun `should hide the certificate when the membership belongs to another user`() {
        // given
        users.withoutRoles(MEMBER)
        val membership = persistedMembership(persistedPeriod(), persistedBranch("Kapoenen"), persistedMember("certificate-owner"))

        // when
        val result = mockMvc.perform(get("/memberships/${membership.id}/certificate").with(loggedInAs(userDetails().username(MEMBER).build())))

        // then
        result.andExpect(status().isNotFound)
    }

    companion object {
        private const val STAFF = "staff"
        private const val MEMBER = "member"
        private const val PRICE = 45.0
    }
}
