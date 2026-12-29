package be.sgl.backend.entity.membership

import be.sgl.backend.entity.Purchase
import be.sgl.backend.organization.domain.Branch
import be.sgl.backend.people.domain.User
import jakarta.persistence.Entity
import jakarta.persistence.ManyToOne

@Entity
class Membership() : Purchase() {
    @ManyToOne
    lateinit var user: User
    @ManyToOne
    lateinit var period: MembershipPeriod
    @ManyToOne
    lateinit var branch: Branch

    constructor(user: User, period: MembershipPeriod, branch: Branch, price: Double) : this() {
        this.user = user
        this.period = period
        this.branch = branch
        this.price = price
    }

    override fun getDescription() = "Lidgeld $period"

    companion object {
        const val PAYMENT_OWNER = "MEMBERSHIP"
    }
}