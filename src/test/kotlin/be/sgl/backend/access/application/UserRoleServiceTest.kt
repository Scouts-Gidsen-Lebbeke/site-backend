package be.sgl.backend.access.application

import be.sgl.backend.access.AccessApi
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchDTOTestMother.branchDto
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.organization.RoleDTOTestMother.roleDto
import be.sgl.backend.organization.RoleSummaryTestMother.staffRoleSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserDTOTestMother.userDto
import be.sgl.backend.shared.exception.RoleNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class UserRoleServiceTest {

    @Mock
    lateinit var roleApi: RoleApi
    @Mock
    lateinit var branchApi: BranchApi
    @Mock
    lateinit var accessApi: AccessApi
    @Mock
    lateinit var userApi: UserApi
    @InjectMocks
    lateinit var testee: UserRoleService

    private val branchId = 4
    private val username = "jdoe"

    @Nested
    inner class GetUserRolesByRole {

        @Test
        fun `should map the holders of the role when it exists`() {
            // given
            val role = staffRoleSummary(branchId).id(2).build()
            val roleDto = roleDto().id(role.id).level(RoleLevel.STAFF).build()
            val user = userDto().username(username).level(RoleLevel.STAFF).build()
            given(roleApi.getRole(role.id)).willReturn(role)
            given(accessApi.userIdsWithRole(role.id)).willReturn(listOf(7))
            given(userApi.findUserDtos(listOf(7))).willReturn(mapOf(7 to user))
            given(roleApi.findRoleDtos(listOf(role.id))).willReturn(mapOf(role.id to roleDto))

            // when
            val result = testee.getUserRolesByRole(role.id)

            // then
            assertThat(result).hasSize(1)
            assertThat(result.single().user).isEqualTo(user)
            assertThat(result.single().role).isEqualTo(roleDto)
        }

        @Test
        fun `should return an empty list when nobody holds the role`() {
            // given
            val role = staffRoleSummary(branchId).id(2).build()
            given(roleApi.getRole(role.id)).willReturn(role)
            given(accessApi.userIdsWithRole(role.id)).willReturn(emptyList())
            given(userApi.findUserDtos(emptyList())).willReturn(emptyMap())
            given(roleApi.findRoleDtos(listOf(role.id))).willReturn(mapOf(role.id to roleDto().id(role.id).build()))

            // when
            val result = testee.getUserRolesByRole(role.id)

            // then
            assertThat(result).isEmpty()
        }

        @Test
        fun `should throw when the role does not exist`() {
            // given
            given(roleApi.getRole(2)).willAnswer { throw RoleNotFoundException() }

            // when / then
            assertThatThrownBy { testee.getUserRolesByRole(2) }
                .isInstanceOf(RoleNotFoundException::class.java)
            then(accessApi).shouldHaveNoInteractions()
        }
    }

    @Nested
    inner class GetStaffBranch {

        @Test
        fun `should return the staff branch when the user has an active one`() {
            // given
            val branch = branchDto().id(branchId).build()
            given(userApi.findIdByUsername(username)).willReturn(7)
            given(accessApi.staffBranchIdOf(7)).willReturn(branchId)
            given(branchApi.findBranchDto(branchId)).willReturn(branch)

            // when
            val result = testee.getStaffBranch(username)

            // then
            assertThat(result).isEqualTo(branch)
        }

        @Test
        fun `should return null when the user has no active staff branch`() {
            // given
            given(userApi.findIdByUsername(username)).willReturn(7)
            given(accessApi.staffBranchIdOf(7)).willReturn(null)

            // when
            val result = testee.getStaffBranch(username)

            // then
            assertThat(result).isNull()
            then(branchApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should throw when the user does not exist`() {
            // given
            given(userApi.findIdByUsername(username)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.getStaffBranch(username) }
                .isInstanceOf(UserNotFoundException::class.java)
                .hasMessage("User $username not found")
            then(accessApi).shouldHaveNoInteractions()
        }
    }
}
