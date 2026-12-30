package be.sgl.backend.belcotax.application

import be.sgl.backend.shared.exception.LocalizedException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper

class DispatchSchemasTest {

    private val testee = DispatchSchemas(JsonMapper())

    @Test
    fun `should give the id of the bundled fiche schema when the year is supported`() {
        // given

        // when
        val schemaId = testee.ficheSchemaId(2026)

        // then
        assertThat(schemaId).isEqualTo("urn:f:d:2026:86:9")
    }

    @Test
    fun `should fail when there is no schema for the year`() {
        // given

        // when / then
        assertThatThrownBy { testee.ficheSchemaId(2025) }
            .isInstanceOf(LocalizedException::class.java)
            .hasMessage("belcotax.service.dispatch.unsupported.year")
            .satisfies({ assertThat((it as LocalizedException).params).containsExactly("2025") })
    }
}
