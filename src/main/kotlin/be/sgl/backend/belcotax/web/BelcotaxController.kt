package be.sgl.backend.belcotax.web

import be.sgl.backend.belcotax.application.BelcotaxService
import be.sgl.backend.belcotax.application.usecase.MailFormsToUser
import be.sgl.backend.shared.config.CustomUserDetails
import be.sgl.backend.shared.security.OnlyAdmin
import be.sgl.backend.shared.security.OnlyAuthenticated
import be.sgl.backend.shared.sse.SseService
import be.sgl.backend.shared.sse.sendProgress
import be.sgl.backend.shared.util.I18nUtil.Companion.i18n
import be.sgl.backend.shared.util.zipped
import io.github.wimdeblauwe.errorhandlingspringbootstarter.ApiErrorResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType.*
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate

@RestController
@RequestMapping("/belcotax")
@Tag(name = "Belcotax", description = "Endpoints for creating Belcotax forms and dispatches.")
class BelcotaxController(
    private val belcotaxService: BelcotaxService,
    private val mailFormsToUser: MailFormsToUser,
    private val sseService: SseService
) {

    @GetMapping("/dispatch", produces = [APPLICATION_NDJSON_VALUE, APPLICATION_JSON_VALUE])
    @OnlyAdmin
    @Operation(
        summary = "Retrieve the Belcotax dispatch file.",
        description = "Generate the JSON Lines file with the 281.86 fiches of all members, to upload in Belcotax-on-web. Uses the previous fiscal year when no year is passed.",
        responses = [
            ApiResponse(responseCode = "200", description = "Dispatch file generated", content = [Content(mediaType = APPLICATION_NDJSON_VALUE)]),
            ApiResponse(responseCode = "400", description = "No relevant activities found, unsupported year or invalid data", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "409", description = "Missing configuration", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getDispatch(@RequestParam(required = false) year: Int?): ResponseEntity<ByteArray> {
        val fiscalYear = year ?: (LocalDate.now().year - 1)
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"belcotax-281.86-$fiscalYear.jsonl\"")
            .contentType(APPLICATION_NDJSON)
            .body(belcotaxService.getDispatch(fiscalYear))
    }

    @GetMapping("/form", produces = [APPLICATION_PDF_VALUE, APPLICATION_OCTET_STREAM_VALUE])
    @OnlyAuthenticated
    @Operation(
        summary = "Retrieve the Belcotax forms for the current user.",
        description = "Generate the tax forms for the previous fiscal year for the current user. If multiple forms are applicable, a zip file is returned.",
        responses = [
            ApiResponse(responseCode = "200", description = "Form(s) generated", content = [Content(mediaType = APPLICATION_OCTET_STREAM_VALUE)]),
            ApiResponse(responseCode = "400", description = "No relevant activities found", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))]),
            ApiResponse(responseCode = "409", description = "Missing configuration", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun getFormsForUserAndPreviousYear(@AuthenticationPrincipal userDetails: CustomUserDetails): ResponseEntity<ByteArray> {
        val forms = belcotaxService.getFormsForUserAndPreviousYear(userDetails.username)
        return if (forms.size == 1) {
            ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"form.pdf\"")
                .contentType(APPLICATION_PDF)
                .body(forms.first())
        } else {
            ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"forms.zip\"")
                .contentType(APPLICATION_OCTET_STREAM)
                .body(forms.zipped())
        }
    }

    @GetMapping("/mail")
    @OnlyAdmin
    @Operation(
        summary = "Mail the Belcotax forms to all relevant users.",
        description = "Generate the tax forms for the previous fiscal year for all relevant users and mail it to them. Returns a feedback stream with emits for each successful email.",
        responses = [
            ApiResponse(responseCode = "200", description = "SSE stream established", content = [Content(mediaType = TEXT_PLAIN_VALUE)]),
            ApiResponse(responseCode = "409", description = "Missing configuration", content = [Content(mediaType = APPLICATION_JSON_VALUE, schema = Schema(implementation = ApiErrorResponse::class))])
        ]
    )
    fun mailFormsForPreviousYear(): String {
        val forms = belcotaxService.getFormsForPreviousYear()
        return sseService.schedule { emitter ->
            forms.onEachIndexed { i, (user, userForms) ->
                emitter.sendProgress(i18n("belcotax.controller.send.mail", i + 1, forms.size))
                mailFormsToUser.execute(user, userForms)
            }
            emitter.sendProgress(i18n("belcotax.controller.mails.sent"))
        }
    }
}
