package be.sgl.backend.organization

import be.sgl.backend.shared.Sex

interface BranchApi {
    fun isActive(branchId: Int): Boolean
    fun findSummaries(ids: Collection<Int>): Map<Int, BranchSummary>
    fun findBranchesWithCalendar(): List<BranchSummary>
    fun findPossibleBranchId(sex: Sex, age: Int): Int?
    fun findPassiveBranchIds(): Set<Int>
    fun findMatchingPassiveBranchIds(sex: Sex, age: Int): List<Int>
    fun findBranchDto(id: Int): BranchDTO?
}
