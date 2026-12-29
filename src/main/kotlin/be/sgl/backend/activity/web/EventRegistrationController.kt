package be.sgl.backend.activity.web

import be.sgl.backend.activity.application.EventRegistrationService
import be.sgl.backend.activity.application.usecase.CancelEventRegistration
import be.sgl.backend.activity.application.usecase.CompleteEventRegistration
import be.sgl.backend.activity.application.usecase.RegisterForEvent
import be.sgl.backend.activity.web.dto.CreateEventRegistrationRequest
import be.sgl.backend.activity.web.dto.EventRegistrationDTO
import be.sgl.backend.payment.PaymentConfirmationDTO
import be.sgl.backend.payment.PaymentUrl
import be.sgl.backend.shared.config.CustomUserDetails
import be.sgl.backend.shared.security.OnlyStaff
import be.sgl.backend.shared.security.Public
import io.github.wimdeblauwe.errorhandlingspringbootstarter.ApiErrorResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.MediaType.APPLICATION_JSON_VALUE
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.*
import java.util.UUID

@Validated
@RestController
@RequestMapping("/events")
@Tag(name = "Event registrations", description = "Endpoints for managing event registrations.")
class EventRegistrationController(
    private val registrationService: EventRegistrationService,
    private val registerForEvent: RegisterForEvent,
    private val completeEventRegistration: CompleteEventRegistration,
    private val cancelEventRegistration: CancelEventRegistration
) {

    @GetMapping("/{id}/registrations", produces = [APPLICATION_JSON_VALUE])
    @OnlyStaff
    @Operation(
        summary = "Get all registrations for the given event",
        description = "Returns a list of all valid (i.e. paid and not cancelled) registrations for the given event.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(array = ArraySchema(schema = Schema(implementation = EventRegistrationDTO::class)))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getAllRegistrationsForActivity(@PathVariable id: Int): List<EventRegistrationDTO> {
        return registrationService.getAllRegistrationsForEvent(id)
    }

    @GetMapping("/registrations/{confirmationToken}", produces = [APPLICATION_JSON_VALUE])
    @Public
    @Operation(
        summary = "Get the payment status of an event registration",
        description = "Returns the payment status of the registration identified with the confirmation token from the payment redirect. Contains no personal data.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(schema = Schema(implementation = PaymentConfirmationDTO::class))]),
            ApiResponse(responseCode = "404", description = "Unknown token", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getConfirmation(@PathVariable confirmationToken: String): PaymentConfirmationDTO {
        return registrationService.getConfirmation(confirmationToken)
    }

    @PostMapping("/{id}/register", consumes = [APPLICATION_JSON_VALUE], produces = [APPLICATION_JSON_VALUE])
    @Public
    @Operation(
        summary = "Create a registration for the given event",
        description = "Creates a registration for the event with the given id and data and returns the payment url.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(schema = Schema(implementation = PaymentUrl::class))]),
            ApiResponse(responseCode = "400", description = "Registration isn't possible", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun register(@PathVariable id: Int, @AuthenticationPrincipal userDetails: CustomUserDetails?, @Valid @RequestBody request: CreateEventRegistrationRequest): PaymentUrl {
        val url = registerForEvent.execute(id, request, userDetails?.username)
        return PaymentUrl(url)
    }

    @PatchMapping("/registrations/{registrationId}/complete", produces = [APPLICATION_JSON_VALUE])
    @OnlyStaff
    @Operation(
        summary = "Mark an event registration as completed",
        description = "Retrieves the registration based on the provided id and marks it as completed. Also notifies the linked customer if configured.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok"),
            ApiResponse(responseCode = "400", description = "Registration isn't paid", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun markCompleted(@PathVariable registrationId: Int) {
        completeEventRegistration.execute(registrationId)
    }

    @DeleteMapping("/registrations/{registrationId}", produces = [APPLICATION_JSON_VALUE])
    @OnlyStaff
    @Operation(
        summary = "Refund an event registration",
        description = "Retrieves the registration based on the provided id and create a payment refund.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok"),
            ApiResponse(responseCode = "400", description = "Registration isn't eligible for cancellation", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun cancelRegistration(@PathVariable registrationId: Int) {
        cancelEventRegistration.execute(registrationId)
    }

    @DeleteMapping("/registrations/cancel/{cancelToken}", produces = [APPLICATION_JSON_VALUE])
    @Public
    @Operation(
        summary = "Refund an event registration via its cancellation link",
        description = "Retrieves the registration based on the secret cancellation token (sent to the registrant by e-mail) and creates a payment refund. No login is needed: knowing the token proves ownership.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok"),
            ApiResponse(responseCode = "400", description = "Registration isn't eligible for cancellation", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid token", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun cancelRegistrationByToken(@PathVariable cancelToken: UUID) {
        cancelEventRegistration.executeByToken(cancelToken.toString())
    }
}