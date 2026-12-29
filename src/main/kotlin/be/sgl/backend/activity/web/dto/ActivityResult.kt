package be.sgl.backend.activity.web.dto

import be.sgl.backend.activity.domain.RegistrableStatus
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.entity.Activity
import java.time.LocalDateTime

data class ActivityResult(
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
        fun of(activity: Activity, registrations: List<Double>): ActivityResult {
            return ActivityResult(activity.id!!, activity.name, activity.start, activity.end, activity.closed,
                activity.cancellable, registrations.count(), registrations.sum(), activity.getStatus())
        }
    }
}