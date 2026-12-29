package be.sgl.backend.membership.domain.repository

import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.membership.domain.entity.MembershipPeriod
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Repository
interface MembershipRepository : JpaRepository<Membership, Int> {
    @Query(value = "from Membership where userId = :userId and now() between period.start and period.end")
    fun getCurrentPossiblyUnpaidByUserId(userId: Int): Membership?
    @Query(value = "from Membership where paid and userId = :userId and now() between period.start and period.end")
    fun getCurrentByUserId(userId: Int): Membership?
    @Query(value = "from Membership where paid and now() between period.start and period.end")
    fun getCurrent(): MutableList<Membership>
    @Query(value = "from Membership where paid and branchId = :branchId and now() between period.start and period.end")
    fun getCurrentByBranchId(branchId: Int): MutableList<Membership>
    @Query(value = "select count(*) from Membership where paid and period = :period and branchId = :branchId")
    fun countByPeriodAndBranchId(period: MembershipPeriod, branchId: Int): Int
    @Query(value = "select count(*) from Membership where paid and period = :period")
    fun countByPeriod(period: MembershipPeriod): Int
    @Query(value = "from Membership where paid and userId = :userId")
    fun getMembershipsByUserId(userId: Int): MutableList<Membership>
    @Query("from Membership where period = :period and paid")
    fun getByPeriod(period: MembershipPeriod): List<Membership>
    @Query("select price from Membership where period = :period and paid")
    fun getPaidByPeriod(period: MembershipPeriod): List<Double>
    @Modifying
    @Query("update Membership set registrationRequested = true, version = version + 1 where id = :id and registrationRequested = false")
    fun claimRegistrationRequest(id: Int): Int
    fun existsByPeriodAndUserId(period: MembershipPeriod, userId: Int): Boolean
    fun findByConfirmationToken(confirmationToken: String): Membership?
}
