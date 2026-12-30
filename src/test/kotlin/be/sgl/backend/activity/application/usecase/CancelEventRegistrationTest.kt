package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.eventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.shared.exception.EventRegistrationNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import java.time.LocalDateTime
import java.util.Optional
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class CancelEventRegistrationTest {

    @Mock
    lateinit var registrationRepository: EventRegistrationRepository
    @Mock
    lateinit var refundOrRemoveEventRegistration: RefundOrRemoveEventRegistration
    @InjectMocks
    lateinit var testee: CancelEventRegistration

    private val now = LocalDateTime.now()

    private fun openedEvent() = event().id(4).open(now.minusDays(1)).closed(now.plusDays(5))
        .start(now.plusDays(10)).end(now.plusDays(11))

    @Test
    fun `should fail when the registration is not paid`() {
        // given
        given(registrationRepository.findById(1)).willReturn(Optional.of(eventRegistration().paid(false).build()))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("Only a paid event registration can be cancelled!")
    }

    @Test
    fun `should fail when registrations are no longer open`() {
        // given
        val closedEvent = event().open(now.minusDays(10)).closed(now.minusDays(1)).start(now.plusDays(5)).end(now.plusDays(6)).build()
        given(registrationRepository.findById(1)).willReturn(Optional.of(eventRegistration().paid().event(closedEvent).build()))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("Cancellation is only possible when registrations are still open!")
    }

    @Test
    fun `should cancel the registration identified by its cancel token`() {
        // given
        val registration = eventRegistration().paid().price(10.0).event(openedEvent().build()).build()
        val token = registration.cancelToken!!
        given(registrationRepository.findByCancelToken(token)).willReturn(registration)

        // when
        testee.executeByToken(token)

        // then
        then(refundOrRemoveEventRegistration).should().execute(registration)
    }

    @Test
    fun `should fail when the cancel token is unknown`() {
        // given
        given(registrationRepository.findByCancelToken("unknown")).willReturn(null)

        // when / then
        assertThatThrownBy { testee.executeByToken("unknown") }
            .isInstanceOf(EventRegistrationNotFoundException::class.java)
        then(refundOrRemoveEventRegistration).shouldHaveNoInteractions()
    }

    @Test
    fun `should fail when the registrant cancels a registration of a non cancellable event by token`() {
        // given
        val registration = eventRegistration().paid().price(10.0).event(openedEvent().cancellable(false).build()).build()
        val token = registration.cancelToken!!
        given(registrationRepository.findByCancelToken(token)).willReturn(registration)

        // when / then
        assertThatThrownBy { testee.executeByToken(token) }
            .isInstanceOf(LocalizedException::class.java)
            .hasMessage("registrable.registration.not.cancellable")
        then(refundOrRemoveEventRegistration).shouldHaveNoInteractions()
    }

    @Test
    fun `should let staff refund a registration of a non cancellable event`() {
        // given
        val registration = eventRegistration().paid().price(10.0).event(openedEvent().cancellable(false).build()).build()
        given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

        // when
        testee.execute(1)

        // then
        then(refundOrRemoveEventRegistration).should().execute(registration)
    }
}
