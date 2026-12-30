package be.sgl.backend.membership

interface MembershipApi {
    fun findCurrentMembership(userId: Int): MembershipSummary?
    fun findCurrentMemberships(): List<MembershipSummary>
    fun hasCurrentPeriod(): Boolean
}
