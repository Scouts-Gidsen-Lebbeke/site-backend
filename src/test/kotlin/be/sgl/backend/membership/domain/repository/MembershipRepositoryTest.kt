package be.sgl.backend.membership.domain.repository

import be.sgl.backend.membership.domain.entity.MembershipPeriodTestMother.membershipPeriod
import be.sgl.backend.membership.domain.entity.MembershipTestMother
import be.sgl.backend.membership.domain.entity.MembershipTestMother.membership
import be.sgl.backend.organization.domain.entity.BranchTestMother.branch
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.util.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDate
import java.util.UUID

@IntegrationTest
class MembershipRepositoryTest {

    @Autowired
    private lateinit var testee: MembershipRepository
    @Autowired
    private lateinit var periodRepository: MembershipPeriodRepository
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var branchRepository: BranchRepository
    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    private val cleanUps = mutableListOf<() -> Unit>()
    private val suffix = UUID.randomUUID().toString()

    @AfterEach
    fun cleanUp() {
        cleanUps.reversed().forEach { it() }
        cleanUps.clear()
    }

    private fun persistedUser() = userRepository.save(user().id(null).username("member-$suffix-${cleanUps.size}").build())
        .also { cleanUps += { userRepository.delete(it) } }

    private fun persistedBranch() = branchRepository.save(branch().id(null).build())
        .also { cleanUps += { branchRepository.delete(it) } }

    private fun persistedPeriod(start: LocalDate, end: LocalDate) =
        periodRepository.save(membershipPeriod().id(null).start(start).end(end).build())
            .also { cleanUps += { periodRepository.deleteById(it.id!!) } }

    private fun currentPeriod() = persistedPeriod(LocalDate.now().minusDays(1), LocalDate.now().plusDays(1))

    private fun pastPeriod() = persistedPeriod(LocalDate.now().minusYears(2), LocalDate.now().minusYears(1))

    private fun persisted(builder: MembershipTestMother.MembershipBuilder) =
        testee.save(builder.id(null).build()).also { cleanUps += { testee.deleteById(it.id!!) } }

    @Test
    fun `should claim registration request only once`() {
        // given
        val saved = persisted(membership().userId(persistedUser().id!!).branchId(persistedBranch().id!!).period(currentPeriod()))

        // when
        val versionBefore = testee.findById(saved.id!!).get().version
        val first = transactionTemplate.execute { testee.claimRegistrationRequest(saved.id!!) }
        val second = transactionTemplate.execute { testee.claimRegistrationRequest(saved.id!!) }

        // then
        assertThat(first).isEqualTo(1)
        assertThat(second).isZero()
        assertThat(testee.findById(saved.id!!).get().registrationRequested).isTrue()
        assertThat(testee.findById(saved.id!!).get().version).isEqualTo(versionBefore + 1)
    }

    @Test
    fun `should not claim when membership was backfilled as requested`() {
        // given
        val saved = persisted(membership().paid().registrationRequested().userId(persistedUser().id!!).branchId(persistedBranch().id!!).period(currentPeriod()))

        // when
        val claimed = transactionTemplate.execute { testee.claimRegistrationRequest(saved.id!!) }

        // then
        assertThat(claimed).isZero()
    }

    @Test
    fun `should find the paid membership of the user in the current period`() {
        // given
        val user = persistedUser()
        val branch = persistedBranch()
        val saved = persisted(membership().paid().userId(user.id!!).branchId(branch.id!!).period(currentPeriod()))
        persisted(membership().paid().userId(user.id!!).branchId(branch.id!!).period(pastPeriod()))

        // when
        val result = testee.getCurrentByUserId(user.id!!)

        // then
        assertThat(result?.id).isEqualTo(saved.id)
    }

    @Test
    fun `should not find an unpaid membership as the current membership of the user`() {
        // given
        val user = persistedUser()
        persisted(membership().userId(user.id!!).branchId(persistedBranch().id!!).period(currentPeriod()))

        // when
        val result = testee.getCurrentByUserId(user.id!!)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should not find a paid membership of a past period as the current membership of the user`() {
        // given
        val user = persistedUser()
        persisted(membership().paid().userId(user.id!!).branchId(persistedBranch().id!!).period(pastPeriod()))

        // when
        val result = testee.getCurrentByUserId(user.id!!)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should find only paid current memberships of the branch`() {
        // given
        val branch = persistedBranch()
        val otherBranch = persistedBranch()
        val period = currentPeriod()
        val paid = persisted(membership().paid().userId(persistedUser().id!!).branchId(branch.id!!).period(period))
        persisted(membership().userId(persistedUser().id!!).branchId(branch.id!!).period(period))
        persisted(membership().paid().userId(persistedUser().id!!).branchId(otherBranch.id!!).period(period))
        persisted(membership().paid().userId(persistedUser().id!!).branchId(branch.id!!).period(pastPeriod()))

        // when
        val result = testee.getCurrentByBranchId(branch.id!!)

        // then
        assertThat(result).extracting<Int?> { it.id }.containsExactly(paid.id)
    }

    @Test
    fun `should tell whether the user has a membership in the period`() {
        // given
        val user = persistedUser()
        val period = currentPeriod()
        val otherPeriod = pastPeriod()
        persisted(membership().userId(user.id!!).branchId(persistedBranch().id!!).period(period))

        // when
        val inPeriod = testee.existsByPeriodAndUserId(period, user.id!!)
        val inOtherPeriod = testee.existsByPeriodAndUserId(otherPeriod, user.id!!)

        // then
        assertThat(inPeriod).isTrue()
        assertThat(inOtherPeriod).isFalse()
    }
}
