package be.sgl.backend.access.web

import be.sgl.backend.access.application.UserRoleService
import be.sgl.backend.access.application.usecase.DeassignRoleFromUser
import be.sgl.backend.access.application.usecase.MarkUserAsAdmin
import be.sgl.backend.access.application.usecase.MarkUserAsStaff
import be.sgl.backend.access.web.dto.StaffLinkRequest
import be.sgl.backend.access.web.dto.UserRoleDTO
import be.sgl.backend.organization.BranchDTO
import be.sgl.backend.shared.config.CustomUserDetails
import be.sgl.backend.shared.security.OnlyAdmin
import be.sgl.backend.shared.security.OnlyAuthenticated
import io.github.wimdeblauwe.errorhandlingspringbootstarter.ApiErrorResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType.APPLICATION_JSON_VALUE
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.*

@Validated
@RestController
@RequestMapping("/user-roles")
@Tag(name = "User roles", description = "Endpoints for managing user roles.")
class UserRoleController(
    private val userRoleService: UserRoleService,
    private val markUserAsStaff: MarkUserAsStaff,
    private val markUserAsAdmin: MarkUserAsAdmin,
    private val deassignRoleFromUser: DeassignRoleFromUser
) {

    @GetMapping("/role/{roleId}", produces = [APPLICATION_JSON_VALUE])
    @OnlyAdmin
    @Operation(
        summary = "Get all user roles for the given role",
        description = "Returns a list of all user roles, filtered by the given role.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(array = ArraySchema(schema = Schema(implementation = UserRoleDTO::class)))])
        ]
    )
    fun getUserRolesByRole(@PathVariable roleId: Int): ResponseEntity<List<UserRoleDTO>> {
        return ResponseEntity.ok(userRoleService.getUserRolesByRole(roleId))
    }

    @PostMapping("/staff", consumes = [APPLICATION_JSON_VALUE], produces = [APPLICATION_JSON_VALUE])
    @OnlyAdmin
    @Operation(
        summary = "Mark the user as staff of the given branch",
        description = "Links a staff role linked to the branch with provided id to the requested user.",
        responses = [
            ApiResponse(responseCode = "201", description = "User role created", content = [Content(schema = Schema(implementation = UserRoleDTO::class))]),
            ApiResponse(responseCode = "400", description = "User role already exists or invalid branch", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "User or branch not found", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun markUserAsStaff(@Valid @RequestBody link: StaffLinkRequest): ResponseEntity<UserRoleDTO> {
        return ResponseEntity(markUserAsStaff.execute(link.branchId!!, link.username!!), HttpStatus.CREATED)
    }

    @GetMapping("/staff-branch", produces = [APPLICATION_JSON_VALUE])
    @OnlyAuthenticated
    @Operation(
        summary = "Get the current staff branch for the given user",
        description = "Returns the (unique) active branch linked to a staff role for the user identified with the given username.",
        responses = [
            ApiResponse(responseCode = "200", description = "Ok", content = [Content(schema = Schema(implementation = BranchDTO::class))]),
            ApiResponse(responseCode = "204", description = "Not found")
        ]
    )
    fun getStaffBranchForCurrentUser(@AuthenticationPrincipal userDetails: CustomUserDetails): ResponseEntity<BranchDTO> {
        val staffBranch = userRoleService.getStaffBranch(userDetails.username)
        return staffBranch?.let { ResponseEntity.ok(it) } ?: ResponseEntity.noContent().build()
    }

    @PostMapping("/admin", consumes = [APPLICATION_JSON_VALUE], produces = [APPLICATION_JSON_VALUE])
    @OnlyAdmin
    @Operation(
        summary = "Mark the user as admin",
        description = "Links an admin role to the requested user.",
        responses = [
            ApiResponse(responseCode = "201", description = "User role created", content = [Content(schema = Schema(implementation = UserRoleDTO::class))]),
            ApiResponse(responseCode = "400", description = "User role already exists", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "User not found", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "500", description = "No admin role configured", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun markUserAsAdmin(@Valid @RequestBody username: String): ResponseEntity<UserRoleDTO> {
        return ResponseEntity(markUserAsAdmin.execute(username), HttpStatus.CREATED)
    }

    @DeleteMapping("/role/{roleId}/user/{username}")
    @OnlyAdmin
    @Operation(
        summary = "Deassign a role from a user",
        description = "Unlinks the role with the given id from the user with the given username. Only admin and staff roles can be manually unlinked.",
        responses = [
            ApiResponse(responseCode = "200", description = "Role deassigned"),
            ApiResponse(responseCode = "400", description = "Member role or last admin", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "404", description = "User, role or user role not found", content = [Content(schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun deassignRoleFromUser(@PathVariable roleId: Int, @PathVariable username: String) {
        deassignRoleFromUser.execute(roleId, username)
    }
}
