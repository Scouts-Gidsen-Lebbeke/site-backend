package be.sgl.backend.membership.web.dto

import be.sgl.backend.membership.domain.entity.MembershipPeriod
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

@Schema(name = "MembershipPeriodBase")
class MembershipPeriodBaseDTO(
    val id: Int,
    val start: LocalDate,
    val end: LocalDate
) {
    companion object {
        fun of(period: MembershipPeriod): MembershipPeriodBaseDTO {
            return MembershipPeriodBaseDTO(period.id!!, period.start, period.end)
        }
    }
}
