package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.domain.entity.UserRole
import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.membership.MembershipApi
import be.sgl.backend.membership.MembershipSummary
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.organization.RoleSummaryTestMother.memberRoleSummary
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class RevokeExpiredMemberRolesTest {

    @Mock
    lateinit var membershipApi: MembershipApi
    @Mock
    lateinit var roleApi: RoleApi
    @Mock
    lateinit var userRoleRepository: UserRoleRepository
    @Mock
    lateinit var assignRole: AssignRole
    @InjectMocks
    lateinit var testee: RevokeExpiredMemberRoles

    private val oldBranchRole = memberRoleSummary(2).id(20).build()
    private val currentBranchRole = memberRoleSummary(3).id(30).build()
    private val periodId = 1

    @Test
    fun `should revoke nothing when no membership period is current`() {
        // given
        given(membershipApi.hasCurrentPeriod()).willReturn(false)

        // when
        testee.execute()

        // then
        then(userRoleRepository).shouldHaveNoInteractions()
        then(roleApi).shouldHaveNoInteractions()
        then(assignRole).shouldHaveNoInteractions()
    }

    @Test
    fun `should assign the member role when a current member lacks it`() {
        // given
        givenCurrentPeriod(MembershipSummary(1, 4, 3, periodId))
        given(roleApi.findMemberRoles()).willReturn(listOf(currentBranchRole))
        given(userRoleRepository.findByRoleId(currentBranchRole.id)).willReturn(emptyList())
        given(assignRole.execute(4, currentBranchRole.id)).willReturn(true)

        // when
        testee.execute()

        // then
        then(assignRole).should().execute(4, currentBranchRole.id)
    }

    @Test
    fun `should not assign the member role twice when a current member already holds it`() {
        // given
        val assignment = UserRole(4, currentBranchRole.id)
        givenCurrentPeriod(MembershipSummary(1, 4, 3, periodId))
        given(roleApi.findMemberRoles()).willReturn(listOf(currentBranchRole))
        given(userRoleRepository.findByRoleId(currentBranchRole.id)).willReturn(listOf(assignment))
        given(assignRole.execute(4, currentBranchRole.id)).willReturn(false)

        // when
        testee.execute()

        // then
        then(userRoleRepository).should().findByRoleId(currentBranchRole.id)
        then(userRoleRepository).shouldHaveNoMoreInteractions()
    }

    @Test
    fun `should keep the member role when the user has a paid membership in its branch`() {
        // given
        val assignment = UserRole(4, currentBranchRole.id)
        givenCurrentPeriod(MembershipSummary(1, 4, 3, periodId))
        given(roleApi.findMemberRoles()).willReturn(listOf(currentBranchRole))
        given(userRoleRepository.findByRoleId(currentBranchRole.id)).willReturn(listOf(assignment))

        // when
        testee.execute()

        // then
        then(userRoleRepository).should().findByRoleId(currentBranchRole.id)
        then(userRoleRepository).shouldHaveNoMoreInteractions()
    }

    @Test
    fun `should revoke the member role when the user has no current membership`() {
        // given
        val assignment = UserRole(4, currentBranchRole.id)
        givenCurrentPeriod()
        given(roleApi.findMemberRoles()).willReturn(listOf(currentBranchRole))
        given(userRoleRepository.findByRoleId(currentBranchRole.id)).willReturn(listOf(assignment))

        // when
        testee.execute()

        // then
        then(userRoleRepository).should().deleteAll(listOf(assignment))
    }

    @Test
    fun `should revoke only the old branch's member role when the user is a member of another branch now`() {
        // given
        val oldAssignment = UserRole(4, oldBranchRole.id)
        val currentAssignment = UserRole(4, currentBranchRole.id)
        givenCurrentPeriod(MembershipSummary(1, 4, 3, periodId))
        given(roleApi.findMemberRoles()).willReturn(listOf(oldBranchRole, currentBranchRole))
        given(userRoleRepository.findByRoleId(oldBranchRole.id)).willReturn(listOf(oldAssignment))
        given(userRoleRepository.findByRoleId(currentBranchRole.id)).willReturn(listOf(currentAssignment))

        // when
        testee.execute()

        // then
        then(userRoleRepository).should().deleteAll(listOf(oldAssignment))
    }

    @Test
    fun `should never touch staff or admin roles`() {
        // given
        givenCurrentPeriod()
        given(roleApi.findMemberRoles()).willReturn(emptyList())

        // when
        testee.execute()

        // then
        then(userRoleRepository).shouldHaveNoInteractions()
    }

    private fun givenCurrentPeriod(vararg memberships: MembershipSummary) {
        given(membershipApi.hasCurrentPeriod()).willReturn(true)
        given(membershipApi.findCurrentMemberships()).willReturn(memberships.toList())
    }
}
