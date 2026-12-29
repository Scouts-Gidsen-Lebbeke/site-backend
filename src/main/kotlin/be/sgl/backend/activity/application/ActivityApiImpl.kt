package be.sgl.backend.activity.application

import be.sgl.backend.activity.ActivityApi
import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Component
class ActivityApiImpl(private val registrationRepository: ActivityRegistrationRepository) : ActivityApi {

    @Transactional(readOnly = true)
    override fun findPaidRegistrations(begin: LocalDateTime, end: LocalDateTime): List<ActivityRegistrationSummary> {
        return registrationRepository.getPaidRegistrationsBetween(begin, end).map(::toSummary)
    }

    @Transactional(readOnly = true)
    override fun findPaidRegistrations(userId: Int, begin: LocalDateTime, end: LocalDateTime): List<ActivityRegistrationSummary> {
        return registrationRepository.getPaidRegistrationsForUserBetween(userId, begin, end).map(::toSummary)
    }

    private fun toSummary(registration: ActivityRegistration): ActivityRegistrationSummary {
        return ActivityRegistrationSummary(registration.id!!, registration.subscribable.id!!, registration.subscribable.name,
            registration.userId, registration.start, registration.end, registration.price)
    }
}
