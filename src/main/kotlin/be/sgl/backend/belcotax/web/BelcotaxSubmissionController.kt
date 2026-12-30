package be.sgl.backend.belcotax.web

import be.sgl.backend.belcotax.application.BelcotaxApiProperties
import be.sgl.backend.belcotax.application.BelcotaxSubmissionService
import be.sgl.backend.belcotax.application.LoginAnswer
import be.sgl.backend.belcotax.application.usecase.CompleteSubmission
import be.sgl.backend.belcotax.application.usecase.StartSubmission
import be.sgl.backend.belcotax.web.dto.SubmissionDTO
import be.sgl.backend.belcotax.web.dto.SubmissionLoginDTO
import be.sgl.backend.shared.security.OnlyAdmin
import be.sgl.backend.shared.security.Public
import be.sgl.backend.shared.util.WhenNotBlank
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus.FOUND
import org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.util.UriComponentsBuilder
import java.time.LocalDate

@RestController
@RequestMapping("/belcotax")
@WhenNotBlank("belcotax.api.client-id")
@Tag(name = "Belcotax", description = "Endpoints for creating Belcotax forms and dispatches.")
class BelcotaxSubmissionController(
    private val properties: BelcotaxApiProperties,
    private val startSubmission: StartSubmission,
    private val completeSubmission: CompleteSubmission,
    private val submissionService: BelcotaxSubmissionService
) {

    @PostMapping("/submissions")
    @OnlyAdmin
    @Operation(
        summary = "Start the submission of the 281.86 fiches to Belcotax.",
        description = "Generates the fiches of all members and returns the FPS Finance login address. The fiches are sent after the login. Uses the previous fiscal year when no year is passed. Only available in the production environment."
    )
    fun startSubmission(@RequestParam(required = false) year: Int?): SubmissionLoginDTO {
        return SubmissionLoginDTO(startSubmission.execute(year ?: (LocalDate.now().year - 1)))
    }

    @PostMapping("/submissions/test", consumes = [MULTIPART_FORM_DATA_VALUE])
    @OnlyAdmin
    @Operation(
        summary = "Start the submission of a test file to Belcotax.",
        description = "Returns the FPS Finance login address for the given test company. Only use made-up data. Only available in the acceptance environment."
    )
    fun startTestSubmission(@RequestParam file: MultipartFile, @RequestParam enterpriseNumber: String): SubmissionLoginDTO {
        return SubmissionLoginDTO(startSubmission.executeTest(file.bytes, enterpriseNumber))
    }

    @GetMapping("/submissions")
    @OnlyAdmin
    @Operation(summary = "Retrieve all Belcotax submissions, newest first.")
    fun getSubmissions(): List<SubmissionDTO> {
        return submissionService.getSubmissions()
    }

    @GetMapping("/submissions/{id}")
    @OnlyAdmin
    @Operation(
        summary = "Retrieve a Belcotax submission.",
        description = "Asks Belcotax for the current status while the submission is in progress. When loginRequired is true, a new login is needed first."
    )
    fun getSubmission(@PathVariable id: Int): SubmissionDTO {
        return submissionService.getSubmission(id)
    }

    @PostMapping("/submissions/{id}/login")
    @OnlyAdmin
    @Operation(summary = "Start a new FPS Finance login to check the status of a submission in progress.")
    fun startStatusLogin(@PathVariable id: Int): SubmissionLoginDTO {
        return SubmissionLoginDTO(submissionService.startStatusLogin(id))
    }

    @GetMapping("/oauth/callback")
    @Public
    @Operation(summary = "Return address of the FPS Finance login, which redirects to the site.")
    fun finishLogin(
        @RequestParam(required = false) state: String?,
        @RequestParam(required = false) code: String?,
        @RequestParam(name = "iss", required = false) issuer: String?,
        @RequestParam(required = false) error: String?
    ): ResponseEntity<Unit> {
        val submissionId = completeSubmission.execute(state, LoginAnswer(code, issuer, error))
        val returnUrl = UriComponentsBuilder.fromUriString(properties.returnUrl)
            .apply { if (submissionId == null) queryParam("error", "login") else queryParam("submission", submissionId) }
            .build()
            .toUri()
        return ResponseEntity.status(FOUND).location(returnUrl).build()
    }
}
