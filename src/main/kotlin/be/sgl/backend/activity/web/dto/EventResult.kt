package be.sgl.backend.activity.web.dto

import be.sgl.backend.activity.domain.RegistrableStatus
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.entity.Event
import java.time.LocalDateTime

data class EventResult(
    val id: Int,
    val name: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val closed: LocalDateTime,
    val cancellable: Boolean,
    val registrationCount: Int,
    val totalPrice: Double,
    val status: RegistrableStatus
) {
    companion object {
        fun of(event: Event, registrations: List<Double>): EventResult {
            return EventResult(event.id!!, event.name, event.start, event.end, event.closed, event.cancellable,
                registrations.count(), registrations.sum(), event.getStatus())
        }
    }
}