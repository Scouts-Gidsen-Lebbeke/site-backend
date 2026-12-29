package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.Event
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.activity.web.dto.CreateOrUpdateEventRequestTestMother.eventRequest
import be.sgl.backend.shared.exception.EventNotFoundException
import be.sgl.backend.shared.util.anyValue
import java.time.LocalDateTime
import java.util.Optional
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class UpdateEventTest {

    @Mock
    lateinit var eventRepository: EventRepository
    @Mock
    lateinit var registrationRepository: EventRegistrationRepository
    @InjectMocks
    lateinit var testee: UpdateEvent

    private val now = LocalDateTime.now()

    private fun notYetOpenEvent() = event().id(1)
        .open(now.plusDays(1)).closed(now.plusDays(10)).start(now.plusDays(20)).end(now.plusDays(21))

    private fun openedEvent() = event().id(1)
        .open(now.minusDays(1)).closed(now.plusDays(10)).start(now.plusDays(20)).end(now.plusDays(21))

    private fun givenSaveReturnsArgument() {
        given(eventRepository.save(anyValue<Event>())).willAnswer { it.getArgument<Event>(0).also { e -> e.id = e.id ?: 1 } }
    }

    @Test
    fun `should validate the request before looking up the event`() {
        // given
        val request = eventRequest().start(now.plusDays(20)).end(now.plusDays(19)).build()

        // when / then
        assertThatThrownBy { testee.execute(1, request) }
            .isInstanceOf(IllegalStateException::class.java)
        then(eventRepository).shouldHaveNoInteractions()
    }

    @Test
    fun `should fail when the event is not found`() {
        // given
        given(eventRepository.findById(1)).willReturn(Optional.empty())

        // when / then
        assertThatThrownBy { testee.execute(1, eventRequest().build()) }
            .isInstanceOf(EventNotFoundException::class.java)
    }

    @Test
    fun `should fail when the event is cancelled`() {
        // given
        given(eventRepository.findById(1)).willReturn(Optional.of(notYetOpenEvent().cancelled(true).build()))

        // when / then
        assertThatThrownBy { testee.execute(1, eventRequest().build()) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("A cancelled event cannot be edited anymore!")
    }

    @Test
    fun `should fail when the new closing date has already passed`() {
        // given
        given(eventRepository.findById(1)).willReturn(Optional.of(openedEvent().build()))
        val request = eventRequest().open(now.minusDays(5)).closed(now.minusDays(1)).build()

        // when / then
        assertThatThrownBy { testee.execute(1, request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("An event with closed registrations cannot be edited anymore!")
    }

    @Test
    fun `should fail when the event has started`() {
        // given
        val started = event().open(now.minusDays(10)).closed(now.minusDays(5)).start(now.minusDays(1)).end(now.plusDays(1)).build()
        given(eventRepository.findById(1)).willReturn(Optional.of(started))
        val request = eventRequest().open(now.minusDays(10)).closed(now.minusDays(5)).build()

        // when / then
        assertThatThrownBy { testee.execute(1, request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("A started event cannot be edited anymore!")
    }

    @Test
    fun `should fail when the event is completed`() {
        // given
        val completed = event().open(now.minusDays(10)).closed(now.minusDays(5)).start(now.minusDays(3)).end(now.minusDays(1)).build()
        given(eventRepository.findById(1)).willReturn(Optional.of(completed))
        val request = eventRequest().open(now.minusDays(10)).closed(now.minusDays(5)).build()

        // when / then
        assertThatThrownBy { testee.execute(1, request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("A completed event cannot be edited anymore!")
    }

    @Test
    fun `should fully update the event when registrations are not yet open`() {
        // given
        given(eventRepository.findById(1)).willReturn(Optional.of(notYetOpenEvent().price(10.0).build()))
        givenSaveReturnsArgument()
        val request = eventRequest().name("newName").price(20.0).needsMobile().additionalFormRule("count * 2")
            .registrationLimit(50).communicationCC("cc@corp.com").build()

        // when
        val result = testee.execute(1, request)

        // then
        assertThat(result.name).isEqualTo(request.name)
        assertThat(result.price).isEqualTo(request.price)
        assertThat(result.needsMobile).isTrue()
        assertThat(result.additionalFormRule).isEqualTo(request.additionalFormRule)
        assertThat(result.registrationLimit).isEqualTo(request.registrationLimit)
        assertThat(result.communicationCC).isEqualTo(request.communicationCC)
        assertThat(result.start).isEqualTo(request.start)
        then(registrationRepository).shouldHaveNoInteractions()
    }

    @Test
    fun `should fail when a cancellable event is made uncancellable`() {
        // given
        given(eventRepository.findById(1)).willReturn(Optional.of(notYetOpenEvent().cancellable(true).build()))
        val request = eventRequest().cancellable(false).build()

        // when / then
        assertThatThrownBy { testee.execute(1, request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("A previously cancellable event cannot be made uncancellable!")
    }

    @Test
    fun `should keep the price when registrations are already open`() {
        // given
        val event = openedEvent().price(10.0).build()
        given(eventRepository.findById(1)).willReturn(Optional.of(event))
        given(registrationRepository.countPaidRegistrationsByEvent(event)).willReturn(0)
        givenSaveReturnsArgument()
        val request = eventRequest().open(event.open).price(99.0).build()

        // when
        val result = testee.execute(1, request)

        // then
        assertThat(result.price).isEqualTo(10.0)
    }

    @Test
    fun `should fail when the registration limit is lowered below the registration count`() {
        // given
        val event = openedEvent().build()
        given(eventRepository.findById(1)).willReturn(Optional.of(event))
        given(registrationRepository.countPaidRegistrationsByEvent(event)).willReturn(10)
        val request = eventRequest().open(event.open).registrationLimit(5).build()

        // when / then
        assertThatThrownBy { testee.execute(1, request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("The registration limit cannot be lowered below the current registration count!")
    }

    @Test
    fun `should accept removing the registration limit when registrations are open`() {
        // given
        val event = openedEvent().registrationLimit(10).build()
        given(eventRepository.findById(1)).willReturn(Optional.of(event))
        given(registrationRepository.countPaidRegistrationsByEvent(event)).willReturn(10)
        givenSaveReturnsArgument()
        val request = eventRequest().open(event.open).registrationLimit(null).build()

        // when
        val result = testee.execute(1, request)

        // then
        assertThat(result.registrationLimit).isNull()
    }

    @Test
    fun `should accept a registration limit equal to the registration count`() {
        // given
        val event = openedEvent().build()
        given(eventRepository.findById(1)).willReturn(Optional.of(event))
        given(registrationRepository.countPaidRegistrationsByEvent(event)).willReturn(10)
        givenSaveReturnsArgument()
        val request = eventRequest().open(event.open).registrationLimit(10).build()

        // when / then
        assertThatCode { testee.execute(1, request) }.doesNotThrowAnyException()
    }
}
