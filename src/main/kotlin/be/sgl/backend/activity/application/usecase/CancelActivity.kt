package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.RegistrableStatus.*
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.entity.Activity
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.repository.ActivityRepository
import be.sgl.backend.shared.exception.ActivityNotFoundException
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging

@Usecase
class CancelActivity(
    private val activityRepository: ActivityRepository,
    private val registrationRepository: ActivityRegistrationRepository,
    private val refundOrRemoveActivityRegistration: RefundOrRemoveActivityRegistration
) {

    private val logger = KotlinLogging.logger {}

    fun execute(id: Int) {
        logger.info { "Cancel activity #$id..." }
        val activity = getActivityById(id)
        check(activity.getStatus() != CANCELLED) { "This activity is already cancelled!" }
        check(activity.getStatus() != STARTED) { "A started activity cannot be cancelled anymore!" }
        check(activity.getStatus() != COMPLETED) { "A completed activity cannot be cancelled anymore!" }
        val registrations = registrationRepository.getRegistrationsByActivity(activity).filter { it.paid }
        if (registrations.isNotEmpty()) {
            logger.info { "Activity has ${registrations.size} linked registrations to refund or remove..." }
            registrations.forEach {
                refundOrRemoveActivityRegistration.execute(it)
                logger.info { "Registration #${it.id} refunded or removed" }
            }
        }
        logger.info { "Registrations fully checked, marking activity as cancelled..." }
        activity.cancelled = true
        activityRepository.save(activity)
        logger.info { "Activity successfully cancelled" }
    }

    private fun getActivityById(id: Int): Activity = activityRepository.findById(id).orElseThrow { ActivityNotFoundException() }
}
