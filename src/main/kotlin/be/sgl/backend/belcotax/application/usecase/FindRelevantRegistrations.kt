package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.activity.ActivityApi
import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import java.time.LocalDateTime

@Usecase
class FindRelevantRegistrations(
    private val activityApi: ActivityApi,
    private val userApi: UserApi,
    private val isRelevantActivityRegistration: IsRelevantActivityRegistration
) {
    private val logger = KotlinLogging.logger {}

    fun forPreviousYear(): List<ActivityRegistrationSummary> {
        val previousYear = LocalDateTime.now().year - 1
        return forYear(previousYear)
    }

    fun forYear(year: Int): List<ActivityRegistrationSummary> {
        val (beginOfYear, endOfYear) = getYearPeriod(year)
        val registrations = activityApi.findPaidRegistrations(beginOfYear, endOfYear)
        if (registrations.isEmpty()) return emptyList()
        val users = userApi.findSummaries(registrations.map { it.userId }.distinct())
        val filteredRegistrations = registrations.filter { registration ->
            users[registration.userId]?.let { isRelevantActivityRegistration.forYear(year, registration, it) } ?: false
        }
        logger.info { "Found ${filteredRegistrations.size} relevant registrations between $beginOfYear and $endOfYear." }
        return filteredRegistrations
    }

    private fun getYearPeriod(year: Int): Pair<LocalDateTime, LocalDateTime> {
        val beginOfYear = LocalDateTime.of(year, 1, 1, 0, 0, 0, 0)
        val endOfYear = LocalDateTime.of(year, 12, 31, 23, 59, 59, 999999999)
        return beginOfYear to endOfYear
    }
}
