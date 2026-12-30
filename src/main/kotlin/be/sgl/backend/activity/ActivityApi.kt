package be.sgl.backend.activity

import java.time.LocalDateTime

interface ActivityApi {
    fun findPaidRegistrations(begin: LocalDateTime, end: LocalDateTime): List<ActivityRegistrationSummary>
    fun findPaidRegistrations(userId: Int, begin: LocalDateTime, end: LocalDateTime): List<ActivityRegistrationSummary>
}
