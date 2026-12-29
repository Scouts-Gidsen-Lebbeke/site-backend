package be.sgl.backend.groepsadmin.application

import be.sgl.backend.access.ExternalRoleSync
import be.sgl.backend.groepsadmin.application.usecase.CreateExternalFunctions
import be.sgl.backend.groepsadmin.application.usecase.EndExternalFunctions
import be.sgl.backend.organization.RoleSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.util.ForExternalOrganization
import mu.KotlinLogging
import org.springframework.stereotype.Component

@Component
@ForExternalOrganization
class GroepsadminRoleSync(
    private val userApi: UserApi,
    private val createExternalFunctions: CreateExternalFunctions,
    private val endExternalFunctions: EndExternalFunctions
) : ExternalRoleSync {

    private val logger = KotlinLogging.logger {}

    override fun started(userId: Int, role: RoleSummary) {
        if (role.memberRole) {
            logger.info { "Starting a role synchronized automatically, skipping external synchronization." }
            return
        }
        val externalId = externalIdOf(userId, role) ?: return
        createExternalFunctions.execute(externalId, role.externalId, role.backupExternalId)
    }

    override fun ended(userId: Int, role: RoleSummary) {
        val externalId = externalIdOf(userId, role) ?: return
        endExternalFunctions.execute(externalId, role.externalId, role.backupExternalId)
    }

    private fun externalIdOf(userId: Int, role: RoleSummary): String? {
        val profile = userApi.findProfile(userId)
        return profile?.externalId ?: run {
            logger.warn { "User ${profile?.username} is not linked to Groepsadmin, skipping external synchronization of role ${role.name}." }
            null
        }
    }
}
