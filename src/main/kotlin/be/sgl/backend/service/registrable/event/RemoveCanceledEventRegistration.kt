package be.sgl.backend.service.registrable.event

import be.sgl.backend.entity.registrable.event.EventRegistration
import be.sgl.backend.payment.PaymentCanceled
import be.sgl.backend.repository.event.EventRegistrationRepository
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class RemoveCanceledEventRegistration(
    private val registrationRepository: EventRegistrationRepository
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: PaymentCanceled) {
        if (event.ownerType != EventRegistration.PAYMENT_OWNER) return
        val registration = registrationRepository.findById(event.ownerId).orElse(null)
        if (registration == null) {
            logger.warn { "Event registration #${event.ownerId} not found for canceled payment!" }
            return
        }
        execute(registration)
    }

    fun execute(registration: EventRegistration) {
        registrationRepository.delete(registration)
    }
}
