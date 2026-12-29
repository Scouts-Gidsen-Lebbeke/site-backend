package be.sgl.backend.membership.application

import be.sgl.backend.entity.registrable.activity.ActivityRegistration
import be.sgl.backend.membership.MembershipPaid
import be.sgl.backend.membership.domain.Membership
import be.sgl.backend.membership.domain.MembershipRepository
import be.sgl.backend.membership.domain.MembershipTestMother.membership
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.payment.PaymentCompleted
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummary
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.eqValue
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Answers
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.BDDMockito.willThrow
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.context.ApplicationEventPublisher
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class MarkMembershipPaidTest {

    @Mock
    lateinit var membershipRepository: MembershipRepository
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var branchApi: BranchApi
    @Mock
    lateinit var mailService: MailService
    @Mock
    lateinit var alertLogger: AlertLogger
    @Mock
    lateinit var eventPublisher: ApplicationEventPublisher
    @Mock(answer = Answers.RETURNS_SELF)
    lateinit var mailBuilder: MailService.MailBuilder
    @InjectMocks
    lateinit var testee: MarkMembershipPaid

    private val member = userSummary().id(4).username("username").firstName("Pieter").email("pieter@corp.com").build()
    private val newMember = userSummary().id(5).username(null).build()
    private val branch = BranchSummary(7, "Kapoenen", "kapoenen.png")

    private fun givenMailFor(membership: Membership, summary: UserSummary) {
        given(userApi.findSummary(membership.userId)).willReturn(summary)
        given(branchApi.findSummaries(listOf(membership.branchId))).willReturn(mapOf(branch.id to branch))
        given(mailService.builder()).willReturn(mailBuilder)
    }

    @Nested
    inner class Execute {

        @Test
        fun `should mark the membership paid and save it when it is unpaid`() {
            // given
            val membership = membership().userId(member.id).branchId(branch.id).paid(false).build()
            givenMailFor(membership, member)

            // when
            testee.execute(membership)

            // then
            assertThat(membership.paid).isTrue()
            then(membershipRepository).should().save(membership)
        }

        @Test
        fun `should publish membership paid when marking paid`() {
            // given
            val membership = membership().id(3).userId(member.id).branchId(branch.id).build()
            givenMailFor(membership, member)

            // when
            testee.execute(membership)

            // then
            then(eventPublisher).should().publishEvent(MembershipPaid(membership.id!!, member.id, branch.id))
        }

        @Test
        fun `should publish nothing when already paid`() {
            // given
            val membership = membership().paid().build()

            // when
            testee.execute(membership)

            // then
            then(eventPublisher).shouldHaveNoInteractions()
            then(membershipRepository).shouldHaveNoInteractions()
            then(userApi).shouldHaveNoInteractions()
            then(mailService).shouldHaveNoInteractions()
        }

        @Test
        fun `should send the confirmation mail when the user has a login`() {
            // given
            val membership = membership().userId(member.id).branchId(branch.id).price(80.0).build()
            givenMailFor(membership, member)

            // when
            testee.execute(membership)

            // then
            val params = mapOf(
                "member" to member.firstName,
                "price" to membership.price,
                "periodName" to membership.period.toString(),
                "branchName" to branch.name
            )
            then(mailBuilder).should().to(member.email)
            then(mailBuilder).should().subject("Bevestiging inschrijving")
            then(mailBuilder).should().template("membership-confirmation.html", params)
            then(mailBuilder).should().send()
            then(userApi).should(never()).acceptRegistration(anyInt())
        }

        @Test
        fun `should accept the registration and send the new user mail when the user has no login`() {
            // given
            val membership = membership().userId(newMember.id).branchId(branch.id).build()
            givenMailFor(membership, newMember)

            // when
            testee.execute(membership)

            // then
            then(userApi).should().acceptRegistration(newMember.id)
            then(mailBuilder).should().template(eqValue("membership-new-user-confirmation.html"), anyValue())
            then(mailBuilder).should().send()
        }

        @Test
        fun `should still confirm the membership and alert when the registration request fails`() {
            // given
            val membership = membership().userId(newMember.id).branchId(branch.id).build()
            givenMailFor(membership, newMember)
            willThrow(IllegalStateException("groepsadmin down")).given(userApi).acceptRegistration(newMember.id)

            // when
            testee.execute(membership)

            // then
            assertThat(membership.paid).isTrue()
            then(membershipRepository).should().save(membership)
            then(alertLogger).should().alert(eqValue(AlertCode.MEMBERSHIP_REGISTRATION_REQUEST_FAILED), anyValue<() -> String>())
            then(mailBuilder).should().send()
        }

        @Test
        fun `should accept the registration after saving and right before the mail when the user has no login`() {
            // given
            val membership = membership().userId(newMember.id).branchId(branch.id).build()
            givenMailFor(membership, newMember)
            val order = inOrder(membershipRepository, userApi, mailBuilder)

            // when
            testee.execute(membership)

            // then
            order.verify(membershipRepository).save(membership)
            order.verify(userApi).acceptRegistration(newMember.id)
            order.verify(mailBuilder).send()
        }

        @Test
        fun `should leave the branch name empty when the branch no longer exists`() {
            // given
            val membership = membership().userId(member.id).branchId(branch.id).build()
            given(userApi.findSummary(member.id)).willReturn(member)
            given(branchApi.findSummaries(listOf(branch.id))).willReturn(emptyMap())
            given(mailService.builder()).willReturn(mailBuilder)

            // when
            testee.execute(membership)

            // then
            then(mailBuilder).should().template("membership-confirmation.html", mapOf(
                "member" to member.firstName,
                "price" to membership.price,
                "periodName" to membership.period.toString(),
                "branchName" to null
            ))
        }

        @Test
        fun `should throw when the user of the membership does not exist`() {
            // given
            val membership = membership().id(3).userId(member.id).build()
            given(userApi.findSummary(member.id)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.execute(membership) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessage("User #${member.id} of membership #${membership.id} not found!")
            then(mailService).shouldHaveNoInteractions()
        }
    }

    @Nested
    inner class OnPaymentCompleted {

        @Test
        fun `should mark the membership paid when its payment completes`() {
            // given
            val membership = membership().id(3).userId(member.id).branchId(branch.id).paid(false).build()
            given(membershipRepository.findById(membership.id!!)).willReturn(Optional.of(membership))
            givenMailFor(membership, member)

            // when
            testee.on(PaymentCompleted(Membership.PAYMENT_OWNER, membership.id!!))

            // then
            assertThat(membership.paid).isTrue()
            then(membershipRepository).should().save(membership)
        }

        @Test
        fun `should ignore events for other owner types`() {
            // given
            val event = PaymentCompleted(ActivityRegistration.PAYMENT_OWNER, 3)

            // when
            testee.on(event)

            // then
            then(membershipRepository).shouldHaveNoInteractions()
        }

        @Test
        fun `should do nothing when owner no longer exists`() {
            // given
            given(membershipRepository.findById(3)).willReturn(Optional.empty())

            // when
            testee.on(PaymentCompleted(Membership.PAYMENT_OWNER, 3))

            // then
            then(membershipRepository).should(never()).save(anyValue())
            then(mailService).shouldHaveNoInteractions()
        }
    }
}
