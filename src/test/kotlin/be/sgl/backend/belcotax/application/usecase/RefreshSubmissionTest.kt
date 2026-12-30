package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.BelcotaxApiClient
import be.sgl.backend.belcotax.application.BelcotaxLogins
import be.sgl.backend.belcotax.domain.BulkProblem
import be.sgl.backend.belcotax.domain.BulkStatus
import be.sgl.backend.belcotax.domain.SubmissionStatus.ACCEPTED
import be.sgl.backend.belcotax.domain.SubmissionStatus.IN_PROGRESS
import be.sgl.backend.belcotax.domain.SubmissionStatus.REJECTED
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmissionTestMother.submission
import be.sgl.backend.belcotax.domain.repository.BelcotaxSubmissionRepository
import be.sgl.backend.shared.exception.LocalizedException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatExceptionOfType
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class RefreshSubmissionTest {

    @Mock
    private lateinit var logins: BelcotaxLogins
    @Mock
    private lateinit var apiClient: BelcotaxApiClient
    @Mock
    private lateinit var submissionRepository: BelcotaxSubmissionRepository
    @InjectMocks
    private lateinit var testee: RefreshSubmission

    private val submission = submission().received("bulkId").build()

    @Test
    fun `should be accepted when belcotax accepted the submission`() {
        // given
        given(logins.accessToken(1)).willReturn("accessToken")
        given(apiClient.status("accessToken", "bulkId")).willReturn(BulkStatus.ACCEPTED)

        // when
        testee.execute(submission)

        // then
        assertThat(submission.status).isEqualTo(ACCEPTED)
        then(submissionRepository).should().save(submission)
    }

    @Test
    fun `should keep the problems when belcotax rejected the submission`() {
        // given
        val problems = listOf(BulkProblem("key", 1, emptyList(), "message"))
        given(logins.accessToken(1)).willReturn("accessToken")
        given(apiClient.status("accessToken", "bulkId")).willReturn(BulkStatus.REJECTED)
        given(apiClient.feedback("accessToken", "bulkId")).willReturn(problems)

        // when
        testee.execute(submission)

        // then
        assertThat(submission.status).isEqualTo(REJECTED)
        assertThat(submission.problems).isEqualTo(problems)
        then(submissionRepository).should().save(submission)
    }

    @Test
    fun `should stay in progress when the problems cannot be read`() {
        // given
        given(logins.accessToken(1)).willReturn("accessToken")
        given(apiClient.status("accessToken", "bulkId")).willReturn(BulkStatus.REJECTED)
        given(apiClient.feedback("accessToken", "bulkId")).willAnswer { throw LocalizedException("belcotax.api.unavailable") }

        // when / then
        assertThatExceptionOfType(LocalizedException::class.java).isThrownBy { testee.execute(submission) }
        assertThat(submission.status).isEqualTo(IN_PROGRESS)
    }

    @Test
    fun `should stay in progress when belcotax is not finished`() {
        // given
        given(logins.accessToken(1)).willReturn("accessToken")
        given(apiClient.status("accessToken", "bulkId")).willReturn(BulkStatus.IN_PROGRESS)

        // when
        testee.execute(submission)

        // then
        assertThat(submission.status).isEqualTo(IN_PROGRESS)
        then(submissionRepository).shouldHaveNoInteractions()
    }

    @Test
    fun `should not call belcotax when no session is open`() {
        // given
        given(logins.accessToken(1)).willReturn(null)

        // when
        testee.execute(submission)

        // then
        assertThat(submission.status).isEqualTo(IN_PROGRESS)
        then(apiClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should not call belcotax when the submission is finished`() {
        // given
        submission.accepted()

        // when
        testee.execute(submission)

        // then
        then(logins).shouldHaveNoInteractions()
        then(apiClient).shouldHaveNoInteractions()
    }
}
