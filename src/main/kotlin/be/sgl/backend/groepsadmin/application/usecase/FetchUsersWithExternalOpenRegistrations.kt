package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.ExternalUsecase
import be.sgl.backend.groepsadmin.client.api.LidaanvragenApi
import be.sgl.backend.people.UserApi
import mu.KotlinLogging

@ExternalUsecase
class FetchUsersWithExternalOpenRegistrations(
    private val userApi: UserApi,
    private val lidaanvragenApi: LidaanvragenApi
) {

    private val logger = KotlinLogging.logger {}

    fun execute(): Map<Int, String> {
        logger.info { "Fetching users with external open registrations..." }
        val externalRegistrations = lidaanvragenApi.aanvragen.aanvragen
        logger.info { "Found ${externalRegistrations.size} external open registrations..." }
        return externalRegistrations.mapNotNull {
            val userId = userApi.findIdByNameFirstNameAndEmail(it.achternaam, it.voornaam, it.email) ?: return@mapNotNull null
            userId to it.id
        }.associate { it }
    }
}
