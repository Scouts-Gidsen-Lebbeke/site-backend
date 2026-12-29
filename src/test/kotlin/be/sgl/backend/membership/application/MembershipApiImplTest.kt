package be.sgl.backend.membership.application

import be.sgl.backend.membership.MembershipSummary
import be.sgl.backend.membership.domain.MembershipRepository
import be.sgl.backend.membership.domain.MembershipTestMother.membership
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class MembershipApiImplTest {

    @Mock
    lateinit var membershipRepository: MembershipRepository
    @InjectMocks
    lateinit var testee: MembershipApiImpl

    private val userId = 4

    @Test
    fun `should return current paid membership of user`() {
        // given
        val membership = membership().id(3).userId(userId).branchId(2).paid().build()
        given(membershipRepository.getCurrentByUserId(userId)).willReturn(membership)

        // when
        val result = testee.findCurrentMembership(userId)

        // then
        assertThat(result).isEqualTo(MembershipSummary(membership.id!!, userId, membership.branchId, membership.period.id!!))
    }

    @Test
    fun `should return null when user has no current paid membership`() {
        // given
        given(membershipRepository.getCurrentByUserId(userId)).willReturn(null)

        // when
        val result = testee.findCurrentMembership(userId)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should return all current paid memberships`() {
        // given
        val first = membership().id(3).userId(userId).branchId(2).paid().build()
        val second = membership().id(5).userId(6).branchId(7).paid().build()
        given(membershipRepository.getCurrent()).willReturn(mutableListOf(first, second))

        // when
        val result = testee.findCurrentMemberships()

        // then
        assertThat(result).containsExactly(
            MembershipSummary(first.id!!, first.userId, first.branchId, first.period.id!!),
            MembershipSummary(second.id!!, second.userId, second.branchId, second.period.id!!)
        )
    }
}
