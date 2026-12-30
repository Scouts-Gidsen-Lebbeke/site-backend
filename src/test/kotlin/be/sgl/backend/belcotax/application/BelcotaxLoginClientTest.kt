package be.sgl.backend.belcotax.application

import be.sgl.backend.belcotax.application.BelcotaxApiPropertiesTestMother.acceptanceProperties
import be.sgl.backend.shared.exception.LocalizedException
import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.crypto.RSASSAVerifier
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import com.nimbusds.oauth2.sdk.pkce.CodeChallenge
import com.nimbusds.oauth2.sdk.pkce.CodeChallengeMethod
import com.nimbusds.oauth2.sdk.pkce.CodeVerifier
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatExceptionOfType
import org.assertj.core.api.Assertions.assertThatIllegalStateException
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.http.HttpMethod.POST
import org.springframework.http.HttpStatus.BAD_REQUEST
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.mock.http.client.MockClientHttpRequest
import org.springframework.test.web.client.ExpectedCount.manyTimes
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withException
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.security.KeyPairGenerator
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset.UTC
import java.util.Base64
import java.util.Date

class BelcotaxLoginClientTest {

    private val now = Instant.parse("2027-02-01T10:00:00Z")
    private val signingKey = BelcotaxSigningKey(
        Base64.getEncoder().encodeToString(KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().private.encoded)
    )
    private val restClientBuilder = RestClient.builder()
    private val server = MockRestServiceServer.bindTo(restClientBuilder).build()
    private val tokenEndpoint = "https://fediamapi-a.minfin.be/sso/oauth2/access_token"
    private val issuer = "https://fediamapi-a.minfin.be/sso/oauth2"
    private val sentForms = mutableListOf<Map<String, String>>()
    private val testee = BelcotaxLoginClient(acceptanceProperties(), signingKey, restClientBuilder.build(), JsonMapper(), Clock.fixed(now, UTC))

    @Test
    fun `should create the login address when a login starts`() {
        // when
        val login = testee.start("0800342347")

        // then
        assertThat(login.url.toString()).startsWith("https://fediamapi-a.minfin.be/sso/oauth2/authorize?")
        assertThat(login.url.queryParameters()).containsExactlyInAnyOrderEntriesOf(mapOf(
            "response_type" to "code",
            "client_id" to "clientId",
            "scope" to "openid profile belcotax-manage-api",
            "redirect_uri" to "https://site.be/api/belcotax/oauth/callback",
            "state" to login.state,
            "nonce" to login.nonce,
            "code_challenge_method" to "S256",
            "code_challenge" to CodeChallenge.compute(CodeChallengeMethod.S256, CodeVerifier(login.codeVerifier)).value,
            "claims" to """{"ecb":"0800342347"}"""
        ))
        assertThat(login.url.queryParameters().getValue("code_challenge")).hasSize(43)
        assertThat(login.enterpriseNumber).isEqualTo("0800342347")
    }

    @Test
    fun `should not start a login when the private key is not valid`() {
        // given
        val withInvalidKey = BelcotaxLoginClient(acceptanceProperties(), BelcotaxSigningKey("invalid"), restClientBuilder.build(), JsonMapper(), Clock.fixed(now, UTC))

        // when / then
        assertThatIllegalStateException().isThrownBy { withInvalidKey.start("0800342347") }
    }

    @Test
    fun `should use new secrets when another login starts`() {
        // when
        val logins = List(2) { testee.start("0800342347") }

        // then
        assertThat(logins.map { it.state }).doesNotHaveDuplicates()
        assertThat(logins.map { it.nonce }).doesNotHaveDuplicates()
        assertThat(logins.map { it.codeVerifier }).doesNotHaveDuplicates()
    }

    @Test
    fun `should return the tokens when the login is finished`() {
        // given
        val login = testee.start("0800342347")
        respondWithTokens(idTokenClaims(login))

        // when
        val tokens = testee.finish(login, "code", issuer)

        // then
        assertThat(tokens.accessToken).isEqualTo("accessToken")
        assertThat(tokens.refreshToken).isEqualTo("refreshToken")
        assertThat(tokens.expiresAt).isEqualTo(now.plusSeconds(299))
        assertThat(sentForms.single()).containsAllEntriesOf(mapOf(
            "grant_type" to "authorization_code",
            "code" to "code",
            "redirect_uri" to "https://site.be/api/belcotax/oauth/callback",
            "code_verifier" to login.codeVerifier,
            "client_id" to "clientId",
            "client_assertion_type" to "urn:ietf:params:oauth:client-assertion-type:jwt-bearer"
        ))
    }

    @Test
    fun `should identify the application with a signed assertion when it requests tokens`() {
        // given
        val login = testee.start("0800342347")
        respondWithTokens(idTokenClaims(login))

        // when
        repeat(2) { testee.finish(login, "code", issuer) }

        // then
        val publishedKey = JWKSet.parse(signingKey.publicKeySet()).keys.single().toRSAKey()
        val assertions = sentForms.map { SignedJWT.parse(it.getValue("client_assertion")) }
        assertThat(assertions).hasSize(2).allSatisfy {
            assertThat(it.verify(RSASSAVerifier(publishedKey))).isTrue()
            assertThat(it.header.type).isEqualTo(JOSEObjectType.JWT)
            assertThat(it.header.algorithm).isEqualTo(JWSAlgorithm.RS256)
            assertThat(it.header.keyID).isEqualTo(publishedKey.keyID)
            assertThat(it.jwtClaimsSet.issuer).isEqualTo("clientId")
            assertThat(it.jwtClaimsSet.subject).isEqualTo("clientId")
            assertThat(it.jwtClaimsSet.audience).containsExactly(tokenEndpoint)
            assertThat(it.jwtClaimsSet.expirationTime.toInstant()).isEqualTo(now.plusSeconds(300))
        }
        assertThat(assertions.map { it.jwtClaimsSet.jwtid }).doesNotContainNull().doesNotHaveDuplicates()
    }

    @ParameterizedTest
    @ValueSource(strings = ["nonce", "iss", "aud", "customerEcb"])
    fun `should refuse the login when a claim does not match`(claim: String) {
        // given
        val login = testee.start("0800342347")
        respondWithTokens(JWTClaimsSet.Builder(idTokenClaims(login)).claim(claim, "other").build())

        // when / then
        assertLoginFails { testee.finish(login, "code", issuer) }
    }

    @Test
    fun `should refuse the login when the id token has expired`() {
        // given
        val login = testee.start("0800342347")
        respondWithTokens(JWTClaimsSet.Builder(idTokenClaims(login)).expirationTime(Date.from(now.minusSeconds(120))).build())

        // when / then
        assertLoginFails { testee.finish(login, "code", issuer) }
    }

    @Test
    fun `should not request tokens when another issuer answers`() {
        // given
        val login = testee.start("0800342347")

        // when / then
        assertLoginFails { testee.finish(login, "code", "https://evil.be") }
    }

    @ParameterizedTest
    @ValueSource(strings = ["<html></html>", "{}", """{"access_token":"accessToken","expires_in":299}""", """{"access_token":"accessToken","expires_in":299,"id_token":"invalid"}"""])
    fun `should refuse the login when the answer is incomplete`(body: String) {
        // given
        val login = testee.start("0800342347")
        server.expect(requestTo(tokenEndpoint)).andRespond(withSuccess(body, APPLICATION_JSON))

        // when / then
        assertLoginFails { testee.finish(login, "code", null) }
    }

    @Test
    fun `should refuse the login when fps finance refuses the code`() {
        // given
        val login = testee.start("0800342347")
        server.expect(requestTo(tokenEndpoint)).andRespond(withStatus(BAD_REQUEST).contentType(APPLICATION_JSON).body("""{"error":"invalid_grant"}"""))

        // when / then
        assertLoginFails { testee.finish(login, "code", null) }
    }

    @Test
    fun `should refuse the login when the connection drops`() {
        // given
        val login = testee.start("0800342347")
        server.expect(requestTo(tokenEndpoint)).andRespond(withException(IOException("reset")))

        // when / then
        assertLoginFails { testee.finish(login, "code", null) }
    }

    @Test
    fun `should return new tokens when they are refreshed`() {
        // given
        server.expect(requestTo(tokenEndpoint)).andRespond { request ->
            sentForms.add((request as MockClientHttpRequest).bodyAsString.formParameters())
            withSuccess("""{"access_token":"accessToken2","refresh_token":"refreshToken2","expires_in":299}""", APPLICATION_JSON).createResponse(request)
        }

        // when
        val tokens = testee.refresh(BelcotaxTokens("accessToken", "refreshToken", now))

        // then
        assertThat(tokens.accessToken).isEqualTo("accessToken2")
        assertThat(tokens.refreshToken).isEqualTo("refreshToken2")
        assertThat(sentForms.single()).containsEntry("grant_type", "refresh_token").containsEntry("refresh_token", "refreshToken").containsKey("client_assertion")
    }

    @Test
    fun `should hide secrets when logins and tokens are printed`() {
        // given
        val login = testee.start("0800342347")

        // when
        val printed = "$login ${BelcotaxTokens("accessToken", "refreshToken", now)}"

        // then
        assertThat(printed).doesNotContain(login.state, login.nonce, login.codeVerifier, "accessToken", "refreshToken")
    }

    private fun assertLoginFails(login: () -> Unit) {
        assertThatExceptionOfType(LocalizedException::class.java).isThrownBy { login() }.withMessage("belcotax.login.failed").withNoCause()
    }

    private fun idTokenClaims(login: PendingLogin) = JWTClaimsSet.Builder()
        .issuer(issuer)
        .audience("clientId")
        .expirationTime(Date.from(now.plusSeconds(3600)))
        .claim("nonce", login.nonce)
        .claim("customerEcb", "0800342347")
        .build()

    private fun respondWithTokens(idTokenClaims: JWTClaimsSet) {
        val idToken = signingKey.sign(idTokenClaims).serialize()
        server.expect(manyTimes(), requestTo(tokenEndpoint)).andExpect(method(POST)).andRespond { request ->
            sentForms.add((request as MockClientHttpRequest).bodyAsString.formParameters())
            withSuccess("""{"access_token":"accessToken","refresh_token":"refreshToken","expires_in":299,"id_token":"$idToken"}""", APPLICATION_JSON)
                .createResponse(request)
        }
    }

    private fun URI.queryParameters() = rawQuery.formParameters()

    private fun String.formParameters() = split("&").associate {
        it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), Charsets.UTF_8)
    }
}
