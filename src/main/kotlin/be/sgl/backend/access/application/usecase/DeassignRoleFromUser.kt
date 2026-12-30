package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.access.ExternalRoleSync
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.util.Usecase
import org.springframework.transaction.annotation.Transactional

@Usecase
class DeassignRoleFromUser(
    private val roleApi: RoleApi,
    private val userApi: UserApi,
    private val accessApi: AccessApi,
    private val externalRoleSync: ExternalRoleSync
) {

    @Transactional
    fun execute(roleId: Int, username: String) {
        val userId = userApi.findIdByUsername(username) ?: throw UserNotFoundException(username)
        val role = roleApi.getRole(roleId)
        accessApi.revoke(userId, role.id)
        externalRoleSync.ended(userId, role)
    }
}
