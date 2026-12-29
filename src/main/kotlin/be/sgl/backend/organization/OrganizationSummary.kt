package be.sgl.backend.organization

import be.sgl.backend.shared.address.Address

data class OrganizationSummary(
    val name: String,
    val address: Address,
    val email: String?,
    val mobile: String?,
    val kbo: String?
)
