package be.sgl.backend.membership.application.usecase

import be.sgl.backend.membership.domain.entity.MembershipTestMother.membership
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.organization.OrganizationSummaryTestMother.organizationSummary
import be.sgl.backend.organization.Representative
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.address.AddressTestMother.address
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Path
import java.time.LocalDateTime
import javax.imageio.ImageIO

@ExtendWith(MockitoExtension::class)
class CreateCertificateForMembershipTest {

    @Mock
    lateinit var organizationApi: OrganizationApi
    @Mock
    lateinit var userApi: UserApi
    @InjectMocks
    lateinit var testee: CreateCertificateForMembership

    @TempDir
    lateinit var tempDir: Path

    private fun signature(): File {
        val file = tempDir.resolve("signature.png").toFile()
        ImageIO.write(BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), "png", file)
        return file
    }

    @Test
    fun `should throw when the membership is not paid`() {
        // given
        val membership = membership().paid(false).build()

        // when / then
        assertThatThrownBy { testee.execute(membership) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("A certificate can only be generated for a paid membership!")
        then(organizationApi).shouldHaveNoInteractions()
        then(userApi).shouldHaveNoInteractions()
    }

    @Test
    fun `should fill the membership form when the membership is paid`() {
        // given
        val member = userSummary().id(4).name("Janssens").firstName("Pieter").build()
        val membership = membership().userId(member.id).paid(true).price(45.0).createdDate(LocalDateTime.of(2025, 9, 10, 10, 0)).build()
        val signatory = "An Peeters"
        given(userApi.findSummary(member.id)).willReturn(member)
        given(organizationApi.owner()).willReturn(organizationSummary().name("Scouts Lebbeke").address(address().build()).email("info@group.com").build())
        given(organizationApi.representative()).willReturn(Representative(signatory, "Voorzitter", signature()))

        // when
        val certificate = testee.execute(membership)

        // then
        val text = Loader.loadPDF(certificate).use { PDFTextStripper().getText(it) }
        assertThat(text).contains(member.name, member.firstName, signatory, "Scouts Lebbeke", "10/09/2025")
    }

    @Test
    fun `should throw when the user of the membership does not exist`() {
        // given
        val membership = membership().id(3).userId(4).paid(true).build()
        given(userApi.findSummary(membership.userId)).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute(membership) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("User #${membership.userId} of membership #${membership.id} not found!")
        then(organizationApi).shouldHaveNoInteractions()
    }
}
