package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.application.checkBranchesExist
import be.sgl.backend.activity.application.linkNewRestrictions
import be.sgl.backend.activity.application.validateActivityRequest
import be.sgl.backend.activity.domain.RegistrableStatus.*
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.repository.ActivityRepository
import be.sgl.backend.activity.domain.repository.ActivityRestrictionRepository
import be.sgl.backend.activity.web.dto.ActivityDTO
import be.sgl.backend.activity.web.dto.CreateOrUpdateActivityRequest
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.shared.exception.ActivityNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging

@Usecase
class UpdateActivity(
    private val activityRepository: ActivityRepository,
    private val registrationRepository: ActivityRegistrationRepository,
    private val restrictionRepository: ActivityRestrictionRepository,
    private val branchApi: BranchApi
) {

    private val logger = KotlinLogging.logger {}

    fun execute(id: Int, request: CreateOrUpdateActivityRequest): ActivityDTO {
        logger.info { "Updating activity #$id" }
        validateActivityRequest(request)
        val activityToUpdate = getActivityById(id)
        val branches = branchApi.findSummaries((request.restrictions.map { it.branch.id } + activityToUpdate.restrictions.map { it.branchId }).distinct())
        checkBranchesExist(request, branches)
        val branchNames = branches.mapValues { it.value.name }
        val activityFromDto = request.toEntity()
        activityToUpdate.closed = activityFromDto.closed
        check(activityToUpdate.getStatus() != CANCELLED) { "A cancelled activity cannot be edited anymore!" }
        check(activityToUpdate.getStatus() != REGISTRATIONS_COMPLETED) { "An activity with closed registrations cannot be edited anymore!" }
        check(activityToUpdate.getStatus() != STARTED) { "A started activity cannot be edited anymore!" }
        check(activityToUpdate.getStatus() != COMPLETED) { "A completed activity cannot be edited anymore!" }
        if (activityToUpdate.getStatus() == NOT_YET_OPEN) {
            logger.info { "Activity registrations are not yet open, activity can be fully edited" }
            activityToUpdate.reductionFactor = activityFromDto.reductionFactor
            activityToUpdate.siblingReduction = activityFromDto.siblingReduction
            activityToUpdate.price = activityFromDto.price
            activityToUpdate.additionalForm = activityFromDto.additionalForm
            activityToUpdate.additionalFormRule = activityFromDto.additionalFormRule
            check(activityFromDto.cancellable || !activityToUpdate.cancellable) { "A previously cancellable activity cannot be made uncancellable!" }
            activityToUpdate.cancellable = activityFromDto.cancellable
            activityToUpdate.name = activityFromDto.name
            activityToUpdate.start = activityFromDto.start
            activityToUpdate.end = activityFromDto.end
            activityToUpdate.open = activityFromDto.open
            restrictionRepository.deleteAll(activityToUpdate.restrictions)
            activityToUpdate.restrictions = activityFromDto.restrictions
            linkNewRestrictions(activityToUpdate, activityToUpdate.restrictions)
            activityToUpdate.validateRestrictions(branchNames)
        } else {
            logger.info { "Activity registrations are already open, only certain restriction modifications are allowed" }
            val updatedRestrictions = activityFromDto.restrictions
            val existingIds = activityToUpdate.restrictions.mapNotNull { it.id }.toSet()
            if (updatedRestrictions.any { it.id != null && it.id !in existingIds }) {
                throw LocalizedException("activity.restriction.foreign")
            }
            for (existing in activityToUpdate.restrictions) {
                val updated = updatedRestrictions.find { it.id == existing.id }
                check(updated != null) { "Existing activity restrictions cannot be removed once the activity has started!" }
                check(updated.alternativePrice == existing.alternativePrice) { "The price cannot be altered once the activity has started!" }
                val restrictionName = existing.name ?: branchNames[existing.branchId] ?: "#${existing.branchId}"
                if (updated.branchId != existing.branchId) {
                    throw LocalizedException("activity.restriction.branch.altered", restrictionName)
                }
                val restrictionCount = registrationRepository.countByRestriction_Id(existing.id!!)
                if (updated.alternativeLimit != null && restrictionCount > updated.alternativeLimit!!) {
                    throw LocalizedException("activity.restriction.limit.below.count", restrictionName, restrictionCount)
                }
                existing.name = updated.name
                existing.alternativeStart = updated.alternativeStart
                existing.alternativeEnd = updated.alternativeEnd
                existing.alternativeLimit = updated.alternativeLimit
            }
            val newRestrictions = updatedRestrictions.filter { it.id == null }
            linkNewRestrictions(activityToUpdate, newRestrictions)
            activityToUpdate.restrictions.addAll(newRestrictions)
            activityToUpdate.validateRestrictions(branchNames)
            val registrationCount = registrationRepository.countPaidRegistrationsByActivity(activityToUpdate)
            check(activityFromDto.registrationLimit == null || registrationCount <= activityFromDto.registrationLimit!!) { "The registration limit cannot be lowered below the current registration count!" }
        }
        activityToUpdate.registrationLimit = activityFromDto.registrationLimit
        activityToUpdate.address = activityFromDto.address
        activityToUpdate.sendConfirmation = activityFromDto.sendConfirmation
        activityToUpdate.sendCompleteConfirmation = activityFromDto.sendCompleteConfirmation
        activityToUpdate.communicationCC = activityFromDto.communicationCC
        activityToUpdate.description = activityFromDto.description
        return ActivityDTO.of(activityRepository.save(activityToUpdate), branches)
    }

    private fun getActivityById(id: Int) = activityRepository.findById(id).orElseThrow { ActivityNotFoundException() }
}
