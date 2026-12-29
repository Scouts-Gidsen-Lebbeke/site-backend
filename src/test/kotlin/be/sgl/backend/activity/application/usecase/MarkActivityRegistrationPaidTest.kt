package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.payment.PaymentCompleted
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.anyValue
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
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
class MarkActivityRegistrationPaidTest {

    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @Mock
    lateinit var mailService: MailService
    @Mock(answer = Answers.RETURNS_SELF)
    lateinit var mailBuilder: MailService.MailBuilder
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var branchApi: BranchApi
    @InjectMocks
    lateinit var testee: MarkActivityRegistrationPaid

    private val user = userSummary().id(7).username("member").email("member@corp.com").build()

    @Nested
    inner class Execute {

        @Test
        fun `should mark the registration paid and save it when it is unpaid`() {
            // given
            val registration = activityRegistration().paid(false).activity(activity().sendConfirmation(false).build()).build()

            // when
            testee.execute(registration)

            // then
            assertThat(registration.paid).isTrue()
            then(registrationRepository).should().save(registration)
        }

        @Test
        fun `should do nothing when owner is already paid`() {
            // given
            val registration = activityRegistration().paid().activity(activity().sendConfirmation(true).build()).build()

            // when
            testee.execute(registration)

            // then
            then(registrationRepository).shouldHaveNoInteractions()
            then(mailService).shouldHaveNoInteractions()
        }

        @Test
        fun `should not send a confirmation when the activity does not require it`() {
            // given
            val registration = activityRegistration().activity(activity().sendConfirmation(false).build()).build()

            // when
            testee.execute(registration)

            // then
            then(mailService).shouldHaveNoInteractions()
        }

        @Test
        fun `should send a confirmation with registration details when the activity requires it`() {
            // given
            val activity = activity().name("Kamp").sendConfirmation(true).build()
            val branch = BranchSummary(4, "Welpen", "welpen.png")
            val restriction = activityRestriction().activity(activity).branchId(branch.id).name("weekend").build()
            val registration = activityRegistration().activity(activity).userId(user.id).restriction(restriction)
                .price(100.0).additionalData("""{"size":"M"}""").build()
            given(userApi.findSummary(user.id)).willReturn(user)
            given(branchApi.findSummaries(listOf(branch.id))).willReturn(mapOf(branch.id to branch))
            given(mailService.builder()).willReturn(mailBuilder)

            // when
            testee.execute(registration)

            // then
            then(mailBuilder).should().to(user.email)
            then(mailBuilder).should().subject("Bevestiging inschrijving")
            then(mailBuilder).should().template("activity-confirmation.html", mapOf(
                "member" to user.firstName,
                "price" to registration.price,
                "activityName" to activity.name,
                "branchName" to branch.name,
                "restrictionName" to restriction.name,
                "additionalData" to mapOf("size" to "M")
            ))
            then(mailBuilder).should(never()).cc(anyValue())
            then(mailBuilder).should().send()
        }

        @Test
        fun `should put the communication address in cc when the activity has one`() {
            // given
            val activity = activity().sendConfirmation(true).communicationCC("cc@corp.com").build()
            val registration = activityRegistration().activity(activity).userId(user.id).build()
            given(userApi.findSummary(user.id)).willReturn(user)
            given(branchApi.findSummaries(listOf(registration.restriction.branchId))).willReturn(emptyMap())
            given(mailService.builder()).willReturn(mailBuilder)

            // when
            testee.execute(registration)

            // then
            then(mailBuilder).should().cc("cc@corp.com")
            then(mailBuilder).should().send()
        }
    }

    @Nested
    inner class OnPaymentCompleted {

        @Test
        fun `should mark the registration paid when its payment completes`() {
            // given
            val registration = activityRegistration().id(3).paid(false).activity(activity().sendConfirmation(false).build()).build()
            given(registrationRepository.findById(registration.id!!)).willReturn(Optional.of(registration))

            // when
            testee.on(PaymentCompleted(ActivityRegistration.PAYMENT_OWNER, registration.id!!))

            // then
            assertThat(registration.paid).isTrue()
            then(registrationRepository).should().save(registration)
        }

        @Test
        fun `should ignore events for other owner types`() {
            // given
            val event = PaymentCompleted(Membership.PAYMENT_OWNER, 3)

            // when
            testee.on(event)

            // then
            then(registrationRepository).shouldHaveNoInteractions()
        }

        @Test
        fun `should do nothing when owner no longer exists`() {
            // given
            given(registrationRepository.findById(3)).willReturn(Optional.empty())

            // when
            testee.on(PaymentCompleted(ActivityRegistration.PAYMENT_OWNER, 3))

            // then
            then(registrationRepository).should(never()).save(anyValue())
            then(mailService).shouldHaveNoInteractions()
        }
    }
}
