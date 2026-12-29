package be.sgl.backend.service.registrable.event

import be.sgl.backend.dto.customerOf
import be.sgl.backend.dto.registrable.event.CreateEventRegistrationRequest
import be.sgl.backend.dto.registrable.event.EventRegistrationDTO
import be.sgl.backend.entity.registrable.RegistrableStatus
import be.sgl.backend.entity.registrable.RegistrableStatus.Companion.getStatus
import be.sgl.backend.entity.registrable.event.Event
import be.sgl.backend.entity.registrable.event.EventRegistration
import be.sgl.backend.repository.event.EventRegistrationRepository
import be.sgl.backend.repository.event.EventRepository
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.exception.EventNotFoundException
import be.sgl.backend.shared.exception.EventRegistrationNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.service.registrable.CalculatePriceFromAdditionalData
import mu.KotlinLogging
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class EventRegistrationService(
    private val registrationRepository: EventRegistrationRepository,
    private val eventRepository: EventRepository,
    private val userRepository: UserRepository,
    private val calculatePriceFromAdditionalData: CalculatePriceFromAdditionalData,
    private val markEventRegistrationPaid: MarkEventRegistrationPaid,
    private val removeRefundedEventRegistration: RemoveRefundedEventRegistration,
    private val paymentApi: PaymentApi,
    private val mailService: MailService,
    private val alertLogger: AlertLogger
) {

    private val logger = KotlinLogging.logger {}

    fun getAllRegistrationsForEvent(id: Int): List<EventRegistrationDTO> {
        val event = getEventById(id)
        return registrationRepository.getPaidRegistrationsByEvent(event).map(EventRegistrationDTO::of)
    }

    fun getEventRegistrationDTOById(id: Int) : EventRegistrationDTO? {
        return registrationRepository.findById(id).map(EventRegistrationDTO::of).orElse(null)
    }

    fun createPaymentForEvent(id: Int, request: CreateEventRegistrationRequest, username: String?): String {
        val event = getEventById(id)
        if (event.getStatus() != RegistrableStatus.REGISTRATIONS_OPENED) {
            throw LocalizedException("registrable.registrations.not.open", event.name)
        }
        check(!event.needsMobile || request.mobile != null) { "No valid mobile number provided!" }
        val user = username?.let { userRepository.findByUsername(it) }
        check(!isGlobalLimitReached(event)) { "The limit for this event is reached!" }
        val finalPrice = calculatePriceForEvent(event, request.additionalData)
        var registration = request.toEntity()
        registration.price = finalPrice
        registration.subscribable = event
        registration.user = user
        registration = registrationRepository.save(registration)
        logger.info { "Created registration #${registration.id}" }
        if (registration.price == 0.0) {
            logger.info { "Registration was free, marking it paid and returning redirect url immediately" }
            markEventRegistrationPaid.execute(registration)
            return paymentApi.confirmationUrl("events", event.id, registration.id!!)
        }
        logger.info { "Registration is not free, linking payment via payment provider" }
        val customer = user?.let { customerOf(it) } ?: Customer("${registration.firstName} ${registration.name}", registration.email)
        val checkoutUrl = paymentApi.startCheckout(CheckoutRequest(EventRegistration.PAYMENT_OWNER, registration.id!!,
            registration.price, registration.getDescription(), customer, "events", event.id))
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

    fun markRegistrationAsCompleted(id: Int) {
        logger.info { "Marking registration #$id as completed..." }
        val registration = getRegistrationById(id)
        check(registration.paid) { "Only a paid event can be marked as completed!" }
        if (registration.completed) {
            logger.warn { "Registration is already marked as completed!" }
            return
        }
        check(registration.subscribable.start.minusHours(1).isBefore(LocalDateTime.now())) { "Registrations can only be completed starting one hour before the event!" }
        registration.completed = true
        registrationRepository.save(registration)
        if (registration.subscribable.sendCompleteConfirmation) {
            logger.info { "Linked event requires completion confirmation, sending mail..." }
            val params = mapOf(
                "customer" to "${registration.firstName} ${registration.name}",
                "eventName" to registration.subscribable.name
            )
            val mailBuilder = mailService.builder()
                .to(registration.email)
                .subject("Afwerking registratie")
                .template("event-completion.html", params)
            registration.subscribable.communicationCC?.let { mailBuilder.cc(it) }
            mailBuilder.send()
        }
        logger.info { "Registration #$id successfully marked as completed" }
    }

    fun cancelRegistration(id: Int) {
        cancelRegistration(getRegistrationById(id))
    }

    fun cancelRegistrationByToken(cancelToken: String) {
        val registration = registrationRepository.findByCancelToken(cancelToken) ?: throw EventRegistrationNotFoundException()
        if (!registration.subscribable.cancellable) {
            throw LocalizedException("registrable.registration.not.cancellable", registration.subscribable.name)
        }
        cancelRegistration(registration)
    }

    private fun cancelRegistration(registration: EventRegistration) {
        val id = registration.id
        logger.info { "Cancelling event registration #$id..." }
        check(registration.paid) { "Only a paid event registration can be cancelled!" }
        check(registration.subscribable.getStatus() == RegistrableStatus.REGISTRATIONS_OPENED) { "Cancellation is only possible when registrations are still open!" }
        refundOrRemove(registration)
        logger.info { "Event registration #$id successfully cancelled" }
    }

    fun refundOrRemove(registration: EventRegistration) {
        if (registration.price > 0) {
            if (paymentApi.refund(EventRegistration.PAYMENT_OWNER, registration.id!!)) {
                registration.markRefunded()
                registrationRepository.save(registration)
                return
            }
            alertLogger.alert(AlertCode.REFUND_NOT_ISSUED) { "No refund possible for paid event registration #${registration.id}, removed it without refund" }
        }
        removeRefundedEventRegistration.execute(registration, 0.0)
    }

    private fun getRegistrationById(id: Int): EventRegistration {
        return registrationRepository.findById(id).orElseThrow { EventRegistrationNotFoundException() }
    }

    private fun getEventById(id: Int): Event {
        return eventRepository.findById(id).orElseThrow { EventNotFoundException() }
    }
}