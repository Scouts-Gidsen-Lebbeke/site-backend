package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.entity.Activity
import be.sgl.backend.activity.domain.entity.ActivityRestriction
import be.sgl.backend.activity.web.dto.CreateOrUpdateActivityRequest
import be.sgl.backend.organization.BranchSummary
import mu.KotlinLogging

private val logger = KotlinLogging.logger {}

internal fun validateActivityRequest(request: CreateOrUpdateActivityRequest) {
    logger.debug { "Validating a correct open-closed-start-end sequence" }
    check(request.open < request.closed) { "The closure of registrations should be after the opening of registrations!" }
    check(request.closed < request.start) { "The start date of an activity should be after the closure of registrations!" }
    check(request.start < request.end) { "The start date of an activity should be before its end date!" }
}

internal fun checkBranchesExist(request: CreateOrUpdateActivityRequest, branches: Map<Int, BranchSummary>) {
    val unknown = request.restrictions.map { it.branch.id }.filter { it !in branches }.distinct()
    check(unknown.isEmpty()) { "Unknown branch(es) $unknown in the activity restrictions!" }
}

internal fun linkNewRestrictions(activity: Activity, restrictions: List<ActivityRestriction>) {
    for (restriction in restrictions) {
        restriction.id = null
        restriction.activity = activity
    }
}
