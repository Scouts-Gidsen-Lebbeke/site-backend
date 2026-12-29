package be.sgl.backend.payment

data class PaymentCompleted(val ownerType: String, val ownerId: Int)

data class PaymentCanceled(val ownerType: String, val ownerId: Int)

data class PaymentRefunded(val ownerType: String, val ownerId: Int, val refundedAmount: Double)
