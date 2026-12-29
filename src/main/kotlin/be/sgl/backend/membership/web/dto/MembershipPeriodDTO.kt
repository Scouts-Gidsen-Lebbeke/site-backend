package be.sgl.backend.membership.web.dto

import be.sgl.backend.membership.domain.entity.MembershipPeriod
import be.sgl.backend.organization.BranchSummary
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

@Schema(name = "MembershipPeriod", description = "The complete membership configuration.")
class MembershipPeriodDTO(
    val id: Int,
    val start: LocalDate,
    val end: LocalDate,
    val price: Double,
    val registrationLimit: Int?,
    val reductionFactor: Double,
    val siblingReduction: Double,
    val restrictions: List<MembershipRestrictionDTO>
) {
    companion object {
        fun of(period: MembershipPeriod, branches: Map<Int, BranchSummary>): MembershipPeriodDTO {
            return MembershipPeriodDTO(period.id!!, period.start, period.end, period.price, period.registrationLimit,
                period.reductionFactor, period.siblingReduction,
                period.restrictions.map { MembershipRestrictionDTO.of(it, it.branchId?.let(branches::get)) })
        }
    }
}
