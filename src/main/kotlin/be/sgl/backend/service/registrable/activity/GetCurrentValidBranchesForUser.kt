package be.sgl.backend.service.registrable.activity

import be.sgl.backend.membership.MembershipApi
import be.sgl.backend.organization.domain.Branch
import be.sgl.backend.organization.domain.BranchRepository
import be.sgl.backend.people.domain.User
import mu.KotlinLogging
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class GetCurrentValidBranchesForUser(
    private val membershipApi: MembershipApi,
    private val branchRepository: BranchRepository
) {

    private val logger = KotlinLogging.logger {}

    fun execute(user: User): List<Branch> {
        logger.info { "Retrieving current valid branch(es) for ${user.username}" }
        val activeBranch = membershipApi.findCurrentMembership(user.id!!)?.let {
            logger.info { "Found active membership for branch #${it.branchId} (#${it.id})" }
            branchRepository.findByIdOrNull(it.branchId)
        }
        val branches = listOfNotNull(activeBranch).toMutableList()
        branchRepository.getPassiveBranches().filter { it.matches(user.getAge() + user.ageDeviation, user.sex) }.forEach {
            logger.info { "Found matching passive branch ${it.name}" }
            branches += it
        }
        return branches
    }
}
