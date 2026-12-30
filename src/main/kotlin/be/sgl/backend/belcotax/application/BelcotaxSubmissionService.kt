package be.sgl.backend.belcotax.application

import be.sgl.backend.belcotax.application.usecase.RefreshSubmission
import be.sgl.backend.belcotax.domain.BelcotaxSubmissionNotFoundException
import be.sgl.backend.belcotax.domain.SubmissionStatus.IN_PROGRESS
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmission
import be.sgl.backend.belcotax.domain.repository.BelcotaxSubmissionRepository
import be.sgl.backend.belcotax.web.dto.SubmissionDTO
import be.sgl.backend.shared.util.I18nUtil.Companion.i18n
import be.sgl.backend.shared.util.WhenNotBlank
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import java.net.URI

@Service
@WhenNotBlank("belcotax.api.client-id")
class BelcotaxSubmissionService(
    private val properties: BelcotaxApiProperties,
    private val submissionRepository: BelcotaxSubmissionRepository,
    private val refreshSubmission: RefreshSubmission,
    private val loginClient: BelcotaxLoginClient,
    private val logins: BelcotaxLogins
) {

    fun getSubmissions(): List<SubmissionDTO> = submissionRepository.findAllByOrderByIdDesc().map { it.toDTO() }

    fun getSubmission(id: Int): SubmissionDTO {
        val submission = findSubmission(id)
        refreshSubmission.execute(submission)
        return submission.toDTO()
    }

    fun startStatusLogin(id: Int): URI {
        val submission = findSubmission(id)
        check(submission.status == IN_PROGRESS) { "Only a submission in progress needs a new login!" }
        check(submission.environment == properties.environment) { "This submission belongs to another Belcotax environment!" }
        val login = loginClient.start(submission.enterpriseNumber)
        logins.remember(id, login, null)
        return login.url
    }

    private fun findSubmission(id: Int) = submissionRepository.findByIdOrNull(id) ?: throw BelcotaxSubmissionNotFoundException()

    private fun BelcotaxSubmission.toDTO() = SubmissionDTO(
        id = id!!,
        year = year,
        environment = environment,
        ficheCount = ficheCount,
        status = status,
        message = failure?.let { i18n("belcotax.submission.failure.$it") },
        bulkId = bulkId,
        problems = problems,
        createdDate = createdDate,
        loginRequired = status == IN_PROGRESS && !logins.isOpen(id!!)
    )
}
