package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.RegistrableStatus
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.repository.ActivityRestrictionRepository
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.exception.RestrictionNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging

@Usecase
class RegisterForActivity(
    private val registrationRepository: ActivityRegistrationRepository,
    private val restrictionRepository: ActivityRestrictionRepository,
    private val validateAndCreateActivityRegistration: ValidateAndCreateActivityRegistration,
    private val markActivityRegistrationPaid: MarkActivityRegistrationPaid,
    private val paymentApi: PaymentApi,
    private val userApi: UserApi
) {

    private val logger = KotlinLogging.logger {}

    fun execute(restrictionId: Int, username: String, additionalData: String?): String {
        val user = userApi.findIdByUsername(username)?.let(userApi::findSummary) ?: throw UserNotFoundException(username)
        val restriction = restrictionRepository.findById(restrictionId).orElseThrow { RestrictionNotFoundException() }
        if (restriction.activity.getStatus() != RegistrableStatus.REGISTRATIONS_OPENED) {
            throw LocalizedException("registrable.registrations.not.open", restriction.activity.name)
        }
        val registration = registrationRepository.save(validateAndCreateActivityRegistration.execute(restriction, user, additionalData))
        logger.info { "Created registration #${registration.id}" }
        if (registration.price == 0.0) {
            logger.info { "Registration was free, marking it paid and returning redirect url immediately" }
            markActivityRegistrationPaid.execute(registration)
            return paymentApi.confirmationUrl("activities", restriction.activity.id, registration.confirmationToken)
        }
        logger.info { "Registration is not free, linking payment via payment provider" }
        val checkoutUrl = paymentApi.startCheckout(CheckoutRequest(ActivityRegistration.PAYMENT_OWNER, registration.id!!,
            registration.price, registration.getDescription(), Customer(user.fullName, user.email, user.customerId), "activities", restriction.activity.id, registration.confirmationToken))
        logger.info { "Redirecting user to payment url $checkoutUrl" }
        return checkoutUrl
    }
}
