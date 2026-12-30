package be.sgl.backend.belcotax.application

import be.sgl.backend.belcotax.domain.BulkProblem
import be.sgl.backend.belcotax.domain.BulkStatus
import be.sgl.backend.belcotax.domain.SubmitResult
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.WhenNotBlank
import org.springframework.core.io.ByteArrayResource
import org.springframework.http.HttpStatus.BAD_REQUEST
import org.springframework.http.HttpStatus.OK
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType.MULTIPART_FORM_DATA
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

@Component
@WhenNotBlank("belcotax.api.client-id")
class BelcotaxApiClient(
    private val properties: BelcotaxApiProperties,
    private val belcotaxRestClient: RestClient,
    private val jsonMapper: JsonMapper
) {

    fun submit(accessToken: String, file: ByteArray): SubmitResult {
        val parts = LinkedMultiValueMap<String, Any>().apply { add("content", DispatchResource(file)) }
        val request = belcotaxRestClient.post()
            .uri("${properties.apiUrl}/bulks/submit")
            .contentType(MULTIPART_FORM_DATA)
            .body(parts)
        return request.call(accessToken) { status, body ->
            when (status) {
                OK -> body.text("id")?.let { SubmitResult.Accepted(it, body.path("count").asInt(0)) }
                BAD_REQUEST -> body.problems().takeIf { it.isNotEmpty() }?.let(SubmitResult::Refused)
                else -> null
            }
        }
    }

    fun status(accessToken: String, bulkId: String): BulkStatus {
        val request = belcotaxRestClient.get().uri("${properties.apiUrl}/bulks/{bulkId}/validations/last", bulkId)
        return request.call(accessToken) { status, body -> if (status == OK) STATUSES[body.text("status")] else null }
    }

    fun feedback(accessToken: String, bulkId: String): List<BulkProblem> {
        val request = belcotaxRestClient.get().uri("${properties.apiUrl}/bulks/{bulkId}/validations/last/feedback", bulkId)
        return request.call(accessToken) { status, body -> if (status == OK) body.problems() else null }
    }

    private fun <T : Any> RestClient.RequestHeadersSpec<*>.call(accessToken: String, interpret: (HttpStatusCode, JsonNode) -> T?): T {
        val (status, result) = try {
            headers { it.setBearerAuth(accessToken) }.exchange { _, response ->
                val body = runCatching { jsonMapper.readTree(response.body) }.getOrNull()
                response.statusCode to body?.let { interpret(response.statusCode, it) }
            }!!
        } catch (_: ResourceAccessException) {
            throw LocalizedException("belcotax.api.unreachable")
        }
        return result ?: throw LocalizedException("belcotax.api.unavailable", status.value().toString())
    }

    private fun JsonNode.problems() = path("issues").values().map { issue ->
        val inputs = listOf(issue) + issue.path("inputs").values()
        val message = issue.text("detail") ?: issue.text("title") ?: issue.text("type").orEmpty()
        BulkProblem(
            key = issue.text("key")?.withoutNationalNumbers(),
            line = issue.text("line")?.toIntOrNull(),
            fields = inputs.mapNotNull { it.text("name")?.withoutNationalNumbers() },
            message = message.withoutValues(inputs.mapNotNull { it.text("value") })
        )
    }

    private fun String.withoutValues(values: List<String>) = values.filter { it.isNotBlank() }
        .fold(this) { message, value -> message.replace(value, MASK) }
        .withoutNationalNumbers()

    private fun String.withoutNationalNumbers() = replace(NATIONAL_NUMBER, MASK)

    private class DispatchResource(file: ByteArray) : ByteArrayResource(file) {
        override fun getFilename() = "belcotax.jsonl"
    }

    companion object {
        private const val MASK = "…"
        private val NATIONAL_NUMBER = Regex("""\b\d{2}\.?\d{2}\.?\d{2}[- ]?\d{3}[. ]?\d{2}\b""")
        private val STATUSES = mapOf(
            "accepted" to BulkStatus.ACCEPTED,
            "rejected" to BulkStatus.REJECTED,
            "inProgress" to BulkStatus.IN_PROGRESS
        )
    }
}
