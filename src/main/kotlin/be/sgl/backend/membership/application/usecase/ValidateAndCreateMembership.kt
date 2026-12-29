package be.sgl.backend.membership.application.usecase

import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.membership.domain.entity.MembershipPeriod
import be.sgl.backend.membership.domain.entity.MembershipRestriction
import be.sgl.backend.membership.domain.repository.MembershipRepository
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummary
import be.sgl.backend.shared.util.Usecase
import be.sgl.backend.shared.util.reducePrice
import mu.KotlinLogging
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters.lastDayOfYear

@Usecase
class ValidateAndCreateMembership(
    private val membershipRepository: MembershipRepository,
    private val branchApi: BranchApi,
    private val userApi: UserApi
) {

    private val logger = KotlinLogging.logger {}

    fun execute(period: MembershipPeriod, user: UserSummary, at: LocalDate = LocalDate.now()): Membership {
        logger.info { "Creating membership entity for $period and user ${user.username} at $at..." }
        period.registrationLimit?.let {
            val periodCount = membershipRepository.countByPeriod(period)
            check(periodCount < it) { "This period already has its maximum number of members!" }
        }
        val branchId = determineCurrentBranchForUser(user, period)
        logger.info { "Applicable branch is #$branchId, checking membership limits for period..." }
        period.getLimitForBranch(branchId)?.let {
            val branchCount = membershipRepository.countByPeriodAndBranchId(period, branchId)
            check(branchCount < it) { "No more free membership spots for this branch!" }
        }
        val price = calculatePrice(period, user, branchId, at)
        return Membership(user.id, period, branchId, price)
    }

    private fun calculatePrice(period: MembershipPeriod, user: UserSummary, branchId: Int, at: LocalDate): Double {
        logger.info { "Calculating price for a membership in $period for user ${user.username} at $at..." }
        val basePrice = calculateBasePriceForBranch(period, branchId, at)
        if (user.hasReduction) {
            logger.info { "User is eligible for reduced tariff, dividing base price with reduction factor (${period.reductionFactor})" }
            return basePrice.reducePrice(period.reductionFactor)
        }
        getSiblingWithoutReductionAndWithMembership(user, period)?.let { sibling ->
            logger.info { "User has already subscribed sibling ${sibling.username}, applying sibling reduction" }
            return (basePrice - period.siblingReduction).coerceAtLeast(0.0)
        }
        logger.info { "User has no additional reduction, returning base price." }
        return basePrice
    }

    private fun determineCurrentBranchForUser(user: UserSummary, period: MembershipPeriod): Int {
        logger.info { "Determining applicable branch user ${user.username}..." }
        val age = user.ageOn(period.end.with(lastDayOfYear())) + user.ageDeviation
        return branchApi.findPossibleBranchId(user.sex, age)
            ?: throw IllegalStateException("No active branch can be linked to a user of this age and sex!")
    }

    private fun calculateBasePriceForBranch(period: MembershipPeriod, branchId: Int, at: LocalDate): Double {
        logger.info { "Calculating price for a membership in $period for branch #$branchId at $at..." }
        val branchTimeRestrictions = period.restrictions.filter { it.branchId == branchId && it.isTimeRestriction }
        val generalTimeRestrictions = period.restrictions.filter { it.branchId == null && it.isTimeRestriction }
        findApplicableTimeRestrictionPrice(branchTimeRestrictions, at)?.let {
            logger.info { "Applicable branch time restriction found with price €$it" }
            return it
        }
        period.getBranchRestriction(branchId)?.alternativePrice?.let {
            logger.info { "Applicable branch restriction has price €$it configured" }
            return it
        }
        findApplicableTimeRestrictionPrice(generalTimeRestrictions, at)?.let {
            logger.info { "Applicable time restriction found with price €$it" }
            return it
        }
        logger.info { "No applicable restriction with a price found, returning base price €${period.price} for period" }
        return period.price
    }

    private fun findApplicableTimeRestrictionPrice(restrictions: List<MembershipRestriction>, at: LocalDate): Double? {
        return restrictions.filter { it.alternativeStart?.isBefore(at) ?: false }
            .maxByOrNull { it.alternativeStart!! }?.alternativePrice
    }

    private fun getSiblingWithoutReductionAndWithMembership(user: UserSummary, period: MembershipPeriod): UserSummary? {
        val siblingIds = userApi.siblingIdsOf(user.id)
        if (siblingIds.isEmpty()) return null
        return userApi.findSummaries(siblingIds).values.firstOrNull {
            !it.hasReduction && membershipRepository.existsByPeriodAndUserId(period, it.id)
        }
    }
}
