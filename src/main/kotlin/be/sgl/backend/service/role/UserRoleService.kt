package be.sgl.backend.service.role

import be.sgl.backend.access.AccessApi
import be.sgl.backend.dto.role.UserRoleDTO
import be.sgl.backend.organization.application.BranchService
import be.sgl.backend.organization.application.RoleService
import be.sgl.backend.organization.domain.Role
import be.sgl.backend.organization.domain.RoleRepository
import be.sgl.backend.organization.web.BranchDTO
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import jakarta.persistence.EntityManager
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class UserRoleService(
    private val roleService: RoleService,
    private val roleRepository: RoleRepository,
    private val branchService: BranchService,
    private val roleAssigner: RoleAssigner,
    private val accessApi: AccessApi,
    private val userRepository: UserRepository,
    private val entityManager: EntityManager,
    private val userLevelProvider: UserLevelProvider
) {

    @Transactional
    fun markUserAsStaff(branchId: Int, username: String): UserRoleDTO {
        val role = roleRepository.getStaffRoleToSyncByBranch(roleService.getBranchById(branchId))
        checkNotNull(role) { "No staff role configured for the given branch!" }
        return assignRole(username, role)
    }

    @Transactional
    fun markUserAsAdmin(username: String): UserRoleDTO {
        val role = roleService.findAdminRole()
        return assignRole(username, role)
    }

    private fun assignRole(username: String, role: Role): UserRoleDTO {
        val user = getUserByUsername(username)
        check(roleAssigner.startRole(user, role)) { "User already has this role!" }
        entityManager.flush()
        entityManager.refresh(user)
        return UserRoleDTO.of(user, userLevelProvider.levelsOf(listOf(user.id!!))[user.id] ?: RoleLevel.GUEST, role)
    }

    @Transactional
    fun deassignRoleFromUser(roleId: Int, username: String) {
        val user = getUserByUsername(username)
        val role = roleService.getRoleById(roleId)
        roleAssigner.endRole(user, role)
    }

    fun getUserRolesByRole(roleId: Int): List<UserRoleDTO> {
        val role = roleService.getRoleById(roleId)
        val users = userRepository.findAllById(accessApi.userIdsWithRole(roleId))
        val levels = userLevelProvider.levelsOf(users.map { it.id!! })
        return users.map { UserRoleDTO.of(it, levels[it.id] ?: RoleLevel.GUEST, role) }
    }

    fun getStaffBranch(username: String): BranchDTO? {
        val user = getUserByUsername(username)
        return accessApi.staffBranchIdOf(user.id!!)?.let(branchService::getBranch)
    }

    private fun getUserByUsername(username: String) =
        userRepository.findByUsername(username) ?: throw UserNotFoundException(username)
}
