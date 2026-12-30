package be.sgl.backend.belcotax.application

import be.sgl.backend.shared.util.WhenNotBlank
import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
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

    private val key: RSAKey by lazy {
        runCatching { readKey() }.getOrNull() ?: error("The configured Belcotax private key is not valid!")
    }

    fun checkValid() {
        check(key.isPrivate)
    }

    fun publicKeySet(): Map<String, Any> = JWKSet(key.toPublicJWK()).toJSONObject()

    fun sign(claims: JWTClaimsSet): SignedJWT {
        val header = JWSHeader.Builder(JWSAlgorithm.RS256).type(JOSEObjectType.JWT).keyID(key.keyID).build()
        return SignedJWT(header, claims).apply { sign(RSASSASigner(key)) }
    }

    private fun readKey(): RSAKey {
        val keyFactory = KeyFactory.getInstance("RSA")
        val privateKey = keyFactory.generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(encodedPrivateKey.trim()))) as RSAPrivateCrtKey
        val publicKey = keyFactory.generatePublic(RSAPublicKeySpec(privateKey.modulus, privateKey.publicExponent)) as RSAPublicKey
        return RSAKey.Builder(publicKey).privateKey(privateKey).keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256).keyIDFromThumbprint().build()
    }
}
