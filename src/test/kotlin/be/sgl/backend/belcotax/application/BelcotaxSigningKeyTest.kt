package be.sgl.backend.belcotax.application

import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.RSAKey
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.security.KeyPairGenerator
import java.util.Base64

class BelcotaxSigningKeyTest {

    private val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val configuredKey = Base64.getEncoder().encodeToString(keyPair.private.encoded)

    @Test
    fun `should publish the public key that belongs to the configured private key`() {
        // given
        val testee = BelcotaxSigningKey(configuredKey)

        // when
        val keySet = testee.publicKeySet()

        // then
        val key = JWKSet.parse(keySet).keys.single() as RSAKey
        assertThat(key.toRSAPublicKey()).isEqualTo(keyPair.public)
    }

    @Test
    fun `should mark the key for rs256 signatures when published`() {
        // given
        val testee = BelcotaxSigningKey(configuredKey)

        // when
        val keySet = testee.publicKeySet()

        // then
        val key = (keySet["keys"] as List<*>).single() as Map<*, *>
        assertThat(key.keys).containsExactlyInAnyOrder("kty", "use", "alg", "kid", "n", "e")
        assertThat(key["use"]).isEqualTo("sig")
        assertThat(key["alg"]).isEqualTo("RS256")
    }

    @Test
    fun `should keep the same key id when the application restarts`() {
        // given
        val keyIds = List(2) { BelcotaxSigningKey(configuredKey) }.map { JWKSet.parse(it.publicKeySet()).keys.single().keyID }

        // when
        val distinctKeyIds = keyIds.distinct()

        // then
        assertThat(distinctKeyIds).singleElement().asString().isNotBlank()
    }

    @Test
    fun `should fail only when used and without revealing the key when it is not valid`() {
        // given
        val invalidKey = "bm90IGEga2V5"
        val testee = BelcotaxSigningKey(invalidKey)

        // when / then
        assertThatThrownBy { testee.publicKeySet() }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("The configured Belcotax private key is not valid!")
            .hasNoCause()
    }
}
