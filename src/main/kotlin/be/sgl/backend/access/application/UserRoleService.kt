package be.sgl.backend.access.application

import be.sgl.backend.access.AccessApi
import be.sgl.backend.access.web.dto.UserRoleDTO
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchDTO
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.UserNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class UserRoleService(
    private val roleApi: RoleApi,
    private val branchApi: BranchApi,
    private val accessApi: AccessApi,
    private val userApi: UserApi
) {

    @Transactional(readOnly = true)
    fun getUserRolesByRole(roleId: Int): List<UserRoleDTO> {
        val role = roleApi.getRole(roleId)
        val userIds = accessApi.userIdsWithRole(roleId)
        val users = userApi.findUserDtos(userIds)
        val roleDto = roleApi.findRoleDtos(listOf(role.id))[role.id]!!
        return userIds.mapNotNull { users[it] }.map { UserRoleDTO(null, it, roleDto) }
    }

    @Transactional(readOnly = true)
    fun getStaffBranch(username: String): BranchDTO? {
        val userId = userApi.findIdByUsername(username) ?: throw UserNotFoundException(username)
        return accessApi.staffBranchIdOf(userId)?.let(branchApi::findBranchDto)
    }
}
