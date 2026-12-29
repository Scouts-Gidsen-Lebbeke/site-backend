package be.sgl.backend.membership.application.usecase

import be.sgl.backend.membership.domain.entity.MembershipPeriod
import be.sgl.backend.membership.domain.entity.MembershipPeriodTestMother.membershipPeriod
import be.sgl.backend.membership.domain.entity.MembershipRestrictionTestMother.membershipRestriction
import be.sgl.backend.membership.domain.repository.MembershipRepository
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummary
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.Sex
import be.sgl.backend.shared.util.reducePrice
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
import java.time.LocalDate

@ExtendWith(MockitoExtension::class)
class ValidateAndCreateMembershipTest {

    @Mock
    lateinit var membershipRepository: MembershipRepository
    @Mock
    lateinit var branchApi: BranchApi
    @Mock
    lateinit var userApi: UserApi
    @InjectMocks
    lateinit var testee: ValidateAndCreateMembership

    private val periodStart = LocalDate.of(2025, 9, 1)
    private val periodEnd = LocalDate.of(2026, 8, 31)
    private val ageReferenceDate = LocalDate.of(2026, 12, 31)
    private val at = LocalDate.of(2025, 10, 15)
    private val birthdate = LocalDate.of(2016, 5, 1)
    private val branchId = 1

    private fun period() = membershipPeriod().start(periodStart).end(periodEnd)

    private fun givenBranchFor(user: UserSummary) {
        given(branchApi.findPossibleBranchId(user.sex, user.ageOn(ageReferenceDate) + user.ageDeviation)).willReturn(branchId)
    }

    private fun givenSibling(user: UserSummary, sibling: UserSummary) {
        given(userApi.siblingIdsOf(user.id)).willReturn(listOf(sibling.id))
        given(userApi.findSummaries(listOf(sibling.id))).willReturn(mapOf(sibling.id to sibling))
    }

    @Nested
    inner class BranchSelection {

        @Test
        fun `should link the membership to the possible branch for the user`() {
            // given
            val user = userSummary().birthdate(birthdate).sex(Sex.FEMALE).build()
            val period = period().build()
            given(branchApi.findPossibleBranchId(Sex.FEMALE, 10)).willReturn(branchId)

            // when
            val membership = testee.execute(period, user, at)

            // then
            assertThat(membership.userId).isEqualTo(user.id)
            assertThat(membership.period).isSameAs(period)
            assertThat(membership.branchId).isEqualTo(branchId)
        }

        @Test
        fun `should add the age deviation when determining the branch`() {
            // given
            val user = userSummary().birthdate(birthdate).sex(Sex.MALE).ageDeviation(-1).build()
            given(branchApi.findPossibleBranchId(Sex.MALE, 9)).willReturn(branchId)

            // when
            val membership = testee.execute(period().build(), user, at)

            // then
            assertThat(membership.branchId).isEqualTo(branchId)
        }

        @Test
        fun `should throw when no branch matches the age and sex of the user`() {
            // given
            val user = userSummary().birthdate(birthdate).build()
            given(branchApi.findPossibleBranchId(user.sex, 10)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.execute(period().build(), user, at) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("No active branch can be linked to a user of this age and sex!")
        }
    }

    @Nested
    inner class Limits {

        private val limit = 10

        @Test
        fun `should throw when the period limit is reached`() {
            // given
            val period = period().registrationLimit(limit).build()
            given(membershipRepository.countByPeriod(period)).willReturn(limit)

            // when / then
            assertThatThrownBy { testee.execute(period, userSummary().build(), at) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("This period already has its maximum number of members!")
            then(branchApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should create the membership when one spot is left in the period`() {
            // given
            val user = userSummary().birthdate(birthdate).build()
            val period = period().registrationLimit(limit).build()
            given(membershipRepository.countByPeriod(period)).willReturn(limit - 1)
            givenBranchFor(user)

            // when
            val membership = testee.execute(period, user, at)

            // then
            assertThat(membership.price).isEqualTo(period.price)
        }

        @Test
        fun `should throw when the branch limit is reached`() {
            // given
            val user = userSummary().birthdate(birthdate).build()
            val period = period().restrictions(membershipRestriction().branchId(branchId).registrationLimit(limit).build()).build()
            givenBranchFor(user)
            given(membershipRepository.countByPeriodAndBranchId(period, branchId)).willReturn(limit)

            // when / then
            assertThatThrownBy { testee.execute(period, user, at) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("No more free membership spots for this branch!")
        }

        @Test
        fun `should create the membership when one spot is left in the branch`() {
            // given
            val user = userSummary().birthdate(birthdate).build()
            val period = period().restrictions(membershipRestriction().branchId(branchId).registrationLimit(limit).build()).build()
            givenBranchFor(user)
            given(membershipRepository.countByPeriodAndBranchId(period, branchId)).willReturn(limit - 1)

            // when
            val membership = testee.execute(period, user, at)

            // then
            assertThat(membership.branchId).isEqualTo(branchId)
        }

        @Test
        fun `should throw when the branch limit is reached and a time branch restriction comes first`() {
            // given
            val user = userSummary().birthdate(birthdate).build()
            val timeBranchRestriction = membershipRestriction().branchId(branchId).alternativeStart(periodStart.plusDays(10)).alternativePrice(70.0).build()
            val limitRestriction = membershipRestriction().branchId(branchId).registrationLimit(limit).build()
            val period = period().restrictions(timeBranchRestriction, limitRestriction).build()
            givenBranchFor(user)
            given(membershipRepository.countByPeriodAndBranchId(period, branchId)).willReturn(limit)

            // when / then
            assertThatThrownBy { testee.execute(period, user, at) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("No more free membership spots for this branch!")
        }
    }

    @Nested
    inner class BasePrice {

        private val timePrice = 120.0
        private val branchPrice = 80.0
        private val branchTimePrice = 90.0

        private fun execute(period: MembershipPeriod): Double {
            val user = userSummary().birthdate(birthdate).build()
            givenBranchFor(user)
            return testee.execute(period, user, at).price
        }

        @Test
        fun `should use the period price when there are no restrictions`() {
            // given
            val period = period().price(100.0).build()

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(period.price)
        }

        @Test
        fun `should use the time restriction price when it started before the registration date`() {
            // given
            val period = period().restrictions(membershipRestriction().alternativeStart(at.minusDays(1)).alternativePrice(timePrice).build()).build()

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(timePrice)
        }

        @Test
        fun `should use the period price when the time restriction starts on the registration date`() {
            // given
            val period = period().restrictions(membershipRestriction().alternativeStart(at).alternativePrice(timePrice).build()).build()

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(period.price)
        }

        @Test
        fun `should use the period price when the time restriction starts after the registration date`() {
            // given
            val period = period().restrictions(membershipRestriction().alternativeStart(at.plusDays(1)).alternativePrice(timePrice).build()).build()

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(period.price)
        }

        @Test
        fun `should use the most recently started time restriction when several have started`() {
            // given
            val laterPrice = 150.0
            val period = period().restrictions(
                membershipRestriction().alternativeStart(at.minusDays(10)).alternativePrice(timePrice).build(),
                membershipRestriction().alternativeStart(at.minusDays(2)).alternativePrice(laterPrice).build(),
                membershipRestriction().alternativeStart(at.minusDays(5)).alternativePrice(130.0).build()
            ).build()

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(laterPrice)
        }

        @Test
        fun `should use the branch restriction price when the branch has one`() {
            // given
            val period = period().restrictions(membershipRestriction().branchId(branchId).alternativePrice(branchPrice).build()).build()

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(branchPrice)
        }

        @Test
        fun `should use the period price when the branch restriction has no price`() {
            // given
            val period = period().restrictions(membershipRestriction().branchId(branchId).registrationLimit(50).build()).build()
            given(membershipRepository.countByPeriodAndBranchId(period, branchId)).willReturn(0)

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(period.price)
        }

        @Test
        fun `should prefer the started branch time restriction over the branch restriction`() {
            // given
            val period = period().restrictions(
                membershipRestriction().branchId(branchId).alternativePrice(branchPrice).build(),
                membershipRestriction().branchId(branchId).alternativeStart(at.minusDays(1)).alternativePrice(branchTimePrice).build()
            ).build()

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(branchTimePrice)
        }

        @Test
        fun `should use the branch restriction price when the branch time restriction has not started`() {
            // given
            val period = period().restrictions(
                membershipRestriction().branchId(branchId).alternativePrice(branchPrice).build(),
                membershipRestriction().branchId(branchId).alternativeStart(at.plusDays(1)).alternativePrice(branchTimePrice).build()
            ).build()

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(branchPrice)
        }

        @Test
        fun `should ignore general time restrictions when the branch has its own restriction`() {
            // given
            val period = period().restrictions(
                membershipRestriction().alternativeStart(at.minusDays(1)).alternativePrice(timePrice).build(),
                membershipRestriction().branchId(branchId).alternativePrice(branchPrice).build()
            ).build()

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(branchPrice)
        }

        @Test
        fun `should ignore the time restriction of another branch when the branch has no restrictions`() {
            // given
            val otherBranchId = 2
            val period = period().restrictions(
                membershipRestriction().branchId(otherBranchId).alternativeStart(at.minusDays(1)).alternativePrice(branchTimePrice).build()
            ).build()

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(period.price)
        }

        @Test
        fun `should use the period price when the branch only has a time restriction that has not started`() {
            // given
            val period = period().restrictions(
                membershipRestriction().branchId(branchId).alternativeStart(at.plusDays(1)).alternativePrice(branchTimePrice).build()
            ).build()

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(period.price)
        }

        @Test
        fun `should use the general time restriction price when the branch restriction only has a limit`() {
            // given
            val period = period().restrictions(
                membershipRestriction().alternativeStart(at.minusDays(1)).alternativePrice(timePrice).build(),
                membershipRestriction().branchId(branchId).registrationLimit(50).build()
            ).build()
            given(membershipRepository.countByPeriodAndBranchId(period, branchId)).willReturn(0)

            // when
            val price = execute(period)

            // then
            assertThat(price).isEqualTo(timePrice)
        }
    }

    @Nested
    inner class Reductions {

        private val siblingReduction = 30.0

        @Test
        fun `should divide the price by the reduction factor when the user has a reduction`() {
            // given
            val user = userSummary().birthdate(birthdate).hasReduction().build()
            val period = period().price(100.0).reductionFactor(3.0).siblingReduction(siblingReduction).build()
            givenBranchFor(user)

            // when
            val membership = testee.execute(period, user, at)

            // then
            assertThat(membership.price).isEqualTo(period.price.reducePrice(period.reductionFactor)).isEqualTo(33.33)
            then(userApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should subtract the sibling reduction when a sibling already has a membership`() {
            // given
            val user = userSummary().birthdate(birthdate).build()
            val sibling = userSummary().id(2).build()
            val period = period().price(100.0).siblingReduction(siblingReduction).build()
            givenBranchFor(user)
            givenSibling(user, sibling)
            given(membershipRepository.existsByPeriodAndUserId(period, sibling.id)).willReturn(true)

            // when
            val membership = testee.execute(period, user, at)

            // then
            assertThat(membership.price).isEqualTo(period.price - period.siblingReduction)
        }

        @Test
        fun `should not go below zero when the sibling reduction exceeds the price`() {
            // given
            val user = userSummary().birthdate(birthdate).build()
            val sibling = userSummary().id(2).build()
            val period = period().price(20.0).siblingReduction(siblingReduction).build()
            givenBranchFor(user)
            givenSibling(user, sibling)
            given(membershipRepository.existsByPeriodAndUserId(period, sibling.id)).willReturn(true)

            // when
            val membership = testee.execute(period, user, at)

            // then
            assertThat(membership.price).isEqualTo(0.0)
        }

        @Test
        fun `should not apply the sibling reduction when the sibling has no membership`() {
            // given
            val user = userSummary().birthdate(birthdate).build()
            val sibling = userSummary().id(2).build()
            val period = period().siblingReduction(siblingReduction).build()
            givenBranchFor(user)
            givenSibling(user, sibling)
            given(membershipRepository.existsByPeriodAndUserId(period, sibling.id)).willReturn(false)

            // when
            val membership = testee.execute(period, user, at)

            // then
            assertThat(membership.price).isEqualTo(period.price)
        }

        @Test
        fun `should not apply the sibling reduction when the sibling has a reduction`() {
            // given
            val user = userSummary().birthdate(birthdate).build()
            val sibling = userSummary().id(2).hasReduction().build()
            val period = period().siblingReduction(siblingReduction).build()
            givenBranchFor(user)
            givenSibling(user, sibling)

            // when
            val membership = testee.execute(period, user, at)

            // then
            assertThat(membership.price).isEqualTo(period.price)
            then(membershipRepository).should(org.mockito.Mockito.never()).existsByPeriodAndUserId(period, sibling.id)
        }

        @Test
        fun `should apply the sibling reduction on the restriction price`() {
            // given
            val user = userSummary().birthdate(birthdate).build()
            val sibling = userSummary().id(2).build()
            val branchPrice = 80.0
            val period = period().siblingReduction(siblingReduction)
                .restrictions(membershipRestriction().branchId(branchId).alternativePrice(branchPrice).build()).build()
            givenBranchFor(user)
            givenSibling(user, sibling)
            given(membershipRepository.existsByPeriodAndUserId(period, sibling.id)).willReturn(true)

            // when
            val membership = testee.execute(period, user, at)

            // then
            assertThat(membership.price).isEqualTo(branchPrice - siblingReduction)
        }
    }
}
