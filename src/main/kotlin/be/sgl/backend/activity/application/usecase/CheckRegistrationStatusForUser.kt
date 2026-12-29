package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.application.ActivityRegistrationStatus
import be.sgl.backend.activity.domain.entity.Activity
import be.sgl.backend.activity.domain.entity.ActivityRestriction
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummary
import be.sgl.backend.shared.util.reducePrice
import mu.KotlinLogging
import org.springframework.stereotype.Component

@Component
class CheckRegistrationStatusForUser(
    private val registrationRepository: ActivityRegistrationRepository,
    private val userApi: UserApi,
    private val branchApi: BranchApi,
    private val getCurrentValidBranchesForUser: GetCurrentValidBranchesForUser
) {

    private val logger = KotlinLogging.logger {}

    fun execute(activity: Activity, user: UserSummary): ActivityRegistrationStatus {
        logger.info { "Calculating registration status for activity #${activity.id} and user ${user.username}" }
        registrationRepository.getByUserIdAndSubscribable(user.id, activity)?.let {
            logger.info { "User already registered (#${it.id})" }
            return ActivityRegistrationStatus(currentRegistration = it)
        }
        val relevantBranches = getCurrentValidBranchesForUser.execute(user)
        if (relevantBranches.isEmpty()) {
            logger.info { "No active branch found for ${user.username}" }
            return ActivityRegistrationStatus(activeMembership = false)
        }
        var relevantRestrictions = activity.getRestrictionsForBranches(relevantBranches)
        if (relevantRestrictions.isEmpty()) {
            logger.info { "No applicable restrictions found for ${user.username}" }
            return ActivityRegistrationStatus()
        }
        val nonPassiveRelevantBranches = relevantBranches - branchApi.findPassiveBranchIds()
        if (activity.getRestrictionsForBranches(nonPassiveRelevantBranches).isNotEmpty()) {
            logger.info { "Applicable non-passive branch restrictions found, prioritizing these" }
            relevantRestrictions = activity.getRestrictionsForBranches(nonPassiveRelevantBranches)
        }
        if (isGlobalLimitReached(activity)) {
            logger.info { "Global activity limit (${activity.registrationLimit}) is reached for ${activity.name}" }
            return ActivityRegistrationStatus(closedOptions = relevantRestrictions)
        }
        val restrictionsWithoutBranchLimit = relevantRestrictions.filter { !isBranchLimitReached(activity, it.branchId) }
        if (restrictionsWithoutBranchLimit.isEmpty()) {
            logger.info { "Branch limit is reached for all active branches of ${user.username}" }
            return ActivityRegistrationStatus(closedOptions = relevantRestrictions)
        }
        val (closed, open) = restrictionsWithoutBranchLimit.partition(::isRestrictionLimitReached)
        if (open.isEmpty()) {
            logger.info { "Limit is reached for each applicable restriction for ${user.username}" }
            return ActivityRegistrationStatus(closedOptions = closed)
        }
        val openOptions = if (user.hasReduction) {
            logger.info { "User is eligible for reduced tariff, altering open option prices..." }
            open.map(::reducePrice)
        } else {
            open
        }
        logger.info { "User has ${open.size} open activity options" }
        val medicalStatus = userApi.findMedicalStatus(user.id)
        if (medicalStatus == null) {
            logger.info { "Medical record not found for ${user.username}" }
        } else if (!medicalStatus.upToDate) {
            logger.info { "Medical record for ${user.username} is older than one year" }
        }
        return ActivityRegistrationStatus(
            openOptions = openOptions,
            closedOptions = closed,
            medicsDate = medicalStatus?.lastModifiedDate,
            medicalsUpToDate = medicalStatus?.upToDate ?: false
        )
    }

    private fun isGlobalLimitReached(activity: Activity): Boolean {
        val globalLimit = activity.registrationLimit ?: return false
        return registrationRepository.countPaidRegistrationsByActivity(activity) >= globalLimit
    }

    private fun isRestrictionLimitReached(restriction: ActivityRestriction): Boolean {
        val restrictionLimit = restriction.alternativeLimit ?: return false
        return registrationRepository.countByRestriction_Id(restriction.id!!) >= restrictionLimit
    }

    private fun isBranchLimitReached(activity: Activity, branchId: Int): Boolean {
        val branchLimit = activity.getBranchLimit(branchId) ?: return false
        return registrationRepository.countByActivityAndBranchId(activity, branchId) >= branchLimit
    }

    private fun reducePrice(restriction: ActivityRestriction) = ActivityRestriction().apply {
        id = restriction.id
        activity = restriction.activity
        branchId = restriction.branchId
        name = restriction.name
        alternativeStart = restriction.alternativeStart
        alternativeEnd = restriction.alternativeEnd
        alternativePrice = (restriction.alternativePrice ?: activity.price).reducePrice(activity.reductionFactor)
        alternativeLimit = restriction.alternativeLimit
    }
}