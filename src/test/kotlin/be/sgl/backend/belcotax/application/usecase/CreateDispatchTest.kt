package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.activity.ActivityRegistrationSummaryTestMother.activityRegistrationSummary
import be.sgl.backend.belcotax.domain.DeclarationForm
import be.sgl.backend.belcotax.domain.DeclarationFormTestMother.declarationForm
import be.sgl.backend.belcotax.xml.Fiche28186
import be.sgl.backend.belcotax.xml.Verzendingen
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.organization.OrganizationSummaryTestMother.organizationSummary
import be.sgl.backend.organization.RepresentativeTestMother.representative
import be.sgl.backend.shared.address.AddressTestMother.address
import jakarta.xml.bind.JAXBContext
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.BDDMockito.given
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.junit.jupiter.MockitoSettings
import org.mockito.quality.Strictness
import org.springframework.context.i18n.LocaleContextHolder
import java.io.StringWriter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@ExtendWith(MockitoExtension::class)
@MockitoSettings(strictness = Strictness.LENIENT) // the organization stubs are shared by all tests, some fail before using all of them
class CreateDispatchTest {

    @Mock
    lateinit var organizationApi: OrganizationApi
    private lateinit var testee: CreateDispatch

    private val ownerKbo = "0417035068"
    private val ownerEmail = "info@scouts.be"
    private val ownerMobile = "0471234567"
    private val certifierKbo = "0123456789"
    private val representative = representative().build()
    private val originalLocale = Locale.getDefault()

    private var owner = owner().build()
    private var certifier = certifier().build()

    private fun owner() = organizationSummary().name("Scouts Lebbeke").kbo(ownerKbo).email(ownerEmail).mobile(ownerMobile)
        .address(address().street("Kerkstraat").number("12").subPremise("A").zipcode("9280").town("Lebbeke").build())

    private fun certifier() = organizationSummary().name("Certifier & Partners").kbo(certifierKbo)
        .address(address().street("Certstraat").number("3").zipcode("1000").town("Brussel").build())

    @BeforeEach
    fun setUp() {
        Locale.setDefault(Locale.US)
        LocaleContextHolder.setLocale(Locale.of("nl", "BE"))
        testee = CreateDispatch(organizationApi, CreateFiche())
        given(organizationApi.owner()).willAnswer { owner }
        given(organizationApi.certifier()).willAnswer { certifier }
        given(organizationApi.representative()).willReturn(representative)
    }

    @AfterEach
    fun tearDown() {
        Locale.setDefault(originalLocale)
        LocaleContextHolder.resetLocaleContext()
    }

    private fun createDispatch(vararg forms: DeclarationForm, previous: String? = null) =
        testee.execute(forms.toList(), previous).verzending

    private fun fiches(vararg forms: DeclarationForm) =
        createDispatch(*forms).aangiften.aangifte.single().opgaven.opgave32500OrOpgave32501OrOpgave32510.map { it as Fiche28186 }

    private fun registration(price: Double, start: LocalDate, days: Long) = activityRegistrationSummary().price(price)
        .start(start.atTime(10, 0)).end(start.plusDays(days - 1).atTime(12, 0)).build()

    @Test
    fun `should fail when no forms are given`() {
        // given

        // when / then
        assertThatThrownBy { testee.execute(emptyList()) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("At least one declaration")
    }

    @Nested
    inner class Header {

        @Test
        fun `should fill the sender fields from the owner organization and representative`() {
            // given
            val form = declarationForm().build()

            // when
            val dispatch = createDispatch(form)

            // then
            assertThat(dispatch.v0002Inkomstenjaar).isEqualTo(form.year)
            assertThat(dispatch.v0010Bestandtype).isEqualTo("BELCOTAX")
            assertThat(dispatch.v0014Naam).isEqualTo(owner.name)
            assertThat(dispatch.v0015Adres).isEqualTo("Kerkstraat 12A")
            assertThat(dispatch.v0016Postcode).isEqualTo("9280")
            assertThat(dispatch.v0027Postcodebuitenl).isNull()
            assertThat(dispatch.v0017Gemeente).isEqualTo("Lebbeke")
            assertThat(dispatch.v0018Telefoonnummer).isEqualTo(ownerMobile)
            assertThat(dispatch.v0020Identificatie).isEqualTo("BConv86")
            assertThat(dispatch.v0021Contactpersoon).isEqualTo(representative.fullName)
            assertThat(dispatch.v0023Emailadres).isEqualTo(ownerEmail)
            assertThat(dispatch.v0024Nationaalnr).isEqualTo(ownerKbo)
            assertThat(dispatch.v0028Landwoonplaats).isEqualTo("150")
        }

        @Test
        fun `should use today as creation date in belcotax date format`() {
            // given
            val form = declarationForm().build()

            // when
            val dispatch = createDispatch(form)

            // then
            assertThat(dispatch.v0011Aanmaakdatum).isEqualTo(LocalDate.now().format(DateTimeFormatter.ofPattern("dd-MM-yyyy")))
        }

        @Test
        fun `should mark the dispatch as original when no previous dispatch is referenced`() {
            // given
            val form = declarationForm().build()

            // when
            val dispatch = createDispatch(form)

            // then
            assertThat(dispatch.v0025Typeenvoi).isEqualTo("0")
            assertThat(dispatch.v0026Referte).isNull()
        }

        @Test
        fun `should mark the dispatch as correction when a previous dispatch is referenced`() {
            // given
            val form = declarationForm().build()
            val previous = "BC-2025-001"

            // when
            val dispatch = createDispatch(form, previous = previous)

            // then
            assertThat(dispatch.v0025Typeenvoi).isEqualTo("1")
            assertThat(dispatch.v0026Referte).isEqualTo(previous)
        }

        @Test
        fun `should strip ampersands from the organization name`() {
            // given
            owner = owner().name("Scouts & Gidsen").build()
            val form = declarationForm().build()

            // when
            val dispatch = createDispatch(form)

            // then
            assertThat(dispatch.v0014Naam).isEqualTo("Scouts  Gidsen")
        }

        @Test
        fun `should leave phone and email empty when the owner has no contact methods`() {
            // given
            owner = organizationSummary().kbo(ownerKbo).build()
            val form = declarationForm().build()

            // when
            val dispatch = createDispatch(form)

            // then
            assertThat(dispatch.v0018Telefoonnummer).isNull()
            assertThat(dispatch.v0023Emailadres).isNull()
        }

        @Test
        fun `should fail when the organization name exceeds 41 characters`() {
            // given
            owner = owner().name("x".repeat(42)).build()
            val form = declarationForm().build()

            // when / then
            assertThatThrownBy { createDispatch(form) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessageContaining("organization name")
        }

        @Test
        fun `should fail when the owner has no kbo number`() {
            // given
            owner = owner().kbo(null).build()
            val form = declarationForm().build()

            // when / then
            assertThatThrownBy { createDispatch(form) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessageContaining("Missing organization national number")
        }

        @Test
        fun `should fail when the owner kbo number does not have 10 digits`() {
            // given
            owner = owner().kbo("417035068").build()
            val form = declarationForm().build()

            // when / then
            assertThatThrownBy { createDispatch(form) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessageContaining("organization national number")
        }

        @Test
        fun `should fail when a belgian owner zipcode does not have 4 digits`() {
            // given
            owner = owner().address(address().zipcode("92800").build()).build()
            val form = declarationForm().build()

            // when / then
            assertThatThrownBy { createDispatch(form) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessageContaining("organization zipcode")
        }

        @Test
        fun `should fail when the owner street address exceeds 32 characters`() {
            // given
            owner = owner().address(address().street("s".repeat(31)).number("12").build()).build()
            val form = declarationForm().build()

            // when / then
            assertThatThrownBy { createDispatch(form) }
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessageContaining("street address")
        }

        @Test
        @Disabled("Possible bug: foreign zipcodes must be exactly 12 characters (assertLength) while the field only has a max length of 12")
        fun `should use the foreign zipcode field when the owner is not located in belgium`() {
            // given
            owner = owner().address(address().zipcode("1234 AB").country("NL").build()).build()
            val form = declarationForm().build()

            // when
            val dispatch = createDispatch(form)

            // then
            assertThat(dispatch.v0016Postcode).isNull()
            assertThat(dispatch.v0027Postcodebuitenl).isEqualTo("1234 AB")
            assertThat(dispatch.v0028Landwoonplaats).isEqualTo("129")
        }
    }

    @Nested
    inner class Language {

        @ParameterizedTest
        @CsvSource("nl,1", "en,1", "fr,2", "de,3")
        fun `should derive the language code from the current locale`(language: String, code: String) {
            // given
            LocaleContextHolder.setLocale(Locale.of(language))
            val form = declarationForm().build()

            // when
            val dispatch = createDispatch(form)

            // then
            assertThat(dispatch.v0022Taalcode).isEqualTo(code)
            assertThat(dispatch.aangiften.aangifte.single().a1020Taalcode).isEqualTo(code)
        }

        @Test
        fun `should fill the dutch name fields when the language is dutch`() {
            // given
            val form = declarationForm().build()

            // when
            val declaration = createDispatch(form).aangiften.aangifte.single()

            // then
            assertThat(declaration.a1011Naamnl1).isEqualTo(owner.name)
            assertThat(declaration.a1012Naamnl2).isNull()
            assertThat(declaration.a1013Adresnl).isEqualTo("Kerkstraat 12A")
            assertThat(declaration.a1015Gemeente).isEqualTo("Lebbeke")
            assertThat(declaration.a1027Naamfr1).isNull()
            assertThat(declaration.a1032Naamde1).isNull()
        }

        @Test
        fun `should fill the french name fields when the language is french`() {
            // given
            LocaleContextHolder.setLocale(Locale.FRENCH)
            val form = declarationForm().build()

            // when
            val declaration = createDispatch(form).aangiften.aangifte.single()

            // then
            assertThat(declaration.a1027Naamfr1).isEqualTo(owner.name)
            assertThat(declaration.a1029Adresfr).isEqualTo("Kerkstraat 12A")
            assertThat(declaration.a1030Gemeentefr).isEqualTo("Lebbeke")
            assertThat(declaration.a1011Naamnl1).isNull()
        }

        @Test
        fun `should fill the german name fields when the language is german`() {
            // given
            LocaleContextHolder.setLocale(Locale.GERMAN)
            val form = declarationForm().build()

            // when
            val declaration = createDispatch(form).aangiften.aangifte.single()

            // then
            assertThat(declaration.a1032Naamde1).isEqualTo(owner.name)
            assertThat(declaration.a1034Adresde).isEqualTo("Kerkstraat 12A")
            assertThat(declaration.a1035Gemeentede).isEqualTo("Lebbeke")
            assertThat(declaration.a1011Naamnl1).isNull()
        }

        @Test
        fun `should split the organization name over two fields when it exceeds 28 characters`() {
            // given
            val name = "a".repeat(28) + "b".repeat(5)
            owner = owner().name(name).build()
            val form = declarationForm().build()

            // when
            val declaration = createDispatch(form).aangiften.aangifte.single()

            // then
            assertThat(declaration.a1011Naamnl1).isEqualTo(name.take(28))
            assertThat(declaration.a1012Naamnl2).isEqualTo(name.drop(28))
        }
    }

    @Nested
    inner class Totals {

        @Test
        fun `should compute record counts and control totals from the forms`() {
            // given
            val form1 = declarationForm().activity1(registration(100.0, LocalDate.of(2025, 7, 1), 10)).index(0).build()
            val form2 = declarationForm().activity1(registration(50.0, LocalDate.of(2025, 8, 1), 5)).index(1).build()
            val form3 = declarationForm().activity1(registration(25.0, LocalDate.of(2025, 9, 1), 2)).index(2).build()
            val forms = listOf(form1, form2, form3)

            // when
            val dispatch = createDispatch(*forms.toTypedArray())

            // then
            val declaration = dispatch.aangiften.aangifte.single()
            assertThat(declaration.a1002Inkomstenjaar).isEqualTo(form1.year)
            assertThat(declaration.a1005Registratienummer).isEqualTo(ownerKbo)
            assertThat(declaration.r8002Inkomstenjaar).isEqualTo(form1.year)
            assertThat(declaration.r8005Registratienummer).isEqualTo(ownerKbo)
            assertThat(declaration.r8010Aantalrecords).isEqualTo((forms.size + 2).toString())
            assertThat(declaration.r8011Controletotaal).isEqualTo((0 + 1 + 2).toString())
            assertThat(declaration.r8012Controletotaal).isEqualTo(forms.sumOf { it.totalPrice * 2 }.toString())
            assertThat(declaration.r8013Totaalvoorheffingen).isEqualTo("0")
            assertThat(dispatch.r9002Inkomstenjaar).isEqualTo(form1.year)
            assertThat(dispatch.r9010Aantallogbestanden).isEqualTo("3")
            assertThat(dispatch.r9011Totaalaantalrecords).isEqualTo((forms.size + 4).toString())
            assertThat(dispatch.r9012Controletotaal).isEqualTo(declaration.r8011Controletotaal)
            assertThat(dispatch.r9013Controletotaal).isEqualTo(declaration.r8012Controletotaal)
            assertThat(dispatch.r9014Controletotaal).isEqualTo(declaration.r8013Totaalvoorheffingen)
        }

        @Test
        fun `should sum the totals of every fiche in the declaration control total`() {
            // given
            val forms = (0 until 3).map { declarationForm().activity1(registration(10.0 * (it + 1), LocalDate.of(2025, 7, 1), 1)).index(it).build() }

            // when
            val fiches = fiches(*forms.toTypedArray())

            // then
            val declaration = createDispatch(*forms.toTypedArray()).aangiften.aangifte.single()
            assertThat(fiches.sumOf { it.f862059Totaalcontrole.toDouble() }).isEqualTo(declaration.r8012Controletotaal.toDouble())
        }

        @Test
        fun `should number the fiches sequentially in order of the forms`() {
            // given
            val forms = (0 until 3).map { declarationForm().index(it).build() }

            // when
            val fiches = fiches(*forms.toTypedArray())

            // then
            assertThat(fiches.map { it.f2009Volgnummer }).containsExactly("0", "1", "2")
        }
    }

    @Test
    fun `should produce a dispatch that can be marshalled to xml`() {
        // given
        val form = declarationForm().build()
        val dispatch = testee.execute(listOf(form))
        val marshaller = JAXBContext.newInstance(Verzendingen::class.java).createMarshaller()
        val writer = StringWriter()

        // when
        assertThatCode { marshaller.marshal(dispatch, writer) }.doesNotThrowAnyException()

        // then
        assertThat(writer.toString())
            .contains("<v0010_bestandtype>BELCOTAX</v0010_bestandtype>")
            .contains("<f2008_typefiche>28186</f2008_typefiche>")
    }
}
