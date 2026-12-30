package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.eventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.eqValue
import java.time.LocalDateTime
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class RefundOrRemoveEventRegistrationTest {

    @Mock
    lateinit var registrationRepository: EventRegistrationRepository
    @Mock
    lateinit var removeRefundedEventRegistration: RemoveRefundedEventRegistration
    @Mock
    lateinit var paymentApi: PaymentApi
    @Mock
    lateinit var alertLogger: AlertLogger
    @InjectMocks
    lateinit var testee: RefundOrRemoveEventRegistration

    private val now = LocalDateTime.now()

    private fun openedEvent() = event().id(4).open(now.minusDays(1)).closed(now.plusDays(5))
        .start(now.plusDays(10)).end(now.plusDays(11))

    @Test
    fun `should mark refunded when provider accepts refund`() {
        // given
        val registration = eventRegistration().paid().price(10.0).event(openedEvent().build()).build()
        given(registrationRepository.save(registration)).willReturn(registration)
        given(paymentApi.refund(EventRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(true)

        // when
        testee.execute(registration)

        // then
        then(registrationRepository).should().save(registration)
        assertThat(registration.paid).isFalse()
        then(removeRefundedEventRegistration).shouldHaveNoInteractions()
    }

    @Test
    fun `should remove and mail zero refund when provider refuses refund`() {
        // given
        val registration = eventRegistration().paid().price(1.0).event(openedEvent().build()).build()
        given(paymentApi.refund(EventRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(false)

        // when
        testee.execute(registration)

        // then
        then(removeRefundedEventRegistration).should().execute(registration, 0.0)
        then(registrationRepository).should(never()).save(anyValue())
        assertThat(registration.paid).isTrue()
    }

    @Test
    fun `should alert when provider refuses refund for a priced registration`() {
        // given
        val registration = eventRegistration().paid().price(1.0).event(openedEvent().build()).build()
        given(paymentApi.refund(EventRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(false)

        // when
        testee.execute(registration)

        // then
        then(alertLogger).should().alert(eqValue(AlertCode.REFUND_NOT_ISSUED), anyValue<() -> String>())
    }

    @Test
    fun `should remove and mail zero refund without asking a refund when the registration is free`() {
        // given
        val registration = eventRegistration().paid().price(0.0).event(openedEvent().build()).build()

        // when
        testee.execute(registration)

        // then
        then(removeRefundedEventRegistration).should().execute(registration, 0.0)
        then(paymentApi).shouldHaveNoInteractions()
    }
}
