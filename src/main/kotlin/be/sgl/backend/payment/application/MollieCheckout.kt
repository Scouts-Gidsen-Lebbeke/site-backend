package be.sgl.backend.payment.application

import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.domain.PaymentStatus as OwnPaymentStatus
import be.sgl.backend.payment.domain.entity.Payment
import be.sgl.backend.shared.util.appendRequestParameters
import be.woutschoovaerts.mollie.Client
import be.woutschoovaerts.mollie.data.common.Amount
import be.woutschoovaerts.mollie.data.customer.CustomerRequest
import be.woutschoovaerts.mollie.data.customer.CustomerResponse
import be.woutschoovaerts.mollie.data.payment.PaymentMethod
import be.woutschoovaerts.mollie.data.payment.PaymentRequest
import be.woutschoovaerts.mollie.data.payment.PaymentStatus
import be.woutschoovaerts.mollie.data.refund.RefundRequest
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.util.*

@Service
@ConditionalOnBean(Client::class)
class MollieCheckout : CheckoutProvider {

    @Autowired
    private lateinit var mollieApiClient: Client
    @Value("\${spring.application.base-url}")
    private lateinit var baseUrl: String
    @Value("\${spring.application.public-base-url}")
    private lateinit var publicBaseUrl: String

    override fun createRedirectUrl(domain: String, payableId: Int?, confirmationToken: String): String {
        return appendRequestParameters("$baseUrl/$domain/confirmation.html", "id" to payableId, "order_id" to confirmationToken)
    }

    override fun createCheckoutUrl(customer: Customer, payment: Payment, domain: String, payableId: Int?, confirmationToken: String): String {
        val customerId = customer.id ?: createCustomer(customer).id
        val request = PaymentRequest.builder()
            .customerId(Optional.ofNullable(customerId))
            .amount(Amount.builder()
                .value(BigDecimal(payment.amount))
                .currency("EUR")
                .build())
            .method(Optional.of(listOf(PaymentMethod.BANCONTACT)))
            .description(payment.description)
            .redirectUrl(createRedirectUrl(domain, payableId, confirmationToken))
            .webhookUrl(Optional.of("$publicBaseUrl/api/payments/updatePayment"))
            .metadata(mapOf("order_id" to payment.ownerId))
            .build()
        val paymentResponse = mollieApiClient.payments().createPayment(request)
        payment.providerPaymentId = paymentResponse.id
        return paymentResponse.links.checkout.href
    }

    private fun createCustomer(customer: Customer): CustomerResponse {
        val request = CustomerRequest.builder()
            .name(Optional.of(customer.name))
            .email(Optional.of(customer.email))
            .build()
        return mollieApiClient.customers().createCustomer(request)
    }

    override fun getCheckoutUrl(payment: Payment): String {
        val providerPaymentId = checkNotNull(payment.providerPaymentId)
        return mollieApiClient.payments().getPayment(providerPaymentId).links.checkout.href
    }

    override fun getPaymentStatusById(providerPaymentId: String): SimplifiedPaymentStatus {
        val payment = mollieApiClient.payments().getPayment(providerPaymentId)
        if (hasRefunds(providerPaymentId)) {
            if (payment.amountRefunded.isPresent && payment.amountRefunded.get().value > BigDecimal.ZERO) {
                return SimplifiedPaymentStatus.REFUNDED
            }
            return SimplifiedPaymentStatus.ONGOING
        }
        return when (payment.status) {
            PaymentStatus.PAID -> SimplifiedPaymentStatus.PAID
            PaymentStatus.CANCELED, PaymentStatus.EXPIRED, PaymentStatus.FAILED -> SimplifiedPaymentStatus.CANCELLED
            else -> SimplifiedPaymentStatus.ONGOING
        }
    }

    private fun hasRefunds(providerPaymentId: String): Boolean {
        return mollieApiClient.refunds().listRefunds(providerPaymentId).count > 0
    }

    override fun refundPayment(payment: Payment): Boolean {
        check(payment.status == OwnPaymentStatus.PAID)
        val refundPrice = (payment.amount - getRefundCost(payment))
        if (refundPrice <= 0.0) return false
        val request = RefundRequest.builder()
            .description(Optional.of(payment.description))
            .amount(Amount.builder()
                .value(BigDecimal(refundPrice))
                .currency("EUR")
                .build()
            ).build()
        mollieApiClient.refunds().createRefund(payment.providerPaymentId, request)
        return true
    }
}