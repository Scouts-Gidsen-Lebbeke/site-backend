package be.sgl.backend.activity

import java.time.LocalDateTime

data class ActivityRegistrationSummary(
    val id: Int,
    val activityId: Int,
    val activityName: String,
    val userId: Int,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val price: Double
) {
    fun calculateDays(): Int {
        return (end.toLocalDate().toEpochDay() - start.toLocalDate().toEpochDay()).toInt() + 1
    }
}
