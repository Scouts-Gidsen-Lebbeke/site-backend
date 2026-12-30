package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.eventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.payment.PaymentRefunded
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.anyValue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Answers
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class RemoveRefundedEventRegistrationTest {

    @Mock
    lateinit var registrationRepository: EventRegistrationRepository
    @Mock
    lateinit var mailService: MailService
    @Mock(answer = Answers.RETURNS_SELF)
    lateinit var mailBuilder: MailService.MailBuilder
    @InjectMocks
    lateinit var testee: RemoveRefundedEventRegistration

    private val refundedAmount = 9.0

    @Test
    fun `should delete the registration and send a cancellation mail with the refunded amount`() {
        // given
        val event = event().name("Quiz").communicationCC("cc@corp.com").build()
        val registration = eventRegistration().event(event).firstName("Jan").name("Peeters").email("jan@corp.com").price(10.0).build()
        given(mailService.builder()).willReturn(mailBuilder)

        // when
        testee.execute(registration, refundedAmount)

        // then
        then(registrationRepository).should().delete(registration)
        then(mailBuilder).should().to(registration.email)
        then(mailBuilder).should().subject("Annulatie registratie")
        then(mailBuilder).should().template("cancel-event-confirmation.html", mapOf(
            "customer" to "${registration.firstName} ${registration.name}",
            "price" to refundedAmount,
            "eventName" to event.name
        ))
        then(mailBuilder).should().cc("cc@corp.com")
        then(mailBuilder).should().send()
    }

    @Test
    fun `should not put anyone in cc when the event has no communication address`() {
        // given
        val registration = eventRegistration().build()
        given(mailService.builder()).willReturn(mailBuilder)

        // when
        testee.execute(registration, refundedAmount)

        // then
        then(mailBuilder).should(never()).cc(anyValue())
        then(mailBuilder).should().send()
    }

    @Test
    fun `should remove the registration with the refunded amount when its payment is refunded`() {
        // given
        val registration = eventRegistration().id(3).build()
        given(registrationRepository.findById(registration.id!!)).willReturn(Optional.of(registration))
        given(mailService.builder()).willReturn(mailBuilder)

        // when
        testee.on(PaymentRefunded(EventRegistration.PAYMENT_OWNER, registration.id!!, refundedAmount))

        // then
        then(registrationRepository).should().delete(registration)
        then(mailBuilder).should().template("cancel-event-confirmation.html", mapOf(
            "customer" to "${registration.firstName} ${registration.name}",
            "price" to refundedAmount,
            "eventName" to registration.subscribable.name
        ))
    }

    @Test
    fun `should ignore events for other owner types`() {
        // given
        val event = PaymentRefunded(ActivityRegistration.PAYMENT_OWNER, 3, refundedAmount)

        // when
        testee.on(event)

        // then
        then(registrationRepository).shouldHaveNoInteractions()
        then(mailService).shouldHaveNoInteractions()
    }

    @Test
    fun `should do nothing when owner no longer exists`() {
        // given
        given(registrationRepository.findById(3)).willReturn(Optional.empty())

        // when
        testee.on(PaymentRefunded(EventRegistration.PAYMENT_OWNER, 3, refundedAmount))

        // then
        then(registrationRepository).should(never()).delete(anyValue())
        then(mailService).shouldHaveNoInteractions()
    }
}
