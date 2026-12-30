package be.sgl.backend.shared.mail

import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import jakarta.mail.Message
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.Session
import jakarta.mail.internet.MimeMessage
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.Mockito.times
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.mail.javamail.JavaMailSender
import org.thymeleaf.spring6.SpringTemplateEngine
import java.util.Properties

@ExtendWith(MockitoExtension::class)
class SendBulkMailTest {

    @Mock
    lateinit var mailSender: JavaMailSender
    @Mock
    lateinit var templateEngine: SpringTemplateEngine
    @Mock
    lateinit var defaultSenderProvider: DefaultSenderProvider

    lateinit var testee: SendBulkMail

    private val recipients = listOf("a@mail.be", "b@mail.be", "c@mail.be")

    @BeforeEach
    fun setUp() {
        testee = SendBulkMail(MailService(mailSender, templateEngine, defaultSenderProvider, "https://scouts.be"))
    }

    private fun givenFreshMessages() {
        given(mailSender.createMimeMessage()).willAnswer { MimeMessage(Session.getInstance(Properties())) }
    }

    private fun bulkMail(cc: String? = null, attachment: MailAttachment? = null) =
        BulkMail("leiding@scouts.be", recipients, cc, "Onderwerp", "<p>Hallo</p>", attachment)

    private fun sentMessages(): List<MimeMessage> {
        val captor = argumentCaptor<MimeMessage>()
        then(mailSender).should(times(recipients.size)).send(captureValue(captor))
        return captor.allValues
    }

    private fun addresses(message: MimeMessage, type: Message.RecipientType) =
        message.getRecipients(type)?.map { it.toString() } ?: emptyList()

    private fun attachmentNames(part: Part): List<String> = when (val content = part.content) {
        is Multipart -> (0 until content.count).flatMap { attachmentNames(content.getBodyPart(it)) }
        else -> listOfNotNull(part.fileName)
    }

    @Test
    fun `should address each mail to its recipient only when sending to several recipients`() {
        // given
        givenFreshMessages()

        // when
        testee.execute(bulkMail()) {}

        // then
        assertThat(sentMessages().map { addresses(it, Message.RecipientType.TO) })
            .containsExactly(listOf("a@mail.be"), listOf("b@mail.be"), listOf("c@mail.be"))
    }

    @Test
    fun `should copy the cc address on the first mail only when a cc is given`() {
        // given
        givenFreshMessages()
        val cc = "groep@scouts.be"

        // when
        testee.execute(bulkMail(cc = cc)) {}

        // then
        assertThat(sentMessages().map { addresses(it, Message.RecipientType.CC) })
            .containsExactly(listOf(cc), emptyList(), emptyList())
    }

    @Test
    fun `should attach the file to every mail when an attachment is given`() {
        // given
        givenFreshMessages()
        val attachment = MailAttachment(byteArrayOf(1, 2, 3), "brief.pdf", "application/pdf")

        // when
        testee.execute(bulkMail(attachment = attachment)) {}

        // then
        assertThat(sentMessages().map { attachmentNames(it) }).allSatisfy { assertThat(it).containsExactly(attachment.name) }
    }

    @Test
    fun `should report progress for each recipient when sending`() {
        // given
        givenFreshMessages()
        val progress = mutableListOf<String>()

        // when
        testee.execute(bulkMail()) { progress.add(it) }

        // then
        assertThat(progress).containsExactly("Sending email 1 of 3", "Sending email 2 of 3", "Sending email 3 of 3")
    }
}
