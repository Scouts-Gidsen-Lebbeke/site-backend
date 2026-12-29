package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.people.UserSummary
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.Usecase
import java.time.LocalDateTime

@Usecase
class MailFormsToUser(private val mailService: MailService) {

    fun execute(user: UserSummary, forms: List<ByteArray>) {
        val fiscalYear = LocalDateTime.now().year - 1
        val params = mapOf(
            "member" to user.firstName,
            "fiscalYear" to fiscalYear
        )
        val mailBuilder = mailService.builder()
            .to(user.email)
            .subject("Fiscaal attest kinderopvang $fiscalYear")
            .template("declaration-form-confirmation.html", params)
        forms.forEach { mailBuilder.addAttachment(it, "form.pdf", "application/pdf") }
        mailBuilder.send()
    }
}
