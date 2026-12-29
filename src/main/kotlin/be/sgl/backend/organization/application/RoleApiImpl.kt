package be.sgl.backend.organization.application

import be.sgl.backend.organization.RoleApi
import be.sgl.backend.organization.RoleDTO
import be.sgl.backend.organization.RoleSummary
import be.sgl.backend.organization.domain.entity.Role
import be.sgl.backend.organization.domain.entity.Role.Companion.adminRole
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.shared.exception.BranchNotFoundException
import be.sgl.backend.shared.exception.RoleNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Component
class RoleApiImpl(
    private val roleRepository: RoleRepository,
    private val branchRepository: BranchRepository
) : RoleApi {

    @Transactional(readOnly = true)
    override fun findRoles(ids: Collection<Int>): List<RoleSummary> {
        return roleRepository.findAllById(ids).map { it.toSummary() }
    }

    @Transactional(readOnly = true)
    override fun findStaffRoles(branchId: Int): List<RoleSummary> {
        return roleRepository.findByStaffBranchId(branchId).map { it.toSummary() }
    }

    @Transactional(readOnly = true)
    override fun findMemberRole(branchId: Int): RoleSummary? {
        val branch = branchRepository.findByIdOrNull(branchId) ?: return null
        return roleRepository.getRoleToSyncByBranch(branch)?.toSummary()
    }

    @Transactional(readOnly = true)
    override fun findMemberRoles(): List<RoleSummary> {
        return roleRepository.findAll().filter { it.memberRole }.map { it.toSummary() }
    }

    @Transactional(readOnly = true)
    override fun getRole(id: Int): RoleSummary {
        return roleRepository.findByIdOrNull(id)?.toSummary() ?: throw RoleNotFoundException()
    }

    @Transactional(readOnly = true)
    override fun findByExternalId(externalId: String): RoleSummary? {
        return roleRepository.getRoleByExternalIdEquals(externalId)?.toSummary()
    }

    @Transactional(readOnly = true)
    override fun findAdminRole(): RoleSummary {
        return roleRepository.findByLevel(RoleLevel.ADMIN).firstOrNull()?.toSummary()
            ?: throw IllegalStateException("No admin role configured!")
    }

    @Transactional(readOnly = true)
    override fun findStaffRoleToSync(branchId: Int): RoleSummary? {
        val branch = branchRepository.findByIdOrNull(branchId) ?: throw BranchNotFoundException()
        return roleRepository.getStaffRoleToSyncByBranch(branch)?.toSummary()
    }

    @Transactional
    override fun ensureAdminRole(externalId: String?, backupExternalId: String?): RoleSummary? {
        if (roleRepository.count() == 0L) {
            return roleRepository.save(adminRole("Admin", externalId, backupExternalId)).toSummary()
        }
        return roleRepository.findByLevel(RoleLevel.ADMIN).firstOrNull()?.toSummary()
    }

    @Transactional(readOnly = true)
    override fun findRoleDtos(ids: Collection<Int>): Map<Int, RoleDTO> {
        return roleRepository.findAllById(ids).map(RoleDTO::of).associateBy(RoleDTO::id)
    }

    private fun Role.toSummary(): RoleSummary {
        return RoleSummary(id!!, name, level, branch?.id, staffBranch?.id, externalId, backupExternalId)
    }
}
