package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.eventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.activity.domain.repository.EventRepository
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
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class CancelEventTest {

    @Mock
    lateinit var eventRepository: EventRepository
    @Mock
    lateinit var registrationRepository: EventRegistrationRepository
    @Mock
    lateinit var refundOrRemoveEventRegistration: RefundOrRemoveEventRegistration
    @InjectMocks
    lateinit var testee: CancelEvent

    private val now = LocalDateTime.now()

    private fun notYetOpenEvent() = event().id(1)
        .open(now.plusDays(1)).closed(now.plusDays(10)).start(now.plusDays(20)).end(now.plusDays(21))

    private fun openedEvent() = event().id(1)
        .open(now.minusDays(1)).closed(now.plusDays(10)).start(now.plusDays(20)).end(now.plusDays(21))

    @Test
    fun `should fail when the event is already cancelled`() {
        // given
        given(eventRepository.findById(1)).willReturn(Optional.of(openedEvent().cancelled(true).build()))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("This event is already cancelled!")
    }

    @Test
    fun `should fail when the event has started`() {
        // given
        val started = event().open(now.minusDays(10)).closed(now.minusDays(5)).start(now.minusDays(1)).end(now.plusDays(1)).build()
        given(eventRepository.findById(1)).willReturn(Optional.of(started))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("A started event cannot be cancelled anymore!")
    }

    @Test
    fun `should fail when the event is completed`() {
        // given
        val completed = event().open(now.minusDays(10)).closed(now.minusDays(5)).start(now.minusDays(3)).end(now.minusDays(1)).build()
        given(eventRepository.findById(1)).willReturn(Optional.of(completed))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("A completed event cannot be cancelled anymore!")
    }

    @Test
    fun `should refund or remove every paid registration and mark the event cancelled`() {
        // given
        val event = openedEvent().build()
        val registration = eventRegistration().event(event).paid().price(10.0).build()
        val freeRegistration = eventRegistration().event(event).paid().price(0.0).build()
        given(eventRepository.findById(1)).willReturn(Optional.of(event))
        given(registrationRepository.getRegistrationsByEvent(event)).willReturn(listOf(registration, freeRegistration))

        // when
        testee.execute(1)

        // then
        then(refundOrRemoveEventRegistration).should().execute(registration)
        then(refundOrRemoveEventRegistration).should().execute(freeRegistration)
        then(eventRepository).should().save(event)
        assertThat(event.cancelled).isTrue()
    }

    @Test
    fun `should mark the event cancelled without refunds when there are no registrations`() {
        // given
        val event = notYetOpenEvent().build()
        given(eventRepository.findById(1)).willReturn(Optional.of(event))
        given(registrationRepository.getRegistrationsByEvent(event)).willReturn(emptyList())

        // when
        testee.execute(1)

        // then
        then(refundOrRemoveEventRegistration).shouldHaveNoInteractions()
        assertThat(event.cancelled).isTrue()
    }

    @Test
    fun `should only refund or remove paid registrations`() {
        // given
        val event = openedEvent().build()
        val unpaid = eventRegistration().event(event).paid(false).price(10.0).build()
        given(eventRepository.findById(1)).willReturn(Optional.of(event))
        given(registrationRepository.getRegistrationsByEvent(event)).willReturn(listOf(unpaid))

        // when
        testee.execute(1)

        // then
        then(refundOrRemoveEventRegistration).shouldHaveNoInteractions()
    }
}
