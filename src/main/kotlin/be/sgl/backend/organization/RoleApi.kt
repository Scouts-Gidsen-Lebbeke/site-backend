package be.sgl.backend.organization

interface RoleApi {
    fun findRoles(ids: Collection<Int>): List<RoleSummary>
    fun findStaffRoles(branchId: Int): List<RoleSummary>
    fun findMemberRole(branchId: Int): RoleSummary?
    fun findMemberRoles(): List<RoleSummary>
    fun getRole(id: Int): RoleSummary
    fun findByExternalId(externalId: String): RoleSummary?
    fun findAdminRole(): RoleSummary
    fun findStaffRoleToSync(branchId: Int): RoleSummary?
    fun ensureAdminRole(externalId: String?, backupExternalId: String?): RoleSummary?
    fun findRoleDtos(ids: Collection<Int>): Map<Int, RoleDTO>
}
