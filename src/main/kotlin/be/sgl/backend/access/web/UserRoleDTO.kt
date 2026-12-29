package be.sgl.backend.access.web

import be.sgl.backend.organization.RoleDTO
import be.sgl.backend.people.UserDTO

data class UserRoleDTO(
    var id: Int?,
    var user: UserDTO,
    var role: RoleDTO
)
