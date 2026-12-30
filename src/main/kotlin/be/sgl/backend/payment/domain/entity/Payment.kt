package be.sgl.backend.payment.domain.entity

import be.sgl.backend.payment.domain.PaymentStatus
import be.sgl.backend.shared.persistence.Auditable
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id

@Entity
class Payment() : Auditable() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Int? = null
    lateinit var ownerType: String
    var ownerId: Int = 0
    var amount: Double = 0.0
    lateinit var description: String
    var providerPaymentId: String? = null
    @Enumerated(EnumType.STRING)
    var status: PaymentStatus = PaymentStatus.OPEN

    constructor(
        ownerType: String,
        ownerId: Int,
        amount: Double,
        description: String,
        providerPaymentId: String? = null,
        status: PaymentStatus = PaymentStatus.OPEN
    ) : this() {
        this.ownerType = ownerType
        this.ownerId = ownerId
        this.amount = amount
        this.description = description
        this.providerPaymentId = providerPaymentId
        this.status = status
    }
}
