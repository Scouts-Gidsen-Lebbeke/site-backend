package be.sgl.backend.shared.util

import be.sgl.backend.access.domain.entity.UserRoleTestMother.userRole
import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.organization.domain.entity.RoleTestMother.adminRole
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.UserRepository

class PersistedUsers(
    private val userRepository: UserRepository,
    private val roleRepository: RoleRepository,
    private val userRoleRepository: UserRoleRepository
) {

    fun admin(username: String): Int {
        val role = roleRepository.save(adminRole().id(null).build())
        val admin = userRepository.save(user().id(null).username(username).build())
        userRoleRepository.save(userRole().userId(admin.id!!).roleId(role.id!!).build())
        return role.id!!
    }

    fun withoutRoles(username: String) {
        userRepository.save(user().id(null).username(username).build())
    }

    fun deleteAll() {
        userRoleRepository.deleteAll()
        userRepository.deleteAll()
        roleRepository.deleteAll()
    }
}
