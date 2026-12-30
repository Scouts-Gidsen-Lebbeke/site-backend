package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.RegistrableStatus
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.shared.exception.EventRegistrationNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging

@Usecase
class CancelEventRegistration(
    private val registrationRepository: EventRegistrationRepository,
    private val refundOrRemoveEventRegistration: RefundOrRemoveEventRegistration
) {

    private val logger = KotlinLogging.logger {}

    fun execute(id: Int) {
        cancel(registrationRepository.findById(id).orElseThrow { EventRegistrationNotFoundException() })
    }

    fun executeByToken(cancelToken: String) {
        val registration = registrationRepository.findByCancelToken(cancelToken) ?: throw EventRegistrationNotFoundException()
        if (!registration.subscribable.cancellable) {
            throw LocalizedException("registrable.registration.not.cancellable", registration.subscribable.name)
        }
        cancel(registration)
    }

    private fun cancel(registration: EventRegistration) {
        val id = registration.id
        logger.info { "Cancelling event registration #$id..." }
        check(registration.paid) { "Only a paid event registration can be cancelled!" }
        check(registration.subscribable.getStatus() == RegistrableStatus.REGISTRATIONS_OPENED) { "Cancellation is only possible when registrations are still open!" }
        refundOrRemoveEventRegistration.execute(registration)
        logger.info { "Event registration #$id successfully cancelled" }
    }
}
