package be.sgl.backend.organization

import be.sgl.backend.shared.security.RoleLevel

object RoleDTOTestMother {

    fun roleDto() = RoleDTOBuilder()

    class RoleDTOBuilder {
        private var id = 1
        private var level = RoleLevel.GUEST

        fun id(id: Int) = apply { this.id = id }

        fun level(level: RoleLevel) = apply { this.level = level }

        fun build() = RoleDTO(id, null, null, "roleName", null, null, level)
    }
}
