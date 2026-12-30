package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.access.ExternalRoleSync
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.organization.RoleDTOTestMother.roleDto
import be.sgl.backend.organization.RoleSummaryTestMother.adminRoleSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserDTOTestMother.userDto
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class MarkUserAsAdminTest {

    @Mock
    lateinit var roleApi: RoleApi
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var accessApi: AccessApi
    @Mock
    lateinit var externalRoleSync: ExternalRoleSync
    @InjectMocks
    lateinit var testee: MarkUserAsAdmin

    private val userId = 7
    private val username = "jdoe"
    private val role = adminRoleSummary().id(2).build()

    @Test
    fun `should assign admin role when admin role exists`() {
        // given
        val user = userDto().username(username).level(RoleLevel.ADMIN).build()
        val roleDto = roleDto().id(role.id).level(RoleLevel.ADMIN).build()
        given(roleApi.findAdminRole()).willReturn(role)
        given(userApi.findIdByUsername(username)).willReturn(userId)
        given(accessApi.assign(userId, role.id)).willReturn(true)
        given(userApi.findUserDtos(listOf(userId))).willReturn(mapOf(userId to user))
        given(roleApi.findRoleDtos(listOf(role.id))).willReturn(mapOf(role.id to roleDto))

        // when
        val result = testee.execute(username)

        // then
        assertThat(result.user).isEqualTo(user)
        assertThat(result.role).isEqualTo(roleDto)
        then(externalRoleSync).should().started(userId, role)
    }

    @Test
    fun `should fail when user already has the role`() {
        // given
        given(roleApi.findAdminRole()).willReturn(role)
        given(userApi.findIdByUsername(username)).willReturn(userId)
        given(accessApi.assign(userId, role.id)).willReturn(false)

        // when / then
        assertThatThrownBy { testee.execute(username) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("User already has this role!")
        then(externalRoleSync).shouldHaveNoInteractions()
    }

    @Test
    fun `should throw not found when username is unknown`() {
        // given
        given(roleApi.findAdminRole()).willReturn(role)
        given(userApi.findIdByUsername(username)).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute(username) }
            .isInstanceOf(UserNotFoundException::class.java)
        then(accessApi).shouldHaveNoInteractions()
    }
}
