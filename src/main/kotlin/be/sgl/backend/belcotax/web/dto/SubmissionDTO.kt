package be.sgl.backend.belcotax.web.dto

import be.sgl.backend.belcotax.domain.BelcotaxEnvironment
import be.sgl.backend.belcotax.domain.BulkProblem
import be.sgl.backend.belcotax.domain.SubmissionStatus
import java.net.URI
import java.time.LocalDateTime

data class SubmissionDTO(
    val id: Int,
    val year: Int,
    val environment: BelcotaxEnvironment,
    val ficheCount: Int,
    val status: SubmissionStatus,
    val message: String?,
    val bulkId: String?,
    val problems: List<BulkProblem>,
    val createdDate: LocalDateTime?,
    val loginRequired: Boolean
)

data class SubmissionLoginDTO(val loginUrl: URI)
