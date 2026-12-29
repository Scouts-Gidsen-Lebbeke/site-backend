package be.sgl.backend.organization.domain.repository

import be.sgl.backend.organization.domain.entity.OrganizationTestMother.organization
import be.sgl.backend.shared.address.AddressRepository
import be.sgl.backend.shared.address.AddressTestMother.address
import be.sgl.backend.shared.util.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional

@IntegrationTest
@Transactional
class OrganizationRepositoryTest {

    @Autowired
    private lateinit var testee: OrganizationRepository
    @Autowired
    private lateinit var addressRepository: AddressRepository

    @Test
    fun `should generate an id for every contact method when saving an organization`() {
        // given
        val address = addressRepository.save(address().build())
        val organization = organization().id(null).certifier().address(address)
            .email("info@corp.com").mobile("0470123456").build()

        // when
        val saved = testee.saveAndFlush(organization)

        // then
        assertThat(saved.contactMethods).extracting<Int?> { it.id }.doesNotContainNull().doesNotHaveDuplicates().hasSize(2)
    }
}
