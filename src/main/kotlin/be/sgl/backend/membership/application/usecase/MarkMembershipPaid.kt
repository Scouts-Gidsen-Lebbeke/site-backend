package be.sgl.backend.membership.application.usecase

import be.sgl.backend.membership.MembershipPaid
import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.membership.domain.repository.MembershipRepository
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.payment.PaymentCompleted
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.context.ApplicationEventPublisher
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class MarkMembershipPaid(
    private val membershipRepository: MembershipRepository,
    private val userApi: UserApi,
    private val branchApi: BranchApi,
    private val mailService: MailService,
    private val eventPublisher: ApplicationEventPublisher
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: PaymentCompleted) {
        if (event.ownerType != Membership.PAYMENT_OWNER) return
        val membership = membershipRepository.findById(event.ownerId).orElse(null)
        if (membership == null) {
            logger.warn { "Membership #${event.ownerId} not found for completed payment!" }
            return
        }
        execute(membership)
    }

    fun execute(membership: Membership) {
        if (membership.paid) {
            logger.info { "Membership #${membership.id} is already paid, skipped." }
            return
        }
        membership.markPaid()
        membershipRepository.save(membership)
        eventPublisher.publishEvent(MembershipPaid(membership.id!!, membership.userId, membership.branchId))
        val member = checkNotNull(userApi.findSummary(membership.userId)) { "User #${membership.userId} of membership #${membership.id} not found!" }
        val params = mapOf(
            "member" to member.firstName,
            "price" to membership.price,
            "periodName" to membership.period.toString(),
            "branchName" to branchApi.findSummaries(listOf(membership.branchId))[membership.branchId]?.name
        )
        val mailBuilder = mailService.builder()
            .to(member.email)
            .subject("Bevestiging inschrijving")
        if (member.username == null) {
            logger.debug { "Membership for new user, sending new user confirmation..." }
            mailBuilder.template("membership-new-user-confirmation.html", params)
        } else {
            mailBuilder.template("membership-confirmation.html", params)
        }
        mailBuilder.send()
    }
}
