package be.sgl.backend.belcotax.application

import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.WhenNotBlank
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import com.nimbusds.oauth2.sdk.id.State
import com.nimbusds.oauth2.sdk.pkce.CodeChallenge
import com.nimbusds.oauth2.sdk.pkce.CodeChallengeMethod
import com.nimbusds.oauth2.sdk.pkce.CodeVerifier
import com.nimbusds.openid.connect.sdk.Nonce
import mu.KotlinLogging
import org.springframework.http.HttpStatus.OK
import org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient
import org.springframework.web.util.UriComponentsBuilder
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Duration
import java.util.Date
import java.util.UUID

@Component
@WhenNotBlank("belcotax.api.client-id")
class BelcotaxLoginClient(
    private val properties: BelcotaxApiProperties,
    private val signingKey: BelcotaxSigningKey,
    private val belcotaxRestClient: RestClient,
    private val jsonMapper: JsonMapper,
    private val belcotaxClock: Clock
) {

    private val logger = KotlinLogging.logger {}
    private val tokenEndpoint = "${properties.authUrl}/access_token"

    fun start(enterpriseNumber: String): PendingLogin {
        signingKey.checkValid()
        val state = State().value
        val nonce = Nonce().value
        val codeVerifier = CodeVerifier()
        val parameters = mapOf(
            "response_type" to "code",
            "client_id" to properties.clientId,
            "scope" to SCOPE,
            "redirect_uri" to properties.redirectUri,
            "state" to state,
            "nonce" to nonce,
            "code_challenge_method" to CodeChallengeMethod.S256.value,
            "code_challenge" to CodeChallenge.compute(CodeChallengeMethod.S256, codeVerifier).value,
            "claims" to """{"ecb":"$enterpriseNumber"}"""
        )
        val url = UriComponentsBuilder.fromUriString("${properties.authUrl}/authorize")
            .apply { parameters.keys.forEach { queryParam(it, "{$it}") } }
            .encode()
            .buildAndExpand(parameters)
            .toUri()
        return PendingLogin(url, state, nonce, codeVerifier.value, enterpriseNumber)
    }

    fun finish(login: PendingLogin, code: String, issuer: String?): BelcotaxTokens {
        if (issuer != null && issuer != properties.authUrl) {
            loginFailed("unexpected issuer")
        }
        val response = requestTokens(
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to properties.redirectUri,
            "code_verifier" to login.codeVerifier
        )
        checkIdToken(response.text("id_token"), login)
        return response.toTokens()
    }

    fun refresh(tokens: BelcotaxTokens): BelcotaxTokens {
        val refreshToken = tokens.refreshToken ?: loginFailed("no refresh token")
        return requestTokens("grant_type" to "refresh_token", "refresh_token" to refreshToken).toTokens()
    }

    private fun requestTokens(vararg parameters: Pair<String, String>): JsonNode {
        val form = LinkedMultiValueMap<String, String>()
        (parameters.toList() + clientAuthentication()).forEach { (name, value) -> form.add(name, value) }
        val (status, body) = try {
            belcotaxRestClient.post()
                .uri(tokenEndpoint)
                .contentType(APPLICATION_FORM_URLENCODED)
                .accept(APPLICATION_JSON)
                .body(form)
                .exchange { _, response -> response.statusCode to runCatching { jsonMapper.readTree(response.body) }.getOrNull() }!!
        } catch (_: ResourceAccessException) {
            loginFailed("no connection")
        }
        if (status != OK || body == null) {
            loginFailed("status ${status.value()}, error ${body?.text("error")}")
        }
        return body
    }

    private fun clientAuthentication() = listOf(
        "client_id" to properties.clientId,
        "client_assertion_type" to "urn:ietf:params:oauth:client-assertion-type:jwt-bearer",
        "client_assertion" to signingKey.sign(
            JWTClaimsSet.Builder()
                .issuer(properties.clientId)
                .subject(properties.clientId)
                .audience(tokenEndpoint)
                .expirationTime(Date.from(belcotaxClock.instant().plus(ASSERTION_VALIDITY)))
                .jwtID(UUID.randomUUID().toString())
                .build()
        ).serialize()
    )

    private fun checkIdToken(idToken: String?, login: PendingLogin) {
        val claims = runCatching { SignedJWT.parse(idToken).jwtClaimsSet }.getOrNull() ?: loginFailed("no readable id token")
        val mismatches = mapOf(
            "iss" to (claims.issuer == properties.authUrl),
            "aud" to (properties.clientId in claims.audience),
            "exp" to (claims.expirationTime?.toInstant()?.isAfter(belcotaxClock.instant().minus(CLOCK_SKEW)) == true),
            "nonce" to (claims.getClaim("nonce") == login.nonce),
            "customerEcb" to (claims.getClaim("customerEcb") == login.enterpriseNumber)
        ).filterValues { !it }.keys
        if (mismatches.isNotEmpty()) {
            loginFailed("unexpected id token claims $mismatches")
        }
    }

    private fun JsonNode.toTokens(): BelcotaxTokens {
        val accessToken = text("access_token") ?: loginFailed("no access token")
        val expiresAt = belcotaxClock.instant().plusSeconds(text("expires_in")?.toLongOrNull() ?: 0)
        return BelcotaxTokens(accessToken, text("refresh_token"), expiresAt)
    }

    private fun loginFailed(reason: String): Nothing {
        logger.warn { "FPS Finance login failed: $reason" }
        throw LocalizedException("belcotax.login.failed")
    }

    companion object {
        private const val SCOPE = "openid profile belcotax-manage-api"
        private val ASSERTION_VALIDITY = Duration.ofMinutes(5)
        private val CLOCK_SKEW = Duration.ofMinutes(1)
    }
}
