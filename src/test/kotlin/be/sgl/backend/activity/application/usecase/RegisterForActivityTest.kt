package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.repository.ActivityRestrictionRepository
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.exception.RestrictionNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.util.anyValue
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
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class RegisterForActivityTest {

    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @Mock
    lateinit var restrictionRepository: ActivityRestrictionRepository
    @Mock
    lateinit var validateAndCreateActivityRegistration: ValidateAndCreateActivityRegistration
    @Mock
    lateinit var markActivityRegistrationPaid: MarkActivityRegistrationPaid
    @Mock
    lateinit var paymentApi: PaymentApi
    @Mock
    lateinit var userApi: UserApi
    @InjectMocks
    lateinit var testee: RegisterForActivity

    private val now = LocalDateTime.now()

    private val user = userSummary().id(1).username("member").email("member@corp.com").build()

    private fun givenUser() {
        given(userApi.findIdByUsername(user.username!!)).willReturn(user.id)
        given(userApi.findSummary(user.id)).willReturn(user)
    }

    private fun openedActivity() = activity().open(now.minusDays(1)).closed(now.plusDays(5))
        .start(now.plusDays(10)).end(now.plusDays(12))

    @Test
    fun `should fail when the user is not found`() {
        // given
        given(userApi.findIdByUsername("member")).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute(1, "member", null) }
            .isInstanceOf(UserNotFoundException::class.java)
    }

    @Test
    fun `should fail when the restriction is not found`() {
        // given
        givenUser()
        given(restrictionRepository.findById(1)).willReturn(Optional.empty())

        // when / then
        assertThatThrownBy { testee.execute(1, "member", null) }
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
        given(paymentApi.confirmationUrl("activities", activity.id, registration.confirmationToken)).willReturn(redirectUrl)

        // when
        val url = testee.execute(1, "member", null)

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
            registration.getDescription(), Customer(user.fullName, user.email, user.customerId), "activities", activity.id, registration.confirmationToken)
        given(paymentApi.startCheckout(request)).willReturn(checkoutUrl)

        // when
        val url = testee.execute(1, "member", null)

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
        assertThatThrownBy { testee.execute(1, "member", null) }
            .isInstanceOf(LocalizedException::class.java)
            .hasMessage("registrable.registrations.not.open")
        then(registrationRepository).shouldHaveNoInteractions()
    }
}
