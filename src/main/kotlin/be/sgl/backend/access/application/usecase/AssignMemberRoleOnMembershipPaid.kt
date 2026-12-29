package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.membership.MembershipPaid
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class AssignMemberRoleOnMembershipPaid(
    private val roleApi: RoleApi,
    private val accessApi: AccessApi
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: MembershipPaid) {
        roleApi.findMemberRole(event.branchId)?.let {
            logger.info { "Membership #${event.membershipId} to branch #${event.branchId} requires role ${it.name}, assigning it..." }
            if (!accessApi.assign(event.userId, it.id)) {
                logger.warn { "User #${event.userId} already has the role ${it.name}, assignment skipped." }
            }
        }
    }
}
