package be.sgl.backend.activity.domain.repository

import be.sgl.backend.activity.domain.entity.Event
import be.sgl.backend.activity.domain.entity.EventRegistration
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Repository
interface EventRegistrationRepository : JpaRepository<EventRegistration, Int> {
    @Query("from EventRegistration where subscribable = :event and paid")
    fun getPaidRegistrationsByEvent(event: Event): List<EventRegistration>
    @Query("select price from EventRegistration where subscribable = :event and paid")
    fun getPaidRegistrationPricesByEvent(event: Event): List<Double>
    @Query("select count(*) from EventRegistration where subscribable = :event and paid")
    fun countPaidRegistrationsByEvent(event: Event): Int
    @Query("from EventRegistration where subscribable = :event")
    fun getRegistrationsByEvent(event: Event): List<EventRegistration>
    fun findByCancelToken(cancelToken: String): EventRegistration?
    fun findByConfirmationToken(confirmationToken: String): EventRegistration?
}