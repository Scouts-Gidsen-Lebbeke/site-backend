package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.domain.DeclarationForm
import be.sgl.backend.belcotax.domain.DeclarationFormTestMother.declarationForm
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.organization.OrganizationSummary
import be.sgl.backend.organization.OrganizationSummaryTestMother.organizationSummary
import be.sgl.backend.organization.RepresentativeTestMother.representative
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.BDDMockito.given
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.context.i18n.LocaleContextHolder
import java.time.LocalDate
import java.util.Locale

@ExtendWith(MockitoExtension::class)
class CreateDispatchLinesTest {

    @Mock
    lateinit var organizationApi: OrganizationApi
    private lateinit var testee: CreateDispatchLines

    private val schemaId = "urn:f:d:2026:86:9"
    private val address = mapOf("s" to "Kerkstraat", "n" to "1", "p" to "9280", "c" to "Lebbeke", "l" to "150")
    private val representative = representative().build()
    private val form = declarationForm().build()

    private fun owner() = organizationSummary().name("Scouts Lebbeke").kbo("0417035068").email("info@scouts.be").mobile("0471234567")

    private fun certifier() = organizationSummary().name("Certifier & Partners").kbo("0123456749")

    @BeforeEach
    fun setUp() {
        testee = CreateDispatchLines(organizationApi, CreateFicheLine())
        LocaleContextHolder.setLocale(Locale.of("nl", "BE"))
    }

    @AfterEach
    fun tearDown() {
        LocaleContextHolder.resetLocaleContext()
    }

    private fun execute(
        vararg forms: DeclarationForm,
        owner: OrganizationSummary = owner().build(),
        certifier: OrganizationSummary = certifier().build()
    ) = run {
        given(organizationApi.owner()).willReturn(owner)
        given(organizationApi.certifier()).willReturn(certifier)
        given(organizationApi.representative()).willReturn(representative)
        testee.execute(forms.toList(), schemaId).map { it.content }
    }

    @Test
    fun `should list resources before the fiches when created`() {
        // given

        // when
        val lines = execute(form)

        // then
        assertThat(lines.map { it["\$s"] }).containsExactly("urn:r:d:o:1", "urn:r:d:o:1", "urn:r:d:c:1", "urn:r:d:p:1", "urn:r:d:p:1", schemaId)
    }

    @Nested
    inner class Resources {

        @Test
        fun `should keep the ampersand when an organisation name has one`() {
            // given

            // when
            val lines = execute(form)

            // then
            assertThat(lines[1]).isEqualTo(mapOf("\$s" to "urn:r:d:o:1", "k" to "ORG-0123456749", "i" to mapOf("cbein" to "0123456749"),
                "n" to mapOf("nl" to "Certifier & Partners"), "a" to address))
        }

        @Test
        fun `should describe the representative as contact when the owner has an email and mobile`() {
            // given

            // when
            val lines = execute(form)

            // then
            assertThat(lines[2]).isEqualTo(mapOf("\$s" to "urn:r:d:c:1", "k" to "CONTACT-0417035068", "ln" to listOf(representative.fullName),
                "e" to "info@scouts.be", "p" to mapOf("m" to "+32471234567"), "l" to "nl"))
        }

        @Test
        fun `should leave out the phone when the owner has no mobile`() {
            // given
            val owner = owner().mobile(null).build()

            // when
            val lines = execute(form, owner = owner)

            // then
            assertThat(lines[2]).doesNotContainKey("p")
        }

        @ParameterizedTest
        @CsvSource("nl,nl", "fr,fr", "de,de", "en,nl")
        fun `should derive the contact language when the locale is set`(locale: String, language: String) {
            // given
            LocaleContextHolder.setLocale(Locale.of(locale))

            // when
            val lines = execute(form)

            // then
            assertThat(lines[2]).containsEntry("l", language)
        }

        @Test
        fun `should describe the parent and child when created`() {
            // given

            // when
            val lines = execute(form)

            // then
            assertThat(lines[3]).isEqualTo(mapOf("\$s" to "urn:r:d:p:1", "k" to "PERSON-85031512369", "i" to mapOf("ssin" to "85031512369"),
                "fn" to listOf(form.parent.firstName), "ln" to listOf(form.parent.name), "a" to address))
            assertThat(lines[4]).isEqualTo(mapOf("\$s" to "urn:r:d:p:1", "k" to "PERSON-15031512383", "i" to mapOf("ssin" to "15031512383"),
                "fn" to listOf("John"), "ln" to listOf("Doe"), "bd" to "2015-03-15", "a" to address))
        }
    }

    @Nested
    inner class Duplicates {

        @Test
        fun `should list a parent once when two siblings share it`() {
            // given
            val sibling = userSummary().id(2).birthdate(LocalDate.of(2017, 5, 2)).nis("17050212344").build()
            val siblingForm = declarationForm().user(sibling).build()

            // when
            val lines = execute(form, siblingForm)

            // then
            assertThat(lines.filter { it["\$s"] == "urn:r:d:p:1" }.map { it["k"] })
                .containsExactlyInAnyOrder("PERSON-85031512369", "PERSON-15031512383", "PERSON-17050212344")
            assertThat(lines.count { it["\$s"] == schemaId }).isEqualTo(2)
        }

        @Test
        fun `should list an organisation once when the owner is also the certifier`() {
            // given

            // when
            val lines = execute(form, certifier = owner().build())

            // then
            assertThat(lines.count { it["\$s"] == "urn:r:d:o:1" }).isEqualTo(1)
        }

        @Test
        fun `should list a member once when they have several fiches`() {
            // given
            val secondForm = declarationForm().index(1).build()

            // when
            val lines = execute(form, secondForm)

            // then
            assertThat(lines.count { it["\$s"] == "urn:r:d:p:1" }).isEqualTo(2)
        }

        @Test
        fun `should keep both members when they have the same national number`() {
            // given
            val otherMember = userSummary().id(2).firstName("Piet").nis(form.user.nis!!).build()

            // when
            val lines = execute(form, declarationForm().user(otherMember).build())

            // then
            assertThat(lines.filter { it["k"] == "PERSON-${form.user.nis}" }.map { it["fn"] })
                .containsExactly(listOf(form.user.firstName), listOf("Piet"))
        }
    }

    @Nested
    inner class MissingKbo {

        @Test
        fun `should fail when the owner has no kbo number`() {
            // given
            given(organizationApi.owner()).willReturn(owner().kbo(null).build())

            // when / then
            assertThatThrownBy { testee.execute(listOf(form), schemaId) }
                .isInstanceOf(IllegalStateException::class.java).hasMessageContaining("Scouts Lebbeke")
        }

        @Test
        fun `should fail when the certifier has no kbo number`() {
            // given
            given(organizationApi.owner()).willReturn(owner().build())
            given(organizationApi.certifier()).willReturn(certifier().kbo(null).build())

            // when / then
            assertThatThrownBy { testee.execute(listOf(form), schemaId) }
                .isInstanceOf(IllegalStateException::class.java).hasMessageContaining("Certifier & Partners")
        }
    }
}
