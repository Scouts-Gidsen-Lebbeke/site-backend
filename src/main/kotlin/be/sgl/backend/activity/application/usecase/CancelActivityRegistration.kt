package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.RegistrableStatus
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.ActivityRegistrationNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging

@Usecase
class CancelActivityRegistration(
    private val registrationRepository: ActivityRegistrationRepository,
    private val refundOrRemoveActivityRegistration: RefundOrRemoveActivityRegistration,
    private val userLevelProvider: UserLevelProvider,
    private val userApi: UserApi
) {

    private val logger = KotlinLogging.logger {}

    fun executeFor(id: Int, username: String) {
        val userId = userApi.findIdByUsername(username) ?: throw UserNotFoundException(username)
        val registration = getRegistrationById(id)
        val level = userLevelProvider.levelOf(username) ?: RoleLevel.GUEST
        if (registration.userId != userId && level < RoleLevel.STAFF) {
            logger.warn { "$username tried to cancel activity registration #$id of another user!" }
            throw ActivityRegistrationNotFoundException()
        }
        if (level < RoleLevel.STAFF && !registration.subscribable.cancellable) {
            throw LocalizedException("registrable.registration.not.cancellable", registration.subscribable.name)
        }
        cancel(registration)
    }

    fun execute(id: Int) {
        cancel(getRegistrationById(id))
    }

    private fun cancel(registration: ActivityRegistration) {
        val id = registration.id
        logger.info { "Cancelling activity registration #$id..." }
        check(registration.paid) { "Only a paid activity registration can be cancelled!" }
        check(registration.subscribable.getStatus() == RegistrableStatus.REGISTRATIONS_OPENED) { "Cancellation is only possible when registrations are still open!" }
        refundOrRemoveActivityRegistration.execute(registration)
        logger.info { "Activity registration #$id successfully cancelled" }
    }

    private fun getRegistrationById(id: Int): ActivityRegistration {
        return registrationRepository.findById(id).orElseThrow { ActivityRegistrationNotFoundException() }
    }
}
