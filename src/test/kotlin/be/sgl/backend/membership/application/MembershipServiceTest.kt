package be.sgl.backend.membership.application

import be.sgl.backend.membership.application.usecase.CreateCertificateForMembership
import be.sgl.backend.membership.application.usecase.ValidateAndCreateMembership
import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.membership.domain.entity.MembershipPeriodTestMother.membershipPeriod
import be.sgl.backend.membership.domain.entity.MembershipTestMother.membership
import be.sgl.backend.membership.domain.repository.MembershipPeriodRepository
import be.sgl.backend.membership.domain.repository.MembershipRepository
import be.sgl.backend.membership.web.dto.MembershipDTO
import be.sgl.backend.membership.web.dto.UserRegistrationDTOTestMother.userRegistration
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.payment.PaymentConfirmationDTO
import be.sgl.backend.people.NewUserRegistration
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserDTO
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.exception.BranchNotFoundException
import be.sgl.backend.shared.exception.MembershipNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argThatValue
import be.sgl.backend.shared.util.eqValue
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
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class MembershipServiceTest {

    @Mock
    lateinit var membershipRepository: MembershipRepository
    @Mock
    lateinit var membershipPeriodRepository: MembershipPeriodRepository
    @Mock
    lateinit var branchApi: BranchApi
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var alertLogger: AlertLogger
    @Mock
    lateinit var validateAndCreateMembership: ValidateAndCreateMembership
    @Mock
    lateinit var createCertificateForMembership: CreateCertificateForMembership
    @Mock
    lateinit var paymentApi: PaymentApi
    @Mock
    lateinit var userLevelProvider: UserLevelProvider
    @InjectMocks
    lateinit var testee: MembershipService

    private val username = "username"
    private val userId = 4
    private val checkoutUrl = "https://checkout/url"
    private val branch = BranchSummary(7, "Kapoenen", "kapoenen.png")
    private val userDto = UserDTO.of(user().id(userId).username(username).build(), RoleLevel.GUEST)

    private fun givenDtoLookups() {
        given(userApi.findUserDtos(setOf(userId))).willReturn(mapOf(userId to userDto))
        given(branchApi.findSummaries(setOf(branch.id))).willReturn(mapOf(branch.id to branch))
    }

    @Nested
    inner class Queries {

        @Test
        fun `should throw when listing the memberships of an unknown user`() {
            // given
            given(userApi.findIdByUsername(username)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.getAllMembershipsForUser(username) }
                .isInstanceOf(UserNotFoundException::class.java)
                .hasMessage("User $username not found")
        }

        @Test
        fun `should map all memberships of the user with their user and branch`() {
            // given
            val membership = membership().userId(userId).branchId(branch.id).build()
            given(userApi.findIdByUsername(username)).willReturn(userId)
            given(membershipRepository.getMembershipsByUserId(userId)).willReturn(mutableListOf(membership))
            givenDtoLookups()

            // when
            val result = testee.getAllMembershipsForUser(username)

            // then
            assertThat(result).usingRecursiveFieldByFieldElementComparator().containsExactly(MembershipDTO.of(membership, userDto, branch))
        }

        @Test
        fun `should look up users and branches once when mapping several memberships`() {
            // given
            val first = membership().id(1).userId(userId).branchId(branch.id).build()
            val second = membership().id(2).userId(userId).branchId(branch.id).build()
            given(membershipRepository.getCurrent()).willReturn(mutableListOf(first, second))
            givenDtoLookups()

            // when
            val result = testee.getCurrentMembershipsForBranch(null)

            // then
            assertThat(result).extracting<Int?> { it.id }.containsExactly(first.id, second.id)
            then(userApi).should().findUserDtos(setOf(userId))
            then(branchApi).should().findSummaries(setOf(branch.id))
        }

        @Test
        fun `should return no current membership when the user has none`() {
            // given
            given(userApi.findIdByUsername(username)).willReturn(userId)
            given(membershipRepository.getCurrentByUserId(userId)).willReturn(null)

            // when
            val result = testee.getCurrentMembershipForUser(username)

            // then
            assertThat(result).isNull()
        }

        @Test
        fun `should return the current membership when the user has one`() {
            // given
            val membership = membership().userId(userId).branchId(branch.id).paid().build()
            given(userApi.findIdByUsername(username)).willReturn(userId)
            given(membershipRepository.getCurrentByUserId(userId)).willReturn(membership)
            givenDtoLookups()

            // when
            val result = testee.getCurrentMembershipForUser(username)

            // then
            assertThat(result).usingRecursiveComparison().isEqualTo(MembershipDTO.of(membership, userDto, branch))
        }

        @Test
        fun `should throw when getting the current membership of an unknown user`() {
            // given
            given(userApi.findIdByUsername(username)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.getCurrentMembershipForUser(username) }
                .isInstanceOf(UserNotFoundException::class.java)
        }

        @Test
        fun `should return all current memberships when no branch is given`() {
            // given
            val membership = membership().userId(userId).branchId(branch.id).build()
            given(membershipRepository.getCurrent()).willReturn(mutableListOf(membership))
            givenDtoLookups()

            // when
            val result = testee.getCurrentMembershipsForBranch(null)

            // then
            assertThat(result).usingRecursiveFieldByFieldElementComparator().containsExactly(MembershipDTO.of(membership, userDto, branch))
        }

        @Test
        fun `should return no memberships without lookups when there are none`() {
            // given
            given(membershipRepository.getCurrent()).willReturn(mutableListOf())

            // when
            val result = testee.getCurrentMembershipsForBranch(null)

            // then
            assertThat(result).isEmpty()
            then(userApi).shouldHaveNoInteractions()
            then(branchApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should return the current memberships of the branch when a branch is given`() {
            // given
            val membership = membership().userId(userId).branchId(branch.id).build()
            given(branchApi.findSummaries(listOf(branch.id))).willReturn(mapOf(branch.id to branch))
            given(membershipRepository.getCurrentByBranchId(branch.id)).willReturn(mutableListOf(membership))
            givenDtoLookups()

            // when
            val result = testee.getCurrentMembershipsForBranch(branch.id)

            // then
            assertThat(result).usingRecursiveFieldByFieldElementComparator().containsExactly(MembershipDTO.of(membership, userDto, branch))
        }

        @Test
        fun `should throw when the branch does not exist`() {
            // given
            given(branchApi.findSummaries(listOf(branch.id))).willReturn(emptyMap())

            // when / then
            assertThatThrownBy { testee.getCurrentMembershipsForBranch(branch.id) }
                .isInstanceOf(BranchNotFoundException::class.java)
        }

        @Test
        fun `should return only the payment status when the confirmation token is known`() {
            // given
            val owner = membership().price(PRICE).paid().build()
            given(membershipRepository.findByConfirmationToken(owner.confirmationToken)).willReturn(owner)

            // when
            val result = testee.getConfirmation(owner.confirmationToken)

            // then
            assertThat(result).isEqualTo(PaymentConfirmationDTO(owner.getDescription(), owner.price, true))
        }

        @Test
        fun `should fail when the confirmation token is unknown`() {
            // given
            given(membershipRepository.findByConfirmationToken(UNKNOWN_TOKEN)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.getConfirmation(UNKNOWN_TOKEN) }
                .isInstanceOf(MembershipNotFoundException::class.java)
        }
    }

    @Nested
    inner class CreateMembershipForExistingUser {

        private val user = userSummary().id(userId).username(username).customerId("cst_1").build()

        @Test
        fun `should throw when the user does not exist`() {
            // given
            given(userApi.findIdByUsername(username)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.createMembershipForExistingUser(username) }
                .isInstanceOf(UserNotFoundException::class.java)
        }

        @Test
        fun `should throw when the user already has an active membership`() {
            // given
            given(userApi.findIdByUsername(username)).willReturn(userId)
            given(userApi.findSummary(userId)).willReturn(user)
            given(membershipRepository.getCurrentByUserId(userId)).willReturn(membership().userId(userId).build())

            // when / then
            assertThatThrownBy { testee.createMembershipForExistingUser(username) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("There is already an active membership for $username!")
            then(validateAndCreateMembership).shouldHaveNoInteractions()
        }

        @Test
        fun `should create a membership in the active period and return the checkout url`() {
            // given
            val period = membershipPeriod().build()
            val membership = membership().userId(userId).period(period).build()
            given(userApi.findIdByUsername(username)).willReturn(userId)
            given(userApi.findSummary(userId)).willReturn(user)
            given(membershipRepository.getCurrentByUserId(userId)).willReturn(null)
            given(membershipPeriodRepository.getActivePeriod()).willReturn(period)
            given(validateAndCreateMembership.execute(eqValue(period), eqValue(user), anyValue())).willReturn(membership)
            given(membershipRepository.save(membership)).willReturn(membership)
            val request = CheckoutRequest(Membership.PAYMENT_OWNER, membership.id!!, membership.price, membership.getDescription(),
                Customer(user.fullName, user.email, user.customerId), "memberships", period.id, membership.confirmationToken)
            given(paymentApi.startCheckout(request)).willReturn(checkoutUrl)

            // when
            val result = testee.createMembershipForExistingUser(username)

            // then
            assertThat(result).isEqualTo(checkoutUrl)
            then(membershipRepository).should().save(membership)
        }
    }

    @Nested
    inner class CreateMembershipForNewUser {

        private val registration = userRegistration().build()

        private fun givenExisting(username: String?) = userSummary().id(userId).username(username).build().also {
            given(userApi.findByNameAndBirthdate(registration.name!!, registration.firstName!!, registration.birthdate!!)).willReturn(it)
        }

        @Test
        fun `should throw when the registered user already has a login`() {
            // given
            givenExisting(username)

            // when / then
            assertThatThrownBy { testee.createMembershipForNewUser(registration) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("This user already exists, contact the organization to retrieve the login!")
            then(alertLogger).shouldHaveNoInteractions()
        }

        @Test
        fun `should raise an alert and throw when the existing user has no membership`() {
            // given
            givenExisting(null)
            given(membershipRepository.getCurrentPossiblyUnpaidByUserId(userId)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.createMembershipForNewUser(registration) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("This user already exists as an old unlinked account, contact the organization for help with creating the account!")
            then(alertLogger).should().alert(eqValue(AlertCode.NEW_USER_EXISTS_NO_MEMBERSHIP), anyValue<() -> String>())
        }

        @Test
        fun `should raise an alert and throw when the existing user has a paid membership`() {
            // given
            givenExisting(null)
            given(membershipRepository.getCurrentPossiblyUnpaidByUserId(userId)).willReturn(membership().userId(userId).paid().build())

            // when / then
            assertThatThrownBy { testee.createMembershipForNewUser(registration) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("This user already exists but was not yet linked to an account, check the e-mail you received upon registration to create an account!")
            then(alertLogger).should().alert(eqValue(AlertCode.NEW_USER_EXISTS_PAID_MEMBERSHIP), anyValue<() -> String>())
        }

        @Test
        fun `should return the existing checkout url when the previous registration is unpaid`() {
            // given
            givenExisting(null)
            val unpaid = membership().userId(userId).paid(false).build()
            given(membershipRepository.getCurrentPossiblyUnpaidByUserId(userId)).willReturn(unpaid)
            given(paymentApi.checkoutUrlOf(Membership.PAYMENT_OWNER, unpaid.id!!)).willReturn(checkoutUrl)

            // when
            val result = testee.createMembershipForNewUser(registration)

            // then
            assertThat(result).isEqualTo(checkoutUrl)
            then(userApi).should().findByNameAndBirthdate(registration.name!!, registration.firstName!!, registration.birthdate!!)
            then(userApi).shouldHaveNoMoreInteractions()
            then(validateAndCreateMembership).shouldHaveNoInteractions()
        }

        @Test
        fun `should register a new user with the registration data and create a membership`() {
            // given
            val registration = userRegistration().hasReduction().build()
            val newUser = userSummary().id(userId).hasReduction().build()
            val period = membershipPeriod().build()
            val membership = membership().userId(userId).period(period).build()
            val expectedRegistration = NewUserRegistration(registration.name!!, registration.firstName!!, registration.email!!,
                registration.birthdate!!, registration.mobile!!, registration.sex!!, true, registration.address!!)
            given(userApi.findByNameAndBirthdate(registration.name!!, registration.firstName!!, registration.birthdate!!)).willReturn(null)
            given(userApi.register(expectedRegistration)).willReturn(userId)
            given(userApi.findSummary(userId)).willReturn(newUser)
            given(membershipPeriodRepository.getActivePeriod()).willReturn(period)
            given(validateAndCreateMembership.execute(eqValue(period), eqValue(newUser), anyValue())).willReturn(membership)
            given(membershipRepository.save(membership)).willReturn(membership)
            given(paymentApi.startCheckout(argThatValue { it.ownerId == membership.id && it.domain == "memberships" && it.payableId == period.id && it.confirmationToken == membership.confirmationToken }))
                .willReturn(checkoutUrl)

            // when
            val result = testee.createMembershipForNewUser(registration)

            // then
            assertThat(result).isEqualTo(checkoutUrl)
            then(userApi).should().register(expectedRegistration)
        }
    }

    @Nested
    inner class Certificate {

        @Test
        fun `should throw when the membership does not exist`() {
            // given
            given(membershipRepository.findById(1)).willReturn(Optional.empty())

            // when / then
            assertThatThrownBy { testee.getCertificateForMembership(1, username) }
                .isInstanceOf(MembershipNotFoundException::class.java)
            then(createCertificateForMembership).shouldHaveNoInteractions()
        }

        @Test
        fun `should create the certificate when the membership exists`() {
            // given
            val membership = membership().userId(userId).paid(true).build()
            given(userApi.findIdByUsername(username)).willReturn(userId)
            val certificate = byteArrayOf(1, 2, 3)
            given(membershipRepository.findById(1)).willReturn(Optional.of(membership))
            given(createCertificateForMembership.execute(membership)).willReturn(certificate)

            // when
            val result = testee.getCertificateForMembership(1, username)

            // then
            assertThat(result).isEqualTo(certificate)
        }
    }

    @Nested
    inner class CertificateOfAnotherUser {

        private val membership = membership().userId(userId).paid(true).build()

        private fun givenAnotherUser(level: RoleLevel?) {
            given(membershipRepository.findById(1)).willReturn(Optional.of(membership))
            given(userApi.findIdByUsername(OTHER)).willReturn(userId + 1)
            given(userLevelProvider.levelOf(OTHER)).willReturn(level)
        }

        @Test
        fun `should create the certificate when staff asks for it`() {
            // given
            val certificate = byteArrayOf(1, 2, 3)
            givenAnotherUser(RoleLevel.STAFF)
            given(createCertificateForMembership.execute(membership)).willReturn(certificate)

            // when
            val result = testee.getCertificateForMembership(1, OTHER)

            // then
            assertThat(result).isEqualTo(certificate)
        }

        @Test
        fun `should hide the certificate when the user has no level`() {
            // given
            givenAnotherUser(null)

            // when / then
            assertThatThrownBy { testee.getCertificateForMembership(1, OTHER) }
                .isInstanceOf(MembershipNotFoundException::class.java)
            then(createCertificateForMembership).shouldHaveNoInteractions()
        }
    }

    companion object {
        private const val OTHER = "other"
        private const val PRICE = 42.0
        private const val UNKNOWN_TOKEN = "unknown-token"
    }
}
