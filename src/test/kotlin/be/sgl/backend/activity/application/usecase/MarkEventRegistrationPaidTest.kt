package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.eventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.payment.PaymentCompleted
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.anyValue
import org.assertj.core.api.Assertions.assertThat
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
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class MarkEventRegistrationPaidTest {

    @Mock
    lateinit var registrationRepository: EventRegistrationRepository
    @Mock
    lateinit var mailService: MailService
    @Mock(answer = Answers.RETURNS_SELF)
    lateinit var mailBuilder: MailService.MailBuilder
    @InjectMocks
    lateinit var testee: MarkEventRegistrationPaid

    @Nested
    inner class Execute {

        @Test
        fun `should mark the registration paid and save it when it is unpaid`() {
            // given
            val registration = eventRegistration().paid(false).event(event().sendConfirmation(false).build()).build()

            // when
            testee.execute(registration)

            // then
            assertThat(registration.paid).isTrue()
            then(registrationRepository).should().save(registration)
        }

        @Test
        fun `should do nothing when owner is already paid`() {
            // given
            val registration = eventRegistration().paid().event(event().sendConfirmation(true).build()).build()

            // when
            testee.execute(registration)

            // then
            then(registrationRepository).shouldHaveNoInteractions()
            then(mailService).shouldHaveNoInteractions()
        }

        @Test
        fun `should not send a confirmation when the event does not require it`() {
            // given
            val registration = eventRegistration().event(event().sendConfirmation(false).build()).build()

            // when
            testee.execute(registration)

            // then
            then(mailService).shouldHaveNoInteractions()
        }

        @Test
        fun `should send a confirmation to the registration email when the event requires it`() {
            // given
            val event = event().name("Quiz").sendConfirmation(true).communicationCC("cc@corp.com").build()
            val registration = eventRegistration().event(event).firstName("Jan").name("Peeters").email("jan@corp.com").price(10.0).build()
            given(mailService.builder()).willReturn(mailBuilder)

            // when
            testee.execute(registration)

            // then
            then(mailBuilder).should().to(registration.email)
            then(mailBuilder).should().subject("Bevestiging registratie")
            then(mailBuilder).should().template("event-confirmation.html", mapOf(
                "customer" to "${registration.firstName} ${registration.name}",
                "price" to registration.price,
                "eventName" to event.name,
                "additionalData" to null
            ))
            then(mailBuilder).should().cc("cc@corp.com")
            then(mailBuilder).should().send()
        }

        @Test
        fun `should not put anyone in cc when the event has no communication address`() {
            // given
            val registration = eventRegistration().event(event().sendConfirmation(true).build()).build()
            given(mailService.builder()).willReturn(mailBuilder)

            // when
            testee.execute(registration)

            // then
            then(mailBuilder).should(never()).cc(anyValue())
            then(mailBuilder).should().send()
        }
    }

    @Nested
    inner class OnPaymentCompleted {

        @Test
        fun `should mark the registration paid when its payment completes`() {
            // given
            val registration = eventRegistration().id(3).paid(false).event(event().sendConfirmation(false).build()).build()
            given(registrationRepository.findById(registration.id!!)).willReturn(Optional.of(registration))

            // when
            testee.on(PaymentCompleted(EventRegistration.PAYMENT_OWNER, registration.id!!))

            // then
            assertThat(registration.paid).isTrue()
            then(registrationRepository).should().save(registration)
        }

        @Test
        fun `should ignore events for other owner types`() {
            // given
            val event = PaymentCompleted(ActivityRegistration.PAYMENT_OWNER, 3)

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
            testee.on(PaymentCompleted(EventRegistration.PAYMENT_OWNER, 3))

            // then
            then(registrationRepository).should(never()).save(anyValue())
            then(mailService).shouldHaveNoInteractions()
        }
    }
}
