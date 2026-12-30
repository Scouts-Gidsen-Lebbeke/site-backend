package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.people.UserSummary
import be.sgl.backend.shared.util.Usecase

@Usecase
class IsRelevantActivityRegistration {

    fun forYear(year: Int, registration: ActivityRegistrationSummary, user: UserSummary): Boolean {
        if (registration.price <= 0) return false
        val ageAtStartOfActivity = user.ageOn(registration.start.toLocalDate())
        val relevantAgeThresholdForUser = if (user.hasHandicap) 21 else 14
        return ageAtStartOfActivity < relevantAgeThresholdForUser
    }
}
