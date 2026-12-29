package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.EventRegistrationRepository
import be.sgl.backend.activity.domain.EventRepository
import be.sgl.backend.activity.domain.RegistrableTestMother.event
import be.sgl.backend.activity.domain.RegistrationTestMother.eventRegistration
import be.sgl.backend.activity.web.EventRegistrationDTO
import be.sgl.backend.shared.exception.EventNotFoundException
import java.util.Optional
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class EventRegistrationServiceTest {

    @Mock
    lateinit var registrationRepository: EventRegistrationRepository
    @Mock
    lateinit var eventRepository: EventRepository
    @InjectMocks
    lateinit var testee: EventRegistrationService

    @Nested
    inner class GetAllRegistrationsForEvent {

        @Test
        fun `should fail when the event is not found`() {
            // given
            given(eventRepository.findById(4)).willReturn(Optional.empty())

            // when / then
            assertThatThrownBy { testee.getAllRegistrationsForEvent(4) }
                .isInstanceOf(EventNotFoundException::class.java)
        }

        @Test
        fun `should map the paid registrations of the event`() {
            // given
            val event = event().id(4).build()
            val registration = eventRegistration().event(event).paid().build()
            given(eventRepository.findById(4)).willReturn(Optional.of(event))
            given(registrationRepository.getPaidRegistrationsByEvent(event)).willReturn(listOf(registration))

            // when
            val result = testee.getAllRegistrationsForEvent(4)

            // then
            assertThat(result).containsExactly(EventRegistrationDTO.of(registration))
        }
    }

    @Nested
    inner class GetEventRegistrationDTOById {

        @Test
        fun `should return null when the registration is not found`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.empty())

            // when
            val result = testee.getEventRegistrationDTOById(1)

            // then
            assertThat(result).isNull()
        }

        @Test
        fun `should map the registration when it exists`() {
            // given
            val registration = eventRegistration().build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

            // when
            val result = testee.getEventRegistrationDTOById(1)

            // then
            assertThat(result).isEqualTo(EventRegistrationDTO.of(registration))
        }
    }
}
