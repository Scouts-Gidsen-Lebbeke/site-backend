package be.sgl.backend.activity.web.dto

import be.sgl.backend.activity.domain.entity.ActivityRestriction
import be.sgl.backend.organization.BranchSummary
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

@Schema(name = "ActivityRestriction", description = "A limitation on the activity registration ability for a branch.")
data class ActivityRestrictionDTO(
    val id: Int?,
    val branch: BranchSummary,
    val name: String?,
    val alternativeStart: LocalDateTime?,
    val alternativeEnd: LocalDateTime?,
    var alternativePrice: Double?,
    val alternativeLimit: Int?
) {

    fun toEntity() = ActivityRestriction().also {
        it.id = id
        it.branchId = branch.id
        it.name = name
        it.alternativeStart = alternativeStart
        it.alternativeEnd = alternativeEnd
        it.alternativePrice = alternativePrice
        it.alternativeLimit = alternativeLimit
    }

    companion object {
        fun of(restriction: ActivityRestriction, branch: BranchSummary): ActivityRestrictionDTO {
            return ActivityRestrictionDTO(restriction.id, branch, restriction.name, restriction.alternativeStart,
                restriction.alternativeEnd, restriction.alternativePrice, restriction.alternativeLimit)
        }
    }
}
