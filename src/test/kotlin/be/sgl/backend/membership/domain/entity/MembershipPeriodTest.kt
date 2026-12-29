package be.sgl.backend.membership.domain.entity

import be.sgl.backend.membership.domain.entity.MembershipPeriodTestMother.membershipPeriod
import be.sgl.backend.membership.domain.entity.MembershipRestrictionTestMother.membershipRestriction
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate

class MembershipPeriodTest {

    @Test
    fun `should return the limit of the restriction for the branch`() {
        // given
        val limit = 20
        val testee = membershipPeriod().restrictions(membershipRestriction().branchId(BRANCH_ID).registrationLimit(limit).build()).build()

        // when
        val result = testee.getLimitForBranch(BRANCH_ID)

        // then
        assertThat(result).isEqualTo(limit)
    }

    @Test
    fun `should return no limit when the branch has no restriction`() {
        // given
        val testee = membershipPeriod().restrictions(membershipRestriction().branchId(OTHER_BRANCH_ID).registrationLimit(20).build()).build()

        // when
        val result = testee.getLimitForBranch(BRANCH_ID)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should return no limit when the period has no restrictions`() {
        // given
        val testee = membershipPeriod().build()

        // when
        val result = testee.getLimitForBranch(BRANCH_ID)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should return the branch limit when a time branch restriction for the same branch comes first`() {
        // given
        val limit = 20
        val timeBranchRestriction = membershipRestriction().branchId(BRANCH_ID).alternativeStart(LocalDate.of(2025, 10, 1)).alternativePrice(60.0).build()
        val branchRestriction = membershipRestriction().branchId(BRANCH_ID).registrationLimit(limit).build()
        val testee = membershipPeriod().restrictions(timeBranchRestriction, branchRestriction).build()

        // when
        val result = testee.getLimitForBranch(BRANCH_ID)

        // then
        assertThat(result).isEqualTo(limit)
    }

    @Test
    fun `should format the period with belgian dates`() {
        // given
        val testee = membershipPeriod().start(LocalDate.of(2025, 9, 1)).end(LocalDate.of(2026, 8, 31)).build()

        // when
        val result = testee.toString()

        // then
        assertThat(result).isEqualTo("01/09/2025 - 31/08/2026")
    }

    companion object {
        private const val BRANCH_ID = 1
        private const val OTHER_BRANCH_ID = 2
    }
}
