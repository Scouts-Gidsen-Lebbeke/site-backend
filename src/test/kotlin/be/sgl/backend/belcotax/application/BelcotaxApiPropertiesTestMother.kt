package be.sgl.backend.belcotax.application

import be.sgl.backend.belcotax.domain.BelcotaxEnvironment

object BelcotaxApiPropertiesTestMother {

    fun acceptanceProperties() = BelcotaxApiProperties(
        clientId = "clientId",
        environment = BelcotaxEnvironment.ACCEPTANCE,
        authUrl = "https://fediamapi-a.minfin.be/sso/oauth2",
        apiUrl = "https://wsapi-a.minfin.be/Belcotax/Bulk/OAU/v1",
        redirectUri = "https://site.be/api/belcotax/oauth/callback",
        returnUrl = "https://site.be/belcotax"
    )

    fun productionProperties() = BelcotaxApiProperties(
        clientId = "clientId",
        environment = BelcotaxEnvironment.PRODUCTION,
        authUrl = "https://fediamapi.minfin.fgov.be/sso/oauth2",
        apiUrl = "https://wsapi.minfin.be/v1",
        redirectUri = "https://site.be/api/belcotax/oauth/callback",
        returnUrl = "https://site.be/belcotax"
    )
}
