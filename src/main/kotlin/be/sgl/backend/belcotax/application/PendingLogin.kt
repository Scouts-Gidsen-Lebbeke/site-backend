package be.sgl.backend.belcotax.application

import java.net.URI
import java.time.Instant

class PendingLogin(
    val url: URI,
    val state: String,
    val nonce: String,
    val codeVerifier: String,
    val enterpriseNumber: String
)

class BelcotaxTokens(val accessToken: String, val refreshToken: String?, val expiresAt: Instant)
