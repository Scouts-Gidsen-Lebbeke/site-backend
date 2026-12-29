package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.people.domain.entity.UserTestMother.user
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
class RefundOrRemoveActivityRegistrationTest {

    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @Mock
    lateinit var removeRefundedActivityRegistration: RemoveRefundedActivityRegistration
    @Mock
    lateinit var paymentApi: PaymentApi
    @Mock
    lateinit var alertLogger: AlertLogger
    @InjectMocks
    lateinit var testee: RefundOrRemoveActivityRegistration

    private val now = LocalDateTime.now()

    private val user = userSummary().id(1).username("member").email("member@corp.com").build()

    private fun openedActivity() = activity().open(now.minusDays(1)).closed(now.plusDays(5))
        .start(now.plusDays(10)).end(now.plusDays(12))

    @Test
    fun `should mark refunded when provider accepts refund`() {
        // given
        val registration = activityRegistration().paid().price(100.0).activity(openedActivity().build()).build()
        given(registrationRepository.save(registration)).willReturn(registration)
        given(paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(true)

        // when
        testee.execute(registration)

        // then
        then(registrationRepository).should().save(registration)
        assertThat(registration.paid).isFalse()
        then(removeRefundedActivityRegistration).shouldHaveNoInteractions()
    }

    @Test
    fun `should remove and mail zero refund when provider refuses refund`() {
        // given
        val registration = activityRegistration().paid().price(1.0).activity(openedActivity().build()).userId(user.id).build()
        given(paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(false)

        // when
        testee.execute(registration)

        // then
        then(removeRefundedActivityRegistration).should().execute(registration, 0.0)
        then(registrationRepository).should(never()).save(anyValue())
        assertThat(registration.paid).isTrue()
    }

    @Test
    fun `should alert when provider refuses refund for a priced registration`() {
        // given
        val registration = activityRegistration().paid().price(1.0).activity(openedActivity().build()).userId(user.id).build()
        given(paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(false)

        // when
        testee.execute(registration)

        // then
        then(alertLogger).should().alert(eqValue(AlertCode.REFUND_NOT_ISSUED), anyValue<() -> String>())
    }

    @Test
    fun `should remove and mail zero refund without asking a refund when the registration is free`() {
        // given
        val registration = activityRegistration().paid().price(0.0).activity(openedActivity().build()).userId(user.id).build()

        // when
        testee.execute(registration)

        // then
        then(removeRefundedActivityRegistration).should().execute(registration, 0.0)
        then(paymentApi).shouldHaveNoInteractions()
    }
}
