package be.sgl.backend.belcotax.application

import be.sgl.backend.shared.util.WhenNotBlank
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.jwk.RSAKey
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.security.KeyFactory
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec
import java.util.Base64

@Component
@WhenNotBlank("belcotax.api.private-key")
class BelcotaxSigningKey(@Value("\${belcotax.api.private-key}") private val encodedPrivateKey: String) {

    private val publicKey: RSAKey by lazy {
        runCatching { readPublicKey() }.getOrNull() ?: error("The configured Belcotax private key is not valid!")
    }

    fun publicKeySet(): Map<String, Any> = JWKSet(publicKey).toJSONObject()

    private fun readPublicKey(): RSAKey {
        val keyFactory = KeyFactory.getInstance("RSA")
        val privateKey = keyFactory.generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(encodedPrivateKey.trim()))) as RSAPrivateCrtKey
        val publicKey = keyFactory.generatePublic(RSAPublicKeySpec(privateKey.modulus, privateKey.publicExponent)) as RSAPublicKey
        return RSAKey.Builder(publicKey).keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256).keyIDFromThumbprint().build()
    }
}
