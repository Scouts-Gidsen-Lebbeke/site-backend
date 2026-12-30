package be.sgl.backend.membership.application.usecase

import be.sgl.backend.membership.MembershipPaid
import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.membership.domain.entity.MembershipPeriodTestMother.membershipPeriod
import be.sgl.backend.membership.domain.entity.MembershipTestMother.membership
import be.sgl.backend.membership.domain.repository.MembershipPeriodRepository
import be.sgl.backend.membership.domain.repository.MembershipRepository
import be.sgl.backend.organization.domain.entity.BranchTestMother.branch
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.people.domain.entity.User
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.util.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationEventPublisher
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.time.Duration
import java.util.UUID

@IntegrationTest
class RequestRegistrationForNewMemberIntegrationTest {

    @Autowired
    private lateinit var eventPublisher: ApplicationEventPublisher
    @Autowired
    private lateinit var membershipRepository: MembershipRepository
    @Autowired
    private lateinit var membershipPeriodRepository: MembershipPeriodRepository
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var branchRepository: BranchRepository
    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate
    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private val cleanUps = mutableListOf<() -> Unit>()
    private val suffix = UUID.randomUUID().toString()

    @AfterEach
    fun cleanUp() {
        cleanUps.reversed().forEach { it() }
        cleanUps.clear()
    }

    private fun persistedUser(name: String, username: String? = null): User {
        val builder = user().id(null).name(name).firstName("Kid")
        val saved = userRepository.save((if (username == null) builder else builder.username(username)).build())
        cleanUps += { userRepository.delete(saved) }
        return saved
    }

    private fun persistedMembership(userId: Int): Membership {
        val branch = branchRepository.save(branch().id(null).build()).also { cleanUps += { branchRepository.delete(it) } }
        val period = membershipPeriodRepository.save(membershipPeriod().id(null).build())
            .also { cleanUps += { membershipPeriodRepository.deleteById(it.id!!) } }
        return membershipRepository.save(membership().id(null).paid().userId(userId).branchId(branch.id!!).period(period).build())
            .also { cleanUps += { membershipRepository.deleteById(it.id!!) } }
    }

    private fun incompletePublications(membershipId: Int) = jdbcTemplate.queryForObject(
        "select count(*) from event_publication where listener_id like ? and serialized_event like ? and completion_date is null",
        Int::class.java, "%RequestRegistrationForNewMember%", "%\"membershipId\":$membershipId,%"
    )!!

    private fun awaitListenerCompleted(membershipId: Int) {
        cleanUps += { jdbcTemplate.update("delete from event_publication where serialized_event like ?", "%\"membershipId\":$membershipId,%") }
        await().atMost(Duration.ofSeconds(15)).untilAsserted {
            assertThat(incompletePublications(membershipId)).isZero()
        }
    }

    @Test
    fun `should keep the claim and complete the listener when the registration request fails`() {
        // given
        val name = "Doe-$suffix"
        persistedUser("Blocker-$suffix", "$name.Kid")
        val newMember = persistedUser(name)
        val membership = persistedMembership(newMember.id!!)
        val event = MembershipPaid(membership.id!!, newMember.id!!, membership.branchId)

        // when
        transactionTemplate.executeWithoutResult { eventPublisher.publishEvent(event) }

        // then
        awaitListenerCompleted(membership.id!!)
        assertThat(membershipRepository.findById(membership.id!!).get().registrationRequested).isTrue()
        assertThat(userRepository.findById(newMember.id!!).get().username).isNull()
    }

    @Test
    fun `should accept the registration once when the event is delivered twice`() {
        // given
        val name = "Roe-$suffix"
        val newMember = persistedUser(name)
        val membership = persistedMembership(newMember.id!!)
        val event = MembershipPaid(membership.id!!, newMember.id!!, membership.branchId)

        // when
        transactionTemplate.executeWithoutResult { eventPublisher.publishEvent(event) }
        awaitListenerCompleted(membership.id!!)
        transactionTemplate.executeWithoutResult { eventPublisher.publishEvent(event) }

        // then
        awaitListenerCompleted(membership.id!!)
        assertThat(membershipRepository.findById(membership.id!!).get().registrationRequested).isTrue()
        assertThat(userRepository.findById(newMember.id!!).get().username).isEqualTo("$name.Kid")
    }
}
