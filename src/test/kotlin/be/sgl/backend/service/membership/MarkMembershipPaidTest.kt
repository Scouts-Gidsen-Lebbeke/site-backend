package be.sgl.backend.service.membership

import be.sgl.backend.access.AccessApi
import be.sgl.backend.entity.PaymentTestMother.membership
import be.sgl.backend.entity.membership.Membership
import be.sgl.backend.entity.registrable.activity.ActivityRegistration
import be.sgl.backend.organization.domain.RoleRepository
import be.sgl.backend.organization.domain.RoleTestMother.memberRole
import be.sgl.backend.payment.PaymentCompleted
import be.sgl.backend.people.application.UserDataProvider
import be.sgl.backend.people.domain.UserTestMother.user
import be.sgl.backend.repository.membership.MembershipRepository
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.eqValue
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Answers
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.BDDMockito.willAnswer
import org.mockito.BDDMockito.willThrow
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class MarkMembershipPaidTest {

    @Mock
    lateinit var membershipRepository: MembershipRepository
    @Mock
    lateinit var roleRepository: RoleRepository
    @Mock
    lateinit var accessApi: AccessApi
    @Mock
    lateinit var userDataProvider: UserDataProvider
    @Mock
    lateinit var mailService: MailService
    @Mock
    lateinit var alertLogger: AlertLogger
    @Mock(answer = Answers.RETURNS_SELF)
    lateinit var mailBuilder: MailService.MailBuilder
    @InjectMocks
    lateinit var testee: MarkMembershipPaid

    private val username = "username"

    @Nested
    inner class Execute {

        @Test
        fun `should mark the membership paid and save it when it is unpaid`() {
            // given
            val membership = membership().user(user().username(username).build()).paid(false).build()
            given(mailService.builder()).willReturn(mailBuilder)

            // when
            testee.execute(membership)

            // then
            assertThat(membership.paid).isTrue()
            then(membershipRepository).should().save(membership)
        }

        @Test
        fun `should do nothing when owner is already paid`() {
            // given
            val membership = membership().user(user().build()).paid().build()

            // when
            testee.execute(membership)

            // then
            then(membershipRepository).shouldHaveNoInteractions()
            then(accessApi).shouldHaveNoInteractions()
            then(userDataProvider).shouldHaveNoInteractions()
            then(mailService).shouldHaveNoInteractions()
        }

        @Test
        fun `should assign the synced role of the branch through the access api when there is one`() {
            // given
            val membership = membership().user(user().username(username).build()).build()
            val role = memberRole(membership.branch).build()
            given(roleRepository.getRoleToSyncByBranch(membership.branch)).willReturn(role)
            given(accessApi.assign(membership.user.id!!, role.id!!)).willReturn(true)
            given(mailService.builder()).willReturn(mailBuilder)

            // when
            testee.execute(membership)

            // then
            then(accessApi).should().assign(membership.user.id!!, role.id!!)
        }

        @Test
        fun `should still confirm the membership when the user already has the synced role`() {
            // given
            val membership = membership().user(user().username(username).build()).build()
            val role = memberRole(membership.branch).build()
            given(roleRepository.getRoleToSyncByBranch(membership.branch)).willReturn(role)
            given(accessApi.assign(membership.user.id!!, role.id!!)).willReturn(false)
            given(mailService.builder()).willReturn(mailBuilder)

            // when
            testee.execute(membership)

            // then
            assertThat(membership.paid).isTrue()
            then(mailBuilder).should().send()
        }

        @Test
        fun `should not start a role when the branch has no synced role`() {
            // given
            val membership = membership().user(user().username(username).build()).build()
            given(roleRepository.getRoleToSyncByBranch(membership.branch)).willReturn(null)
            given(mailService.builder()).willReturn(mailBuilder)

            // when
            testee.execute(membership)

            // then
            then(accessApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should send the confirmation mail when the user has a login`() {
            // given
            val membership = membership().user(user().username(username).build()).price(80.0).build()
            given(mailService.builder()).willReturn(mailBuilder)

            // when
            testee.execute(membership)

            // then
            val params = mapOf(
                "member" to membership.user.firstName,
                "price" to membership.price,
                "periodName" to membership.period.toString(),
                "branchName" to membership.branch.name
            )
            then(mailBuilder).should().to(membership.user.email)
            then(mailBuilder).should().subject("Bevestiging inschrijving")
            then(mailBuilder).should().template("membership-confirmation.html", params)
            then(mailBuilder).should().send()
            then(userDataProvider).should(never()).acceptRegistration(anyValue())
        }

        @Test
        fun `should accept the registration and send the new user mail when the user has no login`() {
            // given
            val membership = membership().user(user().build()).build()
            given(mailService.builder()).willReturn(mailBuilder)
            willAnswer { membership.user.username = username }.given(userDataProvider).acceptRegistration(membership.user)

            // when
            testee.execute(membership)

            // then
            then(userDataProvider).should().acceptRegistration(membership.user)
            then(mailBuilder).should().template(eqValue("membership-new-user-confirmation.html"), anyValue())
            then(mailBuilder).should().send()
        }

        @Test
        fun `should still confirm the membership and alert when the registration request fails`() {
            // given
            val membership = membership().user(user().build()).build()
            given(mailService.builder()).willReturn(mailBuilder)
            willThrow(IllegalStateException("groepsadmin down")).given(userDataProvider).acceptRegistration(membership.user)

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
            val membership = membership().user(user().build()).build()
            given(mailService.builder()).willReturn(mailBuilder)
            val order = inOrder(membershipRepository, userDataProvider, mailBuilder)

            // when
            testee.execute(membership)

            // then
            order.verify(membershipRepository).save(membership)
            order.verify(userDataProvider).acceptRegistration(membership.user)
            order.verify(mailBuilder).send()
        }
    }

    @Nested
    inner class OnPaymentCompleted {

        @Test
        fun `should mark the membership paid when its payment completes`() {
            // given
            val membership = membership().id(3).user(user().username(username).build()).paid(false).build()
            given(membershipRepository.findById(membership.id!!)).willReturn(Optional.of(membership))
            given(mailService.builder()).willReturn(mailBuilder)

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
