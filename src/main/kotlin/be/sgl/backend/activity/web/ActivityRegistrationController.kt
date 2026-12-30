package be.sgl.backend.activity.web

import be.sgl.backend.activity.application.ActivityRegistrationService
import be.sgl.backend.activity.application.usecase.CancelActivityRegistration
import be.sgl.backend.activity.application.usecase.CompleteActivityRegistration
import be.sgl.backend.activity.application.usecase.RegisterForActivity
import be.sgl.backend.activity.web.dto.ActivityRegistrationDTO
import be.sgl.backend.activity.web.dto.ActivityRegistrationStatusDTO
import be.sgl.backend.payment.PaymentConfirmationDTO
import be.sgl.backend.payment.PaymentUrl
import be.sgl.backend.shared.config.CustomUserDetails
import be.sgl.backend.shared.security.OnlyAuthenticated
import be.sgl.backend.shared.security.OnlyStaff
import be.sgl.backend.shared.security.Public
import io.github.wimdeblauwe.errorhandlingspringbootstarter.ApiErrorResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.MediaType.APPLICATION_JSON_VALUE
import org.springframework.http.MediaType.APPLICATION_PDF_VALUE
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.*

@Validated
@RestController
@RequestMapping("/activities")
@Tag(name = "Activity", description = "Endpoints for managing activities and registering users at these activities.")
class ActivityRegistrationController(
    private val registrationService: ActivityRegistrationService,
    private val registerForActivity: RegisterForActivity,
    private val completeActivityRegistration: CompleteActivityRegistration,
    private val cancelActivityRegistration: CancelActivityRegistration
) {

    @GetMapping("/{id}/registrations")
    @OnlyStaff
    @Operation(
        summary = "Get all registrations for the given activity",
        description = "Returns a list of all valid (i.e. paid and not cancelled) registrations for the given activity.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(type = "array", implementation = ActivityRegistrationDTO::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getAllRegistrationsForActivity(@PathVariable id: Int): ResponseEntity<List<ActivityRegistrationDTO>> {
        return ResponseEntity.ok(registrationService.getAllRegistrationsForActivity(id))
    }

    @GetMapping("/registrations")
    @OnlyAuthenticated
    @Operation(
        summary = "Get all activity registrations for the current user",
        description = "Returns a list of all valid (i.e. paid and not cancelled) activity registrations for the given user.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(type = "array", implementation = ActivityRegistrationDTO::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getAllRegistrationsForCurrentUser(@AuthenticationPrincipal userDetails: CustomUserDetails): ResponseEntity<List<ActivityRegistrationDTO>> {
        return ResponseEntity.ok(registrationService.getAllRegistrationsForUser(userDetails.username))
    }

    @GetMapping("/registrations/{confirmationToken}", produces = [APPLICATION_JSON_VALUE])
    @Public
    @Operation(
        summary = "Get the payment status of an activity registration",
        description = "Returns the payment status of the registration identified with the confirmation token from the payment redirect. Contains no personal data.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = PaymentConfirmationDTO::class))]),
            ApiResponse(responseCode = "404", description = "Unknown token", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getConfirmation(@PathVariable confirmationToken: String): PaymentConfirmationDTO {
        return registrationService.getConfirmation(confirmationToken)
    }

    @GetMapping("/{id}/status")
    @OnlyAuthenticated
    @Operation(
        summary = "Get the registration status for the current user",
        description = "Returns the registration status for the current user and the activity identified with the given id.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ActivityRegistrationStatusDTO::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getRegistrationStatusForCurrentUser(@PathVariable id: Int, @AuthenticationPrincipal userDetails: CustomUserDetails): ResponseEntity<ActivityRegistrationStatusDTO> {
        return ResponseEntity.ok(registrationService.getStatusForActivityAndUser(id, userDetails.username))
    }

    @GetMapping("/{id}/user/{username}/status")
    @OnlyStaff
    @Operation(
        summary = "Get the registration status for the given user",
        description = "Returns the registration status for the user with the provided username and the activity identified with the given id.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ActivityRegistrationStatusDTO::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getRegistrationStatusForUser(@PathVariable id: Int, @PathVariable username: String): ResponseEntity<ActivityRegistrationStatusDTO> {
        return ResponseEntity.ok(registrationService.getStatusForActivityAndUser(id, username))
    }

    @PostMapping("/{id}/register/{restrictionId}")
    @OnlyAuthenticated
    @Operation(
        summary = "Register the current user to the given activity",
        description = "Creates a registration to the given activity for the current user (if allowed) and returns the payment url.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = PaymentUrl::class))]),
            ApiResponse(responseCode = "400", description = "Registration isn't possible", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun registerCurrentUser(@PathVariable id: Int, @PathVariable restrictionId: Int, @AuthenticationPrincipal userDetails: CustomUserDetails, @RequestBody data: String): ResponseEntity<PaymentUrl> {
        val url = registerForActivity.execute(restrictionId, userDetails.username, data)
        return ResponseEntity.ok(PaymentUrl(url))
    }

    @PostMapping("/{id}/user/{username}/register/{restrictionId}")
    @OnlyStaff
    @Operation(
        summary = "Register the given user to the given activity",
        description = "Creates a registration to the given activity for the given user (if allowed) and returns the payment url.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = PaymentUrl::class))]),
            ApiResponse(responseCode = "400", description = "Registration isn't possible", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun registerUser(@PathVariable id: Int, @PathVariable username: String, @PathVariable restrictionId: Int, @RequestBody(required = false) data: String?): ResponseEntity<PaymentUrl> {
        val url = registerForActivity.execute(restrictionId, username, data)
        return ResponseEntity.ok(PaymentUrl(url))
    }

    @PatchMapping("/registrations/{registrationId}/complete")
    @OnlyStaff
    @Operation(
        summary = "Mark an activity registration as completed",
        description = "Retrieves the registration based on the provided id and marks it as completed. Also notifies the linked member if configured.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok"),
            ApiResponse(responseCode = "400", description = "Registration isn't paid", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun markCompleted(@PathVariable registrationId: Int): ResponseEntity<Unit> {
        completeActivityRegistration.execute(registrationId)
        return ResponseEntity.ok().build()
    }

    @DeleteMapping("/registrations/{registrationId}")
    @OnlyAuthenticated
    @Operation(
        summary = "Refund an activity registration",
        description = "Retrieves the registration based on the provided id and create a payment refund.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok"),
            ApiResponse(responseCode = "400", description = "Registration isn't eligible for cancellation", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun cancelRegistration(@PathVariable registrationId: Int, @AuthenticationPrincipal userDetails: CustomUserDetails): ResponseEntity<Unit> {
        cancelActivityRegistration.executeFor(registrationId, userDetails.username)
        return ResponseEntity.ok().build()
    }

    @GetMapping("/registrations/{registrationId}/certificate")
    @OnlyAuthenticated
    @Operation(
        summary = "Generate the participation certificate",
        description = "Returns a pdf with a participation certificate for the completed registration identified with the given id. Only available to the member and staff.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = APPLICATION_PDF_VALUE)]),
            ApiResponse(responseCode = "400", description = "Registration isn't completed", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getCertificateForRegistration(@PathVariable registrationId: Int, @AuthenticationPrincipal userDetails: CustomUserDetails): ResponseEntity<ByteArray> {
        val form = registrationService.getCertificateForRegistration(registrationId, userDetails.username)
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"form.pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(form)
    }

    @GetMapping("/registrations/{registrationId}/payment")
    @OnlyAuthenticated
    @Operation(
        summary = "Get the payment url for this activity",
        description = "Returns the payment url for the open registration identified with the given id. Only available to the member and staff.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = APPLICATION_PDF_VALUE)]),
            ApiResponse(responseCode = "400", description = "Registration is already paid", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getPaymentUrlForRegistration(@PathVariable registrationId: Int, @AuthenticationPrincipal userDetails: CustomUserDetails): ResponseEntity<PaymentUrl> {
        return ResponseEntity.ok(PaymentUrl(registrationService.getPaymentForRegistration(registrationId, userDetails.username)))
    }
}