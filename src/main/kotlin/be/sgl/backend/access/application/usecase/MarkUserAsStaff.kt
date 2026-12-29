package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.access.ExternalRoleSync
import be.sgl.backend.access.web.dto.UserRoleDTO
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.util.Usecase
import org.springframework.transaction.annotation.Transactional

@Usecase
class MarkUserAsStaff(
    private val roleApi: RoleApi,
    private val userApi: UserApi,
    private val accessApi: AccessApi,
    private val externalRoleSync: ExternalRoleSync
) {

    @Transactional
    fun execute(branchId: Int, username: String): UserRoleDTO {
        val role = checkNotNull(roleApi.findStaffRoleToSync(branchId)) { "No staff role configured for the given branch!" }
        val userId = userApi.findIdByUsername(username) ?: throw UserNotFoundException(username)
        check(accessApi.assign(userId, role.id)) { "User already has this role!" }
        externalRoleSync.started(userId, role)
        return UserRoleDTO(null, userApi.findUserDtos(listOf(userId))[userId]!!, roleApi.findRoleDtos(listOf(role.id))[role.id]!!)
    }
}
