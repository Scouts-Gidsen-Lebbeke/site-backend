package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.BelcotaxApiClient
import be.sgl.backend.belcotax.application.BelcotaxLoginClient
import be.sgl.backend.belcotax.application.BelcotaxLogins
import be.sgl.backend.belcotax.application.BelcotaxLogins.RememberedLogin
import be.sgl.backend.belcotax.application.BelcotaxTokens
import be.sgl.backend.belcotax.application.LoginAnswer
import be.sgl.backend.belcotax.domain.SubmissionFailure.LOGIN_CANCELLED
import be.sgl.backend.belcotax.domain.SubmissionFailure.LOGIN_FAILED
import be.sgl.backend.belcotax.domain.SubmissionFailure.SENDING_FAILED
import be.sgl.backend.belcotax.domain.SubmissionStatus.AWAITING_LOGIN
import be.sgl.backend.belcotax.domain.SubmitResult
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmission
import be.sgl.backend.belcotax.domain.repository.BelcotaxSubmissionRepository
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.Usecase
import be.sgl.backend.shared.util.WhenNotBlank
import mu.KotlinLogging
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.data.repository.findByIdOrNull

@Usecase
@WhenNotBlank("belcotax.api.client-id")
class CompleteSubmission(
    private val logins: BelcotaxLogins,
    private val loginClient: BelcotaxLoginClient,
    private val apiClient: BelcotaxApiClient,
    private val submissionRepository: BelcotaxSubmissionRepository
) {

    private val logger = KotlinLogging.logger {}

    fun execute(state: String?, answer: LoginAnswer): Int? {
        answer.error?.let { error -> logger.warn { "FPS Finance login returned error ${error.takeIf(ERROR_CODE::matches) ?: "unknown"}" } }
        val rememberedLogin = state?.let(logins::take) ?: return null
        val submission = submissionRepository.findByIdOrNull(rememberedLogin.submissionId) ?: return null
        val file = rememberedLogin.file
        when {
            file == null -> openSession(rememberedLogin, answer)
            submission.status != AWAITING_LOGIN -> logger.warn { "Submission ${submission.id} no longer waits for a login." }
            answer.error == ACCESS_DENIED -> submissionRepository.save(submission.apply { failed(LOGIN_CANCELLED) })
            answer.usableCode == null -> submissionRepository.save(submission.apply { failed(LOGIN_FAILED) })
            else -> claimForSending(submission)?.let { send(it, file, rememberedLogin, answer) }
        }
        return submission.id
    }

    private fun claimForSending(submission: BelcotaxSubmission): BelcotaxSubmission? {
        return try {
            submissionRepository.save(submission.apply { sending() })
        } catch (_: OptimisticLockingFailureException) {
            logger.warn { "Submission ${submission.id} was replaced before it was sent." }
            null
        }
    }

    private fun send(submission: BelcotaxSubmission, file: ByteArray, login: RememberedLogin, answer: LoginAnswer) {
        val tokens = openSession(login, answer)
        if (tokens == null) {
            submission.failed(LOGIN_FAILED)
        } else {
            when (val result = attempt { apiClient.submit(tokens.accessToken, file) }) {
                is SubmitResult.Accepted -> {
                    logger.info { "Belcotax received submission ${submission.id} as bulk ${result.bulkId}." }
                    submission.received(result.bulkId)
                }
                is SubmitResult.Refused -> submission.rejected(result.problems)
                null -> submission.failed(SENDING_FAILED)
            }
        }
        submissionRepository.save(submission)
    }

    private fun openSession(login: RememberedLogin, answer: LoginAnswer): BelcotaxTokens? {
        val code = answer.usableCode ?: return null
        return attempt { loginClient.finish(login.login, code, answer.issuer) }?.also { logins.open(login.submissionId, it) }
    }

    private fun <T : Any> attempt(call: () -> T): T? {
        return try {
            call()
        } catch (e: LocalizedException) {
            logger.warn { "Belcotax submission step failed: ${e.messageKey} ${e.params.toList()}" }
            null
        } catch (e: Exception) {
            logger.error { "Belcotax submission step failed unexpectedly: ${e.javaClass.name}" }
            null
        }
    }

    companion object {
        private const val ACCESS_DENIED = "access_denied"
        private val ERROR_CODE = Regex("[a-z_]{1,40}")
    }
}
