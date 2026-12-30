package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.BelcotaxApiClient
import be.sgl.backend.belcotax.application.BelcotaxLoginClient
import be.sgl.backend.belcotax.application.BelcotaxLogins
import be.sgl.backend.belcotax.application.BelcotaxLogins.RememberedLogin
import be.sgl.backend.belcotax.application.BelcotaxTokens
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

    fun execute(state: String, code: String?, issuer: String?): Int? {
        val rememberedLogin = logins.take(state) ?: return null
        val submission = submissionRepository.findByIdOrNull(rememberedLogin.submissionId) ?: return null
        val file = rememberedLogin.file
        if (file == null) {
            code?.let { openSession(rememberedLogin, it, issuer) }
        } else if (submission.status == AWAITING_LOGIN) {
            send(submission, file, rememberedLogin, code, issuer)
            submissionRepository.save(submission)
        }
        return submission.id
    }

    private fun send(submission: BelcotaxSubmission, file: ByteArray, login: RememberedLogin, code: String?, issuer: String?) {
        if (code == null) {
            return submission.failed(LOGIN_CANCELLED)
        }
        val tokens = openSession(login, code, issuer) ?: return submission.failed(LOGIN_FAILED)
        val result = attempt { apiClient.submit(tokens.accessToken, file) }
        when (result) {
            is SubmitResult.Accepted -> {
                logger.info { "Belcotax received submission ${submission.id} as bulk ${result.bulkId}." }
                submission.received(result.bulkId)
            }
            is SubmitResult.Refused -> submission.rejected(result.problems)
            null -> submission.failed(SENDING_FAILED)
        }
    }

    private fun openSession(login: RememberedLogin, code: String, issuer: String?): BelcotaxTokens? {
        return attempt { loginClient.finish(login.login, code, issuer) }?.also { logins.open(login.submissionId, it) }
    }

    private fun <T : Any> attempt(call: () -> T): T? {
        return try {
            call()
        } catch (e: LocalizedException) {
            logger.warn { "Belcotax submission step failed: ${e.messageKey} ${e.params.toList()}" }
            null
        }
    }
}
