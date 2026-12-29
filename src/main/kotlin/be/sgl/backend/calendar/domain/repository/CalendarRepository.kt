package be.sgl.backend.calendar.domain.repository

import be.sgl.backend.calendar.domain.entity.Calendar
import be.sgl.backend.calendar.domain.entity.CalendarPeriod
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Repository
interface CalendarRepository : JpaRepository<Calendar, Int> {
    @Query("from Calendar where now() between period.start and period.end")
    fun getCurrentCalendars(): List<Calendar>
    @Query("from Calendar where period = :period")
    fun getCalendarsByPeriod(period: CalendarPeriod): List<Calendar>
    fun deleteCalendarsByPeriod(period: CalendarPeriod)
}