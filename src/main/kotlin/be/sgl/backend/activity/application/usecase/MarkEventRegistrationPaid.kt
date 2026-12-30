package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.payment.PaymentCompleted
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class MarkEventRegistrationPaid(
    private val registrationRepository: EventRegistrationRepository,
    private val mailService: MailService
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: PaymentCompleted) {
        if (event.ownerType != EventRegistration.PAYMENT_OWNER) return
        val registration = registrationRepository.findById(event.ownerId).orElse(null)
        if (registration == null) {
            logger.warn { "Event registration #${event.ownerId} not found for completed payment!" }
            return
        }
        execute(registration)
    }

    fun execute(registration: EventRegistration) {
        if (registration.paid) {
            logger.info { "Event registration #${registration.id} is already paid, skipped." }
            return
        }
        registration.markPaid()
        registrationRepository.save(registration)
        if (!registration.subscribable.sendConfirmation) return
        val params = mapOf(
            "customer" to "${registration.firstName} ${registration.name}",
            "price" to registration.price,
            "eventName" to registration.subscribable.name,
            "additionalData" to registration.getAdditionalDataMap()
        )
        val mailBuilder = mailService.builder()
            .to(registration.email)
            .subject("Bevestiging registratie")
            .template("event-confirmation.html", params)
        registration.subscribable.communicationCC?.let { mailBuilder.cc(it) }
        mailBuilder.send()
    }
}
