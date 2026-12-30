package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.payment.PaymentCanceled
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class RemoveCanceledActivityRegistration(
    private val registrationRepository: ActivityRegistrationRepository
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: PaymentCanceled) {
        if (event.ownerType != ActivityRegistration.PAYMENT_OWNER) return
        val registration = registrationRepository.findById(event.ownerId).orElse(null)
        if (registration == null) {
            logger.warn { "Activity registration #${event.ownerId} not found for canceled payment!" }
            return
        }
        execute(registration)
    }

    fun execute(registration: ActivityRegistration) {
        registrationRepository.delete(registration)
    }
}
