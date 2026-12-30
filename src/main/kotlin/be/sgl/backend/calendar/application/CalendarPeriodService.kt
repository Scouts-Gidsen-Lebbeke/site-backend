package be.sgl.backend.calendar.application

import be.sgl.backend.calendar.domain.entity.Calendar
import be.sgl.backend.calendar.domain.entity.CalendarPeriod
import be.sgl.backend.calendar.domain.repository.CalendarItemRepository
import be.sgl.backend.calendar.domain.repository.CalendarPeriodRepository
import be.sgl.backend.calendar.domain.repository.CalendarRepository
import be.sgl.backend.calendar.web.*
import be.sgl.backend.calendar.web.dto.CalendarPeriodDTO
import be.sgl.backend.calendar.web.dto.CreateOrUpdateCalendarPeriodRequest
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.shared.exception.CalendarPeriodNotFoundException
import jakarta.transaction.Transactional
import org.springframework.stereotype.Service
import java.time.LocalDate

@Service
@Transactional
class CalendarPeriodService(
    private val periodRepository: CalendarPeriodRepository,
    private val calendarRepository: CalendarRepository,
    private val itemRepository: CalendarItemRepository,
    private val branchApi: BranchApi,
) {

    fun getAllCalendarPeriods(): List<CalendarPeriodDTO> {
        return periodRepository.findAll().map(CalendarPeriodDTO::of)
    }

    fun getCalendarPeriodDTOById(id: Int): CalendarPeriodDTO {
        return CalendarPeriodDTO.of(getPeriodById(id))
    }

    fun createCalendarPeriod(request: CreateOrUpdateCalendarPeriodRequest): CalendarPeriodDTO {
        var newPeriod = request.toEntity()
        verifyNoOverlaps(newPeriod.start, newPeriod.end)
        newPeriod = periodRepository.save(newPeriod)
        branchApi.findBranchesWithCalendar().forEach {
            calendarRepository.save(Calendar(newPeriod, it.id))
        }
        return CalendarPeriodDTO.of(newPeriod)
    }

    fun updateCalendarPeriod(id: Int, request: CreateOrUpdateCalendarPeriodRequest): CalendarPeriodDTO {
        val periodToUpdate = getPeriodById(id)
        request.name?.let { periodToUpdate.name = it }
        request.start?.let { periodToUpdate.start = it }
        request.end?.let { periodToUpdate.end = it }
        verifyNoOverlaps(periodToUpdate.start, periodToUpdate.end, id)
        return CalendarPeriodDTO.of(periodRepository.save(periodToUpdate))
    }

    fun deleteCalendarPeriod(id: Int) {
        val period = getPeriodById(id)
        calendarRepository.getCalendarsByPeriod(period).forEach(::deleteCalendar)
        periodRepository.delete(period)
    }

    private fun deleteCalendar(calendar: Calendar) {
        calendar.items.forEach {
            it.calendars.remove(calendar)
            if (it.calendars.isEmpty()) {
                itemRepository.delete(it)
            } else {
                itemRepository.save(it)
            }
        }
        calendarRepository.delete(calendar)
    }

    private fun getPeriodById(id: Int): CalendarPeriod {
        return periodRepository.findById(id).orElseThrow { CalendarPeriodNotFoundException() }
    }

    private fun verifyNoOverlaps(start: LocalDate, end: LocalDate, id: Int? = null) {
        val overlaps = periodRepository.getOverlappingPeriods(start, end).filter { it.id != id }
        check(overlaps.isEmpty()) { "Calendar period overlaps with existing periods: ${overlaps.joinToString { it.name }}" }
    }
}