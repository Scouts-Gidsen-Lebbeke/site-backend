package be.sgl.backend.membership.web.dto

import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.people.UserDTO
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

@Schema(name = "Membership")
data class MembershipDTO(
    val id: Int?,
    val period: MembershipPeriodBaseDTO,
    val branch: BranchSummary,
    val user: UserDTO,
    val price: Double,
    val paid: Boolean,
    val createdDate: LocalDateTime?
) {
    companion object {
        fun of(membership: Membership, user: UserDTO, branch: BranchSummary): MembershipDTO {
            return MembershipDTO(membership.id, MembershipPeriodBaseDTO.of(membership.period), branch, user,
                membership.price, membership.paid, membership.createdDate)
        }
    }
}
