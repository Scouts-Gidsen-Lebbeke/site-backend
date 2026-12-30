package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.activity.web.dto.EventBaseDTO
import be.sgl.backend.activity.web.dto.EventDTO
import be.sgl.backend.activity.web.dto.EventResult
import be.sgl.backend.shared.exception.EventNotFoundException
import mu.KotlinLogging
import org.springframework.stereotype.Service

@Service
class EventService(
    private val eventRepository: EventRepository,
    private val registrationRepository: EventRegistrationRepository
) {

    private val logger = KotlinLogging.logger {}

    fun getAllEvents(): List<EventResult> {
        logger.debug { "Fetching all events" }
        return eventRepository.findAllRecentFirst()
            .map { EventResult.of(it, registrationRepository.getPaidRegistrationPricesByEvent(it)) }
    }

    fun getVisibleEvents(): List<EventBaseDTO> {
        logger.debug { "Fetching all visible events" }
        return eventRepository.findAllVisibleEvents().map(EventBaseDTO::of)
    }

    fun getEventDTOById(id: Int): EventDTO {
        logger.debug { "Fetching event #$id" }
        return EventDTO.of(eventRepository.findById(id).orElseThrow { EventNotFoundException() })
    }
}
