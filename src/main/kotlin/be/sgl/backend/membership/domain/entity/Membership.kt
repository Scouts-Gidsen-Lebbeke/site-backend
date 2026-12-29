package be.sgl.backend.membership.domain.entity

import be.sgl.backend.shared.persistence.Auditable
import jakarta.persistence.*
import java.util.UUID

@Entity
class Membership() : Auditable() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Int? = null
    var paid: Boolean = false
    @Column(name = "registration_requested")
    var registrationRequested: Boolean = false
    var price: Double = 0.0
    @Column(name = "user_id")
    var userId: Int = 0
    @ManyToOne
    lateinit var period: MembershipPeriod
    @Column(name = "branch_id")
    var branchId: Int = 0
    @Column(name = "confirmation_token", unique = true, nullable = false, updatable = false, length = 36)
    var confirmationToken: String = UUID.randomUUID().toString()

    constructor(userId: Int, period: MembershipPeriod, branchId: Int, price: Double) : this() {
        this.userId = userId
        this.period = period
        this.branchId = branchId
        this.price = price
    }

    fun getDescription() = "Lidgeld $period"

    fun markPaid() = apply {
        paid = true
    }

    companion object {
        const val PAYMENT_OWNER = "MEMBERSHIP"
    }
}
