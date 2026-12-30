package be.sgl.backend.payment.application

import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.domain.entity.Payment
import be.sgl.backend.shared.util.WhenNotBlank
import org.springframework.stereotype.Service

@Service
@WhenNotBlank("payconiq.api.key")
class PayconiqCheckout : CheckoutProvider {

    override fun createRedirectUrl(domain: String, payableId: Int?, confirmationToken: String): String {
        TODO("Not yet implemented")
    }

    override fun createCheckoutUrl(customer: Customer, payment: Payment, domain: String, payableId: Int?, confirmationToken: String): String {
        TODO("Not yet implemented")
    }

    override fun getCheckoutUrl(payment: Payment): String {
        TODO("Not yet implemented")
    }

    override fun getPaymentStatusById(providerPaymentId: String): SimplifiedPaymentStatus {
        TODO("Not yet implemented")
    }

    override fun refundPayment(payment: Payment): Boolean {
        TODO("Not yet implemented")
    }
}
