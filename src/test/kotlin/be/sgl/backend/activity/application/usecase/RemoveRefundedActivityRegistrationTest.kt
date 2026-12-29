package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.payment.PaymentRefunded
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.anyValue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Answers
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class RemoveRefundedActivityRegistrationTest {

    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @Mock
    lateinit var mailService: MailService
    @Mock(answer = Answers.RETURNS_SELF)
    lateinit var mailBuilder: MailService.MailBuilder
    @Mock
    lateinit var userApi: UserApi
    @InjectMocks
    lateinit var testee: RemoveRefundedActivityRegistration

    private val user = userSummary().id(7).username("member").email("member@corp.com").build()
    private val refundedAmount = 99.0

    @Test
    fun `should delete the registration and send a cancellation mail with the refunded amount`() {
        // given
        val activity = activity().name("Kamp").communicationCC("cc@corp.com").build()
        val registration = activityRegistration().activity(activity).userId(user.id).price(100.0).build()
        given(userApi.findSummary(user.id)).willReturn(user)
        given(mailService.builder()).willReturn(mailBuilder)

        // when
        testee.execute(registration, refundedAmount)

        // then
        then(registrationRepository).should().delete(registration)
        then(mailBuilder).should().to(user.email)
        then(mailBuilder).should().subject("Annulatie inschrijving")
        then(mailBuilder).should().template("cancel-activity-confirmation.html", mapOf(
            "member" to user.firstName,
            "price" to refundedAmount,
            "activityName" to activity.name
        ))
        then(mailBuilder).should().cc("cc@corp.com")
        then(mailBuilder).should().send()
    }

    @Test
    fun `should not put anyone in cc when the activity has no communication address`() {
        // given
        val registration = activityRegistration().userId(user.id).build()
        given(userApi.findSummary(user.id)).willReturn(user)
        given(mailService.builder()).willReturn(mailBuilder)

        // when
        testee.execute(registration, refundedAmount)

        // then
        then(mailBuilder).should(never()).cc(anyValue())
        then(mailBuilder).should().send()
    }

    @Test
    fun `should remove the registration with the refunded amount when its payment is refunded`() {
        // given
        val registration = activityRegistration().id(3).userId(user.id).build()
        given(registrationRepository.findById(registration.id!!)).willReturn(Optional.of(registration))
        given(userApi.findSummary(user.id)).willReturn(user)
        given(mailService.builder()).willReturn(mailBuilder)

        // when
        testee.on(PaymentRefunded(ActivityRegistration.PAYMENT_OWNER, registration.id!!, refundedAmount))

        // then
        then(registrationRepository).should().delete(registration)
        then(mailBuilder).should().template("cancel-activity-confirmation.html", mapOf(
            "member" to user.firstName,
            "price" to refundedAmount,
            "activityName" to registration.subscribable.name
        ))
    }

    @Test
    fun `should ignore events for other owner types`() {
        // given
        val event = PaymentRefunded(EventRegistration.PAYMENT_OWNER, 3, refundedAmount)

        // when
        testee.on(event)

        // then
        then(registrationRepository).shouldHaveNoInteractions()
        then(mailService).shouldHaveNoInteractions()
    }

    @Test
    fun `should do nothing when owner no longer exists`() {
        // given
        given(registrationRepository.findById(3)).willReturn(Optional.empty())

        // when
        testee.on(PaymentRefunded(ActivityRegistration.PAYMENT_OWNER, 3, refundedAmount))

        // then
        then(registrationRepository).should(never()).delete(anyValue())
        then(mailService).shouldHaveNoInteractions()
    }
}
