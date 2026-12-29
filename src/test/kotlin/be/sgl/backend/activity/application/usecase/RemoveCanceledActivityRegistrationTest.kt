package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.payment.PaymentCanceled
import be.sgl.backend.shared.util.anyValue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class RemoveCanceledActivityRegistrationTest {

    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @InjectMocks
    lateinit var testee: RemoveCanceledActivityRegistration

    @Test
    fun `should delete the registration when it is executed`() {
        // given
        val registration = activityRegistration().build()

        // when
        testee.execute(registration)

        // then
        then(registrationRepository).should().delete(registration)
    }

    @Test
    fun `should delete the registration when its payment is canceled`() {
        // given
        val registration = activityRegistration().id(3).build()
        given(registrationRepository.findById(registration.id!!)).willReturn(Optional.of(registration))

        // when
        testee.on(PaymentCanceled(ActivityRegistration.PAYMENT_OWNER, registration.id!!))

        // then
        then(registrationRepository).should().delete(registration)
    }

    @Test
    fun `should ignore events for other owner types`() {
        // given
        val event = PaymentCanceled(EventRegistration.PAYMENT_OWNER, 3)

        // when
        testee.on(event)

        // then
        then(registrationRepository).shouldHaveNoInteractions()
    }

    @Test
    fun `should do nothing when owner no longer exists`() {
        // given
        given(registrationRepository.findById(3)).willReturn(Optional.empty())

        // when
        testee.on(PaymentCanceled(ActivityRegistration.PAYMENT_OWNER, 3))

        // then
        then(registrationRepository).should(never()).delete(anyValue())
    }
}
