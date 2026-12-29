package be.sgl.backend.people

import be.sgl.backend.shared.security.RoleLevel

object UserDTOTestMother {

    fun userDto() = UserDTOBuilder()

    class UserDTOBuilder {
        private var username: String? = "username"
        private var level = RoleLevel.GUEST

        fun username(username: String?) = apply { this.username = username }

        fun level(level: RoleLevel) = apply { this.level = level }

        fun build() = UserDTO(username, "lastName", "firstName", "firstName.lastName@corp.com", null, level, null, null,
            null, null, null, null, false, false)
    }
}
