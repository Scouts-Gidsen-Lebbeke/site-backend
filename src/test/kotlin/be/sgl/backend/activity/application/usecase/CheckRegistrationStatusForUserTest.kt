package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.people.MedicalStatus
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.util.reducePrice
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDateTime

@ExtendWith(MockitoExtension::class)
class CheckRegistrationStatusForUserTest {

    @Mock
    lateinit var registrationRepository: ActivityRegistrationRepository
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var branchApi: BranchApi
    @Mock
    lateinit var getCurrentValidBranchesForUser: GetCurrentValidBranchesForUser
    @InjectMocks
    lateinit var testee: CheckRegistrationStatusForUser

    private val user = userSummary().username("member").build()
    private val branch = 1
    private val passiveBranch = 2

    @Nested
    inner class Eligibility {

        @Test
        fun `should return the current registration when the user is already registered`() {
            // given
            val activity = activity().build()
            val registration = activityRegistration().activity(activity).userId(user.id).build()
            given(registrationRepository.getByUserIdAndSubscribable(user.id, activity)).willReturn(registration)

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.currentRegistration).isSameAs(registration)
            then(getCurrentValidBranchesForUser).shouldHaveNoInteractions()
        }

        @Test
        fun `should report no active membership when the user has no valid branch`() {
            // given
            val activity = activity().build()
            given(getCurrentValidBranchesForUser.execute(user)).willReturn(emptyList())

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.activeMembership).isFalse()
            assertThat(status.openOptions).isEmpty()
        }

        @Test
        fun `should report no options when the activity has no restriction for the user's branches`() {
            // given
            val restriction = activityRestriction().branchId(passiveBranch).build()
            val activity = activity().restrictions(restriction).build()
            given(getCurrentValidBranchesForUser.execute(user)).willReturn(listOf(branch))

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.activeMembership).isTrue()
            assertThat(status.openOptions).isEmpty()
            assertThat(status.closedOptions).isEmpty()
        }

        @Test
        fun `should prioritize restrictions of non-passive branches when both apply`() {
            // given
            val activeRestriction = activityRestriction().id(1).branchId(branch).build()
            val passiveRestriction = activityRestriction().id(2).branchId(passiveBranch).build()
            val activity = activity().restrictions(activeRestriction, passiveRestriction).build()
            given(getCurrentValidBranchesForUser.execute(user)).willReturn(listOf(branch, passiveBranch))
            given(branchApi.findPassiveBranchIds()).willReturn(setOf(passiveBranch))

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.openOptions).containsExactly(activeRestriction)
        }

        @Test
        fun `should offer passive branch restrictions when no non-passive branch restriction applies`() {
            // given
            val passiveRestriction = activityRestriction().id(2).branchId(passiveBranch).build()
            val activity = activity().restrictions(passiveRestriction).build()
            given(getCurrentValidBranchesForUser.execute(user)).willReturn(listOf(branch, passiveBranch))
            given(branchApi.findPassiveBranchIds()).willReturn(setOf(passiveBranch))

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.openOptions).containsExactly(passiveRestriction)
        }
    }

    @Nested
    inner class Limits {

        @Test
        fun `should close all options when the global limit is reached`() {
            // given
            val restriction = activityRestriction().branchId(branch).build()
            val activity = activity().registrationLimit(10).restrictions(restriction).build()
            given(getCurrentValidBranchesForUser.execute(user)).willReturn(listOf(branch))
            given(branchApi.findPassiveBranchIds()).willReturn(setOf(passiveBranch))
            given(registrationRepository.countPaidRegistrationsByActivity(activity)).willReturn(activity.registrationLimit)

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.openOptions).isEmpty()
            assertThat(status.closedOptions).containsExactly(restriction)
        }

        @Test
        fun `should keep options open when the global limit is not reached yet`() {
            // given
            val restriction = activityRestriction().branchId(branch).build()
            val activity = activity().registrationLimit(10).restrictions(restriction).build()
            given(getCurrentValidBranchesForUser.execute(user)).willReturn(listOf(branch))
            given(branchApi.findPassiveBranchIds()).willReturn(setOf(passiveBranch))
            given(registrationRepository.countPaidRegistrationsByActivity(activity)).willReturn(activity.registrationLimit!! - 1)

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.openOptions).containsExactly(restriction)
        }

        @Test
        fun `should close only the options whose restriction limit is reached`() {
            // given
            val fullRestriction = activityRestriction().id(1).branchId(branch).name("weekend").alternativeLimit(5).build()
            val openRestriction = activityRestriction().id(2).branchId(branch).name("week").alternativeLimit(5).build()
            val activity = activity().restrictions(fullRestriction, openRestriction).build()
            given(getCurrentValidBranchesForUser.execute(user)).willReturn(listOf(branch))
            given(branchApi.findPassiveBranchIds()).willReturn(setOf(passiveBranch))
            given(registrationRepository.countByRestriction_Id(fullRestriction.id!!)).willReturn(fullRestriction.alternativeLimit)
            given(registrationRepository.countByRestriction_Id(openRestriction.id!!)).willReturn(openRestriction.alternativeLimit!! - 1)

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.openOptions).containsExactly(openRestriction)
            assertThat(status.closedOptions).containsExactly(fullRestriction)
        }

        @Test
        fun `should only report closed options when every restriction limit is reached`() {
            // given
            val fullRestriction = activityRestriction().branchId(branch).alternativeLimit(5).build()
            val activity = activity().restrictions(fullRestriction).build()
            given(getCurrentValidBranchesForUser.execute(user)).willReturn(listOf(branch))
            given(branchApi.findPassiveBranchIds()).willReturn(setOf(passiveBranch))
            given(registrationRepository.countByRestriction_Id(fullRestriction.id!!)).willReturn(fullRestriction.alternativeLimit)

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.openOptions).isEmpty()
            assertThat(status.closedOptions).containsExactly(fullRestriction)
            then(userApi).shouldHaveNoInteractions()
        }
    }

    @Nested
    inner class OpenOptions {

        @Test
        fun `should show reduced prices when the user is entitled to reduction`() {
            // given
            val reducedUser = userSummary().username("reduced").hasReduction().build()
            val restriction = activityRestriction().branchId(branch).alternativePrice(150.0).build()
            val activity = activity().reductionFactor(3.0).restrictions(restriction).build()
            given(getCurrentValidBranchesForUser.execute(reducedUser)).willReturn(listOf(branch))
            given(branchApi.findPassiveBranchIds()).willReturn(setOf(passiveBranch))

            // when
            val status = testee.execute(activity, reducedUser)

            // then
            assertThat(status.openOptions).singleElement()
                .extracting { it.alternativePrice }
                .isEqualTo(150.0.reducePrice(activity.reductionFactor))
        }

        @Test
        fun `should report medicals as not up to date when the user has no medical record`() {
            // given
            val restriction = activityRestriction().branchId(branch).build()
            val activity = activity().restrictions(restriction).build()
            given(getCurrentValidBranchesForUser.execute(user)).willReturn(listOf(branch))
            given(branchApi.findPassiveBranchIds()).willReturn(setOf(passiveBranch))
            given(userApi.findMedicalStatus(user.id)).willReturn(null)

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.medicsDate).isNull()
            assertThat(status.medicalsUpToDate).isFalse()
        }

        @Test
        fun `should report medicals as up to date when the medical record was modified within a year`() {
            // given
            val restriction = activityRestriction().branchId(branch).build()
            val activity = activity().restrictions(restriction).build()
            val record = MedicalStatus(LocalDateTime.now().minusMonths(6), true)
            given(getCurrentValidBranchesForUser.execute(user)).willReturn(listOf(branch))
            given(branchApi.findPassiveBranchIds()).willReturn(setOf(passiveBranch))
            given(userApi.findMedicalStatus(user.id)).willReturn(record)

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.medicsDate).isEqualTo(record.lastModifiedDate)
            assertThat(status.medicalsUpToDate).isTrue()
        }

        @Test
        fun `should report medicals as outdated when the medical record is older than a year`() {
            // given
            val restriction = activityRestriction().branchId(branch).build()
            val activity = activity().restrictions(restriction).build()
            val record = MedicalStatus(LocalDateTime.now().minusYears(2), false)
            given(getCurrentValidBranchesForUser.execute(user)).willReturn(listOf(branch))
            given(branchApi.findPassiveBranchIds()).willReturn(setOf(passiveBranch))
            given(userApi.findMedicalStatus(user.id)).willReturn(record)

            // when
            val status = testee.execute(activity, user)

            // then
            assertThat(status.medicsDate).isEqualTo(record.lastModifiedDate)
            assertThat(status.medicalsUpToDate).isFalse()
        }
    }
}
