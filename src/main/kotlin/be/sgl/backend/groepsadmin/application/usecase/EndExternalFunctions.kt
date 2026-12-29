package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.groepsadmin.application.ExternalUsecase
import be.sgl.backend.groepsadmin.application.usecase.CheckForInitialRunExternal.Companion.VGA_FUNCTION
import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.groepsadmin.client.model.FunctieInstantie
import be.sgl.backend.groepsadmin.client.model.Lid
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.UserNotFoundException
import mu.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.core.context.SecurityContextHolder
import java.time.OffsetDateTime

@ExternalUsecase
class EndExternalFunctions(
    private val ledenApi: LedenApi,
    private val userApi: UserApi,
    private val roleApi: RoleApi,
    private val accessApi: AccessApi,
    @Value("\${organization.external.id}")
    private val externalOrganizationId: String
) {

    private val logger = KotlinLogging.logger {}

    fun execute(externalId: String, vararg functionIds: String?) {
        val existingLid = ledenApi.getLid(externalId)
        if (functionIds.contains(VGA_FUNCTION)) {
            migrateRootAdmin(externalId)
        }
        val lidPatch = Lid().apply {
            functies = existingLid.functies
                .filter { it.groep == externalOrganizationId && it.functie in functionIds && it.einde == null && it.functie != VGA_FUNCTION }
                .map {
                    logger.debug { "Ending external function $it..." }
                    it.apply { einde = OffsetDateTime.now() }
                }
            adressen = null
        }
        if (lidPatch.functies.isNotEmpty()) {
            ledenApi.patchLid(externalId, true, lidPatch)
        }
    }

    private fun migrateRootAdmin(externalIdOfOldRootAdmin: String) {
        val usernameOfCurrentUser = SecurityContextHolder.getContext().authentication?.name ?: return
        var externalIdOfNewRootAdmin = (userApi.findProfileByUsername(usernameOfCurrentUser)
            ?: throw UserNotFoundException(usernameOfCurrentUser)).externalId
        if (externalIdOfNewRootAdmin == externalIdOfOldRootAdmin) {
            val adminRole = roleApi.findByExternalId(VGA_FUNCTION)
                ?: throw IllegalStateException("Admin role corresponding to VGA not found")
            externalIdOfNewRootAdmin = userApi.findProfiles(accessApi.userIdsWithRole(adminRole.id)).values
                .first { it.externalId != externalIdOfOldRootAdmin }.externalId
        }
        val vgaFunction = FunctieInstantie().apply {
            groep = externalOrganizationId
            functie = VGA_FUNCTION
            begin = OffsetDateTime.now()
        }
        val lidPatch = Lid().apply {
            functies = listOf(vgaFunction)
        }
        ledenApi.patchLid(checkNotNull(externalIdOfNewRootAdmin) { "The new root admin is not linked to Groepsadmin!" }, true, lidPatch)
    }
}