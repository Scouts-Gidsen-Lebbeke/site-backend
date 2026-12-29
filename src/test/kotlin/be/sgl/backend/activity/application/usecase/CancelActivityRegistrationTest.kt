package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.shared.exception.ActivityRegistrationNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import java.time.LocalDateTime
import java.util.Optional
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class CancelActivityRegistrationTest {

    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @Mock
    lateinit var refundOrRemoveActivityRegistration: RefundOrRemoveActivityRegistration
    @Mock
    lateinit var userLevelProvider: UserLevelProvider
    @Mock
    lateinit var userApi: UserApi
    @InjectMocks
    lateinit var testee: CancelActivityRegistration

    private val now = LocalDateTime.now()

    private val user = userSummary().id(1).username("member").email("member@corp.com").build()

    private fun openedActivity() = activity().open(now.minusDays(1)).closed(now.plusDays(5))
        .start(now.plusDays(10)).end(now.plusDays(12))

    @Test
    fun `should fail when the registration is not paid`() {
        // given
        given(registrationRepository.findById(1)).willReturn(Optional.of(activityRegistration().paid(false).build()))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("Only a paid activity registration can be cancelled!")
    }

    @Test
    fun `should fail when registrations are no longer open`() {
        // given
        val closedActivity = activity().open(now.minusDays(10)).closed(now.minusDays(1)).start(now.plusDays(5)).end(now.plusDays(6)).build()
        given(registrationRepository.findById(1)).willReturn(Optional.of(activityRegistration().paid().activity(closedActivity).build()))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("Cancellation is only possible when registrations are still open!")
    }

    @Test
    fun `should refund a registration of a non cancellable activity when staff cancels it by id`() {
        // given
        val registration = activityRegistration().paid().price(100.0).activity(openedActivity().cancellable(false).build()).build()
        given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
        
        // when
        testee.execute(1)

        // then
        then(refundOrRemoveActivityRegistration).should().execute(registration)
    }

    @Test
    fun `should cancel the registration of the user itself`() {
        // given
        val registration = activityRegistration().paid().price(100.0).activity(openedActivity().build()).userId(user.id).build()
        given(userApi.findIdByUsername("member")).willReturn(user.id)
        given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

        // when
        testee.executeFor(1, "member")

        // then
        then(refundOrRemoveActivityRegistration).should().execute(registration)
    }

    @Test
    fun `should hide the registration of another user`() {
        // given
        val owner = userSummary().id(2).username("owner").build()
        val registration = activityRegistration().paid().price(100.0).activity(openedActivity().build()).userId(owner.id).build()
        given(userApi.findIdByUsername("member")).willReturn(user.id)
        given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

        // when / then
        assertThatThrownBy { testee.executeFor(1, "member") }
            .isInstanceOf(ActivityRegistrationNotFoundException::class.java)
        then(refundOrRemoveActivityRegistration).shouldHaveNoInteractions()
    }

    @Test
    fun `should let staff cancel the registration of another user`() {
        // given
        val staff = userSummary().id(3).username("staff").build()
        val registration = activityRegistration().paid().price(100.0).activity(openedActivity().build()).userId(user.id).build()
        given(userApi.findIdByUsername("staff")).willReturn(staff.id)
        given(userLevelProvider.levelOf("staff")).willReturn(RoleLevel.STAFF)
        given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

        // when
        testee.executeFor(1, "staff")

        // then
        then(refundOrRemoveActivityRegistration).should().execute(registration)
    }

    @Test
    fun `should fail when the user cancels a registration of a non cancellable activity`() {
        // given
        val registration = activityRegistration().paid().price(100.0).activity(openedActivity().cancellable(false).build()).userId(user.id).build()
        given(userApi.findIdByUsername("member")).willReturn(user.id)
        given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

        // when / then
        assertThatThrownBy { testee.executeFor(1, "member") }
            .isInstanceOf(LocalizedException::class.java)
            .hasMessage("registrable.registration.not.cancellable")
        then(refundOrRemoveActivityRegistration).shouldHaveNoInteractions()
    }

    @Test
    fun `should let staff cancel a registration of a non cancellable activity`() {
        // given
        val staff = userSummary().id(3).username("staff").build()
        val registration = activityRegistration().paid().price(100.0).activity(openedActivity().cancellable(false).build()).userId(user.id).build()
        given(userApi.findIdByUsername("staff")).willReturn(staff.id)
        given(userLevelProvider.levelOf("staff")).willReturn(RoleLevel.STAFF)
        given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

        // when
        testee.executeFor(1, "staff")

        // then
        then(refundOrRemoveActivityRegistration).should().execute(registration)
    }

    @Test
    fun `should fail when the user is unknown`() {
        // given
        given(userApi.findIdByUsername("unknown")).willReturn(null)

        // when / then
        assertThatThrownBy { testee.executeFor(1, "unknown") }
            .isInstanceOf(UserNotFoundException::class.java)
    }
}
