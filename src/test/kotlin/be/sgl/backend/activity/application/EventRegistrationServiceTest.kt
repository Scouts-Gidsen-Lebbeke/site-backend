package be.sgl.backend.activity.application

import be.sgl.backend.activity.web.CreateEventRegistrationRequestTestMother.eventRegistrationRequest
import be.sgl.backend.activity.domain.RegistrableTestMother.event
import be.sgl.backend.activity.domain.RegistrationTestMother.eventRegistration
import be.sgl.backend.activity.domain.EventRegistration
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.exception.EventNotFoundException
import be.sgl.backend.shared.exception.EventRegistrationNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.activity.domain.EventRegistrationRepository
import be.sgl.backend.activity.domain.EventRepository
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.activity.application.CalculatePriceFromAdditionalData
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import be.sgl.backend.shared.util.eqValue
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Answers
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDateTime
import java.util.Optional
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class EventRegistrationServiceTest {

    @Mock
    lateinit var registrationRepository: EventRegistrationRepository
    @Mock
    lateinit var eventRepository: EventRepository
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var calculatePriceFromAdditionalData: CalculatePriceFromAdditionalData
    @Mock
    lateinit var paymentApi: PaymentApi
    @Mock
    lateinit var markEventRegistrationPaid: MarkEventRegistrationPaid
    @Mock
    lateinit var removeRefundedEventRegistration: RemoveRefundedEventRegistration
    @Mock
    lateinit var mailService: MailService
    @Mock
    lateinit var alertLogger: AlertLogger
    @Mock(answer = Answers.RETURNS_SELF)
    lateinit var mailBuilder: MailService.MailBuilder
    @InjectMocks
    lateinit var testee: EventRegistrationService

    private val now = LocalDateTime.now()

    private fun openedEvent() = event().id(4).open(now.minusDays(1)).closed(now.plusDays(5))
        .start(now.plusDays(10)).end(now.plusDays(11))

    private val registrationId = 7

    private fun withId(registration: EventRegistration) = registration.also { it.id = it.id ?: registrationId }

    private fun givenSaveReturnsArgument() {
        given(registrationRepository.save(anyValue<EventRegistration>())).willAnswer { withId(it.getArgument(0)) }
    }

    @Nested
    inner class CreatePaymentForEvent {

        @Test
        fun `should fail when the event is not found`() {
            // given
            given(eventRepository.findById(4)).willReturn(Optional.empty())

            // when / then
            assertThatThrownBy { testee.createPaymentForEvent(4, eventRegistrationRequest().build(), null) }
                .isInstanceOf(EventNotFoundException::class.java)
        }

        @Test
        fun `should fail when registrations for the event are not open`() {
            // given
            given(eventRepository.findById(4)).willReturn(Optional.of(event().id(4).open(now.plusDays(1)).closed(now.plusDays(5)).start(now.plusDays(10)).end(now.plusDays(11)).build()))

            // when / then
            assertThatThrownBy { testee.createPaymentForEvent(4, eventRegistrationRequest().build(), null) }
                .isInstanceOf(LocalizedException::class.java)
                .hasMessage("registrable.registrations.not.open")
        }

        @Test
        fun `should fail when the event needs a mobile number and none is given`() {
            // given
            given(eventRepository.findById(4)).willReturn(Optional.of(openedEvent().needsMobile().build()))

            // when / then
            assertThatThrownBy { testee.createPaymentForEvent(4, eventRegistrationRequest().build(), null) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("No valid mobile number provided!")
        }

        @Test
        fun `should fail when the event limit is reached`() {
            // given
            val event = openedEvent().registrationLimit(20).build()
            given(eventRepository.findById(4)).willReturn(Optional.of(event))
            given(registrationRepository.countPaidRegistrationsByEvent(event)).willReturn(event.registrationLimit)

            // when / then
            assertThatThrownBy { testee.createPaymentForEvent(4, eventRegistrationRequest().build(), null) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("The limit for this event is reached!")
        }

        @Test
        fun `should accept a registration when the event limit is not reached yet`() {
            // given
            val event = openedEvent().registrationLimit(20).price(0.0).build()
            given(eventRepository.findById(4)).willReturn(Optional.of(event))
            given(registrationRepository.countPaidRegistrationsByEvent(event)).willReturn(event.registrationLimit!! - 1)
            givenSaveReturnsArgument()
            given(paymentApi.confirmationUrl(eqValue("events"), eqValue(event.id), eqValue(registrationId))).willReturn("redirect")

            // when
            val url = testee.createPaymentForEvent(4, eventRegistrationRequest().build(), null)

            // then
            assertThat(url).isEqualTo("redirect")
        }

        @Test
        fun `should mark a free registration paid and return the confirmation url`() {
            // given
            val event = openedEvent().price(0.0).needsMobile().build()
            val request = eventRegistrationRequest().mobile("+32470123456").build()
            given(eventRepository.findById(4)).willReturn(Optional.of(event))
            givenSaveReturnsArgument()
            given(paymentApi.confirmationUrl(eqValue("events"), eqValue(event.id), eqValue(registrationId))).willReturn("redirect")
            val captor = argumentCaptor<EventRegistration>()

            // when
            val url = testee.createPaymentForEvent(4, request, null)

            // then
            assertThat(url).isEqualTo("redirect")
            then(markEventRegistrationPaid).should().execute(captureValue(captor))
            assertThat(captor.value.mobile).isEqualTo(request.mobile)
            then(paymentApi).should(never()).startCheckout(anyValue())
        }

        @Test
        fun `should charge the event price plus additional costs for an anonymous registration`() {
            // given
            val event = openedEvent().price(10.0).build()
            val request = eventRegistrationRequest().firstName("Jan").name("Peeters").email("jan@corp.com")
                .additionalData("""{"count":"2"}""").build()
            val additionalPrice = 5.0
            given(eventRepository.findById(4)).willReturn(Optional.of(event))
            given(calculatePriceFromAdditionalData.execute(event, request.additionalData)).willReturn(additionalPrice)
            val captor = argumentCaptor<EventRegistration>()
            given(registrationRepository.save(captureValue(captor))).willAnswer { withId(it.getArgument(0)) }
            val checkoutRequest = argumentCaptor<CheckoutRequest>()
            given(paymentApi.startCheckout(captureValue(checkoutRequest))).willReturn("checkout")

            // when
            val url = testee.createPaymentForEvent(4, request, null)

            // then
            assertThat(url).isEqualTo("checkout")
            val registration = captor.value
            assertThat(registration.price).isEqualTo(event.price + additionalPrice)
            assertThat(registration.subscribable).isSameAs(event)
            assertThat(registration.userId).isNull()
            assertThat(registration.paid).isFalse()
            assertThat(checkoutRequest.value).isEqualTo(CheckoutRequest(EventRegistration.PAYMENT_OWNER, registrationId,
                registration.price, registration.getDescription(), Customer("Jan Peeters", "jan@corp.com"), "events", event.id))
        }

        @Test
        fun `should link the registration to the logged in user and use it as customer`() {
            // given
            val event = openedEvent().price(10.0).build()
            val user = userSummary().id(7).username("member").customerId("cst_1").build()
            given(eventRepository.findById(4)).willReturn(Optional.of(event))
            given(userApi.findIdByUsername("member")).willReturn(user.id)
            given(userApi.findSummary(user.id)).willReturn(user)
            val captor = argumentCaptor<EventRegistration>()
            given(registrationRepository.save(captureValue(captor))).willAnswer { withId(it.getArgument(0)) }
            val checkoutRequest = argumentCaptor<CheckoutRequest>()
            given(paymentApi.startCheckout(captureValue(checkoutRequest))).willReturn("checkout")

            // when
            testee.createPaymentForEvent(4, eventRegistrationRequest().build(), "member")

            // then
            assertThat(captor.value.userId).isEqualTo(user.id)
            assertThat(checkoutRequest.value.customer).isEqualTo(Customer(user.fullName, user.email, user.customerId))
        }

        @Test
        fun `should fail when registrations for the event are closed`() {
            // given
            val closedEvent = event().open(now.minusDays(10)).closed(now.minusDays(1)).start(now.plusDays(5)).end(now.plusDays(6)).build()
            given(eventRepository.findById(4)).willReturn(Optional.of(closedEvent))

            // when / then
            assertThatThrownBy { testee.createPaymentForEvent(4, eventRegistrationRequest().build(), null) }
                .isInstanceOf(LocalizedException::class.java)
                .hasMessage("registrable.registrations.not.open")
        }
    }

    @Nested
    inner class MarkRegistrationAsCompleted {

        @Test
        fun `should fail when the registration is not found`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.empty())

            // when / then
            assertThatThrownBy { testee.markRegistrationAsCompleted(1) }
                .isInstanceOf(EventRegistrationNotFoundException::class.java)
                .hasMessage("Event registration not found")
        }

        @Test
        fun `should fail when the registration is not paid`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.of(eventRegistration().paid(false).build()))

            // when / then
            assertThatThrownBy { testee.markRegistrationAsCompleted(1) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("Only a paid event can be marked as completed!")
        }

        @Test
        fun `should do nothing when the registration is already completed`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.of(eventRegistration().paid().completed(true).build()))

            // when
            testee.markRegistrationAsCompleted(1)

            // then
            then(registrationRepository).should(never()).save(anyValue())
        }

        @Test
        fun `should fail when the event starts more than one hour from now`() {
            // given
            val event = event().start(now.plusHours(2)).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(eventRegistration().paid().completed(false).event(event).build()))

            // when / then
            assertThatThrownBy { testee.markRegistrationAsCompleted(1) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("Registrations can only be completed starting one hour before the event!")
        }

        @Test
        fun `should mark the registration completed without mail when no completion confirmation is required`() {
            // given
            val registration = eventRegistration().paid().completed(false).event(event().start(now.plusMinutes(30)).build()).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

            // when
            testee.markRegistrationAsCompleted(1)

            // then
            assertThat(registration.completed).isTrue()
            then(registrationRepository).should().save(registration)
            then(mailService).shouldHaveNoInteractions()
        }

        @Test
        fun `should send a completion mail when the event requires completion confirmation`() {
            // given
            val event = event().name("Quiz").start(now.minusHours(1)).sendCompleteConfirmation(true).build()
            val registration = eventRegistration().paid().completed(false).event(event).firstName("Jan").name("Peeters").build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(mailService.builder()).willReturn(mailBuilder)

            // when
            testee.markRegistrationAsCompleted(1)

            // then
            then(mailBuilder).should().template("event-completion.html", mapOf("customer" to "Jan Peeters", "eventName" to event.name))
            then(mailBuilder).should().send()
        }
    }

    @Nested
    inner class CancelRegistration {

        @Test
        fun `should fail when the registration is not paid`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.of(eventRegistration().paid(false).build()))

            // when / then
            assertThatThrownBy { testee.cancelRegistration(1) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("Only a paid event registration can be cancelled!")
        }

        @Test
        fun `should fail when registrations are no longer open`() {
            // given
            val closedEvent = event().open(now.minusDays(10)).closed(now.minusDays(1)).start(now.plusDays(5)).end(now.plusDays(6)).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(eventRegistration().paid().event(closedEvent).build()))

            // when / then
            assertThatThrownBy { testee.cancelRegistration(1) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("Cancellation is only possible when registrations are still open!")
        }

        @Test
        fun `should mark refunded when provider accepts refund`() {
            // given
            val registration = eventRegistration().paid().price(10.0).event(openedEvent().build()).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(registrationRepository.save(registration)).willReturn(registration)
            given(paymentApi.refund(EventRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(true)

            // when
            testee.cancelRegistration(1)

            // then
            then(registrationRepository).should().save(registration)
            assertThat(registration.paid).isFalse()
            then(removeRefundedEventRegistration).shouldHaveNoInteractions()
        }

        @Test
        fun `should remove and mail zero refund when provider refuses refund`() {
            // given
            val registration = eventRegistration().paid().price(1.0).event(openedEvent().build()).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(paymentApi.refund(EventRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(false)

            // when
            testee.cancelRegistration(1)

            // then
            then(removeRefundedEventRegistration).should().execute(registration, 0.0)
            then(registrationRepository).should(never()).save(anyValue())
            assertThat(registration.paid).isTrue()
        }

        @Test
        fun `should alert when provider refuses refund for a priced registration`() {
            // given
            val registration = eventRegistration().paid().price(1.0).event(openedEvent().build()).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(paymentApi.refund(EventRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(false)

            // when
            testee.cancelRegistration(1)

            // then
            then(alertLogger).should().alert(eqValue(AlertCode.REFUND_NOT_ISSUED), anyValue<() -> String>())
        }

        @Test
        fun `should remove and mail zero refund without asking a refund when the registration is free`() {
            // given
            val registration = eventRegistration().paid().price(0.0).event(openedEvent().build()).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

            // when
            testee.cancelRegistration(1)

            // then
            then(removeRefundedEventRegistration).should().execute(registration, 0.0)
            then(paymentApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should cancel the registration identified by its cancel token`() {
            // given
            val registration = eventRegistration().paid().price(10.0).event(openedEvent().build()).build()
            val token = registration.cancelToken!!
            given(registrationRepository.findByCancelToken(token)).willReturn(registration)
            given(registrationRepository.save(registration)).willReturn(registration)
            given(paymentApi.refund(EventRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(true)

            // when
            testee.cancelRegistrationByToken(token)

            // then
            then(paymentApi).should().refund(EventRegistration.PAYMENT_OWNER, registration.id!!)
            assertThat(registration.paid).isFalse()
        }

        @Test
        fun `should fail when the cancel token is unknown`() {
            // given
            given(registrationRepository.findByCancelToken("unknown")).willReturn(null)

            // when / then
            assertThatThrownBy { testee.cancelRegistrationByToken("unknown") }
                .isInstanceOf(EventRegistrationNotFoundException::class.java)
            then(paymentApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should give every registration its own random cancel token`() {
            // when
            val first = eventRegistration().build()
            val second = eventRegistration().build()

            // then
            assertThat(first.cancelToken).isNotNull().isNotEqualTo(second.cancelToken)
            assertThat(UUID.fromString(first.cancelToken)).isNotNull()
        }

        @Test
        fun `should fail when the registrant cancels a registration of a non cancellable event by token`() {
            // given
            val registration = eventRegistration().paid().price(10.0).event(openedEvent().cancellable(false).build()).build()
            val token = registration.cancelToken!!
            given(registrationRepository.findByCancelToken(token)).willReturn(registration)

            // when / then
            assertThatThrownBy { testee.cancelRegistrationByToken(token) }
                .isInstanceOf(LocalizedException::class.java)
                .hasMessage("registrable.registration.not.cancellable")
            then(paymentApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should let staff refund a registration of a non cancellable event`() {
            // given
            val registration = eventRegistration().paid().price(10.0).event(openedEvent().cancellable(false).build()).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(registrationRepository.save(registration)).willReturn(registration)
            given(paymentApi.refund(EventRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(true)

            // when
            testee.cancelRegistration(1)

            // then
            then(paymentApi).should().refund(EventRegistration.PAYMENT_OWNER, registration.id!!)
        }
    }
}
