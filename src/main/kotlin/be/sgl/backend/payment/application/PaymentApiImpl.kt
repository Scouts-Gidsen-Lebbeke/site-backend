package be.sgl.backend.payment.application

import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.payment.domain.PaymentStatus
import be.sgl.backend.payment.domain.entity.Payment
import be.sgl.backend.payment.domain.repository.PaymentRepository
import mu.KotlinLogging
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Component
class PaymentApiImpl(
    private val paymentRepository: PaymentRepository,
    private val checkoutProvider: CheckoutProvider
) : PaymentApi {

    private val logger = KotlinLogging.logger {}

    @Transactional
    override fun startCheckout(request: CheckoutRequest): String {
        check(paymentRepository.findByOwnerTypeAndOwnerId(request.ownerType, request.ownerId) == null) {
            "A payment already exists for ${request.ownerType} #${request.ownerId}!"
        }
        val payment = paymentRepository.save(Payment(request.ownerType, request.ownerId, request.amount, request.description))
        val checkoutUrl = checkoutProvider.createCheckoutUrl(request.customer, payment, request.domain, request.payableId, request.confirmationToken)
        logger.info { "${request.ownerType} #${request.ownerId} linked to payment ${payment.providerPaymentId}" }
        paymentRepository.save(payment)
        return checkoutUrl
    }

    @Transactional(readOnly = true)
    override fun checkoutUrlOf(ownerType: String, ownerId: Int): String {
        val payment = checkNotNull(paymentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId)) {
            "No payment found for $ownerType #$ownerId!"
        }
        return checkoutProvider.getCheckoutUrl(payment)
    }

    override fun confirmationUrl(domain: String, payableId: Int?, confirmationToken: String): String {
        return checkoutProvider.createRedirectUrl(domain, payableId, confirmationToken)
    }

    @Transactional
    override fun refund(ownerType: String, ownerId: Int): Boolean {
        val payment = paymentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId) ?: return false
        check(payment.status == PaymentStatus.PAID) { "Only a paid payment can be refunded!" }
        if (!checkoutProvider.refundPayment(payment)) return false
        payment.status = PaymentStatus.REFUNDING
        paymentRepository.save(payment)
        return true
    }
}
