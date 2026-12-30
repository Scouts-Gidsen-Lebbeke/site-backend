package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.BelcotaxApiClient
import be.sgl.backend.belcotax.application.BelcotaxLogins
import be.sgl.backend.belcotax.domain.BulkStatus
import be.sgl.backend.belcotax.domain.SubmissionStatus
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmission
import be.sgl.backend.belcotax.domain.repository.BelcotaxSubmissionRepository
import be.sgl.backend.shared.util.Usecase
import be.sgl.backend.shared.util.WhenNotBlank

@Usecase
@WhenNotBlank("belcotax.api.client-id")
class RefreshSubmission(
    private val logins: BelcotaxLogins,
    private val apiClient: BelcotaxApiClient,
    private val submissionRepository: BelcotaxSubmissionRepository
) {

    fun execute(submission: BelcotaxSubmission) {
        val bulkId = submission.bulkId
        if (submission.status != SubmissionStatus.IN_PROGRESS || bulkId == null) return
        val accessToken = logins.accessToken(submission.id!!) ?: return
        when (apiClient.status(accessToken, bulkId)) {
            BulkStatus.IN_PROGRESS -> return
            BulkStatus.ACCEPTED -> submission.accepted()
            BulkStatus.REJECTED -> submission.rejected(apiClient.feedback(accessToken, bulkId))
        }
        submissionRepository.save(submission)
    }
}
