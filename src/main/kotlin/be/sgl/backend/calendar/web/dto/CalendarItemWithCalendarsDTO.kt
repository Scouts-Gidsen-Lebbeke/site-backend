package be.sgl.backend.calendar.web.dto

import be.sgl.backend.calendar.domain.entity.CalendarItem
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.shared.address.AddressDTO
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

@Schema(name = "CalendarItemWithCalendars")
class CalendarItemWithCalendarsDTO(
    val id: Int,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val title: String,
    val content: String,
    val image: String?,
    val closed: Boolean,
    val address: AddressDTO?,
    val calendars: MutableList<CalendarBaseDTO>
) {
    companion object {
        fun of(item: CalendarItem, branches: Map<Int, BranchSummary>): CalendarItemWithCalendarsDTO {
            return CalendarItemWithCalendarsDTO(item.id!!, item.start, item.end, item.title, item.content, item.image,
                item.closed, item.address?.let(AddressDTO::of),
                item.calendars.map { CalendarBaseDTO.of(it, branches.getValue(it.branchId)) }.toMutableList())
        }
    }
}
