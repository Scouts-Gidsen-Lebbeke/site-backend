package be.sgl.backend.activity.application

import be.sgl.backend.activity.web.ActivityRegistrationDTO
import be.sgl.backend.activity.web.ActivityRegistrationStatusDTO
import be.sgl.backend.activity.domain.RegistrableStatus
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.Activity
import be.sgl.backend.activity.domain.ActivityRegistration
import be.sgl.backend.activity.domain.ActivityRestriction
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import be.sgl.backend.people.UserApi
import be.sgl.backend.activity.domain.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.ActivityRepository
import be.sgl.backend.activity.domain.ActivityRestrictionRepository
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.Customer
import be.sgl.backend.people.UserSummary
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.exception.ActivityNotFoundException
import be.sgl.backend.shared.exception.ActivityRegistrationNotFoundException
import be.sgl.backend.shared.exception.BranchNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.exception.RestrictionNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import mu.KotlinLogging
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class ActivityRegistrationService(
    private val registrationRepository: ActivityRegistrationRepository,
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
    private val userApi: UserApi,
    private val branchApi: BranchApi
) {

    private val logger = KotlinLogging.logger {}

    private fun toDtos(registrations: List<ActivityRegistration>): List<ActivityRegistrationDTO> {
        val users = userApi.findUserDtos(registrations.map { it.userId }.distinct())
        val branches = branchApi.findSummaries(registrations.map { it.restriction.branchId }.distinct())
        return registrations.map { ActivityRegistrationDTO.of(it, users.getValue(it.userId), branchOf(branches, it.restriction.branchId)) }
    }

    private fun toStatusDto(status: ActivityRegistrationStatus): ActivityRegistrationStatusDTO {
        val branches = branchApi.findSummaries((status.openOptions + status.closedOptions).map { it.branchId }.distinct())
        return ActivityRegistrationStatusDTO.of(status, status.currentRegistration?.let { toDtos(listOf(it)).single() }) {
            branchOf(branches, it.branchId)
        }
    }

    private fun branchOf(branches: Map<Int, BranchSummary>, branchId: Int): BranchSummary {
        return branches[branchId] ?: throw BranchNotFoundException()
    }

    private fun getUserByUsername(username: String): UserSummary {
        return userApi.findIdByUsername(username)?.let(userApi::findSummary) ?: throw UserNotFoundException(username)
    }

    fun getAllRegistrationsForActivity(id: Int): List<ActivityRegistrationDTO> {
        logger.info { "Fetching all registrations for activity #$id" }
        val activity = getActivityById(id)
        return toDtos(registrationRepository.getPaidRegistrationsByActivity(activity))
    }

    fun getAllRegistrationsForUser(username: String): List<ActivityRegistrationDTO> {
        logger.info { "Fetching all registrations for user $username" }
        val userId = userApi.findIdByUsername(username) ?: throw UserNotFoundException(username)
        return toDtos(registrationRepository.getByUserId(userId))
    }

    fun getActivityRegistrationDTOById(id: Int) : ActivityRegistrationDTO? {
        logger.info { "Fetching registration #$id" }
        return registrationRepository.findById(id).map { toDtos(listOf(it)).single() }.orElse(null)
    }

    fun getStatusForActivityAndUser(activityId: Int, username: String): ActivityRegistrationStatusDTO {
        logger.info { "Fetching status for activity $activityId and user $username" }
        val activity = getActivityById(activityId)
        val user = getUserByUsername(username)
        return toStatusDto(checkRegistrationStatusForUser.execute(activity, user))
    }

    fun createPaymentForActivity(id: Int, restrictionId: Int, username: String, additionalData: String?): String {
        val user = getUserByUsername(username)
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
            registration.price, registration.getDescription(), Customer(user.fullName, user.email, user.customerId), "activities", restriction.activity.id))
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
            val user = userApi.findSummary(registration.userId) ?: throw UserNotFoundException("#${registration.userId}")
            val params = mapOf(
                "member" to user.firstName,
                "activityName" to registration.subscribable.name
            )
            val mailBuilder = mailService.builder()
                .to(user.email)
                .subject("Afwerking inschrijving")
                .template("activity-completion.html", params)
            registration.subscribable.communicationCC?.let { mailBuilder.cc(it) }
            mailBuilder.send()
        }
        logger.info { "Registration #$id successfully marked as completed" }
    }

    fun cancelRegistrationForUser(id: Int, username: String) {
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