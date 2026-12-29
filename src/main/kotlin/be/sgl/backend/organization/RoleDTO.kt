package be.sgl.backend.organization

import be.sgl.backend.organization.domain.entity.Role
import be.sgl.backend.shared.security.RoleLevel
import io.swagger.v3.oas.annotations.media.Schema

@Schema(name = "Role")
data class RoleDTO(
    val id: Int,
    val externalId: String?,
    val backupExternalId: String?,
    val name: String,
    val branch: BranchSummary?,
    val staffBranch: BranchSummary?,
    val level: RoleLevel
) {
    companion object {
        fun of(role: Role): RoleDTO {
            return RoleDTO(role.id!!, role.externalId, role.backupExternalId, role.name,
                role.branch?.let { BranchSummary(it.id!!, it.name, it.image) },
                role.staffBranch?.let { BranchSummary(it.id!!, it.name, it.image) }, role.level)
        }
    }
}
