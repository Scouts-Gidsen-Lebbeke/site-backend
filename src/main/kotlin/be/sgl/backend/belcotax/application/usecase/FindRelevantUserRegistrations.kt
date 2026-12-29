package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.activity.ActivityApi
import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.people.UserSummary
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import java.time.LocalDateTime

@Usecase
class FindRelevantUserRegistrations(
    private val activityApi: ActivityApi,
    private val isRelevantActivityRegistration: IsRelevantActivityRegistration
) {
    private val logger = KotlinLogging.logger {}

    fun forPreviousYear(user: UserSummary): List<ActivityRegistrationSummary> {
        val previousYear = LocalDateTime.now().year - 1
        return forYear(previousYear, user)
    }

    fun forYear(year: Int, user: UserSummary): List<ActivityRegistrationSummary> {
        val (beginOfYear, endOfYear) = getYearPeriod(year)
        val filteredRegistrations = activityApi.findPaidRegistrations(user.id, beginOfYear, endOfYear)
            .filter { registration -> isRelevantActivityRegistration.forYear(year, registration, user) }
        logger.info { "Found ${filteredRegistrations.size} relevant registrations between $beginOfYear and $endOfYear." }
        return filteredRegistrations
    }

    private fun getYearPeriod(year: Int): Pair<LocalDateTime, LocalDateTime> {
        val beginOfYear = LocalDateTime.of(year, 1, 1, 0, 0, 0, 0)
        val endOfYear = LocalDateTime.of(year, 12, 31, 23, 59, 59, 999999999)
        return beginOfYear to endOfYear
    }
}
