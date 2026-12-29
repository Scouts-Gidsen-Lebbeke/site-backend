package be.sgl.backend.activity.web

import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.eventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.activity.domain.repository.EventRepository
import be.sgl.backend.shared.util.IntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@IntegrationTest
class EventRegistrationControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var eventRepository: EventRepository
    @Autowired
    private lateinit var registrationRepository: EventRegistrationRepository

    @AfterEach
    fun cleanUp() {
        registrationRepository.deleteAll()
        eventRepository.deleteAll()
    }

    private fun givenPaidRegistration() =
        registrationRepository.save(eventRegistration().id(null).event(eventRepository.save(event().id(null).build())).paid().build())

    @Test
    fun `should return only the payment status when the confirmation token is known`() {
        // given
        val registration = givenPaidRegistration()

        // when
        val result = mockMvc.perform(get("/events/registrations/${registration.confirmationToken}"))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.description").value(registration.getDescription()))
            .andExpect(jsonPath("$.paid").value(true))
            .andExpect(jsonPath("$.length()").value(3))
    }

    @Test
    fun `should not find the registration when it is looked up by its numeric id`() {
        // given
        val registration = givenPaidRegistration()

        // when
        val result = mockMvc.perform(get("/events/registrations/${registration.id}"))

        // then
        result.andExpect(status().isNotFound)
    }
}
