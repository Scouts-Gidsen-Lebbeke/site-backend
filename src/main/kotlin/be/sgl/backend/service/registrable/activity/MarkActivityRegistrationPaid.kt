package be.sgl.backend.service.registrable.activity

import be.sgl.backend.entity.registrable.activity.ActivityRegistration
import be.sgl.backend.payment.PaymentCompleted
import be.sgl.backend.repository.activity.ActivityRegistrationRepository
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class MarkActivityRegistrationPaid(
    private val registrationRepository: ActivityRegistrationRepository,
    private val mailService: MailService
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: PaymentCompleted) {
        if (event.ownerType != ActivityRegistration.PAYMENT_OWNER) return
        val registration = registrationRepository.findById(event.ownerId).orElse(null)
        if (registration == null) {
            logger.warn { "Activity registration #${event.ownerId} not found for completed payment!" }
            return
        }
        execute(registration)
    }

    fun execute(registration: ActivityRegistration) {
        if (registration.paid) {
            logger.info { "Activity registration #${registration.id} is already paid, skipped." }
            return
        }
        registration.markPaid()
        registrationRepository.save(registration)
        if (!registration.subscribable.sendConfirmation) return
        val params = mapOf(
            "member" to registration.user.firstName,
            "price" to registration.price,
            "activityName" to registration.subscribable.name,
            "branchName" to registration.restriction.branch.name,
            "restrictionName" to registration.restriction.name,
            "additionalData" to registration.getAdditionalDataMap()
        )
        val mailBuilder = mailService.builder()
            .to(registration.user.email)
            .subject("Bevestiging inschrijving")
            .template("activity-confirmation.html", params)
        registration.subscribable.communicationCC?.let { mailBuilder.cc(it) }
        mailBuilder.send()
    }
}
