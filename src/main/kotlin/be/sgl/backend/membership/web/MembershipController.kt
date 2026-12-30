package be.sgl.backend.membership.web

import be.sgl.backend.membership.application.MembershipService
import be.sgl.backend.membership.web.dto.MembershipDTO
import be.sgl.backend.membership.web.dto.UserRegistrationDTO
import be.sgl.backend.payment.PaymentConfirmationDTO
import be.sgl.backend.payment.PaymentUrl
import be.sgl.backend.shared.config.CustomUserDetails
import be.sgl.backend.shared.security.OnlyAuthenticated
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
@RequestMapping("/memberships")
@Tag(name = "Memberships", description = "Endpoints for creating memberships for users.")
class MembershipController(
    private val membershipService: MembershipService
) {

    @GetMapping(produces = [APPLICATION_JSON_VALUE])
    @OnlyAuthenticated
    @Operation(
        summary = "Get all memberships for the current user",
        description = "Returns a list of all valid (i.e. paid and not cancelled) memberships for the given user.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(array = ArraySchema(schema = Schema(implementation = MembershipDTO::class)))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getAllMembershipsForCurrentUser(@AuthenticationPrincipal userDetails: CustomUserDetails): List<MembershipDTO> {
        return membershipService.getAllMembershipsForUser(userDetails.username)
    }

    @GetMapping("/current", produces = [APPLICATION_JSON_VALUE])
    @OnlyAuthenticated
    @Operation(
        summary = "Get the current membership for the current user",
        description = "Returns the paid membership linked to the current period for the current user.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(schema = Schema(implementation = MembershipDTO::class))]),
            ApiResponse(responseCode = "204", description = "Not found")
        ]
    )
    fun getCurrentMembershipForCurrentUser(@AuthenticationPrincipal userDetails: CustomUserDetails): ResponseEntity<MembershipDTO> {
        val currentMembership = membershipService.getCurrentMembershipForUser(userDetails.username)
        return currentMembership?.let { ResponseEntity.ok(it) } ?: ResponseEntity.noContent().build()
    }

    @GetMapping("/user/{username}/current", produces = [APPLICATION_JSON_VALUE])
    @OnlyStaff
    @Operation(
        summary = "Get the current membership for the given user",
        description = "Returns the paid membership linked to the current period for the user identified with the given username.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(schema = Schema(implementation = MembershipDTO::class))]),
            ApiResponse(responseCode = "204", description = "Not found")
        ]
    )
    fun getCurrentMembershipForUser(@PathVariable username: String): ResponseEntity<MembershipDTO> {
        val currentMembership = membershipService.getCurrentMembershipForUser(username)
        return currentMembership?.let { ResponseEntity.ok(it) } ?: ResponseEntity.noContent().build()
    }

    @GetMapping("/branch/{branchId}", "/branch", produces = [APPLICATION_JSON_VALUE])
    @OnlyStaff
    @Operation(
        summary = "Get all current memberships for a branch",
        description = "Returns the memberships linked to the current membership period. If a branch is provided, only the memberships for this branch are listed",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(array = ArraySchema(schema = Schema(implementation = MembershipDTO::class)))]),
        ]
    )
    fun getAllMembershipsForBranch(@PathVariable(required = false) branchId: Int?): List<MembershipDTO> {
        return membershipService.getCurrentMembershipsForBranch(branchId)
    }

    @GetMapping("/{confirmationToken}", produces = [APPLICATION_JSON_VALUE])
    @Public
    @Operation(
        summary = "Get the payment status of a membership",
        description = "Returns the payment status of the membership identified with the confirmation token from the payment redirect. Contains no personal data.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(schema = Schema(implementation = PaymentConfirmationDTO::class))]),
            ApiResponse(responseCode = "404", description = "Unknown token", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getConfirmation(@PathVariable confirmationToken: String): PaymentConfirmationDTO {
        return membershipService.getConfirmation(confirmationToken)
    }

    @PostMapping(produces = [APPLICATION_JSON_VALUE])
    @OnlyAuthenticated
    @Operation(
        summary = "Register the current user to the current membership period",
        description = "Creates a membership for the current membership period and the current user (if allowed) and returns the payment url.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(schema = Schema(implementation = PaymentUrl::class))]),
            ApiResponse(responseCode = "400", description = "Registration isn't possible", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun createMembershipForCurrentUser(@AuthenticationPrincipal userDetails: CustomUserDetails): PaymentUrl {
        val url = membershipService.createMembershipForExistingUser(userDetails.username)
        return PaymentUrl(url)
    }

    @PostMapping("/user/{username}", produces = [APPLICATION_JSON_VALUE])
    @OnlyStaff
    @Operation(
        summary = "Register a user to the current membership period",
        description = "Creates a membership for the current membership period and the user identified with the given username (if allowed) and returns the payment url.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(schema = Schema(implementation = PaymentUrl::class))]),
            ApiResponse(responseCode = "400", description = "Registration isn't possible", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun createMembershipForUser(@PathVariable username: String): PaymentUrl {
        val url = membershipService.createMembershipForExistingUser(username)
        return PaymentUrl(url)
    }

    @PostMapping("/register", consumes = [APPLICATION_JSON_VALUE], produces = [APPLICATION_JSON_VALUE])
    @Public
    @Operation(
        summary = "Register a new user to the current membership period",
        description = "Creates a membership for the current membership period and a new user created with the given request body (if allowed) and returns the payment url.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(schema = Schema(implementation = PaymentUrl::class))]),
            ApiResponse(responseCode = "400", description = "Bad registration format", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "400", description = "Registration isn't possible", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun createMembershipForNewUser(@Valid @RequestBody userRegistrationDTO: UserRegistrationDTO): PaymentUrl {
        val url = membershipService.createMembershipForNewUser(userRegistrationDTO)
        return PaymentUrl(url)
    }

    @GetMapping("/{id}/certificate", produces = [APPLICATION_PDF_VALUE, APPLICATION_JSON_VALUE])
    @OnlyAuthenticated
    @Operation(
        summary = "Generate the membership certificate",
        description = "Returns a pdf with a membership certificate for the membership identified with the given id. Only available to the member and staff.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = APPLICATION_PDF_VALUE)]),
            ApiResponse(responseCode = "400", description = "Membership isn't paid", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "Invalid id", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getCertificateForMembership(@PathVariable id: Int, @AuthenticationPrincipal userDetails: CustomUserDetails): ResponseEntity<ByteArray> {
        val form = membershipService.getCertificateForMembership(id, userDetails.username)
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"form.pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(form)
    }
}