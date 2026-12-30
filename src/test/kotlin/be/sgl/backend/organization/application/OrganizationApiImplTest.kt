package be.sgl.backend.organization.application

import be.sgl.backend.organization.OrganizationSummary
import be.sgl.backend.organization.OwnerRegistration
import be.sgl.backend.organization.RepresentativeTestMother.representative
import be.sgl.backend.organization.application.usecase.GetRepresentativeForOwner
import be.sgl.backend.organization.domain.ContactMethodType
import be.sgl.backend.organization.domain.OrganizationType
import be.sgl.backend.organization.domain.entity.Organization
import be.sgl.backend.organization.domain.entity.OrganizationTestMother.organization
import be.sgl.backend.organization.domain.repository.OrganizationRepository
import be.sgl.backend.shared.address.Address
import be.sgl.backend.shared.address.AddressDTO
import be.sgl.backend.shared.address.AddressRepository
import be.sgl.backend.shared.address.AddressTestMother.address
import be.sgl.backend.shared.exception.IncompleteConfigurationException
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import org.mockito.BDDMockito.then
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.io.File

@ExtendWith(MockitoExtension::class)
class OrganizationApiImplTest {

    @Mock
    lateinit var organizationProvider: OrganizationProvider
    @Mock
    lateinit var getRepresentativeForOwner: GetRepresentativeForOwner
    @Mock
    lateinit var organizationRepository: OrganizationRepository
    @Mock
    lateinit var addressRepository: AddressRepository
    @InjectMocks
    lateinit var testee: OrganizationApiImpl

    @Test
    fun `should return owner summary with contact data`() {
        // given
        val address = address().street("Kerkstraat").build()
        given(organizationProvider.getOwner()).willReturn(
            organization().name("Scouts Lebbeke").address(address).kbo("0417035068")
                .email("info@scouts.be").mobile("0471234567").build()
        )

        // when
        val result = testee.owner()

        // then
        assertThat(result).isEqualTo(OrganizationSummary("Scouts Lebbeke", address, "info@scouts.be", "0471234567", "0417035068"))
    }

    @Test
    fun `should return certifier summary when a certifier is configured`() {
        // given
        val certifier = organization().certifier().name("Certificeerder").kbo("0123456789").build()
        given(organizationProvider.getCertifier()).willReturn(certifier)

        // when
        val result = testee.certifier()

        // then
        assertThat(result).isEqualTo(OrganizationSummary("Certificeerder", certifier.address, null, null, "0123456789"))
    }

    @Test
    fun `should throw when no owner is configured`() {
        // given
        given(organizationProvider.getOwner()).willAnswer { throw IncompleteConfigurationException("No organization configured!") }

        // when / then
        assertThatThrownBy { testee.owner() }
            .isInstanceOf(IncompleteConfigurationException::class.java)
            .hasMessage("No organization configured!")
    }

    @Test
    fun `should return representative with full name title and signature`() {
        // given
        val representative = representative().fullName("An Peeters").title("Voorzitter").signature(File("signature.png")).build()
        given(getRepresentativeForOwner.execute()).willReturn(representative)

        // when
        val result = testee.representative()

        // then
        assertThat(result.fullName).isEqualTo("An Peeters")
        assertThat(result.title).isEqualTo("Voorzitter")
        assertThat(result.signature).isEqualTo(File("signature.png"))
    }

    @Test
    fun `should throw when representative username is not configured`() {
        // given
        given(getRepresentativeForOwner.execute())
            .willAnswer { throw IncompleteConfigurationException("No representative configured for organization!") }

        // when / then
        assertThatThrownBy { testee.representative() }
            .isInstanceOf(IncompleteConfigurationException::class.java)
            .hasMessage("No representative configured for organization!")
    }

    @Test
    fun `should create owner with address and contact methods when registered`() {
        // given
        val registration = OwnerRegistration("Scouts Lebbeke", "info", AddressDTO.of(address().street("Kerkstraat").build()),
            "a-1", "info@sgl.be", "052")
        val captor = argumentCaptor<Organization>()
        given(addressRepository.save(anyValue<Address>())).willAnswer { it.arguments[0] }

        // when
        testee.createOwner(registration)

        // then
        then(organizationRepository).should().save(captureValue(captor))
        val owner = captor.value
        assertThat(owner).extracting("name", "type", "description").containsExactly("Scouts Lebbeke", OrganizationType.OWNER, "info")
        assertThat(owner.address).extracting("externalId", "street").containsExactly("a-1", "Kerkstraat")
        assertThat(owner.contactMethods).extracting("type", "value").containsExactly(
            org.assertj.core.groups.Tuple.tuple(ContactMethodType.EMAIL, "info@sgl.be"),
            org.assertj.core.groups.Tuple.tuple(ContactMethodType.MOBILE, "052"))
    }

    @Test
    fun `should create owner without contact methods when registration has none`() {
        // given
        val registration = OwnerRegistration("Scouts Lebbeke", null, AddressDTO.of(address().build()), null, null, null)
        val captor = argumentCaptor<Organization>()
        given(addressRepository.save(anyValue<Address>())).willAnswer { it.arguments[0] }

        // when
        testee.createOwner(registration)

        // then
        then(organizationRepository).should().save(captureValue(captor))
        assertThat(captor.value.contactMethods).isEmpty()
    }

    @Test
    fun `should report owner exists when owner is saved`() {
        // given
        given(organizationRepository.getByType(OrganizationType.OWNER)).willReturn(organization().owner().build())

        // when
        val result = testee.ownerExists()

        // then
        assertThat(result).isTrue()
    }

    @Test
    fun `should report owner missing when no owner is saved`() {
        // given
        given(organizationRepository.getByType(OrganizationType.OWNER)).willReturn(null)

        // when
        val result = testee.ownerExists()

        // then
        assertThat(result).isFalse()
    }
}
