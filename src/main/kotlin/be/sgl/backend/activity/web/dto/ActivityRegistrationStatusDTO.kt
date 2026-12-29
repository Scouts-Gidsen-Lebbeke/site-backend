package be.sgl.backend.activity.web.dto

import be.sgl.backend.activity.application.ActivityRegistrationStatus
import be.sgl.backend.activity.domain.entity.ActivityRestriction
import be.sgl.backend.organization.BranchSummary
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

@Schema(name = "ActivityRegistrationStatus")
data class ActivityRegistrationStatusDTO(
    var currentRegistration: ActivityRegistrationDTO? = null,
    var activeMembership: Boolean = true,
    var openOptions: MutableList<ActivityRestrictionDTO> = mutableListOf(),
    var closedOptions: MutableList<ActivityRestrictionDTO> = mutableListOf(),
    var medicsDate: LocalDateTime? = null,
    var medicalsUpToDate: Boolean = false
) {
    companion object {
        fun of(status: ActivityRegistrationStatus, currentRegistration: ActivityRegistrationDTO?,
               branchOf: (ActivityRestriction) -> BranchSummary): ActivityRegistrationStatusDTO {
            return ActivityRegistrationStatusDTO(currentRegistration,
                status.activeMembership, status.openOptions.map { ActivityRestrictionDTO.of(it, branchOf(it)) }.toMutableList(),
                status.closedOptions.map { ActivityRestrictionDTO.of(it, branchOf(it)) }.toMutableList(), status.medicsDate,
                status.medicalsUpToDate)
        }
    }
}
