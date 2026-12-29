package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.entity.Event
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.activity.web.dto.CreateOrUpdateEventRequestTestMother.eventRequest
import be.sgl.backend.shared.util.anyValue
import java.time.LocalDateTime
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
class CreateEventTest {

    @Mock
    lateinit var eventRepository: EventRepository
    @InjectMocks
    lateinit var testee: CreateEvent

    private val now = LocalDateTime.now()

    private fun givenSaveReturnsArgument() {
        given(eventRepository.save(anyValue<Event>())).willAnswer { it.getArgument<Event>(0).also { e -> e.id = e.id ?: 1 } }
    }

    @Test
    fun `should fail when the closing date is already in the past`() {
        // given
        val request = eventRequest().open(now.minusDays(10)).closed(now.minusDays(1)).build()

        // when / then
        assertThatThrownBy { testee.execute(request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("New events cannot be closed for registrations yet!")
    }

    @Test
    fun `should fail when registrations close before they open`() {
        // given
        val request = eventRequest().open(now.plusDays(6)).closed(now.plusDays(5)).build()

        // when / then
        assertThatThrownBy { testee.execute(request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("The closure of registrations should be after the opening of registrations!")
    }

    @Test
    fun `should fail when the event starts before registrations close`() {
        // given
        val request = eventRequest().closed(now.plusDays(10)).start(now.plusDays(9)).build()

        // when / then
        assertThatThrownBy { testee.execute(request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("The start date of an event should be after the closure of registrations!")
    }

    @Test
    fun `should fail when the event ends before it starts`() {
        // given
        val request = eventRequest().start(now.plusDays(20)).end(now.plusDays(19)).build()

        // when / then
        assertThatThrownBy { testee.execute(request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("The start date of an event should be before its end date!")
    }

    @Test
    fun `should save a valid event`() {
        // given
        val request = eventRequest().needsMobile().price(15.0).build()
        givenSaveReturnsArgument()

        // when
        val result = testee.execute(request)

        // then
        assertThat(result.name).isEqualTo(request.name)
        assertThat(result.price).isEqualTo(request.price)
        assertThat(result.needsMobile).isTrue()
    }
}
