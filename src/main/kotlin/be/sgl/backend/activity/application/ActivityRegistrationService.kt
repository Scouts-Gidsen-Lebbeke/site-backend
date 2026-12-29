package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.ActivityRepository
import be.sgl.backend.activity.domain.ActivityRegistration
import be.sgl.backend.activity.web.ActivityRegistrationDTO
import be.sgl.backend.activity.web.ActivityRegistrationStatusDTO
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.payment.PaymentConfirmationDTO
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.ActivityNotFoundException
import be.sgl.backend.shared.exception.ActivityRegistrationNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import mu.KotlinLogging
import org.springframework.stereotype.Service

@Service
class ActivityRegistrationService(
    private val registrationRepository: ActivityRegistrationRepository,
    private val activityRepository: ActivityRepository,
    private val checkRegistrationStatusForUser: CheckRegistrationStatusForUser,
    private val createCertificateForActivityRegistration: CreateCertificateForActivityRegistration,
    private val activityDtoAssembler: ActivityDtoAssembler,
    private val paymentApi: PaymentApi,
    private val userApi: UserApi
) {

    private val logger = KotlinLogging.logger {}

    fun getAllRegistrationsForActivity(id: Int): List<ActivityRegistrationDTO> {
        logger.info { "Fetching all registrations for activity #$id" }
        val activity = activityRepository.findById(id).orElseThrow { ActivityNotFoundException() }
        return activityDtoAssembler.toDtos(registrationRepository.getPaidRegistrationsByActivity(activity))
    }

    fun getAllRegistrationsForUser(username: String): List<ActivityRegistrationDTO> {
        logger.info { "Fetching all registrations for user $username" }
        val userId = userApi.findIdByUsername(username) ?: throw UserNotFoundException(username)
        return activityDtoAssembler.toDtos(registrationRepository.getByUserId(userId))
    }

    fun getConfirmation(confirmationToken: String): PaymentConfirmationDTO {
        val registration = registrationRepository.findByConfirmationToken(confirmationToken) ?: throw ActivityRegistrationNotFoundException()
        return PaymentConfirmationDTO(registration.getDescription(), registration.price, registration.paid)
    }

    fun getStatusForActivityAndUser(activityId: Int, username: String): ActivityRegistrationStatusDTO {
        logger.info { "Fetching status for activity $activityId and user $username" }
        val activity = activityRepository.findById(activityId).orElseThrow { ActivityNotFoundException() }
        val user = userApi.findIdByUsername(username)?.let(userApi::findSummary) ?: throw UserNotFoundException(username)
        return activityDtoAssembler.toStatusDto(checkRegistrationStatusForUser.execute(activity, user))
    }

    fun getCertificateForRegistration(id: Int): ByteArray {
        return createCertificateForActivityRegistration.execute(getRegistrationById(id))
    }

    fun getPaymentForRegistration(id: Int): String {
        val registration = getRegistrationById(id)
        check(!registration.paid) { "This activity is already paid!" }
        return paymentApi.checkoutUrlOf(ActivityRegistration.PAYMENT_OWNER, registration.id!!)
    }

    private fun getRegistrationById(id: Int): ActivityRegistration {
        return registrationRepository.findById(id).orElseThrow { ActivityRegistrationNotFoundException() }
    }
}
