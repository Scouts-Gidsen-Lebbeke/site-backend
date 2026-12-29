package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.util.Usecase

@Usecase
class RefundOrRemoveActivityRegistration(
    private val registrationRepository: ActivityRegistrationRepository,
    private val removeRefundedActivityRegistration: RemoveRefundedActivityRegistration,
    private val paymentApi: PaymentApi,
    private val alertLogger: AlertLogger
) {

    fun execute(registration: ActivityRegistration) {
        if (registration.price > 0) {
            if (paymentApi.refund(ActivityRegistration.PAYMENT_OWNER, registration.id!!)) {
                registration.markRefunded()
                registrationRepository.save(registration)
                return
            }
            alertLogger.alert(AlertCode.REFUND_NOT_ISSUED) { "No refund possible for paid activity registration #${registration.id}, removed it without refund" }
        }
        removeRefundedActivityRegistration.execute(registration, 0.0)
    }
}
