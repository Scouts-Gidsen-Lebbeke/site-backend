package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.groepsadmin.application.ExternalUsecase
import be.sgl.backend.groepsadmin.application.GroepsadminRegistrationAcceptor.Companion.toLid
import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.groepsadmin.client.api.LidaanvragenApi
import be.sgl.backend.groepsadmin.client.model.FunctieInstantie
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.organization.RoleSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserProfile
import mu.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import java.time.OffsetDateTime

@ExternalUsecase
class AcceptExternalMembershipRequest(
    @Value("\${organization.external.id}")
    private val externalOrganizationId: String,
    private val userApi: UserApi,
    private val lidaanvragenApi: LidaanvragenApi,
    private val ledenApi: LedenApi,
    private val createExternalFunctions: CreateExternalFunctions,
    private val roleApi: RoleApi,
    private val accessApi: AccessApi
) {

    private val logger = KotlinLogging.logger {}

    fun execute(profile: UserProfile, requestId: String): Boolean {
        logger.info { "User has external membership request $requestId, trying to accept..." }
        val newRole = roleApi.findRoles(accessApi.roleIdsOf(profile.id)).firstOrNull { it.forExternalSync }
        if (newRole == null) {
            logger.info { "Internal membership didn't assign role, manual intervention is needed." }
            return false
        }
        logger.info { "Internal membership assigned role ${newRole.name}, passing it for external creation..." }
        userApi.linkExternalId(profile.id, createExternalMemberForUser(profile, newRole))
        lidaanvragenApi.deleteAanvraag(requestId, "ja", false)
        logger.info { "External membership request accepted." }
        return true
    }

    private fun createExternalMemberForUser(profile: UserProfile, newRole: RoleSummary): String {
        logger.info { "Translating internal user #${profile.id} into an external user..." }
        var newLid = profile.toLid()
        newLid.functies = listOf(
            FunctieInstantie().apply {
                groep = externalOrganizationId
                functie = checkNotNull(newRole.externalId) { "Role ${newRole.name} has no external function to assign!" }
                begin = OffsetDateTime.now()
            }
        )
        newLid = ledenApi.postLid(false, newLid, null)
        logger.info { "Created external member with id ${newLid.id} and external function ${newRole.externalId}" }
        newRole.backupExternalId?.let {
            logger.info { "${newRole.name} has an additional external function $it to link..." }
            createExternalFunctions.execute(newLid.id, it)
        }
        return newLid.id
    }
}
