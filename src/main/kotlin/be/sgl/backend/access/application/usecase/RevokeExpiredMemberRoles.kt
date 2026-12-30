package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.membership.MembershipApi
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.shared.util.ForInternalOrganization
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.transaction.annotation.Transactional

@Usecase
@ForInternalOrganization
class RevokeExpiredMemberRoles(
    private val membershipApi: MembershipApi,
    private val roleApi: RoleApi,
    private val userRoleRepository: UserRoleRepository,
    private val assignRole: AssignRole
) {

    private val logger = KotlinLogging.logger {}

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    fun execute() {
        if (!membershipApi.hasCurrentPeriod()) {
            logger.info { "No membership period is current, no member roles revoked." }
            return
        }
        val current = membershipApi.findCurrentMemberships().map { it.userId to it.branchId }.toSet()
        val memberRoles = roleApi.findMemberRoles()
        var revoked = 0
        memberRoles.forEach { role ->
            val branchId = role.branchId ?: return@forEach
            val expired = userRoleRepository.findByRoleId(role.id).filter { (it.userId to branchId) !in current }
            if (expired.isNotEmpty()) {
                userRoleRepository.deleteAll(expired)
                revoked += expired.size
            }
        }
        logger.info { "Revoked $revoked member roles of expired memberships." }
        val roleIdByBranch = memberRoles.mapNotNull { role -> role.branchId?.let { it to role.id } }.toMap()
        val assigned = current.count { (userId, branchId) ->
            roleIdByBranch[branchId]?.let { assignRole.execute(userId, it) } ?: false
        }
        logger.info { "Re-assigned $assigned member roles of current memberships." }
    }
}
