package be.sgl.backend.belcotax.application

import be.sgl.backend.belcotax.application.usecase.CreateDispatchLines.Companion.CONTACT_SCHEMA
import be.sgl.backend.belcotax.application.usecase.CreateDispatchLines.Companion.ORGANISATION_SCHEMA
import be.sgl.backend.belcotax.application.usecase.CreateDispatchLines.Companion.PERSON_SCHEMA
import be.sgl.backend.shared.exception.LocalizedException
import com.networknt.schema.Schema
import com.networknt.schema.SchemaRegistry
import com.networknt.schema.SpecificationVersion
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode

@Component
class DispatchSchemas(private val jsonMapper: JsonMapper) {

    private val registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
    private val ficheSchemas = SUPPORTED_YEARS.associateWith { readSchema("$it/fiche_86.json") }
    private val schemasById: Map<String, Schema> = buildMap {
        put(ORGANISATION_SCHEMA, registry.getSchema(readSchema("organisation.json")))
        put(CONTACT_SCHEMA, registry.getSchema(readSchema("contact.json")))
        put(PERSON_SCHEMA, registry.getSchema(readSchema("person.json")))
        ficheSchemas.values.forEach { put(it.schemaId(), registry.getSchema(it)) }
    }

    fun ficheSchemaId(year: Int): String {
        return ficheSchemas[year]?.schemaId() ?: throw LocalizedException("belcotax.service.dispatch.unsupported.year", year.toString())
    }

    fun validate(content: Map<String, Any>): List<String> {
        val node = jsonMapper.valueToTree<JsonNode>(content)
        return schemasById.getValue(content["\$s"] as String).validate(node) { context ->
            context.executionConfig { it.formatAssertionsEnabled(true) }
        }.map { it.toString() }
    }

    private fun readSchema(path: String): ObjectNode {
        val schema = ClassPathResource("belcotax/$path").inputStream.use { jsonMapper.readTree(it) } as ObjectNode
        return schema.put("\$schema", STANDARD_DIALECT)
    }

    private fun ObjectNode.schemaId() = get("\$id").asString()

    companion object {
        private const val STANDARD_DIALECT = "https://json-schema.org/draft/2020-12/schema"
        private val SUPPORTED_YEARS = listOf(2026)
    }
}
