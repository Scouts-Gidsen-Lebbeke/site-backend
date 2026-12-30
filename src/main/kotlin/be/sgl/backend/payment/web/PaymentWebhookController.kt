package be.sgl.backend.payment.web

import be.sgl.backend.payment.application.usecase.UpdatePaymentStatus
import be.sgl.backend.shared.security.Public
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED_VALUE
import org.springframework.web.bind.annotation.CrossOrigin
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Payments", description = "Endpoints called by the payment provider.")
class PaymentWebhookController(
    private val updatePaymentStatus: UpdatePaymentStatus
) {

    @PostMapping(
        path = ["/payments/updatePayment", "/memberships/updatePayment", "/activities/updatePayment", "/events/updatePayment"],
        consumes = [APPLICATION_FORM_URLENCODED_VALUE]
    )
    @Public
    @CrossOrigin(origins = ["*"])
    @Operation(
        summary = "Trigger a payment update request",
        description = "Retrieves the payment based on the provided id and updates the payment status of the linked membership, activity or event registration. This call never fails (except on server errors), to avoid exposing payment data.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok")
        ]
    )
    fun updatePayment(@RequestParam id: String) {
        updatePaymentStatus.execute(id)
    }
}
