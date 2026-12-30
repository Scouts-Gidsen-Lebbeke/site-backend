package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.payment.PaymentRefunded
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class RemoveRefundedActivityRegistration(
    private val registrationRepository: ActivityRegistrationRepository,
    private val mailService: MailService,
    private val userApi: UserApi
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: PaymentRefunded) {
        if (event.ownerType != ActivityRegistration.PAYMENT_OWNER) return
        val registration = registrationRepository.findById(event.ownerId).orElse(null)
        if (registration == null) {
            logger.warn { "Activity registration #${event.ownerId} not found for refunded payment!" }
            return
        }
        execute(registration, event.refundedAmount)
    }

    fun execute(registration: ActivityRegistration, refundedAmount: Double) {
        registrationRepository.delete(registration)
        val user = userApi.findSummary(registration.userId) ?: throw UserNotFoundException("#${registration.userId}")
        val params = mapOf(
            "member" to user.firstName,
            "price" to refundedAmount,
            "activityName" to registration.subscribable.name,
        )
        val mailBuilder = mailService.builder()
            .to(user.email)
            .subject("Annulatie inschrijving")
            .template("cancel-activity-confirmation.html", params)
        registration.subscribable.communicationCC?.let { mailBuilder.cc(it) }
        mailBuilder.send()
    }
}
