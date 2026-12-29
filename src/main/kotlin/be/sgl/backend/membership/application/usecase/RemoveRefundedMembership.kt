package be.sgl.backend.membership.application.usecase

import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.membership.domain.repository.MembershipRepository
import be.sgl.backend.payment.PaymentRefunded
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class RemoveRefundedMembership(
    private val membershipRepository: MembershipRepository
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: PaymentRefunded) {
        if (event.ownerType != Membership.PAYMENT_OWNER) return
        val membership = membershipRepository.findById(event.ownerId).orElse(null)
        if (membership == null) {
            logger.warn { "Membership #${event.ownerId} not found for refunded payment!" }
            return
        }
        execute(membership)
    }

    fun execute(membership: Membership) {
        membershipRepository.delete(membership)
    }
}
