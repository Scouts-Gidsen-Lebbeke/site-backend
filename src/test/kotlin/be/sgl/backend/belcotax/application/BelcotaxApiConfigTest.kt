package be.sgl.backend.belcotax.application

import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.ACCEPTANCE
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.PRODUCTION
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.test.context.runner.ApplicationContextRunner

class BelcotaxApiConfigTest {

    private val contextRunner = ApplicationContextRunner()
        .withUserConfiguration(BelcotaxApiConfig::class.java)
        .withPropertyValues(
            "belcotax.api.environment=",
            "belcotax.api.auth-url=",
            "belcotax.api.api-url=",
            "belcotax.api.redirect-uri=https://site.be/api/belcotax/oauth/callback",
            "belcotax.api.return-url=https://site.be/belcotax"
        )
    private val configured = contextRunner.withPropertyValues("belcotax.api.client-id=clientId")

    @Test
    fun `should not be available when no client id is configured`() {
        // given
        val unconfigured = contextRunner.withPropertyValues("belcotax.api.client-id=")

        // when / then
        unconfigured.run { assertThat(it.getBeansOfType(BelcotaxApiProperties::class.java)).isEmpty() }
    }

    @Test
    fun `should use the acceptance environment when only the client id is configured`() {
        // when / then
        configured.run {
            val properties = it.getBean(BelcotaxApiProperties::class.java)
            assertThat(properties.environment).isEqualTo(ACCEPTANCE)
            assertThat(properties.authUrl).isEqualTo("https://fediamapi-a.minfin.be/sso/oauth2")
            assertThat(properties.apiUrl).isEqualTo("https://wsapi-a.minfin.be/Belcotax/Bulk/OAU/v1")
            assertThat(properties.redirectUri).isEqualTo("https://site.be/api/belcotax/oauth/callback")
        }
    }

    @Test
    fun `should use the production login when production is configured`() {
        // given
        val production = configured.withPropertyValues("belcotax.api.environment=production", "belcotax.api.api-url=https://wsapi.minfin.be/v1")

        // when / then
        production.run {
            val properties = it.getBean(BelcotaxApiProperties::class.java)
            assertThat(properties.environment).isEqualTo(PRODUCTION)
            assertThat(properties.authUrl).isEqualTo("https://fediamapi.minfin.fgov.be/sso/oauth2")
            assertThat(properties.apiUrl).isEqualTo("https://wsapi.minfin.be/v1")
        }
    }

    @Test
    fun `should fail to start when production has no api url`() {
        // given
        val production = configured.withPropertyValues("belcotax.api.environment=production")

        // when / then
        production.run { assertThat(it.startupFailure).rootCause().hasMessageContaining("belcotax.api.api-url") }
    }

    @ParameterizedTest
    @ValueSource(strings = [
        "belcotax.api.api-url=https://wsapi-a.minfin.be/v1",
        "belcotax.api.auth-url=https://fediamapi-a.minfin.be/sso/oauth2",
        "belcotax.api.api-url=http://wsapi.minfin.be/v1"
    ])
    fun `should fail to start when production has an unsafe address`(property: String) {
        // given
        val production = configured.withPropertyValues("belcotax.api.environment=production", "belcotax.api.api-url=https://wsapi.minfin.be/v1", property)

        // when / then
        production.run { assertThat(it).hasFailed() }
    }

    @ParameterizedTest
    @ValueSource(strings = [
        "belcotax.api.api-url=https://wsapi.minfin.be/v1",
        "belcotax.api.auth-url=https://fediamapi.minfin.fgov.be/sso/oauth2",
        "belcotax.api.api-url=https://evil.be/wsapi-a.minfin.be"
    ])
    fun `should fail to start when acceptance has an address of another environment`(property: String) {
        // given
        val acceptance = configured.withPropertyValues(property)

        // when / then
        acceptance.run { assertThat(it).hasFailed() }
    }
}
