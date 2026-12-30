package be.sgl.backend.shared.config

import be.sgl.backend.belcotax.application.BelcotaxApiProperties
import be.sgl.backend.belcotax.application.BelcotaxLoginClient
import be.sgl.backend.belcotax.application.BelcotaxSigningKey
import be.sgl.backend.belcotax.application.BelcotaxTokens
import be.sgl.backend.belcotax.application.PendingLogin
import org.springframework.context.annotation.Primary
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Instant

@Primary
@Component
class MockedBelcotaxLoginClient(
    properties: BelcotaxApiProperties,
    signingKey: BelcotaxSigningKey,
    belcotaxRestClient: RestClient,
    jsonMapper: JsonMapper,
    belcotaxClock: Clock
) : BelcotaxLoginClient(properties, signingKey, belcotaxRestClient, jsonMapper, belcotaxClock) {

    override fun finish(login: PendingLogin, code: String, issuer: String?) = BelcotaxTokens("secretToken", "secretRefresh", Instant.MAX)
}
