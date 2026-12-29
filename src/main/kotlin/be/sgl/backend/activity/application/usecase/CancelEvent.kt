package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.RegistrableStatus.*
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.entity.Event
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.shared.exception.EventNotFoundException
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging

@Usecase
class CancelEvent(
    private val eventRepository: EventRepository,
    private val registrationRepository: EventRegistrationRepository,
    private val refundOrRemoveEventRegistration: RefundOrRemoveEventRegistration
) {

    private val logger = KotlinLogging.logger {}

    fun execute(id: Int) {
        logger.info { "Cancel event #$id..." }
        val event = getEventById(id)
        check(event.getStatus() != CANCELLED) { "This event is already cancelled!" }
        check(event.getStatus() != STARTED) { "A started event cannot be cancelled anymore!" }
        check(event.getStatus() != COMPLETED) { "A completed event cannot be cancelled anymore!" }
        val registrations = registrationRepository.getRegistrationsByEvent(event).filter { it.paid }
        if (registrations.isNotEmpty()) {
            logger.info { "Event has ${registrations.size} linked registrations to refund or remove..." }
            registrations.forEach {
                refundOrRemoveEventRegistration.execute(it)
                logger.info { "Registration #${it.id} refunded or removed" }
            }
        }
        logger.info { "Registrations fully checked, marking event as cancelled..." }
        event.cancelled = true
        eventRepository.save(event)
        logger.info { "Event successfully cancelled" }
    }

    private fun getEventById(id: Int): Event {
        return eventRepository.findById(id).orElseThrow { EventNotFoundException() }
    }
}
