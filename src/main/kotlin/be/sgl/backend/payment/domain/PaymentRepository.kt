package be.sgl.backend.payment.domain

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface PaymentRepository : JpaRepository<Payment, Int> {
    fun findByProviderPaymentId(providerPaymentId: String): Payment?
    fun findByOwnerTypeAndOwnerId(ownerType: String, ownerId: Int): Payment?
}
