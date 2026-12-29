package be.sgl.backend.payment.domain.entity

import be.sgl.backend.payment.domain.PaymentStatus

object PaymentTestMother {

    fun payment() = PaymentBuilder()

    class PaymentBuilder {
        private var ownerType = "ACTIVITY_REGISTRATION"
        private var ownerId = 1
        private var amount = 10.0
        private var description = "paymentDescription"
        private var providerPaymentId: String? = "tr_provider"
        private var status = PaymentStatus.OPEN

        fun ownerType(ownerType: String) = apply { this.ownerType = ownerType }

        fun ownerId(ownerId: Int) = apply { this.ownerId = ownerId }

        fun amount(amount: Double) = apply { this.amount = amount }

        fun description(description: String) = apply { this.description = description }

        fun providerPaymentId(providerPaymentId: String?) = apply { this.providerPaymentId = providerPaymentId }

        fun status(status: PaymentStatus) = apply { this.status = status }

        fun build() = Payment(ownerType, ownerId, amount, description, providerPaymentId, status)
    }
}
