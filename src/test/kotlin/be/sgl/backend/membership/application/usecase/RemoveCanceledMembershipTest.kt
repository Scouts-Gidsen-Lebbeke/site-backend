package be.sgl.backend.membership.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.membership.domain.entity.MembershipTestMother.membership
import be.sgl.backend.membership.domain.repository.MembershipRepository
import be.sgl.backend.payment.PaymentCanceled
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.util.anyValue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.anyInt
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
    lateinit var userApi: UserApi
    @InjectMocks
    lateinit var testee: RemoveCanceledMembership

    @Test
    fun `should delete the membership and then the user when the user has no login`() {
        // given
        val member = userSummary().id(4).username(null).build()
        val membership = membership().userId(member.id).build()
        given(userApi.findSummary(member.id)).willReturn(member)
        val order = inOrder(membershipRepository, userApi)

        // when
        testee.execute(membership)

        // then
        order.verify(membershipRepository).delete(membership)
        order.verify(userApi).deleteUnregistered(member.id)
    }

    @Test
    fun `should keep the user when the user has a login`() {
        // given
        val member = userSummary().id(4).username("username").build()
        val membership = membership().userId(member.id).build()
        given(userApi.findSummary(member.id)).willReturn(member)

        // when
        testee.execute(membership)

        // then
        then(membershipRepository).should().delete(membership)
        then(userApi).should(never()).deleteUnregistered(anyInt())
    }

    @Test
    fun `should delete the membership when its payment is canceled`() {
        // given
        val member = userSummary().id(4).username("username").build()
        val membership = membership().id(3).userId(member.id).build()
        given(membershipRepository.findById(membership.id!!)).willReturn(Optional.of(membership))
        given(userApi.findSummary(member.id)).willReturn(member)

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
        then(userApi).shouldHaveNoInteractions()
    }

    @Test
    fun `should do nothing when owner no longer exists`() {
        // given
        given(membershipRepository.findById(3)).willReturn(Optional.empty())

        // when
        testee.on(PaymentCanceled(Membership.PAYMENT_OWNER, 3))

        // then
        then(membershipRepository).should(never()).delete(anyValue())
        then(userApi).shouldHaveNoInteractions()
    }

    @Test
    fun `should only delete the membership when its user no longer exists`() {
        // given
        val membership = membership().userId(4).build()
        given(userApi.findSummary(membership.userId)).willReturn(null)

        // when
        testee.execute(membership)

        // then
        then(membershipRepository).should().delete(membership)
        then(userApi).should(never()).deleteUnregistered(anyInt())
    }
}
