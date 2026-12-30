package be.sgl.backend.activity.domain.repository

import be.sgl.backend.activity.domain.entity.Event
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Repository
interface EventRepository : JpaRepository<Event, Int> {
    @Query("from Event order by start desc")
    fun findAllRecentFirst(): List<Event>
    @Query("from Event where now() between open and end and not cancelled order by start")
    fun findAllVisibleEvents(): List<Event>
}