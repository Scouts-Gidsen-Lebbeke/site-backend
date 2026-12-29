package be.sgl.backend.service.membership

import be.sgl.backend.entity.PaymentTestMother.membership
import be.sgl.backend.entity.membership.Membership
import be.sgl.backend.entity.registrable.activity.ActivityRegistration
import be.sgl.backend.payment.PaymentCanceled
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.people.domain.UserTestMother.user
import be.sgl.backend.repository.membership.MembershipRepository
import be.sgl.backend.shared.util.anyValue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class RemoveCanceledMembershipTest {

    @Mock
    lateinit var membershipRepository: MembershipRepository
    @Mock
    lateinit var userRepository: UserRepository
    @InjectMocks
    lateinit var testee: RemoveCanceledMembership

    @Test
    fun `should delete the membership and then the user when the user has no login`() {
        // given
        val membership = membership().user(user().build()).build()
        val order = inOrder(membershipRepository, userRepository)

        // when
        testee.execute(membership)

        // then
        order.verify(membershipRepository).delete(membership)
        order.verify(userRepository).delete(membership.user)
    }

    @Test
    fun `should keep the user when the user has a login`() {
        // given
        val membership = membership().user(user().username("username").build()).build()

        // when
        testee.execute(membership)

        // then
        then(membershipRepository).should().delete(membership)
        then(userRepository).shouldHaveNoInteractions()
    }

    @Test
    fun `should delete the membership when its payment is canceled`() {
        // given
        val membership = membership().id(3).user(user().username("username").build()).build()
        given(membershipRepository.findById(membership.id!!)).willReturn(Optional.of(membership))

        // when
        testee.on(PaymentCanceled(Membership.PAYMENT_OWNER, membership.id!!))

        // then
        then(membershipRepository).should().delete(membership)
    }

    @Test
    fun `should ignore events for other owner types`() {
        // given
        val event = PaymentCanceled(ActivityRegistration.PAYMENT_OWNER, 3)

        // when
        testee.on(event)

        // then
        then(membershipRepository).shouldHaveNoInteractions()
        then(userRepository).shouldHaveNoInteractions()
    }

    @Test
    fun `should do nothing when owner no longer exists`() {
        // given
        given(membershipRepository.findById(3)).willReturn(Optional.empty())

        // when
        testee.on(PaymentCanceled(Membership.PAYMENT_OWNER, 3))

        // then
        then(membershipRepository).should(never()).delete(anyValue())
        then(userRepository).shouldHaveNoInteractions()
    }
}
