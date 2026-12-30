package be.sgl.backend.belcotax.application

import be.sgl.backend.belcotax.application.BelcotaxApiPropertiesTestMother.acceptanceProperties
import be.sgl.backend.belcotax.application.usecase.RefreshSubmission
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.PRODUCTION
import be.sgl.backend.belcotax.domain.BulkProblem
import be.sgl.backend.belcotax.domain.SubmissionFailure.LOGIN_FAILED
import be.sgl.backend.belcotax.domain.SubmissionStatus.FAILED
import be.sgl.backend.belcotax.domain.SubmissionStatus.IN_PROGRESS
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmissionTestMother.submission
import be.sgl.backend.belcotax.domain.repository.BelcotaxSubmissionRepository
import be.sgl.backend.shared.exception.NotFoundException
import be.sgl.backend.shared.util.useMessageKeysAsMessages
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatExceptionOfType
import org.assertj.core.api.Assertions.assertThatIllegalStateException
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.net.URI
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class BelcotaxSubmissionServiceTest {

    @Mock
    private lateinit var submissionRepository: BelcotaxSubmissionRepository
    @Mock
    private lateinit var refreshSubmission: RefreshSubmission
    @Mock
    private lateinit var loginClient: BelcotaxLoginClient
    @Mock
    private lateinit var logins: BelcotaxLogins
    private lateinit var testee: BelcotaxSubmissionService

    @BeforeEach
    fun setUp() {
        useMessageKeysAsMessages()
        testee = BelcotaxSubmissionService(acceptanceProperties(), submissionRepository, refreshSubmission, loginClient, logins)
    }

    @Test
    fun `should return all submissions with their result when listed`() {
        // given
        val inProgress = submission().id(3).received("bulkId").build()
        val failed = submission().id(2).build().apply { failed(LOGIN_FAILED) }
        val rejected = submission().id(1).build().apply { rejected(listOf(BulkProblem("key", 1, listOf("field"), "message"))) }
        given(submissionRepository.findAllByOrderByIdDesc()).willReturn(listOf(inProgress, failed, rejected))
        given(logins.isOpen(3)).willReturn(false)

        // when
        val submissions = testee.getSubmissions()

        // then
        assertThat(submissions.map { it.id }).containsExactly(3, 2, 1)
        assertThat(submissions.map { it.loginRequired }).containsExactly(true, false, false)
        assertThat(submissions[0].status).isEqualTo(IN_PROGRESS)
        assertThat(submissions[1].status).isEqualTo(FAILED)
        assertThat(submissions[1].message).isEqualTo("belcotax.submission.failure.LOGIN_FAILED")
        assertThat(submissions[2].message).isNull()
        assertThat(submissions[2].problems).containsExactly(BulkProblem("key", 1, listOf("field"), "message"))
    }

    @Test
    fun `should ask belcotax for the status when a submission is requested`() {
        // given
        val submission = submission().received("bulkId").build()
        given(submissionRepository.findById(1)).willReturn(Optional.of(submission))
        given(logins.isOpen(1)).willReturn(true)

        // when
        val result = testee.getSubmission(1)

        // then
        assertThat(result.loginRequired).isFalse()
        assertThat(result.bulkId).isEqualTo("bulkId")
        then(refreshSubmission).should().execute(submission)
    }

    @Test
    fun `should not find a submission when it does not exist`() {
        // given
        given(submissionRepository.findById(1)).willReturn(Optional.empty())

        // when / then
        assertThatExceptionOfType(NotFoundException::class.java).isThrownBy { testee.getSubmission(1) }
    }

    @Test
    fun `should start a login without file when the status needs a new login`() {
        // given
        val login = PendingLogin(URI("https://login.be"), "state", "nonce", "codeVerifier", "0800342347")
        given(submissionRepository.findById(1)).willReturn(Optional.of(submission().received("bulkId").build()))
        given(loginClient.start("0800342347")).willReturn(login)

        // when
        val url = testee.startStatusLogin(1)

        // then
        assertThat(url).isEqualTo(login.url)
        then(logins).should().remember(1, login, null)
    }

    @Test
    fun `should refuse a status login when the submission is finished`() {
        // given
        given(submissionRepository.findById(1)).willReturn(Optional.of(submission().build().apply { accepted() }))

        // when / then
        assertThatIllegalStateException().isThrownBy { testee.startStatusLogin(1) }
    }

    @Test
    fun `should refuse a status login when the submission belongs to another environment`() {
        // given
        given(submissionRepository.findById(1)).willReturn(Optional.of(submission().environment(PRODUCTION).received("bulkId").build()))

        // when / then
        assertThatIllegalStateException().isThrownBy { testee.startStatusLogin(1) }
    }
}
