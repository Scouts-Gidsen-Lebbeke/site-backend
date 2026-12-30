package be.sgl.backend.payment

data class CheckoutRequest(
    val ownerType: String,
    val ownerId: Int,
    val amount: Double,
    val description: String,
    val customer: Customer,
    val domain: String,
    val payableId: Int?,
    val confirmationToken: String
)
