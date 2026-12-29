package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.access.ExternalRoleSync
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.organization.RoleSummaryTestMother.staffRoleSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.RoleNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.inOrder
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class DeassignRoleFromUserTest {

    @Mock
    lateinit var roleApi: RoleApi
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var accessApi: AccessApi
    @Mock
    lateinit var externalRoleSync: ExternalRoleSync
    @InjectMocks
    lateinit var testee: DeassignRoleFromUser

    private val userId = 7
    private val username = "jdoe"
    private val role = staffRoleSummary(4).id(2).build()

    @Test
    fun `should revoke role and end external sync when deassigned`() {
        // given
        given(userApi.findIdByUsername(username)).willReturn(userId)
        given(roleApi.getRole(role.id)).willReturn(role)

        // when
        testee.execute(role.id, username)

        // then
        val order = inOrder(accessApi, externalRoleSync)
        order.verify(accessApi).revoke(userId, role.id)
        order.verify(externalRoleSync).ended(userId, role)
    }

    @Test
    fun `should throw not found when username is unknown`() {
        // given
        given(userApi.findIdByUsername(username)).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute(role.id, username) }
            .isInstanceOf(UserNotFoundException::class.java)
        then(accessApi).shouldHaveNoInteractions()
        then(externalRoleSync).shouldHaveNoInteractions()
    }

    @Test
    fun `should throw not found when role is unknown`() {
        // given
        given(userApi.findIdByUsername(username)).willReturn(userId)
        given(roleApi.getRole(role.id)).willAnswer { throw RoleNotFoundException() }

        // when / then
        assertThatThrownBy { testee.execute(role.id, username) }
            .isInstanceOf(RoleNotFoundException::class.java)
        then(accessApi).shouldHaveNoInteractions()
        then(externalRoleSync).shouldHaveNoInteractions()
    }
}
