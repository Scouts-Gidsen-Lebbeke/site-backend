package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.util.Usecase

@Usecase
class RefundOrRemoveEventRegistration(
    private val registrationRepository: EventRegistrationRepository,
    private val removeRefundedEventRegistration: RemoveRefundedEventRegistration,
    private val paymentApi: PaymentApi,
    private val alertLogger: AlertLogger
) {

    fun execute(registration: EventRegistration) {
        if (registration.price > 0) {
            if (paymentApi.refund(EventRegistration.PAYMENT_OWNER, registration.id!!)) {
                registration.markRefunded()
                registrationRepository.save(registration)
                return
            }
            alertLogger.alert(AlertCode.REFUND_NOT_ISSUED) { "No refund possible for paid event registration #${registration.id}, removed it without refund" }
        }
        removeRefundedEventRegistration.execute(registration, 0.0)
    }
}
