package be.sgl.backend.activity.application

import be.sgl.backend.activity.application.usecase.CheckRegistrationStatusForUser
import be.sgl.backend.activity.application.usecase.CreateCertificateForActivityRegistration
import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.repository.ActivityRepository
import be.sgl.backend.activity.web.dto.ActivityRegistrationDTO
import be.sgl.backend.activity.web.dto.ActivityRegistrationStatusDTO
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.payment.PaymentConfirmationDTO
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.ActivityNotFoundException
import be.sgl.backend.shared.exception.ActivityRegistrationNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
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
    private val userApi: UserApi,
    private val userLevelProvider: UserLevelProvider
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

    fun getCertificateForRegistration(id: Int, username: String): ByteArray {
        return createCertificateForActivityRegistration.execute(getRegistrationForOwnerOrStaff(id, username))
    }

    fun getPaymentForRegistration(id: Int, username: String): String {
        val registration = getRegistrationForOwnerOrStaff(id, username)
        check(!registration.paid) { "This activity is already paid!" }
        return paymentApi.checkoutUrlOf(ActivityRegistration.PAYMENT_OWNER, registration.id!!)
    }

    private fun getRegistrationForOwnerOrStaff(id: Int, username: String): ActivityRegistration {
        val registration = registrationRepository.findById(id).orElseThrow { ActivityRegistrationNotFoundException() }
        if (registration.userId != userApi.findIdByUsername(username) && !isStaff(username)) {
            logger.warn { "$username tried to access activity registration #$id of another user!" }
            throw ActivityRegistrationNotFoundException()
        }
        return registration
    }

    private fun isStaff(username: String): Boolean {
        return (userLevelProvider.levelOf(username) ?: RoleLevel.GUEST) >= RoleLevel.STAFF
    }
}
