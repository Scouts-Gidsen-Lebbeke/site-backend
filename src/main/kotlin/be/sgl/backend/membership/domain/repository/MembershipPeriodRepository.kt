package be.sgl.backend.membership.domain.repository

import be.sgl.backend.membership.domain.entity.MembershipPeriod
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.time.LocalDate

@Repository
interface MembershipPeriodRepository : JpaRepository<MembershipPeriod, Int> {
    @Query("from MembershipPeriod order by start desc")
    fun findAllRecentFirst(): List<MembershipPeriod>
    @Query("from MembershipPeriod where now() between start and end")
    fun getActivePeriod(): MembershipPeriod
    @Query("from MembershipPeriod where now() between start and end")
    fun findActivePeriod(): MembershipPeriod?
    @Query("from MembershipPeriod where :date between start and end")
    fun getPeriodActiveOn(date: LocalDate): MembershipPeriod
}
