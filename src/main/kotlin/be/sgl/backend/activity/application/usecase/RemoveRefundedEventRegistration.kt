package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.payment.PaymentRefunded
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class RemoveRefundedEventRegistration(
    private val registrationRepository: EventRegistrationRepository,
    private val mailService: MailService
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: PaymentRefunded) {
        if (event.ownerType != EventRegistration.PAYMENT_OWNER) return
        val registration = registrationRepository.findById(event.ownerId).orElse(null)
        if (registration == null) {
            logger.warn { "Event registration #${event.ownerId} not found for refunded payment!" }
            return
        }
        execute(registration, event.refundedAmount)
    }

    fun execute(registration: EventRegistration, refundedAmount: Double) {
        registrationRepository.delete(registration)
        val params = mapOf(
            "customer" to "${registration.firstName} ${registration.name}",
            "price" to refundedAmount,
            "eventName" to registration.subscribable.name,
        )
        val mailBuilder = mailService.builder()
            .to(registration.email)
            .subject("Annulatie registratie")
            .template("cancel-event-confirmation.html", params)
        registration.subscribable.communicationCC?.let { mailBuilder.cc(it) }
        mailBuilder.send()
    }
}
