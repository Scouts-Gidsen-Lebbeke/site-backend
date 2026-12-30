package be.sgl.backend.activity.application.usecase

import be.sgl.backend.membership.MembershipApi
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.people.UserSummary
import mu.KotlinLogging
import org.springframework.stereotype.Component
import java.time.LocalDate

@Component
class GetCurrentValidBranchesForUser(
    private val membershipApi: MembershipApi,
    private val branchApi: BranchApi
) {

    private val logger = KotlinLogging.logger {}

    fun execute(user: UserSummary): List<Int> {
        logger.info { "Retrieving current valid branch(es) for ${user.username}" }
        val activeBranchId = membershipApi.findCurrentMembership(user.id)?.let {
            logger.info { "Found active membership for branch #${it.branchId} (#${it.id})" }
            it.branchId
        }
        val age = user.ageOn(LocalDate.now()) + user.ageDeviation
        val passiveBranchIds = branchApi.findMatchingPassiveBranchIds(user.sex, age)
        passiveBranchIds.forEach { logger.info { "Found matching passive branch #$it" } }
        return listOfNotNull(activeBranchId) + passiveBranchIds
    }
}
