package be.sgl.backend.organization

import be.sgl.backend.shared.address.AddressDTO

data class OwnerRegistration(
    val name: String,
    val description: String?,
    val address: AddressDTO,
    val addressExternalId: String?,
    val email: String?,
    val mobile: String?
)
