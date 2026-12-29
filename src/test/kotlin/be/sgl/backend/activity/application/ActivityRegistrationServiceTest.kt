package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.ActivityRegistration
import be.sgl.backend.activity.domain.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserDTO
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.people.domain.UserTestMother.user
import be.sgl.backend.shared.exception.ActivityNotFoundException
import be.sgl.backend.shared.exception.ActivityRegistrationNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.exception.RestrictionNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.activity.domain.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.ActivityRepository
import be.sgl.backend.activity.domain.ActivityRestrictionRepository
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.eqValue
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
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
import java.time.LocalDateTime
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class ActivityRegistrationServiceTest {

    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @Mock
    lateinit var activityRepository: ActivityRepository
    @Mock
    lateinit var restrictionRepository: ActivityRestrictionRepository
    @Mock
    lateinit var checkRegistrationStatusForUser: CheckRegistrationStatusForUser
    @Mock
    lateinit var validateAndCreateActivityRegistration: ValidateAndCreateActivityRegistration
    @Mock
    lateinit var createCertificateForActivityRegistration: CreateCertificateForActivityRegistration
    @Mock
    lateinit var paymentApi: PaymentApi
    @Mock
    lateinit var markActivityRegistrationPaid: MarkActivityRegistrationPaid
    @Mock
    lateinit var removeRefundedActivityRegistration: RemoveRefundedActivityRegistration
    @Mock
    lateinit var mailService: MailService
    @Mock
    lateinit var alertLogger: AlertLogger
    @Mock
    lateinit var userLevelProvider: UserLevelProvider
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var branchApi: BranchApi
    @Mock(answer = Answers.RETURNS_SELF)
    lateinit var mailBuilder: MailService.MailBuilder
    @InjectMocks
    lateinit var testee: ActivityRegistrationService

    private val now = LocalDateTime.now()
    private val user = userSummary().id(1).username("member").email("member@corp.com").build()
    private val branch = BranchSummary(1, "Welpen", "welpen.png")

    private fun givenUser() {
        given(userApi.findIdByUsername(user.username!!)).willReturn(user.id)
        given(userApi.findSummary(user.id)).willReturn(user)
    }

    private fun openedActivity() = activity().open(now.minusDays(1)).closed(now.plusDays(5))
        .start(now.plusDays(10)).end(now.plusDays(12))

    @Nested
    inner class Lookups {

        @Test
        fun `should fail to list registrations when the activity is not found`() {
            // given
            given(activityRepository.findById(1)).willReturn(Optional.empty())

            // when / then
            assertThatThrownBy { testee.getAllRegistrationsForActivity(1) }
                .isInstanceOf(ActivityNotFoundException::class.java)
        }

        @Test
        fun `should fail to list registrations when the user is not found`() {
            // given
            given(userApi.findIdByUsername("unknown")).willReturn(null)

            // when / then
            assertThatThrownBy { testee.getAllRegistrationsForUser("unknown") }
                .isInstanceOf(UserNotFoundException::class.java)
                .hasMessage("User unknown not found")
        }

        @Test
        fun `should return null when the registration is not found`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.empty())

            // when
            val result = testee.getActivityRegistrationDTOById(1)

            // then
            assertThat(result).isNull()
        }

        @Test
        fun `should fill the user of the registration from the user api when fetching a registration`() {
            // given
            val registration = activityRegistration().paid().userId(user.id).build()
            val userDto = UserDTO.of(user().id(user.id).username(user.username!!).build(), RoleLevel.STAFF)
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(userApi.findUserDtos(listOf(user.id))).willReturn(mapOf(user.id to userDto))
            given(branchApi.findSummaries(listOf(registration.restriction.branchId))).willReturn(mapOf(branch.id to branch))

            // when
            val result = testee.getActivityRegistrationDTOById(1)

            // then
            assertThat(result!!.user).isEqualTo(userDto)
        }

        @Test
        fun `should fail to get the status when the user is not found`() {
            // given
            given(activityRepository.findById(1)).willReturn(Optional.of(activity().build()))
            given(userApi.findIdByUsername("unknown")).willReturn(null)

            // when / then
            assertThatThrownBy { testee.getStatusForActivityAndUser(1, "unknown") }
                .isInstanceOf(UserNotFoundException::class.java)
        }

        @Test
        fun `should map the registration status for the activity and user`() {
            // given
            val activity = activity().build()
            val restriction = activityRestriction().activity(activity).name("weekend").build()
            given(activityRepository.findById(1)).willReturn(Optional.of(activity))
            givenUser()
            given(checkRegistrationStatusForUser.execute(activity, user))
                .willReturn(ActivityRegistrationStatus(openOptions = listOf(restriction), medicalsUpToDate = true))
            given(branchApi.findSummaries(listOf(restriction.branchId))).willReturn(mapOf(branch.id to branch))

            // when
            val status = testee.getStatusForActivityAndUser(1, "member")

            // then
            assertThat(status.openOptions).singleElement().extracting { it.name }.isEqualTo(restriction.name)
            assertThat(status.medicalsUpToDate).isTrue()
            assertThat(status.currentRegistration).isNull()
        }

        @Test
        fun `should delegate certificate creation for the registration`() {
            // given
            val registration = activityRegistration().build()
            val certificate = byteArrayOf(1, 2, 3)
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(createCertificateForActivityRegistration.execute(registration)).willReturn(certificate)

            // when
            val result = testee.getCertificateForRegistration(1)

            // then
            assertThat(result).isEqualTo(certificate)
        }

        @Test
        fun `should fail to create a certificate when the registration is not found`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.empty())

            // when / then
            assertThatThrownBy { testee.getCertificateForRegistration(1) }
                .isInstanceOf(ActivityRegistrationNotFoundException::class.java)
                .hasMessage("Activity registration not found")
        }
    }

    @Nested
    inner class CreatePaymentForActivity {

        @Test
        fun `should fail when the user is not found`() {
            // given
            given(userApi.findIdByUsername("member")).willReturn(null)

            // when / then
            assertThatThrownBy { testee.createPaymentForActivity(1, 1, "member", null) }
                .isInstanceOf(UserNotFoundException::class.java)
        }

        @Test
        fun `should fail when the restriction is not found`() {
            // given
            givenUser()
            given(restrictionRepository.findById(1)).willReturn(Optional.empty())

            // when / then
            assertThatThrownBy { testee.createPaymentForActivity(1, 1, "member", null) }
                .isInstanceOf(RestrictionNotFoundException::class.java)
                .hasMessage("Restriction not found")
        }

        @Test
        fun `should mark a free registration paid and return the confirmation url`() {
            // given
            val activity = openedActivity().id(3).build()
            val restriction = activityRestriction().activity(activity).build()
            val registration = activityRegistration().activity(activity).userId(user.id).restriction(restriction).price(0.0).build()
            val redirectUrl = "https://site/activities/confirmation.html"
            givenUser()
            given(restrictionRepository.findById(1)).willReturn(Optional.of(restriction))
            given(validateAndCreateActivityRegistration.execute(restriction, user, null)).willReturn(registration)
            given(registrationRepository.save(registration)).willReturn(registration)
            given(paymentApi.confirmationUrl("activities", activity.id, registration.id!!)).willReturn(redirectUrl)

            // when
            val url = testee.createPaymentForActivity(activity.id!!, 1, "member", null)

            // then
            assertThat(url).isEqualTo(redirectUrl)
            then(markActivityRegistrationPaid).should().execute(registration)
            then(paymentApi).should(never()).startCheckout(anyValue())
        }

        @Test
        fun `should link a paid registration to the payment provider and return the checkout url`() {
            // given
            val activity = openedActivity().id(3).build()
            val restriction = activityRestriction().activity(activity).build()
            val registration = activityRegistration().activity(activity).userId(user.id).restriction(restriction).price(100.0).build()
            val checkoutUrl = "https://mollie/checkout"
            givenUser()
            given(restrictionRepository.findById(1)).willReturn(Optional.of(restriction))
            given(validateAndCreateActivityRegistration.execute(restriction, user, null)).willReturn(registration)
            given(registrationRepository.save(registration)).willReturn(registration)
            val request = CheckoutRequest(ActivityRegistration.PAYMENT_OWNER, registration.id!!, registration.price,
                registration.getDescription(), Customer(user.fullName, user.email, user.customerId), "activities", activity.id)
            given(paymentApi.startCheckout(request)).willReturn(checkoutUrl)

            // when
            val url = testee.createPaymentForActivity(activity.id!!, 1, "member", null)

            // then
            assertThat(url).isEqualTo(checkoutUrl)
            assertThat(registration.paid).isFalse()
            then(markActivityRegistrationPaid).shouldHaveNoInteractions()
        }

        @Test
        fun `should fail when registrations for the activity are closed`() {
            // given
            val closedActivity = activity().open(now.minusDays(10)).closed(now.minusDays(1)).start(now.plusDays(5)).end(now.plusDays(6)).build()
            val restriction = activityRestriction().activity(closedActivity).build()
            givenUser()
            given(restrictionRepository.findById(1)).willReturn(Optional.of(restriction))

            // when / then
            assertThatThrownBy { testee.createPaymentForActivity(1, 1, "member", null) }
                .isInstanceOf(LocalizedException::class.java)
                .hasMessage("registrable.registrations.not.open")
            then(registrationRepository).shouldHaveNoInteractions()
        }
    }

    @Nested
    inner class MarkRegistrationAsCompleted {

        @Test
        fun `should fail when the registration is not paid`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.of(activityRegistration().paid(false).build()))

            // when / then
            assertThatThrownBy { testee.markRegistrationAsCompleted(1) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("Only a paid activity can be marked as completed!")
        }

        @Test
        fun `should do nothing when the registration is already completed`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.of(activityRegistration().paid().completed(true).build()))

            // when
            testee.markRegistrationAsCompleted(1)

            // then
            then(registrationRepository).should(never()).save(anyValue())
        }

        @Test
        fun `should fail when the activity starts more than one hour from now`() {
            // given
            val registration = activityRegistration().paid().completed(false).start(now.plusHours(2)).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

            // when / then
            assertThatThrownBy { testee.markRegistrationAsCompleted(1) }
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
            testee.markRegistrationAsCompleted(1)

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
            testee.markRegistrationAsCompleted(1)

            // then
            then(mailBuilder).should().to(user.email)
            then(mailBuilder).should().template("activity-completion.html", mapOf("member" to user.firstName, "activityName" to activity.name))
            then(mailBuilder).should().cc("cc@corp.com")
            then(mailBuilder).should().send()
        }
    }

    @Nested
    inner class CancelRegistration {

        @Test
        fun `should fail when the registration is not paid`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.of(activityRegistration().paid(false).build()))

            // when / then
            assertThatThrownBy { testee.cancelRegistration(1) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("Only a paid activity registration can be cancelled!")
        }

        @Test
        fun `should fail when registrations are no longer open`() {
            // given
            val closedActivity = activity().open(now.minusDays(10)).closed(now.minusDays(1)).start(now.plusDays(5)).end(now.plusDays(6)).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(activityRegistration().paid().activity(closedActivity).build()))

            // when / then
            assertThatThrownBy { testee.cancelRegistration(1) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("Cancellation is only possible when registrations are still open!")
        }

        @Test
        fun `should mark refunded when provider accepts refund`() {
            // given
            val registration = activityRegistration().paid().price(100.0).activity(openedActivity().build()).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(registrationRepository.save(registration)).willReturn(registration)
            given(paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(true)

            // when
            testee.cancelRegistration(1)

            // then
            then(registrationRepository).should().save(registration)
            assertThat(registration.paid).isFalse()
            then(removeRefundedActivityRegistration).shouldHaveNoInteractions()
        }

        @Test
        fun `should remove and mail zero refund when provider refuses refund`() {
            // given
            val registration = activityRegistration().paid().price(1.0).activity(openedActivity().build()).userId(user.id).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(false)

            // when
            testee.cancelRegistration(1)

            // then
            then(removeRefundedActivityRegistration).should().execute(registration, 0.0)
            then(registrationRepository).should(never()).save(anyValue())
            assertThat(registration.paid).isTrue()
        }

        @Test
        fun `should alert when provider refuses refund for a priced registration`() {
            // given
            val registration = activityRegistration().paid().price(1.0).activity(openedActivity().build()).userId(user.id).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(false)

            // when
            testee.cancelRegistration(1)

            // then
            then(alertLogger).should().alert(eqValue(AlertCode.REFUND_NOT_ISSUED), anyValue<() -> String>())
        }

        @Test
        fun `should remove and mail zero refund without asking a refund when the registration is free`() {
            // given
            val registration = activityRegistration().paid().price(0.0).activity(openedActivity().build()).userId(user.id).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

            // when
            testee.cancelRegistration(1)

            // then
            then(removeRefundedActivityRegistration).should().execute(registration, 0.0)
            then(paymentApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should refund a registration of a non cancellable activity when staff cancels it by id`() {
            // given
            val registration = activityRegistration().paid().price(100.0).activity(openedActivity().cancellable(false).build()).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(registrationRepository.save(registration)).willReturn(registration)
            given(paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(true)

            // when
            testee.cancelRegistration(1)

            // then
            then(paymentApi).should().refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)
        }
    }

    @Nested
    inner class CancelRegistrationForUser {

        @Test
        fun `should cancel the registration of the user itself`() {
            // given
            val registration = activityRegistration().paid().price(100.0).activity(openedActivity().build()).userId(user.id).build()
            given(userApi.findIdByUsername("member")).willReturn(user.id)
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(registrationRepository.save(registration)).willReturn(registration)
            given(paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(true)

            // when
            testee.cancelRegistrationForUser(1, "member")

            // then
            then(paymentApi).should().refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)
        }

        @Test
        fun `should hide the registration of another user`() {
            // given
            val owner = userSummary().id(2).username("owner").build()
            val registration = activityRegistration().paid().price(100.0).activity(openedActivity().build()).userId(owner.id).build()
            given(userApi.findIdByUsername("member")).willReturn(user.id)
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

            // when / then
            assertThatThrownBy { testee.cancelRegistrationForUser(1, "member") }
                .isInstanceOf(ActivityRegistrationNotFoundException::class.java)
            then(paymentApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should let staff cancel the registration of another user`() {
            // given
            val staff = userSummary().id(3).username("staff").build()
            val registration = activityRegistration().paid().price(100.0).activity(openedActivity().build()).userId(user.id).build()
            given(userApi.findIdByUsername("staff")).willReturn(staff.id)
            given(userLevelProvider.levelOf("staff")).willReturn(RoleLevel.STAFF)
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(registrationRepository.save(registration)).willReturn(registration)
            given(paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(true)

            // when
            testee.cancelRegistrationForUser(1, "staff")

            // then
            then(paymentApi).should().refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)
        }

        @Test
        fun `should fail when the user cancels a registration of a non cancellable activity`() {
            // given
            val registration = activityRegistration().paid().price(100.0).activity(openedActivity().cancellable(false).build()).userId(user.id).build()
            given(userApi.findIdByUsername("member")).willReturn(user.id)
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))

            // when / then
            assertThatThrownBy { testee.cancelRegistrationForUser(1, "member") }
                .isInstanceOf(LocalizedException::class.java)
                .hasMessage("registrable.registration.not.cancellable")
            then(paymentApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should let staff cancel a registration of a non cancellable activity`() {
            // given
            val staff = userSummary().id(3).username("staff").build()
            val registration = activityRegistration().paid().price(100.0).activity(openedActivity().cancellable(false).build()).userId(user.id).build()
            given(userApi.findIdByUsername("staff")).willReturn(staff.id)
            given(userLevelProvider.levelOf("staff")).willReturn(RoleLevel.STAFF)
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(registrationRepository.save(registration)).willReturn(registration)
            given(paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn(true)

            // when
            testee.cancelRegistrationForUser(1, "staff")

            // then
            then(paymentApi).should().refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)
        }

        @Test
        fun `should fail when the user is unknown`() {
            // given
            given(userApi.findIdByUsername("unknown")).willReturn(null)

            // when / then
            assertThatThrownBy { testee.cancelRegistrationForUser(1, "unknown") }
                .isInstanceOf(UserNotFoundException::class.java)
        }
    }

    @Nested
    inner class GetPaymentForRegistration {

        @Test
        fun `should fail when the registration is already paid`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.of(activityRegistration().paid().build()))

            // when / then
            assertThatThrownBy { testee.getPaymentForRegistration(1) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("This activity is already paid!")
        }

        @Test
        fun `should return the existing checkout url when the registration is not paid`() {
            // given
            val registration = activityRegistration().paid(false).build()
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(paymentApi.checkoutUrlOf(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn("https://mollie/checkout")

            // when
            val url = testee.getPaymentForRegistration(1)

            // then
            assertThat(url).isEqualTo("https://mollie/checkout")
        }
    }
}
