package be.sgl.backend.shared.config

import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.application.CheckoutProvider
import be.sgl.backend.payment.application.SimplifiedPaymentStatus
import be.sgl.backend.payment.domain.PaymentStatus
import be.sgl.backend.payment.domain.entity.Payment
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class MockedCheckoutProvider : CheckoutProvider {

    override fun createRedirectUrl(domain: String, payableId: Int?, confirmationToken: String): String {
        return DEFAULT_CHECKOUT_URL
    }

    override fun createCheckoutUrl(customer: Customer, payment: Payment, domain: String, payableId: Int?, confirmationToken: String): String {
        payment.providerPaymentId = "${SimplifiedPaymentStatus.PAID.name}-${UUID.randomUUID()}"
        return DEFAULT_CHECKOUT_URL
    }

    override fun getCheckoutUrl(payment: Payment): String {
        checkNotNull(payment.providerPaymentId)
        return DEFAULT_CHECKOUT_URL
    }

    override fun getPaymentStatusById(providerPaymentId: String): SimplifiedPaymentStatus {
        return SimplifiedPaymentStatus.valueOf(providerPaymentId.substringBefore("-"))
    }

    override fun refundPayment(payment: Payment): Boolean {
        check(payment.status == PaymentStatus.PAID)
        return true
    }

    companion object {
        private const val DEFAULT_CHECKOUT_URL = "http://localhost:8080/checkout"
    }
}
