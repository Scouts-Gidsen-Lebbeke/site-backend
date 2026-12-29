package be.sgl.backend.shared.mail

import be.sgl.backend.shared.security.OnlyStaff
import be.sgl.backend.shared.sse.SseService
import be.sgl.backend.shared.sse.sendProgress
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.MediaType
import org.springframework.http.MediaType.APPLICATION_OCTET_STREAM_VALUE
import org.springframework.http.MediaType.TEXT_PLAIN_VALUE
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

@Validated
@RestController
@RequestMapping("/mails")
@Tag(name = "Mail", description = "Endpoints for managing mails.")
class MailController(
    private val sendBulkMail: SendBulkMail,
    private val sseService: SseService
) {

    @PostMapping(consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    @OnlyStaff
    @Operation(
        summary = "Send mails to recipients.",
        description = "Sends mails based on the provided data. Returns the id to a feedback stream with emits for each successful email.",
        responses = [
            ApiResponse(responseCode = "200", description = "SSE stream established", content = [Content(mediaType = TEXT_PLAIN_VALUE)])
        ]
    )
    fun sendMails(@RequestPart("file", required = false) attachment: MultipartFile?, @Valid @ModelAttribute mailDTO: MailDTO): String {
        val mail = BulkMail(
            from = mailDTO.from,
            to = mailDTO.to,
            cc = mailDTO.cc,
            subject = mailDTO.subject.orEmpty(),
            body = mailDTO.body.orEmpty(),
            attachment = attachment?.let { MailAttachment(it.bytes, it.originalFilename ?: it.name, it.contentType ?: APPLICATION_OCTET_STREAM_VALUE) }
        )
        return sseService.schedule { emitter ->
            sendBulkMail.execute(mail, emitter::sendProgress)
            emitter.sendProgress("All emails sent successfully!")
        }
    }
}
