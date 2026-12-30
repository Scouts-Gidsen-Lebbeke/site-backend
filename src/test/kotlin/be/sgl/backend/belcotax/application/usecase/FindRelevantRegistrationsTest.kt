package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.activity.ActivityApi
import be.sgl.backend.activity.ActivityRegistrationSummaryTestMother.activityRegistrationSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.util.anyValue
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDateTime

@ExtendWith(MockitoExtension::class)
class FindRelevantRegistrationsTest {

    @Mock
    lateinit var activityApi: ActivityApi
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var isRelevantActivityRegistration: IsRelevantActivityRegistration
    @InjectMocks
    lateinit var testee: FindRelevantRegistrations

    private val year = 2025
    private val beginOfYear = LocalDateTime.of(year, 1, 1, 0, 0, 0, 0)
    private val endOfYear = LocalDateTime.of(year, 12, 31, 23, 59, 59, 999_999_999)

    @Test
    fun `should return empty list without relevance checks when no paid registrations exist in the calendar year`() {
        // given
        given(activityApi.findPaidRegistrations(beginOfYear, endOfYear)).willReturn(emptyList())

        // when
        val result = testee.forYear(year)

        // then
        assertThat(result).isEmpty()
        then(isRelevantActivityRegistration).shouldHaveNoInteractions()
        then(userApi).shouldHaveNoInteractions()
    }

    @Test
    fun `should only keep relevant registrations when some registrations are not relevant`() {
        // given
        val user = userSummary().id(4).build()
        val otherUser = userSummary().id(5).build()
        val relevant = activityRegistrationSummary().id(1).userId(user.id).build()
        val irrelevant = activityRegistrationSummary().id(2).userId(otherUser.id).build()
        given(activityApi.findPaidRegistrations(beginOfYear, endOfYear)).willReturn(listOf(relevant, irrelevant))
        given(userApi.findSummaries(listOf(user.id, otherUser.id))).willReturn(mapOf(user.id to user, otherUser.id to otherUser))
        given(isRelevantActivityRegistration.forYear(year, relevant, user)).willReturn(true)
        given(isRelevantActivityRegistration.forYear(year, irrelevant, otherUser)).willReturn(false)

        // when
        val result = testee.forYear(year)

        // then
        assertThat(result).containsExactly(relevant)
    }

    @Test
    fun `should query the previous calendar year when searching for the previous year`() {
        // given
        val previousYear = LocalDateTime.now().year - 1
        given(activityApi.findPaidRegistrations(anyValue(), anyValue())).willReturn(emptyList())

        // when
        testee.forPreviousYear()

        // then
        then(activityApi).should().findPaidRegistrations(
            LocalDateTime.of(previousYear, 1, 1, 0, 0, 0, 0),
            LocalDateTime.of(previousYear, 12, 31, 23, 59, 59, 999_999_999)
        )
    }
}
