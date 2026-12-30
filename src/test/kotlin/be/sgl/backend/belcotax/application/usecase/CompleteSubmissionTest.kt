package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.BelcotaxApiClient
import be.sgl.backend.belcotax.application.BelcotaxLoginClient
import be.sgl.backend.belcotax.application.BelcotaxLogins
import be.sgl.backend.belcotax.application.BelcotaxLogins.RememberedLogin
import be.sgl.backend.belcotax.application.BelcotaxTokens
import be.sgl.backend.belcotax.application.PendingLogin
import be.sgl.backend.belcotax.domain.BulkProblem
import be.sgl.backend.belcotax.domain.SubmissionFailure.LOGIN_CANCELLED
import be.sgl.backend.belcotax.domain.SubmissionFailure.LOGIN_FAILED
import be.sgl.backend.belcotax.domain.SubmissionFailure.SENDING_FAILED
import be.sgl.backend.belcotax.domain.SubmissionFailure.SUPERSEDED
import be.sgl.backend.belcotax.domain.SubmissionStatus.FAILED
import be.sgl.backend.belcotax.domain.SubmissionStatus.IN_PROGRESS
import be.sgl.backend.belcotax.domain.SubmissionStatus.REJECTED
import be.sgl.backend.belcotax.domain.SubmitResult
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmission
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmissionTestMother.submission
import be.sgl.backend.belcotax.domain.repository.BelcotaxSubmissionRepository
import be.sgl.backend.shared.exception.LocalizedException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.net.URI
import java.time.Instant
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class CompleteSubmissionTest {

    @Mock
    private lateinit var logins: BelcotaxLogins
    @Mock
    private lateinit var loginClient: BelcotaxLoginClient
    @Mock
    private lateinit var apiClient: BelcotaxApiClient
    @Mock
    private lateinit var submissionRepository: BelcotaxSubmissionRepository
    @InjectMocks
    private lateinit var testee: CompleteSubmission

    private val login = PendingLogin(URI("https://login.be"), "state", "nonce", "codeVerifier", "0800342347")
    private val tokens = BelcotaxTokens("accessToken", "refreshToken", Instant.EPOCH)
    private val file = "file".toByteArray()

    @Test
    fun `should send the file when the login succeeded`() {
        // given
        val submission = givenSubmission(submission().build(), file)
        given(loginClient.finish(login, "code", "issuer")).willReturn(tokens)
        given(apiClient.submit("accessToken", file)).willReturn(SubmitResult.Accepted("bulkId", 2))

        // when
        val id = testee.execute("state", "code", "issuer")

        // then
        assertThat(id).isEqualTo(1)
        assertThat(submission.status).isEqualTo(IN_PROGRESS)
        assertThat(submission.bulkId).isEqualTo("bulkId")
        then(logins).should().open(1, tokens)
        then(submissionRepository).should().save(submission)
    }

    @Test
    fun `should keep the problems when belcotax refuses the file`() {
        // given
        val problems = listOf(BulkProblem("key", 1, emptyList(), "message"))
        val submission = givenSubmission(submission().build(), file)
        given(loginClient.finish(login, "code", null)).willReturn(tokens)
        given(apiClient.submit("accessToken", file)).willReturn(SubmitResult.Refused(problems))

        // when
        testee.execute("state", "code", null)

        // then
        assertThat(submission.status).isEqualTo(REJECTED)
        assertThat(submission.problems).isEqualTo(problems)
        then(submissionRepository).should().save(submission)
    }

    @Test
    fun `should not submit when the state is unknown`() {
        // given
        given(logins.take("state")).willReturn(null)

        // when
        val id = testee.execute("state", "code", null)

        // then
        assertThat(id).isNull()
        then(loginClient).shouldHaveNoInteractions()
        then(apiClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should fail when the login is cancelled`() {
        // given
        val submission = givenSubmission(submission().build(), file)

        // when
        val id = testee.execute("state", null, null)

        // then
        assertThat(id).isEqualTo(1)
        assertThat(submission.status).isEqualTo(FAILED)
        assertThat(submission.failure).isEqualTo(LOGIN_CANCELLED)
        then(submissionRepository).should().save(submission)
        then(apiClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should fail when the login is refused`() {
        // given
        val submission = givenSubmission(submission().build(), file)
        given(loginClient.finish(login, "code", null)).willAnswer { throw LocalizedException("belcotax.login.failed") }

        // when
        testee.execute("state", "code", null)

        // then
        assertThat(submission.failure).isEqualTo(LOGIN_FAILED)
        then(submissionRepository).should().save(submission)
        then(apiClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should fail when sending the file fails`() {
        // given
        val submission = givenSubmission(submission().build(), file)
        given(loginClient.finish(login, "code", null)).willReturn(tokens)
        given(apiClient.submit("accessToken", file)).willAnswer { throw LocalizedException("belcotax.api.unreachable") }

        // when
        testee.execute("state", "code", null)

        // then
        assertThat(submission.failure).isEqualTo(SENDING_FAILED)
        then(submissionRepository).should().save(submission)
    }

    @Test
    fun `should not submit when a newer submission replaced this one`() {
        // given
        givenSubmission(submission().build().apply { failed(SUPERSEDED) }, file)

        // when
        testee.execute("state", "code", null)

        // then
        then(loginClient).shouldHaveNoInteractions()
        then(apiClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should only open a session when the login was meant to check the status`() {
        // given
        val submission = givenSubmission(submission().received("bulkId").build(), null)
        given(loginClient.finish(login, "code", null)).willReturn(tokens)

        // when
        val id = testee.execute("state", "code", null)

        // then
        assertThat(id).isEqualTo(1)
        assertThat(submission.status).isEqualTo(IN_PROGRESS)
        then(logins).should().open(1, tokens)
        then(apiClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should leave the submission in progress when a login to check the status is cancelled`() {
        // given
        val submission = givenSubmission(submission().received("bulkId").build(), null)

        // when
        testee.execute("state", null, null)

        // then
        assertThat(submission.status).isEqualTo(IN_PROGRESS)
        then(loginClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should leave the submission in progress when a login to check the status fails`() {
        // given
        val submission = givenSubmission(submission().received("bulkId").build(), null)
        given(loginClient.finish(login, "code", null)).willAnswer { throw LocalizedException("belcotax.login.failed") }

        // when
        testee.execute("state", "code", null)

        // then
        assertThat(submission.status).isEqualTo(IN_PROGRESS)
    }

    private fun givenSubmission(submission: BelcotaxSubmission, file: ByteArray?): BelcotaxSubmission {
        given(logins.take("state")).willReturn(RememberedLogin(1, login, file, Instant.EPOCH))
        given(submissionRepository.findById(1)).willReturn(Optional.of(submission))
        return submission
    }
}
