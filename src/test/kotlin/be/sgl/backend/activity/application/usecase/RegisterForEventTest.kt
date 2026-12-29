package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.activity.web.dto.CreateEventRegistrationRequestTestMother.eventRegistrationRequest
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.exception.EventNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import be.sgl.backend.shared.util.eqValue
import java.time.LocalDateTime
import java.util.Optional
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class RegisterForEventTest {

    @Mock
    lateinit var registrationRepository: EventRegistrationRepository
    @Mock
    lateinit var eventRepository: EventRepository
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var calculatePriceFromAdditionalData: CalculatePriceFromAdditionalData
    @Mock
    lateinit var markEventRegistrationPaid: MarkEventRegistrationPaid
    @Mock
    lateinit var paymentApi: PaymentApi
    @InjectMocks
    lateinit var testee: RegisterForEvent

    private val now = LocalDateTime.now()

    private fun openedEvent() = event().id(4).open(now.minusDays(1)).closed(now.plusDays(5))
        .start(now.plusDays(10)).end(now.plusDays(11))

    private val registrationId = 7

    private fun withId(registration: EventRegistration) = registration.also { it.id = it.id ?: registrationId }

    private fun givenSaveReturnsArgument() {
        given(registrationRepository.save(anyValue<EventRegistration>())).willAnswer { withId(it.getArgument(0)) }
    }

    @Test
    fun `should fail when the event is not found`() {
        // given
        given(eventRepository.findById(4)).willReturn(Optional.empty())

        // when / then
        assertThatThrownBy { testee.execute(4, eventRegistrationRequest().build(), null) }
            .isInstanceOf(EventNotFoundException::class.java)
    }

    @Test
    fun `should fail when registrations for the event are not open`() {
        // given
        given(eventRepository.findById(4)).willReturn(Optional.of(event().id(4).open(now.plusDays(1)).closed(now.plusDays(5)).start(now.plusDays(10)).end(now.plusDays(11)).build()))

        // when / then
        assertThatThrownBy { testee.execute(4, eventRegistrationRequest().build(), null) }
            .isInstanceOf(LocalizedException::class.java)
            .hasMessage("registrable.registrations.not.open")
    }

    @Test
    fun `should fail when the event needs a mobile number and none is given`() {
        // given
        given(eventRepository.findById(4)).willReturn(Optional.of(openedEvent().needsMobile().build()))

        // when / then
        assertThatThrownBy { testee.execute(4, eventRegistrationRequest().build(), null) }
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
        assertThatThrownBy { testee.execute(4, eventRegistrationRequest().build(), null) }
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
        given(paymentApi.confirmationUrl(eqValue("events"), eqValue(event.id), anyValue())).willReturn("redirect")

        // when
        val url = testee.execute(4, eventRegistrationRequest().build(), null)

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
        val confirmationToken = argumentCaptor<String>()
        given(paymentApi.confirmationUrl(eqValue("events"), eqValue(event.id), captureValue(confirmationToken))).willReturn("redirect")
        val captor = argumentCaptor<EventRegistration>()

        // when
        val url = testee.execute(4, request, null)

        // then
        assertThat(url).isEqualTo("redirect")
        then(markEventRegistrationPaid).should().execute(captureValue(captor))
        assertThat(captor.value.mobile).isEqualTo(request.mobile)
        assertThat(confirmationToken.value).isEqualTo(captor.value.confirmationToken)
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
        val url = testee.execute(4, request, null)

        // then
        assertThat(url).isEqualTo("checkout")
        val registration = captor.value
        assertThat(registration.price).isEqualTo(event.price + additionalPrice)
        assertThat(registration.subscribable).isSameAs(event)
        assertThat(registration.userId).isNull()
        assertThat(registration.paid).isFalse()
        assertThat(checkoutRequest.value).isEqualTo(CheckoutRequest(EventRegistration.PAYMENT_OWNER, registrationId,
            registration.price, registration.getDescription(), Customer("Jan Peeters", "jan@corp.com"), "events", event.id, registration.confirmationToken))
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
        testee.execute(4, eventRegistrationRequest().build(), "member")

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
        assertThatThrownBy { testee.execute(4, eventRegistrationRequest().build(), null) }
            .isInstanceOf(LocalizedException::class.java)
            .hasMessage("registrable.registrations.not.open")
    }
}
