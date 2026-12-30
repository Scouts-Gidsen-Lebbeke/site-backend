package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.anyValue
import java.time.LocalDateTime
import java.util.Optional
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Answers
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class CompleteActivityRegistrationTest {

    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @Mock
    lateinit var mailService: MailService
    @Mock
    lateinit var userApi: UserApi
    @Mock(answer = Answers.RETURNS_SELF)
    lateinit var mailBuilder: MailService.MailBuilder
    @InjectMocks
    lateinit var testee: CompleteActivityRegistration

    private val now = LocalDateTime.now()

    private val user = userSummary().id(1).username("member").email("member@corp.com").build()

    @Test
    fun `should fail when the registration is not paid`() {
        // given
        given(registrationRepository.findById(1)).willReturn(Optional.of(activityRegistration().paid(false).build()))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("Only a paid activity can be marked as completed!")
    }

    @Test
    fun `should do nothing when the registration is already completed`() {
        // given
        given(registrationRepository.findById(1)).willReturn(Optional.of(activityRegistration().paid().completed(true).build()))

        // when
        testee.execute(1)

        // then
        then(registrationRepository).should(never()).save(anyValue())
    }

    @Test
    fun `should fail when the activity starts more than one hour from now`() {
        // given
        val registration = activityRegistration().paid().completed(false).start(now.plusHours(2)).build()
        given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("Registrations can only be completed starting one hour before the activity!")
    }

    @Test
    fun `should mark the registration completed without mail when no completion confirmation is required`() {
        // given
        val registration = activityRegistration().paid().completed(false).start(now.plusMinutes(30))
            .activity(activity().sendCompleteConfirmation(false).build()).build()
        given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

        // when
        testee.execute(1)

        // then
        assertThat(registration.completed).isTrue()
        then(registrationRepository).should().save(registration)
        then(mailService).shouldHaveNoInteractions()
    }

    @Test
    fun `should send a completion mail when the activity requires completion confirmation`() {
        // given
        val activity = activity().name("Kamp").sendCompleteConfirmation(true).communicationCC("cc@corp.com").build()
        val registration = activityRegistration().paid().completed(false).start(now.minusDays(1)).activity(activity).userId(user.id).build()
        given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
        given(userApi.findSummary(user.id)).willReturn(user)
        given(mailService.builder()).willReturn(mailBuilder)

        // when
        testee.execute(1)

        // then
        then(mailBuilder).should().to(user.email)
        then(mailBuilder).should().template("activity-completion.html", mapOf("member" to user.firstName, "activityName" to activity.name))
        then(mailBuilder).should().cc("cc@corp.com")
        then(mailBuilder).should().send()
    }
}
