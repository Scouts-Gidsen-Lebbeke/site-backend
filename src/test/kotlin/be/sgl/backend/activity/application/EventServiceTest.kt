package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.entity.Event
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.shared.exception.EventNotFoundException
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
class EventServiceTest {

    @Mock
    lateinit var eventRepository: EventRepository
    @Mock
    lateinit var registrationRepository: EventRegistrationRepository
    @InjectMocks
    lateinit var testee: EventService

    @Test
    fun `should summarize the paid registrations per event`() {
        // given
        val event = event().build()
        val prices = listOf(10.0, 12.5)
        given(eventRepository.findAllRecentFirst()).willReturn(listOf(event))
        given(registrationRepository.getPaidRegistrationPricesByEvent(event)).willReturn(prices)

        // when
        val results = testee.getAllEvents()

        // then
        assertThat(results).singleElement().satisfies({
            assertThat(it.registrationCount).isEqualTo(prices.size)
            assertThat(it.totalPrice).isEqualTo(prices.sum())
        })
    }

    @Test
    fun `should fail when the event is not found`() {
        // given
        given(eventRepository.findById(1)).willReturn(Optional.empty())

        // when / then
        assertThatThrownBy { testee.getEventDTOById(1) }
            .isInstanceOf(EventNotFoundException::class.java)
            .hasMessage("Event not found")
    }
}
