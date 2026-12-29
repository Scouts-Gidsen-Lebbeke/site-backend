package be.sgl.backend.activity.application

import be.sgl.backend.activity.web.ActivityBaseDTO
import be.sgl.backend.activity.web.ActivityDTO
import be.sgl.backend.activity.web.ActivityResult
import be.sgl.backend.activity.web.CreateOrUpdateActivityRequest
import be.sgl.backend.activity.domain.RegistrableStatus.*
import be.sgl.backend.activity.domain.RegistrableStatus.Companion.getStatus
import be.sgl.backend.activity.domain.Activity
import be.sgl.backend.activity.domain.ActivityRestriction
import be.sgl.backend.activity.domain.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.ActivityRepository
import be.sgl.backend.activity.domain.ActivityRestrictionRepository
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.shared.exception.ActivityNotFoundException
import be.sgl.backend.shared.exception.LocalizedException
import mu.KotlinLogging
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class ActivityService(
    private val activityRepository: ActivityRepository,
    private val registrationRepository: ActivityRegistrationRepository,
    private val restrictionRepository: ActivityRestrictionRepository,
    private val registrationService: ActivityRegistrationService,
    private val branchApi: BranchApi
) {

    private val logger = KotlinLogging.logger {}

    fun getAllActivities(): List<ActivityResult> {
        logger.debug { "Fetching all activities" }
        return activityRepository.findAllRecentFirst()
            .map { ActivityResult.of(it, registrationRepository.getPaidRegistrationPricesByActivity(it)) }
    }

    fun getVisibleActivities(): List<ActivityBaseDTO> {
        logger.debug { "Fetching all visible activities" }
        return activityRepository.findAllVisibleActivities().map(ActivityBaseDTO::of)
    }

    fun getActivityDTOById(id: Int): ActivityDTO {
        logger.debug { "Fetching activity #$id" }
        return toDto(getActivityById(id))
    }

    fun createActivity(request: CreateOrUpdateActivityRequest): ActivityDTO {
        logger.info { "Saving new activity ${request.name} (${request.start} - ${request.end})" }
        check(LocalDateTime.now() < request.closed) { "New activities cannot be closed for registrations yet!" }
        validateActivityRequest(request)
        val branches = findRequestedBranches(request)
        val newActivity = request.toEntity()
        linkNewRestrictions(newActivity, newActivity.restrictions)
        newActivity.validateRestrictions(branches.mapValues { it.value.name })
        return ActivityDTO.of(activityRepository.save(newActivity), branches)
    }

    fun updateActivity(id: Int, request: CreateOrUpdateActivityRequest): ActivityDTO {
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

    fun cancelActivity(id: Int) {
        logger.info { "Cancel activity #$id..." }
        val activity = getActivityById(id)
        check(activity.getStatus() != CANCELLED) { "This activity is already cancelled!" }
        check(activity.getStatus() != STARTED) { "A started activity cannot be cancelled anymore!" }
        check(activity.getStatus() != COMPLETED) { "A completed activity cannot be cancelled anymore!" }
        val registrations = registrationRepository.getRegistrationsByActivity(activity).filter { it.paid }
        if (registrations.isNotEmpty()) {
            logger.info { "Activity has ${registrations.size} linked registrations to refund or remove..." }
            registrations.forEach {
                registrationService.refundOrRemove(it)
                logger.info { "Registration #${it.id} refunded or removed" }
            }
        }
        logger.info { "Registrations fully checked, marking activity as cancelled..." }
        activity.cancelled = true
        activityRepository.save(activity)
        logger.info { "Activity successfully cancelled" }
    }

    private fun validateActivityRequest(request: CreateOrUpdateActivityRequest) {
        logger.debug { "Validating a correct open-closed-start-end sequence" }
        check(request.open < request.closed) { "The closure of registrations should be after the opening of registrations!" }
        check(request.closed < request.start) { "The start date of an activity should be after the closure of registrations!" }
        check(request.start < request.end) { "The start date of an activity should be before its end date!" }
    }

    private fun findRequestedBranches(request: CreateOrUpdateActivityRequest): Map<Int, BranchSummary> {
        val branches = branchApi.findSummaries(request.restrictions.map { it.branch.id }.distinct())
        checkBranchesExist(request, branches)
        return branches
    }

    private fun checkBranchesExist(request: CreateOrUpdateActivityRequest, branches: Map<Int, BranchSummary>) {
        val unknown = request.restrictions.map { it.branch.id }.filter { it !in branches }.distinct()
        check(unknown.isEmpty()) { "Unknown branch(es) $unknown in the activity restrictions!" }
    }

    private fun toDto(activity: Activity): ActivityDTO {
        return ActivityDTO.of(activity, branchApi.findSummaries(activity.restrictions.map { it.branchId }.distinct()))
    }

    private fun linkNewRestrictions(activity: Activity, restrictions: List<ActivityRestriction>) {
        for (restriction in restrictions) {
            restriction.id = null
            restriction.activity = activity
        }
    }

    private fun getActivityById(id: Int): Activity {
        return activityRepository.findById(id).orElseThrow { ActivityNotFoundException() }
    }
}