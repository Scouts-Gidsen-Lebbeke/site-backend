package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.application.validateEvent
import be.sgl.backend.activity.domain.RegistrableStatus.*
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.entity.Event
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.activity.web.dto.CreateOrUpdateEventRequest
import be.sgl.backend.activity.web.dto.EventDTO
import be.sgl.backend.shared.exception.EventNotFoundException
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging

@Usecase
class UpdateEvent(
    private val eventRepository: EventRepository,
    private val registrationRepository: EventRegistrationRepository
) {

    private val logger = KotlinLogging.logger {}

    fun execute(id: Int, request: CreateOrUpdateEventRequest): EventDTO {
        logger.info { "Updating event #$id" }
        val eventFromDto = request.toEntity()
        validateEvent(eventFromDto)
        val eventToUpdate = getEventById(id)
        eventToUpdate.closed = eventFromDto.closed
        check(eventToUpdate.getStatus() != CANCELLED) { "A cancelled event cannot be edited anymore!" }
        check(eventToUpdate.getStatus() != REGISTRATIONS_COMPLETED) { "An event with closed registrations cannot be edited anymore!" }
        check(eventToUpdate.getStatus() != STARTED) { "A started event cannot be edited anymore!" }
        check(eventToUpdate.getStatus() != COMPLETED) { "A completed event cannot be edited anymore!" }
        if (eventToUpdate.getStatus() == NOT_YET_OPEN) {
            logger.info { "Event registrations are not yet open, activity can be fully edited" }
            eventToUpdate.price = eventFromDto.price
            eventToUpdate.additionalForm = eventFromDto.additionalForm
            eventToUpdate.additionalFormRule = eventFromDto.additionalFormRule
            eventToUpdate.needsMobile = eventFromDto.needsMobile
            check(eventFromDto.cancellable || !eventToUpdate.cancellable) { "A previously cancellable event cannot be made uncancellable!" }
            eventToUpdate.cancellable = eventFromDto.cancellable
            eventToUpdate.name = eventFromDto.name
            eventToUpdate.start = eventFromDto.start
            eventToUpdate.end = eventFromDto.end
            eventToUpdate.open = eventFromDto.open
        } else {
            logger.info { "Event registrations are already open, registration limit should respect current registration count" }
            val registrationCount = registrationRepository.countPaidRegistrationsByEvent(eventToUpdate)
            check(eventFromDto.registrationLimit == null || registrationCount <= eventFromDto.registrationLimit!!) { "The registration limit cannot be lowered below the current registration count!" }
        }
        eventToUpdate.registrationLimit = eventFromDto.registrationLimit
        eventToUpdate.address = eventFromDto.address
        eventToUpdate.sendConfirmation = eventFromDto.sendConfirmation
        eventToUpdate.sendCompleteConfirmation = eventFromDto.sendCompleteConfirmation
        eventToUpdate.communicationCC = eventFromDto.communicationCC
        eventToUpdate.description = eventFromDto.description
        return EventDTO.of(eventRepository.save(eventToUpdate))
    }

    private fun getEventById(id: Int): Event {
        return eventRepository.findById(id).orElseThrow { EventNotFoundException() }
    }
}
