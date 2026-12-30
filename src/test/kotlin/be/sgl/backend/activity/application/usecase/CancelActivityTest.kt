package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.repository.ActivityRepository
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
class CancelActivityTest {

    @Mock
    lateinit var activityRepository: ActivityRepository
    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @Mock
    lateinit var refundOrRemoveActivityRegistration: RefundOrRemoveActivityRegistration
    @InjectMocks
    lateinit var testee: CancelActivity

    private val now = LocalDateTime.now()

    private fun notYetOpenActivity() = activity().id(1)
        .open(now.plusDays(1)).closed(now.plusDays(10)).start(now.plusDays(20)).end(now.plusDays(22))

    private fun openedActivity() = activity().id(1)
        .open(now.minusDays(1)).closed(now.plusDays(10)).start(now.plusDays(20)).end(now.plusDays(22))

    @Test
    fun `should fail when the activity is already cancelled`() {
        // given
        given(activityRepository.findById(1)).willReturn(Optional.of(openedActivity().cancelled(true).build()))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("This activity is already cancelled!")
    }

    @Test
    fun `should fail when the activity has started`() {
        // given
        val started = activity().open(now.minusDays(10)).closed(now.minusDays(5)).start(now.minusDays(1)).end(now.plusDays(2)).build()
        given(activityRepository.findById(1)).willReturn(Optional.of(started))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("A started activity cannot be cancelled anymore!")
    }

    @Test
    fun `should fail when the activity is completed`() {
        // given
        val completed = activity().open(now.minusDays(10)).closed(now.minusDays(5)).start(now.minusDays(3)).end(now.minusDays(1)).build()
        given(activityRepository.findById(1)).willReturn(Optional.of(completed))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("A completed activity cannot be cancelled anymore!")
    }

    @Test
    fun `should refund or remove every paid registration and mark the activity cancelled`() {
        // given
        val activity = openedActivity().build()
        val registration = activityRegistration().id(1).activity(activity).paid().price(100.0).build()
        val freeRegistration = activityRegistration().id(2).activity(activity).paid().price(0.0).build()
        given(activityRepository.findById(1)).willReturn(Optional.of(activity))
        given(registrationRepository.getRegistrationsByActivity(activity)).willReturn(listOf(registration, freeRegistration))

        // when
        testee.execute(1)

        // then
        then(refundOrRemoveActivityRegistration).should().execute(registration)
        then(refundOrRemoveActivityRegistration).should().execute(freeRegistration)
        then(activityRepository).should().save(activity)
        assertThat(activity.cancelled).isTrue()
    }

    @Test
    fun `should mark the activity cancelled without refunds when there are no registrations`() {
        // given
        val activity = notYetOpenActivity().build()
        given(activityRepository.findById(1)).willReturn(Optional.of(activity))
        given(registrationRepository.getRegistrationsByActivity(activity)).willReturn(emptyList())

        // when
        testee.execute(1)

        // then
        then(refundOrRemoveActivityRegistration).shouldHaveNoInteractions()
        assertThat(activity.cancelled).isTrue()
    }

    @Test
    fun `should only refund or remove paid registrations`() {
        // given
        val activity = openedActivity().build()
        val unpaid = activityRegistration().id(1).activity(activity).paid(false).price(100.0).build()
        given(activityRepository.findById(1)).willReturn(Optional.of(activity))
        given(registrationRepository.getRegistrationsByActivity(activity)).willReturn(listOf(unpaid))

        // when
        testee.execute(1)

        // then
        then(refundOrRemoveActivityRegistration).shouldHaveNoInteractions()
    }
}
