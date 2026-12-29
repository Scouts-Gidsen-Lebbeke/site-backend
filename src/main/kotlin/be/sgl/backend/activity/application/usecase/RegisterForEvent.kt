package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.RegistrableStatus
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.entity.Event
import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.activity.web.dto.CreateEventRegistrationRequest
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.EventNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging

@Usecase
class RegisterForEvent(
    private val registrationRepository: EventRegistrationRepository,
    private val eventRepository: EventRepository,
    private val userApi: UserApi,
    private val calculatePriceFromAdditionalData: CalculatePriceFromAdditionalData,
    private val markEventRegistrationPaid: MarkEventRegistrationPaid,
    private val paymentApi: PaymentApi
) {

    private val logger = KotlinLogging.logger {}

    fun execute(eventId: Int, request: CreateEventRegistrationRequest, username: String?): String {
        val event = eventRepository.findById(eventId).orElseThrow { EventNotFoundException() }
        if (event.getStatus() != RegistrableStatus.REGISTRATIONS_OPENED) {
            throw LocalizedException("registrable.registrations.not.open", event.name)
        }
        check(!event.needsMobile || request.mobile != null) { "No valid mobile number provided!" }
        val user = username?.let(userApi::findIdByUsername)?.let(userApi::findSummary)
        check(!isGlobalLimitReached(event)) { "The limit for this event is reached!" }
        val finalPrice = calculatePriceForEvent(event, request.additionalData)
        var registration = request.toEntity()
        registration.price = finalPrice
        registration.subscribable = event
        registration.userId = user?.id
        registration = registrationRepository.save(registration)
        logger.info { "Created registration #${registration.id}" }
        if (registration.price == 0.0) {
            logger.info { "Registration was free, marking it paid and returning redirect url immediately" }
            markEventRegistrationPaid.execute(registration)
            return paymentApi.confirmationUrl("events", event.id, registration.confirmationToken)
        }
        logger.info { "Registration is not free, linking payment via payment provider" }
        val customer = user?.let { Customer(it.fullName, it.email, it.customerId) } ?: Customer("${registration.firstName} ${registration.name}", registration.email)
        val checkoutUrl = paymentApi.startCheckout(CheckoutRequest(EventRegistration.PAYMENT_OWNER, registration.id!!,
            registration.price, registration.getDescription(), customer, "events", event.id, registration.confirmationToken))
        logger.info { "Redirecting user to payment url $checkoutUrl" }
        return checkoutUrl
    }

    private fun isGlobalLimitReached(event: Event): Boolean {
        val globalLimit = event.registrationLimit ?: return false
        return registrationRepository.countPaidRegistrationsByEvent(event) >= globalLimit
    }

    private fun calculatePriceForEvent(event: Event, additionalData: String?): Double {
        return event.price + calculatePriceFromAdditionalData.execute(event, additionalData)
    }
}
