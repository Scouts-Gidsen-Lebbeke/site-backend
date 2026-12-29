package be.sgl.backend.organization.web.dto

import be.sgl.backend.organization.domain.OrganizationType
import be.sgl.backend.shared.address.AddressDTO
import be.sgl.backend.shared.util.Kbo
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull

data class CreateOrUpdateOrganizationRequest(
    @field:NotBlank
    var name: String?,
    @field:NotNull
    var type: OrganizationType?,
    @field:Kbo
    var kbo: String?,
    @field:NotNull
    var address: AddressDTO?,
    var contactMethods: List<ContactMethodDTO>,
    var image: String?,
    var description: String?
)