package be.sgl.backend.payment.web

import be.sgl.backend.entity.PayableTestMother.activity
import be.sgl.backend.entity.PaymentTestMother.activityRegistration
import be.sgl.backend.membership.domain.MembershipTestMother.membership
import be.sgl.backend.membership.domain.Membership
import be.sgl.backend.membership.domain.MembershipPeriodTestMother.membershipPeriod
import be.sgl.backend.entity.registrable.activity.ActivityRegistration
import be.sgl.backend.entity.registrable.activity.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.entity.registrable.event.EventRegistration
import be.sgl.backend.access.domain.UserRoleRepository
import be.sgl.backend.organization.domain.Branch
import be.sgl.backend.organization.domain.BranchRepository
import be.sgl.backend.organization.domain.BranchTestMother.branch
import be.sgl.backend.organization.domain.OrganizationRepository
import be.sgl.backend.organization.domain.OrganizationTestMother.organization
import be.sgl.backend.organization.domain.OrganizationType
import be.sgl.backend.organization.domain.RoleRepository
import be.sgl.backend.organization.domain.RoleTestMother.memberRole
import be.sgl.backend.payment.domain.Payment
import be.sgl.backend.payment.domain.PaymentRepository
import be.sgl.backend.payment.domain.PaymentStatus
import be.sgl.backend.payment.domain.PaymentTestMother.payment
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.people.domain.UserTestMother.user
import be.sgl.backend.repository.activity.ActivityRegistrationRepository
import be.sgl.backend.repository.activity.ActivityRepository
import be.sgl.backend.repository.activity.ActivityRestrictionRepository
import be.sgl.backend.membership.domain.MembershipPeriodRepository
import be.sgl.backend.membership.domain.MembershipRepository
import be.sgl.backend.shared.address.AddressRepository
import be.sgl.backend.shared.address.AddressTestMother.address
import be.sgl.backend.shared.util.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Duration
import java.util.UUID

@IntegrationTest
class PaymentWebhookControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var paymentRepository: PaymentRepository
    @Autowired
    private lateinit var branchRepository: BranchRepository
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var activityRepository: ActivityRepository
    @Autowired
    private lateinit var restrictionRepository: ActivityRestrictionRepository
    @Autowired
    private lateinit var activityRegistrationRepository: ActivityRegistrationRepository
    @Autowired
    private lateinit var membershipPeriodRepository: MembershipPeriodRepository
    @Autowired
    private lateinit var membershipRepository: MembershipRepository
    @Autowired
    private lateinit var addressRepository: AddressRepository
    @Autowired
    private lateinit var organizationRepository: OrganizationRepository
    @Autowired
    private lateinit var roleRepository: RoleRepository
    @Autowired
    private lateinit var userRoleRepository: UserRoleRepository
    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private val cleanUps = mutableListOf<() -> Unit>()

    @BeforeEach
    fun persistOwnerOrganization() {
        if (organizationRepository.getByType(OrganizationType.OWNER) != null) return
        val address = addressRepository.save(address().build())
            .also { cleanUps += { addressRepository.delete(it) } }
        val owner = organizationRepository.save(organization().id(null).owner().address(address).build())
            .also { cleanUps += { organizationRepository.deleteById(it.id!!) } }
        // TODO: save the email through the organization once contact_method.id is auto_increment in the schema
        jdbcTemplate.update(
            "insert into contact_method (id, version, type, value, organization_id) " +
                "select coalesce(max(id), 0) + 1, 0, 'EMAIL', ?, ? from contact_method",
            "info@corp.com", owner.id
        )
    }

    @AfterEach
    fun cleanUp() {
        cleanUps.reversed().forEach { it() }
        cleanUps.clear()
    }

    private fun persistedUser() = userRepository.save(user().id(null).username("payer-${UUID.randomUUID()}").build())
        .also { cleanUps += { userRepository.delete(it) } }

    private fun persistedBranch() = branchRepository.save(branch().id(null).build())
        .also { cleanUps += { branchRepository.delete(it) } }

    private fun persistedOpenPayment(ownerType: String, ownerId: Int = Int.MAX_VALUE): Payment {
        val providerPaymentId = "PAID-${UUID.randomUUID()}"
        return paymentRepository.save(payment().ownerType(ownerType).ownerId(ownerId).providerPaymentId(providerPaymentId).build())
            .also { cleanUps += { paymentRepository.deleteById(it.id!!) } }
    }

    private fun persistedActivityRegistration(): ActivityRegistration {
        val user = persistedUser()
        val branch = persistedBranch()
        val activity = activityRepository.save(activity().id(null).sendConfirmation(false).build())
            .also { cleanUps += { activityRepository.deleteById(it.id!!) } }
        val restriction = restrictionRepository.save(activityRestriction().id(null).activity(activity).branch(branch).build())
            .also { cleanUps += { restrictionRepository.deleteById(it.id!!) } }
        return activityRegistrationRepository.save(activityRegistration().id(null).paid(false).price(12.5)
            .activity(activity).restriction(restriction).user(user).build())
            .also { cleanUps += { activityRegistrationRepository.deleteById(it.id!!) } }
    }

    private fun persistedMembership(branch: Branch = persistedBranch()): Membership {
        val user = persistedUser()
        val period = membershipPeriodRepository.save(membershipPeriod().id(null).build())
            .also { cleanUps += { membershipPeriodRepository.deleteById(it.id!!) } }
        return membershipRepository.save(membership().id(null).paid(false).price(45.0).userId(user.id!!).branchId(branch.id!!).period(period).build())
            .also { cleanUps += { membershipRepository.deleteById(it.id!!) } }
    }

    @Test
    fun `should mark activity registration paid when legacy activities path reports paid`() {
        // given
        val registration = persistedActivityRegistration()
        val payment = persistedOpenPayment(ActivityRegistration.PAYMENT_OWNER, registration.id!!)

        // when
        val result = mockMvc.perform(post("/activities/updatePayment").contentType(APPLICATION_FORM_URLENCODED).param("id", payment.providerPaymentId!!))

        // then
        result.andExpect(status().isOk).andExpect(content().string(""))
        await().atMost(Duration.ofSeconds(10)).untilAsserted {
            assertThat(activityRegistrationRepository.findById(registration.id!!).get().paid).isTrue()
        }
    }

    @Test
    fun `should mark membership paid when payments path reports paid`() {
        // given
        val membership = persistedMembership()
        val payment = persistedOpenPayment(Membership.PAYMENT_OWNER, membership.id!!)

        // when
        val result = mockMvc.perform(post("/payments/updatePayment").contentType(APPLICATION_FORM_URLENCODED).param("id", payment.providerPaymentId!!))

        // then
        result.andExpect(status().isOk)
        assertThat(paymentRepository.findById(payment.id!!).get().status).isEqualTo(PaymentStatus.PAID)
        await().atMost(Duration.ofSeconds(10)).untilAsserted {
            assertThat(membershipRepository.findById(membership.id!!).get().paid).isTrue()
        }
    }

    @Test
    fun `should assign member role when membership payment completes`() {
        // given
        val branch = persistedBranch()
        val role = roleRepository.save(memberRole(branch).id(null).build())
            .also { cleanUps += { roleRepository.deleteById(it.id!!) } }
        val membership = persistedMembership(branch)
        cleanUps += { userRoleRepository.deleteAll(userRoleRepository.findByRoleId(role.id!!)) }
        val payment = persistedOpenPayment(Membership.PAYMENT_OWNER, membership.id!!)

        // when
        val result = mockMvc.perform(post("/payments/updatePayment").contentType(APPLICATION_FORM_URLENCODED).param("id", payment.providerPaymentId!!))

        // then
        result.andExpect(status().isOk)
        await().atMost(Duration.ofSeconds(10)).untilAsserted {
            assertThat(userRoleRepository.findByUserId(membership.userId)).extracting<Int> { it.roleId }.containsExactly(role.id)
        }
    }

    @Test
    fun `should return 200 and change no payment when provider id is unknown`() {
        // given
        val existing = persistedOpenPayment(EventRegistration.PAYMENT_OWNER)
        val unknownProviderPaymentId = "PAID-${UUID.randomUUID()}"

        // when
        val result = mockMvc.perform(post("/events/updatePayment").contentType(APPLICATION_FORM_URLENCODED).param("id", unknownProviderPaymentId))

        // then
        result.andExpect(status().isOk)
        assertThat(paymentRepository.findById(existing.id!!).get().status).isEqualTo(PaymentStatus.OPEN)
    }
}
