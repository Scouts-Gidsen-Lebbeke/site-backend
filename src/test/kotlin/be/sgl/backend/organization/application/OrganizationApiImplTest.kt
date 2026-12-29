package be.sgl.backend.organization.application

import be.sgl.backend.organization.OrganizationSummary
import be.sgl.backend.organization.RepresentativeTestMother.representative
import be.sgl.backend.organization.domain.OrganizationTestMother.organization
import be.sgl.backend.shared.address.AddressTestMother.address
import be.sgl.backend.shared.exception.IncompleteConfigurationException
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
    @InjectMocks
    lateinit var testee: OrganizationApiImpl

    @Test
    fun `should return owner summary with email`() {
        // given
        val address = address().street("Kerkstraat").build()
        given(organizationProvider.getOwner()).willReturn(
            organization().name("Scouts Lebbeke").address(address).email("info@scouts.be").build()
        )

        // when
        val result = testee.owner()

        // then
        assertThat(result).isEqualTo(OrganizationSummary("Scouts Lebbeke", address, "info@scouts.be"))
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
}
