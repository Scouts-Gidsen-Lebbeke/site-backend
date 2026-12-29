package be.sgl.backend.dto.role

import be.sgl.backend.people.UserDTO
import be.sgl.backend.people.domain.User
import be.sgl.backend.organization.domain.Role
import be.sgl.backend.organization.web.RoleDTO
import be.sgl.backend.shared.security.RoleLevel

// read-only
data class UserRoleDTO(
    var id: Int?,
    var user: UserDTO,
    var role: RoleDTO
) {
    companion object {
        fun of(user: User, level: RoleLevel, role: Role): UserRoleDTO {
            return UserRoleDTO(null, UserDTO.of(user, level), RoleDTO.of(role))
        }
    }
}
