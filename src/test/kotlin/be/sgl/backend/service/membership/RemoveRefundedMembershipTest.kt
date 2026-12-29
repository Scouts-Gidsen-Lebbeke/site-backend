package be.sgl.backend.service.membership

import be.sgl.backend.entity.PaymentTestMother.membership
import be.sgl.backend.entity.membership.Membership
import be.sgl.backend.entity.registrable.activity.ActivityRegistration
import be.sgl.backend.payment.PaymentRefunded
import be.sgl.backend.people.domain.UserTestMother.user
import be.sgl.backend.repository.membership.MembershipRepository
import be.sgl.backend.shared.util.anyValue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class RemoveRefundedMembershipTest {

    @Mock
    lateinit var membershipRepository: MembershipRepository
    @InjectMocks
    lateinit var testee: RemoveRefundedMembership

    private val refundedAmount = 44.0

    @Test
    fun `should delete the membership when it is executed`() {
        // given
        val membership = membership().user(user().build()).build()

        // when
        testee.execute(membership)

        // then
        then(membershipRepository).should().delete(membership)
        then(membershipRepository).shouldHaveNoMoreInteractions()
    }

    @Test
    fun `should delete the membership when its payment is refunded`() {
        // given
        val membership = membership().id(3).build()
        given(membershipRepository.findById(membership.id!!)).willReturn(Optional.of(membership))

        // when
        testee.on(PaymentRefunded(Membership.PAYMENT_OWNER, membership.id!!, refundedAmount))

        // then
        then(membershipRepository).should().delete(membership)
    }

    @Test
    fun `should ignore events for other owner types`() {
        // given
        val event = PaymentRefunded(ActivityRegistration.PAYMENT_OWNER, 3, refundedAmount)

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
        testee.on(PaymentRefunded(Membership.PAYMENT_OWNER, 3, refundedAmount))

        // then
        then(membershipRepository).should(never()).delete(anyValue())
    }
}
