package be.sgl.backend.activity.web.dto

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.people.UserDTO
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

@Schema(name = "ActivityRegistration")
data class ActivityRegistrationDTO(
    val id: Int,
    val price: Double,
    val paid: Boolean,
    val completed: Boolean,
    val additionalData: String?,
    val user: UserDTO,
    val restriction: ActivityRestrictionDTO,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val createdDate: LocalDateTime,
    val subscribable: ActivityBaseDTO
) {
    companion object {
        fun of(registration: ActivityRegistration, user: UserDTO, branch: BranchSummary): ActivityRegistrationDTO {
            return ActivityRegistrationDTO(registration.id!!, registration.price, registration.paid,
                registration.completed, registration.additionalData, user,
                ActivityRestrictionDTO.of(registration.restriction, branch), registration.start, registration.end,
                registration.createdDate!!, ActivityBaseDTO.of(registration.subscribable))
        }
    }
}
