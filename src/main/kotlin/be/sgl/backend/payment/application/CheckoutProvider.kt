package be.sgl.backend.payment.application

import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.domain.Payment

interface CheckoutProvider {
    fun createRedirectUrl(domain: String, payableId: Int?, ownerId: Int): String
    fun createCheckoutUrl(customer: Customer, payment: Payment, domain: String, payableId: Int?): String
    fun getCheckoutUrl(payment: Payment): String
    fun getPaymentStatusById(providerPaymentId: String): SimplifiedPaymentStatus
    fun refundPayment(payment: Payment): Boolean
    fun getRefundCost(payment: Payment) = 1.0
}
