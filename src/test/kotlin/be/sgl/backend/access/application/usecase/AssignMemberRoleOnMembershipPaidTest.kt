package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.membership.MembershipPaid
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.organization.RoleSummaryTestMother.memberRoleSummary
import org.assertj.core.api.Assertions.assertThatCode
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class AssignMemberRoleOnMembershipPaidTest {

    @Mock
    lateinit var roleApi: RoleApi
    @Mock
    lateinit var accessApi: AccessApi
    @InjectMocks
    lateinit var testee: AssignMemberRoleOnMembershipPaid

    private val event = MembershipPaid(membershipId = 3, userId = 4, branchId = 5)

    @Test
    fun `should assign member role of branch when membership is paid`() {
        // given
        val role = memberRoleSummary(event.branchId).id(9).build()
        given(roleApi.findMemberRole(event.branchId)).willReturn(role)
        given(accessApi.assign(event.userId, role.id)).willReturn(true)

        // when
        testee.on(event)

        // then
        then(accessApi).should().assign(event.userId, role.id)
    }

    @Test
    fun `should do nothing when branch has no member role`() {
        // given
        given(roleApi.findMemberRole(event.branchId)).willReturn(null)

        // when
        testee.on(event)

        // then
        then(accessApi).shouldHaveNoInteractions()
    }

    @Test
    fun `should not fail when user already has the role`() {
        // given
        val role = memberRoleSummary(event.branchId).id(9).build()
        given(roleApi.findMemberRole(event.branchId)).willReturn(role)
        given(accessApi.assign(event.userId, role.id)).willReturn(false)

        // when / then
        assertThatCode { testee.on(event) }.doesNotThrowAnyException()
    }
}
