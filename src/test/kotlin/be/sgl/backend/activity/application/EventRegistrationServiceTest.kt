package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.eventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.activity.web.dto.EventRegistrationDTO
import be.sgl.backend.payment.PaymentConfirmationDTO
import be.sgl.backend.shared.exception.EventNotFoundException
import be.sgl.backend.shared.exception.EventRegistrationNotFoundException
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
    inner class GetConfirmation {

        @Test
        fun `should return only the payment status when the confirmation token is known`() {
            // given
            val owner = eventRegistration().price(PRICE).paid().build()
            given(registrationRepository.findByConfirmationToken(owner.confirmationToken)).willReturn(owner)

            // when
            val result = testee.getConfirmation(owner.confirmationToken)

            // then
            assertThat(result).isEqualTo(PaymentConfirmationDTO(owner.getDescription(), owner.price, true))
        }

        @Test
        fun `should fail when the confirmation token is unknown`() {
            // given
            given(registrationRepository.findByConfirmationToken(UNKNOWN_TOKEN)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.getConfirmation(UNKNOWN_TOKEN) }
                .isInstanceOf(EventRegistrationNotFoundException::class.java)
        }
    }

    companion object {
        private const val PRICE = 42.0
        private const val UNKNOWN_TOKEN = "unknown-token"
    }
}
