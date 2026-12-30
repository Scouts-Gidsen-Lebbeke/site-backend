package be.sgl.backend.shared.config

import be.sgl.backend.belcotax.application.BelcotaxApiClient
import be.sgl.backend.belcotax.application.BelcotaxApiProperties
import be.sgl.backend.belcotax.domain.BulkProblem
import be.sgl.backend.belcotax.domain.BulkStatus
import be.sgl.backend.belcotax.domain.SubmitResult
import org.springframework.context.annotation.Primary
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

@Primary
@Component
class MockedBelcotaxApiClient(properties: BelcotaxApiProperties, belcotaxRestClient: RestClient, jsonMapper: JsonMapper) :
    BelcotaxApiClient(properties, belcotaxRestClient, jsonMapper) {

    override fun submit(accessToken: String, file: ByteArray): SubmitResult {
        val expectedStatus = BulkStatus.entries.first { it.name in String(file) }
        return SubmitResult.Accepted("${expectedStatus.name}-${UUID.randomUUID()}", 1)
    }

    override fun status(accessToken: String, bulkId: String) = BulkStatus.valueOf(bulkId.substringBefore("-"))

    override fun feedback(accessToken: String, bulkId: String) = listOf(BulkProblem("key", 1, listOf("field"), "message"))
}
