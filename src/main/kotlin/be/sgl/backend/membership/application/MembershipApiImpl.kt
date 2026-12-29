package be.sgl.backend.membership.application

import be.sgl.backend.membership.MembershipApi
import be.sgl.backend.membership.MembershipSummary
import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.membership.domain.repository.MembershipPeriodRepository
import be.sgl.backend.membership.domain.repository.MembershipRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Component
class MembershipApiImpl(
    private val membershipRepository: MembershipRepository,
    private val membershipPeriodRepository: MembershipPeriodRepository
) : MembershipApi {

    @Transactional(readOnly = true)
    override fun findCurrentMembership(userId: Int): MembershipSummary? {
        return membershipRepository.getCurrentByUserId(userId)?.let(::toSummary)
    }

    @Transactional(readOnly = true)
    override fun findCurrentMemberships(): List<MembershipSummary> {
        return membershipRepository.getCurrent().map(::toSummary)
    }

    @Transactional(readOnly = true)
    override fun hasCurrentPeriod(): Boolean {
        return membershipPeriodRepository.findActivePeriod() != null
    }

    private fun toSummary(membership: Membership): MembershipSummary {
        return MembershipSummary(membership.id!!, membership.userId, membership.branchId, membership.period.id!!)
    }
}
