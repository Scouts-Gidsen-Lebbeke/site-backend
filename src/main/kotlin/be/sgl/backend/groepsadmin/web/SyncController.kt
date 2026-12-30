package be.sgl.backend.groepsadmin.web

import be.sgl.backend.groepsadmin.application.usecase.FindUnsyncedMembers
import be.sgl.backend.groepsadmin.application.usecase.FixNewExternalMemberId
import be.sgl.backend.groepsadmin.application.usecase.FixNoActiveMembership
import be.sgl.backend.groepsadmin.application.usecase.FixOpenExternalRegistration
import be.sgl.backend.groepsadmin.application.usecase.FixUnmatchedExternalFunctions
import be.sgl.backend.groepsadmin.application.usecase.SyncMembers
import be.sgl.backend.groepsadmin.application.usecase.SyncUser
import be.sgl.backend.groepsadmin.application.usecase.SyncUsers
import be.sgl.backend.groepsadmin.web.dto.ExternalMember
import be.sgl.backend.shared.security.OnlyAdmin
import be.sgl.backend.shared.security.Public
import be.sgl.backend.shared.sse.SseService
import be.sgl.backend.shared.util.ForExternalOrganization
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.MediaType.APPLICATION_JSON_VALUE
import org.springframework.http.MediaType.TEXT_PLAIN_VALUE
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping

@Controller
@ForExternalOrganization
@RequestMapping("/sync")
class SyncController(
    private val sseService: SseService,
    private val syncUsers: SyncUsers,
    private val syncUser: SyncUser,
    private val syncMembers: SyncMembers,
    private val findUnsyncedMembers: FindUnsyncedMembers,
    private val fixOpenExternalRegistration: FixOpenExternalRegistration,
    private val fixNewExternalMemberId: FixNewExternalMemberId,
    private val fixUnmatchedExternalFunctions: FixUnmatchedExternalFunctions,
    private val fixNoActiveMembership: FixNoActiveMembership,
    @Value("\${organization.external.id}")
    private val externalOrganizationId: String
) {

    @PutMapping("/users")
    @OnlyAdmin
    @Operation(
        summary = "Fetch all external data for all currently known users, and optionally create new users for unknown external ones",
        responses = [
            ApiResponse(responseCode = "200", description = "SSE stream established", content = [Content(mediaType = TEXT_PLAIN_VALUE)])
        ]
    )
    fun fetchExternalDataForAllUsers(): String {
        return sseService.schedule(syncUsers::execute)
    }

    @PutMapping("/user/{username}")
    @OnlyAdmin
    @Operation(
        summary = "Fetch all external data for a currently known user, identified with the given username",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok")
        ]
    )
    fun fetchExternalDataForUser(@PathVariable username: String) {
        syncUser.execute(username)
    }

    @PostMapping("/members")
    @OnlyAdmin
    @Operation(
        summary = "Synchronize the external state of all members",
        description = "Compares the internal role and membership state with the externally known users and their assigned functions, and synchronize missing and obsolete links.",
        responses = [
            ApiResponse(responseCode = "200", description = "SSE stream established", content = [Content(mediaType = TEXT_PLAIN_VALUE)])
        ]
    )
    fun syncMembers(): String {
        return sseService.schedule(syncMembers::execute)
    }

    @GetMapping("/members")
    @OnlyAdmin
    @Operation(
        summary = "Get all out-of-sync members",
        description = "Compares the internal role and membership state with the externally known users and their assigned functions, and return the non-matching members.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(type = "array", implementation = ExternalMember::class))]),
        ]
    )
    fun getUnsyncedMembers(): ResponseEntity<List<ExternalMember>> {
        return ResponseEntity.ok(findUnsyncedMembers.execute())
    }

    @GetMapping("/external-id")
    @Public
    @Operation(
        summary = "Retrieve the configured external organization id",
        description = "Returns the organization id used for external synchronization. This endpoint is only reachable if the id is indeed present.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(mediaType = TEXT_PLAIN_VALUE)])
        ]
    )
    fun getExternalId(): ResponseEntity<String> {
        return ResponseEntity.ok(externalOrganizationId)
    }

    @PostMapping("/member/{userId}/open-external-registration/{requestId}")
    @OnlyAdmin
    fun syncMemberWithOpenExternalRegistration(@PathVariable userId: Int, @PathVariable requestId: String): ResponseEntity<Unit> {
        if (fixOpenExternalRegistration.execute(userId, requestId)) {
            return ResponseEntity.noContent().build()
        }
        return ResponseEntity.badRequest().build()
    }

    @PostMapping("/member/{userId}/new-external-member-id")
    @OnlyAdmin
    fun synMemberWithNewExternalMemberId(@PathVariable userId: Int): ResponseEntity<Unit> {
        if (fixNewExternalMemberId.execute(userId)) {
            return ResponseEntity.noContent().build()
        }
        return ResponseEntity.badRequest().build()
    }

    @PostMapping("/member/{userId}/unmatched-external-functions")
    @OnlyAdmin
    @Operation(summary = "Match the external functions with the current internal roles")
    fun syncMemberWithUnmatchedExternalFunctions(@PathVariable userId: Int): ResponseEntity<Unit> {
        fixUnmatchedExternalFunctions.execute(userId)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/member/{userId}/no-active-membership")
    @OnlyAdmin
    @Operation(summary = "Remove all external roles")
    fun syncMemberWithNoActiveMembership(@RequestBody externalMember: ExternalMember): ResponseEntity<Unit> {
        fixNoActiveMembership.execute(externalMember)
        return ResponseEntity.noContent().build()
    }
}
