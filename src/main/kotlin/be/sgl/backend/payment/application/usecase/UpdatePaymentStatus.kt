package be.sgl.backend.payment.application.usecase

import be.sgl.backend.payment.PaymentCanceled
import be.sgl.backend.payment.PaymentCompleted
import be.sgl.backend.payment.PaymentRefunded
import be.sgl.backend.payment.application.CheckoutProvider
import be.sgl.backend.payment.application.SimplifiedPaymentStatus
import be.sgl.backend.payment.domain.PaymentStatus
import be.sgl.backend.payment.domain.entity.Payment
import be.sgl.backend.payment.domain.repository.PaymentRepository
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.context.ApplicationEventPublisher
import org.springframework.transaction.annotation.Transactional

@Usecase
class UpdatePaymentStatus(
    private val paymentRepository: PaymentRepository,
    private val checkoutProvider: CheckoutProvider,
    private val eventPublisher: ApplicationEventPublisher
) {

    private val logger = KotlinLogging.logger {}

    @Transactional
    fun execute(providerPaymentId: String) {
        logger.debug { "Update payment request for payment $providerPaymentId..." }
        val payment = paymentRepository.findByProviderPaymentId(providerPaymentId)
        if (payment == null) {
            logger.warn { "Payment $providerPaymentId not found!" }
            return
        }
        when (checkoutProvider.getPaymentStatusById(providerPaymentId)) {
            SimplifiedPaymentStatus.PAID -> markPaid(payment)
            SimplifiedPaymentStatus.CANCELLED -> markCanceled(payment)
            SimplifiedPaymentStatus.REFUNDED -> markRefunded(payment)
            SimplifiedPaymentStatus.ONGOING -> logger.debug { "Payment $providerPaymentId is still ongoing" }
        }
    }

    private fun markPaid(payment: Payment) {
        if (payment.status == PaymentStatus.PAID) {
            logger.info { "Paid payment update received for payment already marked as paid, skipped." }
            return
        }
        payment.status = PaymentStatus.PAID
        paymentRepository.save(payment)
        eventPublisher.publishEvent(PaymentCompleted(payment.ownerType, payment.ownerId))
    }

    private fun markCanceled(payment: Payment) {
        check(payment.status != PaymentStatus.PAID) { "This payment should never have been marked as paid!" }
        if (payment.status == PaymentStatus.CANCELED) {
            logger.info { "Cancelled payment update received for payment already marked as canceled, skipped." }
            return
        }
        payment.status = PaymentStatus.CANCELED
        paymentRepository.save(payment)
        eventPublisher.publishEvent(PaymentCanceled(payment.ownerType, payment.ownerId))
    }

    private fun markRefunded(payment: Payment) {
        if (payment.status == PaymentStatus.REFUNDED) {
            logger.info { "Refunded payment update received for payment already marked as refunded, skipped." }
            return
        }
        payment.status = PaymentStatus.REFUNDED
        paymentRepository.save(payment)
        val refundedAmount = (payment.amount - checkoutProvider.getRefundCost(payment)).coerceAtLeast(0.0)
        eventPublisher.publishEvent(PaymentRefunded(payment.ownerType, payment.ownerId, refundedAmount))
    }
}
