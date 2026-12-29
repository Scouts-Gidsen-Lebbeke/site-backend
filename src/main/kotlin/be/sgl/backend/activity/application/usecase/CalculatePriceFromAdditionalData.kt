package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.Registrable
import com.dashjoin.jsonata.Jsonata.jsonata
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

@Component
class CalculatePriceFromAdditionalData(
    private val jsonMapper: JsonMapper
) {

    fun execute(registrable: Registrable, additionalData: String?): Double {
        registrable.additionalFormRule ?: return 0.0
        additionalData ?: return 0.0
        val values = jsonMapper
            .readerFor(Map::class.java)
            .readValue<Map<String, Any?>>(additionalData)
            .mapValues { (_, value) -> (value as? String)?.toDoubleOrNull() ?: value }
        val result: Any? = jsonata(registrable.additionalFormRule).evaluate(values)
        return result?.toString()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    }
}
