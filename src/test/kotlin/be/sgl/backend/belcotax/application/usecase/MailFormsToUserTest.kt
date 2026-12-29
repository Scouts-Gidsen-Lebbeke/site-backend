package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.mail.MailService
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Answers
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDateTime

@ExtendWith(MockitoExtension::class)
class MailFormsToUserTest {

    @Mock
    lateinit var mailService: MailService
    @Mock(answer = Answers.RETURNS_SELF)
    lateinit var mailBuilder: MailService.MailBuilder
    @InjectMocks
    lateinit var testee: MailFormsToUser

    @Test
    fun `should mail every form as pdf attachment to the user for the previous fiscal year`() {
        // given
        val user = userSummary().build()
        val fiscalYear = LocalDateTime.now().year - 1
        val forms = listOf(byteArrayOf(1), byteArrayOf(2))
        given(mailService.builder()).willReturn(mailBuilder)

        // when
        testee.execute(user, forms)

        // then
        then(mailBuilder).should().to(user.email)
        then(mailBuilder).should().subject("Fiscaal attest kinderopvang $fiscalYear")
        then(mailBuilder).should().template("declaration-form-confirmation.html", mapOf("member" to user.firstName, "fiscalYear" to fiscalYear))
        then(mailBuilder).should().addAttachment(forms[0], "form.pdf", "application/pdf")
        then(mailBuilder).should().addAttachment(forms[1], "form.pdf", "application/pdf")
        then(mailBuilder).should().send()
    }
}
