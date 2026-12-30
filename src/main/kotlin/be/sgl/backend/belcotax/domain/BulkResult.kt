package be.sgl.backend.belcotax.domain

data class BulkProblem(val key: String?, val line: Int?, val fields: List<String>, val message: String)

enum class BulkStatus { ACCEPTED, REJECTED, IN_PROGRESS }

sealed interface SubmitResult {
    data class Accepted(val bulkId: String, val count: Int) : SubmitResult
    data class Refused(val problems: List<BulkProblem>) : SubmitResult
}
