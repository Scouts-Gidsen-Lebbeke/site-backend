package be.sgl.backend.payment

data class PaymentConfirmationDTO(val description: String, val price: Double, val paid: Boolean)
