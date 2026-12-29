package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.ActivityRegistration
import be.sgl.backend.activity.domain.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.ActivityRepository
import be.sgl.backend.activity.domain.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.activity.domain.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.RegistrationTestMother.activityRegistration
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserDTO
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.people.domain.UserTestMother.user
import be.sgl.backend.shared.exception.ActivityNotFoundException
import be.sgl.backend.shared.exception.ActivityRegistrationNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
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
    lateinit var testee: ActivityRegistrationService

    @BeforeEach
    fun setUp() {
        testee = ActivityRegistrationService(registrationRepository, activityRepository, checkRegistrationStatusForUser,
            createCertificateForActivityRegistration, ActivityDtoAssembler(userApi, branchApi), paymentApi, userApi)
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
