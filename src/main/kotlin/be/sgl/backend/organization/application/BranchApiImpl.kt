package be.sgl.backend.organization.application

import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchDTO
import be.sgl.backend.organization.BranchStatus
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.organization.domain.entity.Branch
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.shared.Sex
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class BranchApiImpl(private val branchRepository: BranchRepository) : BranchApi {

    override fun isActive(branchId: Int): Boolean {
        return branchRepository.findByIdOrNull(branchId)?.status == BranchStatus.ACTIVE
    }

    override fun findSummaries(ids: Collection<Int>): Map<Int, BranchSummary> {
        return branchRepository.findAllById(ids).map(::toSummary).associateBy(BranchSummary::id)
    }

    override fun findBranchesWithCalendar(): List<BranchSummary> {
        return branchRepository.getBranchesWithCalendar().map(::toSummary)
    }

    override fun findPossibleBranchId(sex: Sex, age: Int): Int? {
        return branchRepository.getPossibleBranchesForSexAndAge(sex, age).firstOrNull()?.id
    }

    override fun findPassiveBranchIds(): Set<Int> {
        return branchRepository.getPassiveBranches().mapNotNull { it.id }.toSet()
    }

    override fun findMatchingPassiveBranchIds(sex: Sex, age: Int): List<Int> {
        return branchRepository.getPassiveBranches().filter { it.matches(age, sex) }.mapNotNull { it.id }
    }

    override fun findBranchDto(id: Int): BranchDTO? {
        return branchRepository.findByIdOrNull(id)?.let(BranchDTO::of)
    }

    private fun toSummary(branch: Branch) = BranchSummary(branch.id!!, branch.name, branch.image)
}
