package be.sgl.backend.payment.application

import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.domain.entity.Payment

interface CheckoutProvider {
    fun createRedirectUrl(domain: String, payableId: Int?, confirmationToken: String): String
    fun createCheckoutUrl(customer: Customer, payment: Payment, domain: String, payableId: Int?, confirmationToken: String): String
    fun getCheckoutUrl(payment: Payment): String
    fun getPaymentStatusById(providerPaymentId: String): SimplifiedPaymentStatus
    fun refundPayment(payment: Payment): Boolean
    fun getRefundCost(payment: Payment) = 1.0
}
