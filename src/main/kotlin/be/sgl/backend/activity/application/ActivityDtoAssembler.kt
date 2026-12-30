package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.entity.Activity
import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.web.dto.ActivityDTO
import be.sgl.backend.activity.web.dto.ActivityRegistrationDTO
import be.sgl.backend.activity.web.dto.ActivityRegistrationStatusDTO
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.BranchNotFoundException
import org.springframework.stereotype.Component

@Component
class ActivityDtoAssembler(
    private val userApi: UserApi,
    private val branchApi: BranchApi
) {

    fun toDto(activity: Activity): ActivityDTO {
        return ActivityDTO.of(activity, branchApi.findSummaries(activity.restrictions.map { it.branchId }.distinct()))
    }

    fun toDtos(registrations: List<ActivityRegistration>): List<ActivityRegistrationDTO> {
        val users = userApi.findUserDtos(registrations.map { it.userId }.distinct())
        val branches = branchApi.findSummaries(registrations.map { it.restriction.branchId }.distinct())
        return registrations.map { ActivityRegistrationDTO.of(it, users.getValue(it.userId), branchOf(branches, it.restriction.branchId)) }
    }

    fun toStatusDto(status: ActivityRegistrationStatus): ActivityRegistrationStatusDTO {
        val branches = branchApi.findSummaries((status.openOptions + status.closedOptions).map { it.branchId }.distinct())
        return ActivityRegistrationStatusDTO.of(status, status.currentRegistration?.let { toDtos(listOf(it)).single() }) {
            branchOf(branches, it.branchId)
        }
    }

    private fun branchOf(branches: Map<Int, BranchSummary>, branchId: Int): BranchSummary {
        return branches[branchId] ?: throw BranchNotFoundException()
    }
}
