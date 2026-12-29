package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.EventRegistrationRepository
import be.sgl.backend.activity.domain.EventRepository
import be.sgl.backend.activity.web.EventRegistrationDTO
import be.sgl.backend.shared.exception.EventNotFoundException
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

    fun getEventRegistrationDTOById(id: Int): EventRegistrationDTO? {
        return registrationRepository.findById(id).map(EventRegistrationDTO::of).orElse(null)
    }
}
