package be.sgl.backend.organization.application

import be.sgl.backend.organization.domain.OrganizationType
import be.sgl.backend.organization.domain.entity.OrganizationTestMother.organization
import be.sgl.backend.organization.domain.repository.OrganizationRepository
import be.sgl.backend.organization.web.dto.OrganizationDTO
import be.sgl.backend.shared.address.AddressRepository
import be.sgl.backend.shared.address.AddressTestMother.address
import be.sgl.backend.shared.util.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

@IntegrationTest
class OrganizationServiceIntegrationTest {

    @Autowired
    private lateinit var testee: OrganizationService
    @Autowired
    private lateinit var organizationRepository: OrganizationRepository
    @Autowired
    private lateinit var addressRepository: AddressRepository

    @AfterEach
    fun cleanUp() {
        organizationRepository.getByType(OrganizationType.CERTIFIER)?.let {
            organizationRepository.delete(it)
            addressRepository.deleteById(it.address.id!!)
        }
    }

    private fun certifier() = organization().certifier().email("old@group.com")

    @Test
    fun `should save the address and contact methods when creating an organization`() {
        // given
        val dto = OrganizationDTO.of(certifier().build())

        // when
        testee.createOrganization(dto)

        // then
        val saved = organizationRepository.getByType(OrganizationType.CERTIFIER)!!
        assertThat(saved.address.street).isEqualTo(dto.address.street)
        assertThat(saved.getEmail()).isEqualTo(dto.contactMethods.single().value)
    }

    @Test
    fun `should replace the address and contact methods when updating an organization`() {
        // given
        val oldAddress = addressRepository.save(address().build())
        val existing = organizationRepository.save(certifier().id(null).address(oldAddress).build())
        val dto = OrganizationDTO.of(organization().certifier().email("new@group.com").address(address().street(NEW_STREET).build()).build())

        // when
        testee.updateOrganization(existing.id!!, dto)

        // then
        val saved = organizationRepository.getByType(OrganizationType.CERTIFIER)!!
        assertThat(saved.address.street).isEqualTo(NEW_STREET)
        assertThat(saved.contactMethods.map { it.value }).containsExactly("new@group.com")
        assertThat(addressRepository.existsById(oldAddress.id!!)).isFalse()
    }

    companion object {
        private const val NEW_STREET = "Nieuwe straat"
    }
}
