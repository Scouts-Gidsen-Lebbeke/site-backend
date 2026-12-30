package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.application.checkBranchesExist
import be.sgl.backend.activity.application.linkNewRestrictions
import be.sgl.backend.activity.application.validateActivityRequest
import be.sgl.backend.activity.domain.repository.ActivityRepository
import be.sgl.backend.activity.web.dto.ActivityDTO
import be.sgl.backend.activity.web.dto.CreateOrUpdateActivityRequest
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import java.time.LocalDateTime

@Usecase
class CreateActivity(
    private val activityRepository: ActivityRepository,
    private val branchApi: BranchApi
) {

    private val logger = KotlinLogging.logger {}

    fun execute(request: CreateOrUpdateActivityRequest): ActivityDTO {
        logger.info { "Saving new activity ${request.name} (${request.start} - ${request.end})" }
        check(LocalDateTime.now() < request.closed) { "New activities cannot be closed for registrations yet!" }
        validateActivityRequest(request)
        val branches = branchApi.findSummaries(request.restrictions.map { it.branch.id }.distinct())
        checkBranchesExist(request, branches)
        val newActivity = request.toEntity()
        linkNewRestrictions(newActivity, newActivity.restrictions)
        newActivity.validateRestrictions(branches.mapValues { it.value.name })
        return ActivityDTO.of(activityRepository.save(newActivity), branches)
    }
}
