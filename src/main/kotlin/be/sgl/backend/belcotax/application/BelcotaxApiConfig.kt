package be.sgl.backend.belcotax.application

import be.sgl.backend.belcotax.domain.BelcotaxEnvironment
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.ACCEPTANCE
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.PRODUCTION
import be.sgl.backend.shared.util.WhenNotBlank
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient
import java.net.http.HttpClient
import java.time.Clock
import java.time.Duration

@Configuration
@WhenNotBlank("belcotax.api.client-id")
class BelcotaxApiConfig {

    @Bean
    fun belcotaxApiProperties(
        @Value("\${belcotax.api.client-id}") clientId: String,
        @Value("\${belcotax.api.environment}") configuredEnvironment: String,
        @Value("\${belcotax.api.auth-url}") authUrl: String,
        @Value("\${belcotax.api.api-url}") apiUrl: String,
        @Value("\${belcotax.api.redirect-uri}") redirectUri: String,
        @Value("\${belcotax.api.return-url}") returnUrl: String
    ): BelcotaxApiProperties {
        val environment = configuredEnvironment.ifBlank { ACCEPTANCE.name }.let { BelcotaxEnvironment.valueOf(it.uppercase()) }
        return BelcotaxApiProperties(
            clientId = clientId,
            environment = environment,
            authUrl = authUrl.ifBlank { DEFAULT_AUTH_URLS.getValue(environment) },
            apiUrl = apiUrl.ifBlank { DEFAULT_API_URLS[environment].orEmpty() },
            redirectUri = redirectUri,
            returnUrl = returnUrl
        )
    }

    @Bean
    fun belcotaxRestClient(): RestClient {
        val httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
        val requestFactory = JdkClientHttpRequestFactory(httpClient).apply { setReadTimeout(Duration.ofSeconds(60)) }
        return RestClient.builder().requestFactory(requestFactory).build()
    }

    @Bean
    fun belcotaxClock(): Clock = Clock.systemDefaultZone()

    companion object {
        private val DEFAULT_AUTH_URLS = mapOf(
            ACCEPTANCE to "https://fediamapi-a.minfin.be/sso/oauth2",
            PRODUCTION to "https://fediamapi.minfin.fgov.be/sso/oauth2"
        )
        private val DEFAULT_API_URLS = mapOf(ACCEPTANCE to "https://wsapi-a.minfin.be/Belcotax/Bulk/OAU/v1")
    }
}
