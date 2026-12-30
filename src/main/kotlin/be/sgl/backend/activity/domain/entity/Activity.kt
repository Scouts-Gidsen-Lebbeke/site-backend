package be.sgl.backend.activity.domain.entity

import jakarta.persistence.*

@Entity
class Activity : Registrable() {
    var reductionFactor: Double = 3.0
    var siblingReduction: Double = 0.0
    @OneToMany(mappedBy = "activity", fetch = FetchType.EAGER, cascade = [CascadeType.ALL])
    var restrictions = mutableListOf<ActivityRestriction>()

    fun getRestrictionsForBranches(branchIds: Collection<Int>): List<ActivityRestriction> {
        return restrictions.filter { it.branchId in branchIds && !isBranchLimit(it) }
    }

    fun getBranchLimit(branchId: Int): Int? {
        return restrictions.find { it.branchId == branchId && isBranchLimit(it) }?.alternativeLimit
    }

    fun isBranchLimit(restriction: ActivityRestriction): Boolean {
        return restriction.name == null && restrictions.count { it.branchId == restriction.branchId } > 1
    }

    fun validateRestrictions(branchNames: Map<Int, String>) {
        for ((branchId, branchRestrictions) in restrictions.groupBy { it.branchId }) {
            val branch = branchNames[branchId] ?: "#$branchId"
            if (branchRestrictions.size == 1) continue
            if (branchRestrictions.size == 2) {
                check(branchRestrictions.all { it.name != null }) { "All restrictions should be named for branch $branch" }
                continue
            }
            val unnamed = branchRestrictions.filter { it.name == null }
            check(unnamed.size <= 1) { "At most one restriction (serving as branch limit) should be unnamed for branch $branch" }
            val branchLimit = unnamed.singleOrNull() ?: continue
            check(branchLimit.alternativeLimit != null) { "The single unnamed restriction (serving as branch limit) for branch $branch should have a limit" }
            check(branchLimit.alternativePrice == null) { "The single unnamed restriction (serving as branch limit) for branch $branch should not have a price" }
            check(branchLimit.alternativeStart == null) { "The single unnamed restriction (serving as branch limit) for branch $branch should not have a start date" }
            check(branchLimit.alternativeEnd == null) { "The single unnamed restriction (serving as branch limit) for branch $branch should not have an end date" }
        }
    }
}
