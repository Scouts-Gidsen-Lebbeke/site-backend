package be.sgl.backend.payment

interface PaymentApi {
    fun startCheckout(request: CheckoutRequest): String
    fun checkoutUrlOf(ownerType: String, ownerId: Int): String
    fun confirmationUrl(domain: String, payableId: Int?, confirmationToken: String): String
    fun refund(ownerType: String, ownerId: Int): Boolean
}
