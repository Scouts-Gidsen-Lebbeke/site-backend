package be.sgl.backend.activity.application

import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDateTime

@ExtendWith(MockitoExtension::class)
class ActivityApiImplTest {

    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @InjectMocks
    lateinit var testee: ActivityApiImpl

    private val begin = LocalDateTime.of(2025, 1, 1, 0, 0)
    private val end = LocalDateTime.of(2025, 12, 31, 23, 59)
    private val activity = activity().id(5).name("Zomerkamp").build()

    @Test
    fun `should return paid registrations between two dates ordered by start`() {
        // given
        val first = registration(1, 3, LocalDateTime.of(2025, 2, 1, 10, 0))
        val second = registration(2, 4, LocalDateTime.of(2025, 7, 1, 10, 0))
        given(registrationRepository.getPaidRegistrationsBetween(begin, end)).willReturn(listOf(first, second))

        // when
        val result = testee.findPaidRegistrations(begin, end)

        // then
        assertThat(result).containsExactly(summaryOf(first), summaryOf(second))
    }

    @Test
    fun `should return only the user's paid registrations when a user id is given`() {
        // given
        val userId = 3
        val registration = registration(1, userId, LocalDateTime.of(2025, 2, 1, 10, 0))
        given(registrationRepository.getPaidRegistrationsForUserBetween(userId, begin, end)).willReturn(listOf(registration))

        // when
        val result = testee.findPaidRegistrations(userId, begin, end)

        // then
        assertThat(result).containsExactly(summaryOf(registration))
    }

    private fun registration(id: Int, userId: Int, start: LocalDateTime) = activityRegistration().id(id).paid().price(120.0)
        .activity(activity).userId(userId).start(start).end(start.plusDays(3)).build()

    private fun summaryOf(registration: ActivityRegistration) = ActivityRegistrationSummary(registration.id!!, activity.id!!,
        activity.name, registration.userId, registration.start, registration.end, registration.price)
}
