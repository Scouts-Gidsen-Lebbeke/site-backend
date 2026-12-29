package be.sgl.backend.organization

interface OrganizationApi {
    fun owner(): OrganizationSummary
    fun representative(): Representative
}
