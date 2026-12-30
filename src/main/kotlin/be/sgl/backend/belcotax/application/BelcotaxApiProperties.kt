package be.sgl.backend.belcotax.application

import be.sgl.backend.belcotax.domain.BelcotaxEnvironment
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.ACCEPTANCE
import java.net.URI

class BelcotaxApiProperties(
    val clientId: String,
    val environment: BelcotaxEnvironment,
    val authUrl: String,
    val apiUrl: String,
    val redirectUri: String,
    val returnUrl: String
) {

    init {
        checkAddress("belcotax.api.auth-url", authUrl)
        checkAddress("belcotax.api.api-url", apiUrl)
    }

    private fun checkAddress(property: String, address: String) {
        check(address.isNotBlank()) { "$property is required for the $environment environment!" }
        val uri = URI(address)
        check(uri.scheme == "https") { "$property must be an https address!" }
        val isAcceptanceHost = uri.host.orEmpty().endsWith(ACCEPTANCE_HOST_SUFFIX)
        check(isAcceptanceHost == (environment == ACCEPTANCE)) { "$property does not belong to the $environment environment!" }
    }

    companion object {
        private const val ACCEPTANCE_HOST_SUFFIX = "-a.minfin.be"
    }
}
