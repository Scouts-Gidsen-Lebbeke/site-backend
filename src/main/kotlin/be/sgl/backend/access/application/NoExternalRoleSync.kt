package be.sgl.backend.access.application

import be.sgl.backend.access.ExternalRoleSync
import be.sgl.backend.organization.RoleSummary
import be.sgl.backend.shared.util.ForInternalOrganization
import org.springframework.stereotype.Component

@Component
@ForInternalOrganization
class NoExternalRoleSync : ExternalRoleSync {

    override fun started(userId: Int, role: RoleSummary) {
    }

    override fun ended(userId: Int, role: RoleSummary) {
    }
}
