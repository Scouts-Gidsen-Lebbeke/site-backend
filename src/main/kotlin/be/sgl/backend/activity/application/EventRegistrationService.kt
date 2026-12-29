package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.activity.web.dto.EventRegistrationDTO
import be.sgl.backend.payment.PaymentConfirmationDTO
import be.sgl.backend.shared.exception.EventNotFoundException
import be.sgl.backend.shared.exception.EventRegistrationNotFoundException
import org.springframework.stereotype.Service

@Service
class EventRegistrationService(
    private val registrationRepository: EventRegistrationRepository,
    private val eventRepository: EventRepository
) {

    fun getAllRegistrationsForEvent(id: Int): List<EventRegistrationDTO> {
        val event = eventRepository.findById(id).orElseThrow { EventNotFoundException() }
        return registrationRepository.getPaidRegistrationsByEvent(event).map(EventRegistrationDTO::of)
    }

    fun getConfirmation(confirmationToken: String): PaymentConfirmationDTO {
        val registration = registrationRepository.findByConfirmationToken(confirmationToken) ?: throw EventRegistrationNotFoundException()
        return PaymentConfirmationDTO(registration.getDescription(), registration.price, registration.paid)
    }
}
