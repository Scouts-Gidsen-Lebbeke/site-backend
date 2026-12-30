package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.access.ExternalRoleSync
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.organization.RoleDTOTestMother.roleDto
import be.sgl.backend.organization.RoleSummaryTestMother.staffRoleSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserDTOTestMother.userDto
import be.sgl.backend.shared.exception.UserNotFoundException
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
class MarkUserAsStaffTest {

    @Mock
    lateinit var roleApi: RoleApi
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var accessApi: AccessApi
    @Mock
    lateinit var externalRoleSync: ExternalRoleSync
    @InjectMocks
    lateinit var testee: MarkUserAsStaff

    private val branchId = 4
    private val userId = 7
    private val username = "jdoe"
    private val role = staffRoleSummary(branchId).id(2).build()

    @Test
    fun `should assign staff role and start external sync when user lacks it`() {
        // given
        val user = userDto().username(username).build()
        val roleDto = roleDto().id(role.id).build()
        given(roleApi.findStaffRoleToSync(branchId)).willReturn(role)
        given(userApi.findIdByUsername(username)).willReturn(userId)
        given(accessApi.assign(userId, role.id)).willReturn(true)
        given(userApi.findUserDtos(listOf(userId))).willReturn(mapOf(userId to user))
        given(roleApi.findRoleDtos(listOf(role.id))).willReturn(mapOf(role.id to roleDto))

        // when
        val result = testee.execute(branchId, username)

        // then
        assertThat(result.user).isEqualTo(user)
        assertThat(result.role).isEqualTo(roleDto)
        then(externalRoleSync).should().started(userId, role)
    }

    @Test
    fun `should fail when user already has the role`() {
        // given
        given(roleApi.findStaffRoleToSync(branchId)).willReturn(role)
        given(userApi.findIdByUsername(username)).willReturn(userId)
        given(accessApi.assign(userId, role.id)).willReturn(false)

        // when / then
        assertThatThrownBy { testee.execute(branchId, username) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("User already has this role!")
        then(externalRoleSync).shouldHaveNoInteractions()
    }

    @Test
    fun `should fail when branch has no staff role to sync`() {
        // given
        given(roleApi.findStaffRoleToSync(branchId)).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute(branchId, username) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("No staff role configured for the given branch!")
        then(accessApi).shouldHaveNoInteractions()
        then(externalRoleSync).shouldHaveNoInteractions()
    }

    @Test
    fun `should throw not found when username is unknown`() {
        // given
        given(roleApi.findStaffRoleToSync(branchId)).willReturn(role)
        given(userApi.findIdByUsername(username)).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute(branchId, username) }
            .isInstanceOf(UserNotFoundException::class.java)
        then(accessApi).shouldHaveNoInteractions()
        then(externalRoleSync).shouldHaveNoInteractions()
    }
}
