package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.entity.Event
import mu.KotlinLogging

private val logger = KotlinLogging.logger {}

internal fun validateEvent(event: Event) {
    logger.debug { "Validating a correct open-closed-start-end sequence" }
    check(event.open < event.closed) { "The closure of registrations should be after the opening of registrations!" }
    check(event.closed < event.start) { "The start date of an event should be after the closure of registrations!" }
    check(event.start < event.end) { "The start date of an event should be before its end date!" }
}
