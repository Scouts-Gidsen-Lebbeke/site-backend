package be.sgl.backend.access

import be.sgl.backend.organization.RoleSummary

interface ExternalRoleSync {
    fun started(userId: Int, role: RoleSummary)
    fun ended(userId: Int, role: RoleSummary)
}
