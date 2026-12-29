package be.sgl.backend.membership.application.usecase

import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.membership.domain.repository.MembershipRepository
import be.sgl.backend.payment.PaymentCanceled
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class RemoveCanceledMembership(
    private val membershipRepository: MembershipRepository,
    private val userApi: UserApi
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: PaymentCanceled) {
        if (event.ownerType != Membership.PAYMENT_OWNER) return
        val membership = membershipRepository.findById(event.ownerId).orElse(null)
        if (membership == null) {
            logger.warn { "Membership #${event.ownerId} not found for canceled payment!" }
            return
        }
        execute(membership)
    }

    fun execute(membership: Membership) {
        membershipRepository.delete(membership)
        val member = userApi.findSummary(membership.userId) ?: return
        if (member.username == null) {
            userApi.deleteUnregistered(member.id)
        }
    }
}
