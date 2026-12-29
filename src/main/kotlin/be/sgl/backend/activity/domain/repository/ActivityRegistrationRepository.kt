package be.sgl.backend.activity.domain.repository

import be.sgl.backend.activity.domain.entity.Activity
import be.sgl.backend.activity.domain.entity.ActivityRegistration
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

@Repository
interface ActivityRegistrationRepository : JpaRepository<ActivityRegistration, Int> {
    @Query("from ActivityRegistration where start between :begin and :end and paid order by start")
    fun getPaidRegistrationsBetween(begin: LocalDateTime, end: LocalDateTime): List<ActivityRegistration>
    @Query("from ActivityRegistration where userId = :userId and start between :begin and :end and paid order by start")
    fun getPaidRegistrationsForUserBetween(userId: Int, begin: LocalDateTime, end: LocalDateTime): List<ActivityRegistration>
    @Query("from ActivityRegistration where subscribable = :activity and paid")
    fun getPaidRegistrationsByActivity(activity: Activity): List<ActivityRegistration>
    @Query("select price from ActivityRegistration where subscribable = :activity and paid")
    fun getPaidRegistrationPricesByActivity(activity: Activity): List<Double>
    @Query("select count(*) from ActivityRegistration where subscribable = :activity and paid")
    fun countPaidRegistrationsByActivity(activity: Activity): Int
    @Query("from ActivityRegistration where subscribable = :activity")
    fun getRegistrationsByActivity(activity: Activity): List<ActivityRegistration>
    fun getByUserId(userId: Int): List<ActivityRegistration>
    fun existsBySubscribableAndUserId(subscribable: Activity, userId: Int): Boolean
    fun countByRestriction_Id(restrictionId: Int): Int
    @Query("select count(*) from ActivityRegistration where subscribable = :activity and restriction.branchId = :branchId")
    fun countByActivityAndBranchId(activity: Activity, branchId: Int): Int
    fun getByUserIdAndSubscribable(userId: Int, subscribable: Activity): ActivityRegistration?
    fun findByConfirmationToken(confirmationToken: String): ActivityRegistration?
}
