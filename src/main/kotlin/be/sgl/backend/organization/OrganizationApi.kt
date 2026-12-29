package be.sgl.backend.organization

interface OrganizationApi {
    fun owner(): OrganizationSummary
    fun certifier(): OrganizationSummary
    fun representative(): Representative
    fun ownerExists(): Boolean
    fun createOwner(registration: OwnerRegistration)
}
