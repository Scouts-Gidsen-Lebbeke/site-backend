package be.sgl.backend.service.registrable.activity

import be.sgl.backend.dto.registrable.activity.ActivityRegistrationDTO
import be.sgl.backend.dto.registrable.activity.ActivityRegistrationStatusDTO
import be.sgl.backend.dto.customerOf
import be.sgl.backend.entity.registrable.RegistrableStatus
import be.sgl.backend.entity.registrable.RegistrableStatus.Companion.getStatus
import be.sgl.backend.entity.registrable.activity.Activity
import be.sgl.backend.entity.registrable.activity.ActivityRegistration
import be.sgl.backend.entity.registrable.activity.ActivityRestriction
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import be.sgl.backend.people.UserApi
import be.sgl.backend.repository.activity.ActivityRegistrationRepository
import be.sgl.backend.repository.activity.ActivityRepository
import be.sgl.backend.repository.activity.ActivityRestrictionRepository
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.exception.ActivityNotFoundException
import be.sgl.backend.shared.exception.ActivityRegistrationNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.exception.RestrictionNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import mu.KotlinLogging
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class ActivityRegistrationService(
    private val registrationRepository: ActivityRegistrationRepository,
    private val userRepository: UserRepository,
    private val activityRepository: ActivityRepository,
    private val restrictionRepository: ActivityRestrictionRepository,
    private val checkRegistrationStatusForUser: CheckRegistrationStatusForUser,
    private val validateAndCreateActivityRegistration: ValidateAndCreateActivityRegistration,
    private val createCertificateForActivityRegistration: CreateCertificateForActivityRegistration,
    private val markActivityRegistrationPaid: MarkActivityRegistrationPaid,
    private val removeRefundedActivityRegistration: RemoveRefundedActivityRegistration,
    private val paymentApi: PaymentApi,
    private val mailService: MailService,
    private val alertLogger: AlertLogger,
    private val userLevelProvider: UserLevelProvider,
    private val userApi: UserApi
) {

    private val logger = KotlinLogging.logger {}

    private fun toDtos(registrations: List<ActivityRegistration>): List<ActivityRegistrationDTO> {
        val users = userApi.findUserDtos(registrations.map { it.user.id!! }.distinct())
        return registrations.map { ActivityRegistrationDTO.of(it, users.getValue(it.user.id!!)) }
    }

    fun getAllRegistrationsForActivity(id: Int): List<ActivityRegistrationDTO> {
        logger.info { "Fetching all registrations for activity #$id" }
        val activity = getActivityById(id)
        return toDtos(registrationRepository.getPaidRegistrationsByActivity(activity))
    }

    fun getAllRegistrationsForUser(username: String): List<ActivityRegistrationDTO> {
        logger.info { "Fetching all registrations for user $username" }
        val user = userRepository.findByUsername(username) ?: throw UserNotFoundException(username)
        return toDtos(registrationRepository.getByUser(user))
    }

    fun getActivityRegistrationDTOById(id: Int) : ActivityRegistrationDTO? {
        logger.info { "Fetching registration #$id" }
        return registrationRepository.findById(id).map { toDtos(listOf(it)).single() }.orElse(null)
    }

    fun getStatusForActivityAndUser(activityId: Int, username: String): ActivityRegistrationStatusDTO {
        logger.info { "Fetching status for activity $activityId and user $username" }
        val activity = getActivityById(activityId)
        val user = userRepository.findByUsername(username) ?: throw UserNotFoundException(username)
        val status = checkRegistrationStatusForUser.execute(activity, user)
        return ActivityRegistrationStatusDTO.of(status, status.currentRegistration?.let { toDtos(listOf(it)).single() })
    }

    fun createPaymentForActivity(id: Int, restrictionId: Int, username: String, additionalData: String?): String {
        val user = userRepository.findByUsername(username) ?: throw UserNotFoundException(username)
        val restriction = getActivityRestrictionById(restrictionId)
        if (restriction.activity.getStatus() != RegistrableStatus.REGISTRATIONS_OPENED) {
            throw LocalizedException("registrable.registrations.not.open", restriction.activity.name)
        }
        val registration = registrationRepository.save(validateAndCreateActivityRegistration.execute(restriction, user, additionalData))
        logger.info { "Created registration #${registration.id}" }
        if (registration.price == 0.0) {
            logger.info { "Registration was free, marking it paid and returning redirect url immediately" }
            markActivityRegistrationPaid.execute(registration)
            return paymentApi.confirmationUrl("activities", restriction.activity.id, registration.id!!)
        }
        logger.info { "Registration is not free, linking payment via payment provider" }
        val checkoutUrl = paymentApi.startCheckout(CheckoutRequest(ActivityRegistration.PAYMENT_OWNER, registration.id!!,
            registration.price, registration.getDescription(), customerOf(user), "activities", restriction.activity.id))
        logger.info { "Redirecting user to payment url $checkoutUrl" }
        return checkoutUrl
    }

    fun markRegistrationAsCompleted(id: Int) {
        logger.info { "Marking registration #$id as completed..." }
        val registration = getRegistrationById(id)
        check(registration.paid) { "Only a paid activity can be marked as completed!" }
        if (registration.completed) {
            logger.warn { "Registration is already marked as completed!" }
            return
        }
        check(registration.start.minusHours(1).isBefore(LocalDateTime.now())) { "Registrations can only be completed starting one hour before the activity!" }
        registration.completed = true
        registrationRepository.save(registration)
        if (registration.subscribable.sendCompleteConfirmation) {
            logger.info { "Linked activity requires completion confirmation, sending mail..." }
            val params = mapOf(
                "member" to registration.user.firstName,
                "activityName" to registration.subscribable.name
            )
            val mailBuilder = mailService.builder()
                .to(registration.user.email)
                .subject("Afwerking inschrijving")
                .template("activity-completion.html", params)
            registration.subscribable.communicationCC?.let { mailBuilder.cc(it) }
            mailBuilder.send()
        }
        logger.info { "Registration #$id successfully marked as completed" }
    }

    /**
     * Cancels the registration on behalf of [username]: only the registered user or staff may do so.
     * Others get a not found, so registration ids of other users can't be probed.
     */
    fun cancelRegistrationForUser(id: Int, username: String) {
        val user = userRepository.findByUsername(username) ?: throw UserNotFoundException(username)
        val registration = getRegistrationById(id)
        val level = userLevelProvider.levelOf(username) ?: RoleLevel.GUEST
        if (registration.user.id != user.id && level < RoleLevel.STAFF) {
            logger.warn { "$username tried to cancel activity registration #$id of another user!" }
            throw ActivityRegistrationNotFoundException()
        }
        if (level < RoleLevel.STAFF && !registration.subscribable.cancellable) {
            throw LocalizedException("registrable.registration.not.cancellable", registration.subscribable.name)
        }
        cancelRegistration(registration)
    }

    fun cancelRegistration(id: Int) {
        cancelRegistration(getRegistrationById(id))
    }

    private fun cancelRegistration(registration: ActivityRegistration) {
        val id = registration.id
        logger.info { "Cancelling activity registration #$id..." }
        check(registration.paid) { "Only a paid activity registration can be cancelled!" }
        check(registration.subscribable.getStatus() == RegistrableStatus.REGISTRATIONS_OPENED) { "Cancellation is only possible when registrations are still open!" }
        refundOrRemove(registration)
        logger.info { "Activity registration #$id successfully cancelled" }
    }

    fun refundOrRemove(registration: ActivityRegistration) {
        if (registration.price > 0) {
            if (paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)) {
                registration.markRefunded()
                registrationRepository.save(registration)
                return
            }
            alertLogger.alert(AlertCode.REFUND_NOT_ISSUED) { "No refund possible for paid activity registration #${registration.id}, removed it without refund" }
        }
        removeRefundedActivityRegistration.execute(registration, 0.0)
    }

    fun getCertificateForRegistration(id: Int): ByteArray {
        val registration = getRegistrationById(id)
        return createCertificateForActivityRegistration.execute(registration)
    }

    fun getPaymentForRegistration(id: Int): String {
        val registration = getRegistrationById(id)
        check(!registration.paid) { "This activity is already paid!" }
        return paymentApi.checkoutUrlOf(ActivityRegistration.PAYMENT_OWNER, registration.id!!)
    }

    private fun getRegistrationById(id: Int): ActivityRegistration {
        return registrationRepository.findById(id).orElseThrow { ActivityRegistrationNotFoundException() }
    }

    private fun getActivityById(id: Int): Activity {
        return activityRepository.findById(id).orElseThrow { ActivityNotFoundException() }
    }

    private fun getActivityRestrictionById(id: Int): ActivityRestriction {
        return restrictionRepository.findById(id).orElseThrow { RestrictionNotFoundException() }
    }
}