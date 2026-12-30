package be.sgl.backend.membership.web.dto

import be.sgl.backend.membership.domain.entity.MembershipRestriction
import be.sgl.backend.organization.BranchSummary
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

@Schema(name = "MembershipRestriction", description = "A limitation on the membership registration ability for a branch.")
data class MembershipRestrictionDTO(
    var id: Int?,
    var branch: BranchSummary?,
    var alternativeStart: LocalDate?,
    var alternativePrice: Double?,
    var alternativeLimit: Int?
) {

    fun toEntity() = MembershipRestriction().also {
        it.id = id
        it.branchId = branch?.id
        it.alternativeStart = alternativeStart
        it.alternativePrice = alternativePrice
        it.registrationLimit = alternativeLimit
    }

    companion object {
        fun of(restriction: MembershipRestriction, branch: BranchSummary?): MembershipRestrictionDTO {
            return MembershipRestrictionDTO(restriction.id, branch, restriction.alternativeStart,
                restriction.alternativePrice, restriction.registrationLimit)
        }
    }
}
