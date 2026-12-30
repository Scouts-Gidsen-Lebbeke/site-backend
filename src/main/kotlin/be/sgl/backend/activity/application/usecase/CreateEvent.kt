package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.application.validateEvent
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.activity.web.dto.CreateOrUpdateEventRequest
import be.sgl.backend.activity.web.dto.EventDTO
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import java.time.LocalDateTime

@Usecase
class CreateEvent(
    private val eventRepository: EventRepository
) {

    private val logger = KotlinLogging.logger {}

    fun execute(request: CreateOrUpdateEventRequest): EventDTO {
        logger.info { "Saving new event ${request.name} (${request.start} - ${request.end})" }
        check(LocalDateTime.now() < request.closed) { "New events cannot be closed for registrations yet!" }
        val newEvent = request.toEntity()
        validateEvent(newEvent)
        return EventDTO.of(eventRepository.save(newEvent))
    }
}
