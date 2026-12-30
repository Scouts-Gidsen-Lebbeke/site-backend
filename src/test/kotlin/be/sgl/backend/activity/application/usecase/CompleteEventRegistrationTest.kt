package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.eventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.shared.exception.EventRegistrationNotFoundException
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.anyValue
import java.time.LocalDateTime
import java.util.Optional
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Answers
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class CompleteEventRegistrationTest {

    @Mock
    lateinit var registrationRepository: EventRegistrationRepository
    @Mock
    lateinit var mailService: MailService
    @Mock(answer = Answers.RETURNS_SELF)
    lateinit var mailBuilder: MailService.MailBuilder
    @InjectMocks
    lateinit var testee: CompleteEventRegistration

    private val now = LocalDateTime.now()

    @Test
    fun `should fail when the registration is not found`() {
        // given
        given(registrationRepository.findById(1)).willReturn(Optional.empty())

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(EventRegistrationNotFoundException::class.java)
            .hasMessage("Event registration not found")
    }

    @Test
    fun `should fail when the registration is not paid`() {
        // given
        given(registrationRepository.findById(1)).willReturn(Optional.of(eventRegistration().paid(false).build()))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("Only a paid event can be marked as completed!")
    }

    @Test
    fun `should do nothing when the registration is already completed`() {
        // given
        given(registrationRepository.findById(1)).willReturn(Optional.of(eventRegistration().paid().completed(true).build()))

        // when
        testee.execute(1)

        // then
        then(registrationRepository).should(never()).save(anyValue())
    }

    @Test
    fun `should fail when the event starts more than one hour from now`() {
        // given
        val event = event().start(now.plusHours(2)).build()
        given(registrationRepository.findById(1)).willReturn(Optional.of(eventRegistration().paid().completed(false).event(event).build()))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("Registrations can only be completed starting one hour before the event!")
    }

    @Test
    fun `should mark the registration completed without mail when no completion confirmation is required`() {
        // given
        val registration = eventRegistration().paid().completed(false).event(event().start(now.plusMinutes(30)).build()).build()
        given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

        // when
        testee.execute(1)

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
        testee.execute(1)

        // then
        then(mailBuilder).should().template("event-completion.html", mapOf("customer" to "Jan Peeters", "eventName" to event.name))
        then(mailBuilder).should().send()
    }
}
