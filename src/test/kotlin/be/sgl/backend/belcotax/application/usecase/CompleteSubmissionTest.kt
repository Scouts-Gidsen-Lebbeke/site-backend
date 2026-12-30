package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.BelcotaxApiClient
import be.sgl.backend.belcotax.application.BelcotaxLoginClient
import be.sgl.backend.belcotax.application.BelcotaxLogins
import be.sgl.backend.belcotax.application.BelcotaxLogins.RememberedLogin
import be.sgl.backend.belcotax.application.BelcotaxTokens
import be.sgl.backend.belcotax.application.LoginAnswer
import be.sgl.backend.belcotax.application.PendingLogin
import be.sgl.backend.belcotax.domain.BulkProblem
import be.sgl.backend.belcotax.domain.SubmissionFailure.LOGIN_CANCELLED
import be.sgl.backend.belcotax.domain.SubmissionFailure.LOGIN_FAILED
import be.sgl.backend.belcotax.domain.SubmissionFailure.SENDING_FAILED
import be.sgl.backend.belcotax.domain.SubmissionFailure.SUPERSEDED
import be.sgl.backend.belcotax.domain.SubmissionStatus
import be.sgl.backend.belcotax.domain.SubmissionStatus.AWAITING_LOGIN
import be.sgl.backend.belcotax.domain.SubmissionStatus.FAILED
import be.sgl.backend.belcotax.domain.SubmissionStatus.IN_PROGRESS
import be.sgl.backend.belcotax.domain.SubmissionStatus.REJECTED
import be.sgl.backend.belcotax.domain.SubmissionStatus.SENDING
import be.sgl.backend.belcotax.domain.SubmitResult
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmission
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmissionTestMother.submission
import be.sgl.backend.belcotax.domain.repository.BelcotaxSubmissionRepository
import be.sgl.backend.shared.exception.LocalizedException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.atLeastOnce
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.dao.OptimisticLockingFailureException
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
    private val savedStatuses = mutableListOf<SubmissionStatus>()

    @Test
    fun `should send the file when the login succeeded`() {
        // given
        val submission = givenSubmission(submission().build(), file)
        given(loginClient.finish(login, "code", "issuer")).willReturn(tokens)
        given(apiClient.submit("accessToken", file)).willReturn(SubmitResult.Accepted("bulkId", 2))

        // when
        val id = testee.execute("state", LoginAnswer("code", "issuer"))

        // then
        assertThat(id).isEqualTo(1)
        assertThat(submission.status).isEqualTo(IN_PROGRESS)
        assertThat(submission.bulkId).isEqualTo("bulkId")
        assertThat(savedStatuses).containsExactly(SENDING, IN_PROGRESS)
        then(logins).should().open(1, tokens)
        then(submissionRepository).should(atLeastOnce()).save(submission)
    }

    @Test
    fun `should keep the problems when belcotax refuses the file`() {
        // given
        val problems = listOf(BulkProblem("key", 1, emptyList(), "message"))
        val submission = givenSubmission(submission().build(), file)
        given(loginClient.finish(login, "code", null)).willReturn(tokens)
        given(apiClient.submit("accessToken", file)).willReturn(SubmitResult.Refused(problems))

        // when
        testee.execute("state", LoginAnswer("code"))

        // then
        assertThat(submission.status).isEqualTo(REJECTED)
        assertThat(submission.problems).isEqualTo(problems)
        then(submissionRepository).should(atLeastOnce()).save(submission)
    }

    @Test
    fun `should not submit when the state is unknown`() {
        // given
        given(logins.take("state")).willReturn(null)

        // when
        val id = testee.execute("state", LoginAnswer("code"))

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
        val id = testee.execute("state", LoginAnswer(null, error = "access_denied"))

        // then
        assertThat(id).isEqualTo(1)
        assertThat(submission.status).isEqualTo(FAILED)
        assertThat(submission.failure).isEqualTo(LOGIN_CANCELLED)
        then(submissionRepository).should(atLeastOnce()).save(submission)
        then(apiClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should fail when the login is refused`() {
        // given
        val submission = givenSubmission(submission().build(), file)
        given(loginClient.finish(login, "code", null)).willAnswer { throw LocalizedException("belcotax.login.failed") }

        // when
        testee.execute("state", LoginAnswer("code"))

        // then
        assertThat(submission.failure).isEqualTo(LOGIN_FAILED)
        then(submissionRepository).should(atLeastOnce()).save(submission)
        then(apiClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should fail when sending the file fails`() {
        // given
        val submission = givenSubmission(submission().build(), file)
        given(loginClient.finish(login, "code", null)).willReturn(tokens)
        given(apiClient.submit("accessToken", file)).willAnswer { throw LocalizedException("belcotax.api.unreachable") }

        // when
        testee.execute("state", LoginAnswer("code"))

        // then
        assertThat(submission.failure).isEqualTo(SENDING_FAILED)
        then(submissionRepository).should(atLeastOnce()).save(submission)
    }

    @Test
    fun `should not submit when a newer submission replaced this one`() {
        // given
        givenSubmission(submission().build().apply { failed(SUPERSEDED) }, file)

        // when
        testee.execute("state", LoginAnswer("code"))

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
        val id = testee.execute("state", LoginAnswer("code"))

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
        testee.execute("state", LoginAnswer(null, error = "access_denied"))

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
        testee.execute("state", LoginAnswer("code"))

        // then
        assertThat(submission.status).isEqualTo(IN_PROGRESS)
    }

    @ParameterizedTest
    @ValueSource(strings = ["invalid_scope", "server_error", "<script>"])
    fun `should not call it cancelled when fps finance returns another error`(error: String) {
        // given
        val submission = givenSubmission(submission().build(), file)

        // when
        testee.execute("state", LoginAnswer("code", error = error))

        // then
        assertThat(submission.failure).isEqualTo(LOGIN_FAILED)
        then(loginClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should fail when the login ends with an unexpected error`() {
        // given
        val submission = givenSubmission(submission().build(), file)
        given(loginClient.finish(login, "code", null)).willThrow(IllegalStateException("unexpected"))

        // when
        val id = testee.execute("state", LoginAnswer("code"))

        // then
        assertThat(id).isEqualTo(1)
        assertThat(submission.failure).isEqualTo(LOGIN_FAILED)
    }

    @Test
    fun `should not send when a newer submission replaces this one at the same time`() {
        // given
        val submission = submission().build()
        given(logins.take("state")).willReturn(RememberedLogin(1, login, file, Instant.EPOCH))
        given(submissionRepository.findById(1)).willReturn(Optional.of(submission))
        given(submissionRepository.save(submission)).willThrow(OptimisticLockingFailureException("changed"))

        // when
        val id = testee.execute("state", LoginAnswer("code"))

        // then
        assertThat(id).isEqualTo(1)
        then(loginClient).shouldHaveNoInteractions()
        then(apiClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should not submit when there is no state`() {
        // when
        val id = testee.execute(null, LoginAnswer(null, error = "server_error"))

        // then
        assertThat(id).isNull()
        then(logins).shouldHaveNoInteractions()
    }

    private fun givenSubmission(submission: BelcotaxSubmission, file: ByteArray?): BelcotaxSubmission {
        given(logins.take("state")).willReturn(RememberedLogin(1, login, file, Instant.EPOCH))
        given(submissionRepository.findById(1)).willReturn(Optional.of(submission))
        if (file != null && submission.status == AWAITING_LOGIN) {
            given(submissionRepository.save(submission)).willAnswer {
                savedStatuses.add(submission.status)
                submission
            }
        }
        return submission
    }
}
