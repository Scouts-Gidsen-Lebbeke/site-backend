package be.sgl.backend.organization.application

import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.organization.OrganizationSummary
import be.sgl.backend.organization.OwnerRegistration
import be.sgl.backend.organization.Representative
import be.sgl.backend.organization.application.usecase.GetRepresentativeForOwner
import be.sgl.backend.organization.domain.ContactMethodType
import be.sgl.backend.organization.domain.OrganizationType
import be.sgl.backend.organization.domain.entity.ContactMethod
import be.sgl.backend.organization.domain.entity.Organization
import be.sgl.backend.organization.domain.repository.OrganizationRepository
import be.sgl.backend.shared.address.AddressRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Component
class OrganizationApiImpl(
    private val organizationProvider: OrganizationProvider,
    private val getRepresentativeForOwner: GetRepresentativeForOwner,
    private val organizationRepository: OrganizationRepository,
    private val addressRepository: AddressRepository
) : OrganizationApi {

    override fun owner(): OrganizationSummary {
        return toSummary(organizationProvider.getOwner())
    }

    override fun certifier(): OrganizationSummary {
        return toSummary(organizationProvider.getCertifier())
    }

    override fun representative(): Representative {
        return getRepresentativeForOwner.execute()
    }

    @Transactional(readOnly = true)
    override fun ownerExists(): Boolean {
        return organizationRepository.getByType(OrganizationType.OWNER) != null
    }

    @Transactional
    override fun createOwner(registration: OwnerRegistration) {
        val address = registration.address.toEntity().apply { externalId = registration.addressExternalId }
        val owner = Organization().apply {
            name = registration.name
            type = OrganizationType.OWNER
            description = registration.description
            this.address = addressRepository.save(address)
            registration.email?.let { contactMethods.add(ContactMethod(this, ContactMethodType.EMAIL, it)) }
            registration.mobile?.let { contactMethods.add(ContactMethod(this, ContactMethodType.MOBILE, it)) }
        }
        organizationRepository.save(owner)
    }

    private fun toSummary(organization: Organization): OrganizationSummary {
        return OrganizationSummary(organization.name, organization.address, organization.getEmail(),
            organization.getMobile(), organization.kbo)
    }
}
