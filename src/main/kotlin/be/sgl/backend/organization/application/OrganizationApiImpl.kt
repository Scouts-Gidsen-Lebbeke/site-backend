package be.sgl.backend.organization.application

import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.organization.OrganizationSummary
import be.sgl.backend.organization.Representative
import org.springframework.stereotype.Component

@Component
class OrganizationApiImpl(
    private val organizationProvider: OrganizationProvider,
    private val getRepresentativeForOwner: GetRepresentativeForOwner
) : OrganizationApi {

    override fun owner(): OrganizationSummary {
        val owner = organizationProvider.getOwner()
        return OrganizationSummary(owner.name, owner.address, owner.getEmail())
    }

    override fun representative(): Representative {
        return getRepresentativeForOwner.execute()
    }
}
