package be.sgl.backend.activity.application

import be.sgl.backend.activity.application.usecase.CheckRegistrationStatusForUser
import be.sgl.backend.activity.application.usecase.CreateCertificateForActivityRegistration
import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.repository.ActivityRepository
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.payment.PaymentConfirmationDTO
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.shared.exception.ActivityNotFoundException
import be.sgl.backend.shared.exception.ActivityRegistrationNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import java.time.LocalDateTime
import java.util.Optional
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class ActivityRegistrationServiceTest {

    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @Mock
    lateinit var activityRepository: ActivityRepository
    @Mock
    lateinit var checkRegistrationStatusForUser: CheckRegistrationStatusForUser
    @Mock
    lateinit var createCertificateForActivityRegistration: CreateCertificateForActivityRegistration
    @Mock
    lateinit var paymentApi: PaymentApi
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var branchApi: BranchApi
    @Mock
    lateinit var userLevelProvider: UserLevelProvider
    lateinit var testee: ActivityRegistrationService

    @BeforeEach
    fun setUp() {
        testee = ActivityRegistrationService(registrationRepository, activityRepository, checkRegistrationStatusForUser,
            createCertificateForActivityRegistration, ActivityDtoAssembler(userApi, branchApi), paymentApi, userApi, userLevelProvider)
    }

    private val now = LocalDateTime.now()

    private val user = userSummary().id(1).username("member").email("member@corp.com").build()

    private fun givenUser() {
        given(userApi.findIdByUsername(user.username!!)).willReturn(user.id)
        given(userApi.findSummary(user.id)).willReturn(user)
    }

    private val branch = BranchSummary(1, "Welpen", "welpen.png")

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
        fun `should return only the payment status when the confirmation token is known`() {
            // given
            val owner = activityRegistration().price(PRICE).paid().build()
            given(registrationRepository.findByConfirmationToken(owner.confirmationToken)).willReturn(owner)

            // when
            val result = testee.getConfirmation(owner.confirmationToken)

            // then
            assertThat(result).isEqualTo(PaymentConfirmationDTO(owner.getDescription(), owner.price, true))
        }

        @Test
        fun `should fail when the confirmation token is unknown`() {
            // given
            given(registrationRepository.findByConfirmationToken(UNKNOWN_TOKEN)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.getConfirmation(UNKNOWN_TOKEN) }
                .isInstanceOf(ActivityRegistrationNotFoundException::class.java)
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
            val registration = activityRegistration().userId(user.id).build()
            given(userApi.findIdByUsername(OWNER)).willReturn(user.id)
            val certificate = byteArrayOf(1, 2, 3)
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(createCertificateForActivityRegistration.execute(registration)).willReturn(certificate)

            // when
            val result = testee.getCertificateForRegistration(1, OWNER)

            // then
            assertThat(result).isEqualTo(certificate)
        }

        @Test
        fun `should fail to create a certificate when the registration is not found`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.empty())

            // when / then
            assertThatThrownBy { testee.getCertificateForRegistration(1, OWNER) }
                .isInstanceOf(ActivityRegistrationNotFoundException::class.java)
                .hasMessage("Activity registration not found")
        }
    }

    @Nested
    inner class AccessByAnotherUser {

        private val registration = activityRegistration().userId(user.id).build()

        private fun givenAnotherUser(level: RoleLevel?) {
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(userApi.findIdByUsername(OTHER)).willReturn(user.id + 1)
            given(userLevelProvider.levelOf(OTHER)).willReturn(level)
        }

        @Test
        fun `should create the certificate when staff asks for it`() {
            // given
            val certificate = byteArrayOf(1, 2, 3)
            givenAnotherUser(RoleLevel.STAFF)
            given(createCertificateForActivityRegistration.execute(registration)).willReturn(certificate)

            // when
            val result = testee.getCertificateForRegistration(1, OTHER)

            // then
            assertThat(result).isEqualTo(certificate)
        }

        @Test
        fun `should hide the certificate when the user is not staff`() {
            // given
            givenAnotherUser(RoleLevel.GUEST)

            // when / then
            assertThatThrownBy { testee.getCertificateForRegistration(1, OTHER) }
                .isInstanceOf(ActivityRegistrationNotFoundException::class.java)
            then(createCertificateForActivityRegistration).shouldHaveNoInteractions()
        }

        @Test
        fun `should hide the payment url when the user has no level`() {
            // given
            givenAnotherUser(null)

            // when / then
            assertThatThrownBy { testee.getPaymentForRegistration(1, OTHER) }
                .isInstanceOf(ActivityRegistrationNotFoundException::class.java)
            then(paymentApi).shouldHaveNoInteractions()
        }
    }

    @Nested
    inner class GetPaymentForRegistration {

        @Test
        fun `should fail when the registration is already paid`() {
            // given
            given(registrationRepository.findById(1)).willReturn(Optional.of(activityRegistration().userId(user.id).paid().build()))
            given(userApi.findIdByUsername(OWNER)).willReturn(user.id)

            // when / then
            assertThatThrownBy { testee.getPaymentForRegistration(1, OWNER) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("This activity is already paid!")
        }

        @Test
        fun `should return the existing checkout url when the registration is not paid`() {
            // given
            val registration = activityRegistration().userId(user.id).paid(false).build()
            given(userApi.findIdByUsername(OWNER)).willReturn(user.id)
            given(registrationRepository.findById(1)).willReturn(Optional.of(registration))
            given(paymentApi.checkoutUrlOf(ActivityRegistration.PAYMENT_OWNER, registration.id!!)).willReturn("https://mollie/checkout")

            // when
            val url = testee.getPaymentForRegistration(1, OWNER)

            // then
            assertThat(url).isEqualTo("https://mollie/checkout")
        }
    }

    companion object {
        private const val OWNER = "member"
        private const val OTHER = "other"
        private const val PRICE = 42.0
        private const val UNKNOWN_TOKEN = "unknown-token"
    }
}
