package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.Activity
import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.ActivityRestriction
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummary
import be.sgl.backend.shared.util.reducePrice
import mu.KotlinLogging
import org.springframework.stereotype.Component

@Component
class ValidateAndCreateActivityRegistration(
    private val checkRegistrationStatusForUser: CheckRegistrationStatusForUser,
    private val calculatePriceFromAdditionalData: CalculatePriceFromAdditionalData,
    private val userApi: UserApi,
    private val registrationRepository: ActivityRegistrationRepository
) {

    private val logger = KotlinLogging.logger {}

    fun execute(restriction: ActivityRestriction, user: UserSummary, additionalData: String?): ActivityRegistration {
        val activity = restriction.activity
        val status = checkRegistrationStatusForUser.execute(activity, user)
        check(status.currentRegistration == null) { "Registration for user ${user.username} already exists!" }
        check(status.activeMembership) { "User ${user.username} has no active membership!" }
        check(status.openOptions.any { it.id == restriction.id }) { "The chosen restriction is not valid (anymore) for ${activity.name} and ${user.username}!" }
        // TODO: require an up-to-date medical record (status.medicalsUpToDate) before registering
        val finalPrice = calculatePriceForActivity(user, activity, restriction, additionalData)
        logger.info { "Calculated price for this registration is €$finalPrice" }
        return ActivityRegistration(activity, user.id, restriction, finalPrice, additionalData)
    }

    private fun calculatePriceForActivity(user: UserSummary, activity: Activity, restriction: ActivityRestriction, additionalData: String?): Double {
        logger.info { "Calculating price applicable to ${user.username} for activity #${activity.id} (restriction #${restriction.id})" }
        var finalPrice = restriction.alternativePrice ?: activity.price
        logger.info { "Calculated base price is €$finalPrice" }
        val additionalPrice = calculatePriceFromAdditionalData.execute(activity, additionalData)
        logger.info { "Additional cost from extra data is €$additionalPrice" }
        if (user.hasReduction) {
            logger.info { "User is eligible for reduced tariff, dividing base price with reduction factor (${activity.reductionFactor})" }
            return finalPrice.reducePrice(activity.reductionFactor) + additionalPrice
        }
        finalPrice += additionalPrice
        getSiblingWithoutReductionAndWithRegistration(user, activity)?.let { sibling ->
            logger.info { "${user.username} has already subscribed sibling ${sibling.username}, applying sibling reduction" }
            return (finalPrice - activity.siblingReduction).coerceAtLeast(0.0)
        }
        return finalPrice
    }

    private fun getSiblingWithoutReductionAndWithRegistration(user: UserSummary, activity: Activity): UserSummary? {
        val siblingIds = userApi.siblingIdsOf(user.id)
        if (siblingIds.isEmpty()) return null
        val siblings = userApi.findSummaries(siblingIds)
        return siblingIds.mapNotNull { siblings[it] }.firstOrNull {
            !it.hasReduction && registrationRepository.existsBySubscribableAndUserId(activity, it.id)
        }
    }
}
