package be.sgl.backend.calendar.domain.repository

import be.sgl.backend.calendar.domain.entity.CalendarItem
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface CalendarItemRepository : JpaRepository<CalendarItem, Int>
