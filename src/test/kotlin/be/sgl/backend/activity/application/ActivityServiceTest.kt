package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.entity.Activity
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.repository.ActivityRepository
import be.sgl.backend.activity.web.dto.ActivityDTO
import be.sgl.backend.shared.exception.ActivityNotFoundException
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
class ActivityServiceTest {

    @Mock
    lateinit var activityRepository: ActivityRepository
    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @Mock
    lateinit var activityDtoAssembler: ActivityDtoAssembler
    @InjectMocks
    lateinit var testee: ActivityService

    @Nested
    inner class GetAllActivities {

        @Test
        fun `should summarize the paid registrations per activity`() {
            // given
            val activity = activity().build()
            val prices = listOf(100.0, 50.0)
            given(activityRepository.findAllRecentFirst()).willReturn(listOf(activity))
            given(registrationRepository.getPaidRegistrationPricesByActivity(activity)).willReturn(prices)

            // when
            val results = testee.getAllActivities()

            // then
            assertThat(results).singleElement().satisfies({
                assertThat(it.registrationCount).isEqualTo(prices.size)
                assertThat(it.totalPrice).isEqualTo(prices.sum())
            })
        }

        @Test
        fun `should fail when the activity is not found`() {
            // given
            given(activityRepository.findById(1)).willReturn(Optional.empty())

            // when / then
            assertThatThrownBy { testee.getActivityDTOById(1) }
                .isInstanceOf(ActivityNotFoundException::class.java)
                .hasMessage("Activity not found")
        }
    }

    @Test
    fun `should assemble the dto when the activity exists`() {
        // given
        val activity = activity().build()
        val dto = ActivityDTO.of(activity, emptyMap())
        given(activityRepository.findById(1)).willReturn(Optional.of(activity))
        given(activityDtoAssembler.toDto(activity)).willReturn(dto)

        // when
        val result = testee.getActivityDTOById(1)

        // then
        assertThat(result).isSameAs(dto)
    }
}
