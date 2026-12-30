package be.sgl.backend.shared.mail

import be.sgl.backend.shared.util.Usecase

data class BulkMail(
    val from: String?,
    val to: List<String>,
    val cc: String?,
    val subject: String,
    val body: String,
    val attachment: MailAttachment?
)

class MailAttachment(val content: ByteArray, val name: String, val mimeType: String)

@Usecase
class SendBulkMail(private val mailService: MailService) {

    fun execute(mail: BulkMail, progress: (String) -> Unit) {
        mail.to.forEachIndexed { i, recipient ->
            progress("Sending email ${i + 1} of ${mail.to.size}")
            val builder = mailService.builder().to(recipient).subject(mail.subject).body(mail.body)
            mail.from?.let { builder.from(it) }
            if (i == 0) mail.cc?.let { builder.cc(it) }
            mail.attachment?.let { builder.addAttachment(it.content, it.name, it.mimeType) }
            builder.send()
        }
    }
}
