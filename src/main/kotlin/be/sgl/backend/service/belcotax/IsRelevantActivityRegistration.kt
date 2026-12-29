package be.sgl.backend.service.belcotax

import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.people.domain.User
import be.sgl.backend.shared.util.Usecase

@Usecase
class IsRelevantActivityRegistration {

    fun forYear(year: Int, registration: ActivityRegistrationSummary, user: User): Boolean {
        val ageAtStartOfActivity = user.getAge(registration.start.toLocalDate())
        val relevantAgeThresholdForUser = if (user.hasHandicap) 21 else 14
        return ageAtStartOfActivity < relevantAgeThresholdForUser
    }
}