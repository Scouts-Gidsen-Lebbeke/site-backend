package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.activity.ActivityRegistrationSummaryTestMother.activityRegistrationSummary
import be.sgl.backend.belcotax.domain.DeclarationForm
import be.sgl.backend.belcotax.domain.DeclarationFormTestMother.declarationForm
import be.sgl.backend.organization.OrganizationSummaryTestMother.organizationSummary
import be.sgl.backend.people.ContactSummaryTestMother.contactSummary
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.address.AddressTestMother.address
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDate
import java.util.Locale

class CreateFicheTest {

    private val testee = CreateFiche()

    private val ownerKbo = "0417035068"
    private val certifierKbo = "0123456789"
    private val originalLocale = Locale.getDefault()

    private var certifier = certifier().build()

    private fun certifier() = organizationSummary().name("Certifier & Partners").kbo(certifierKbo)
        .address(address().street("Certstraat").number("3").zipcode("1000").town("Brussel").build())

    @BeforeEach
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @AfterEach
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    private fun fiche(form: DeclarationForm) = testee.execute(0, form, certifier, ownerKbo)

    private fun registration(price: Double, start: LocalDate, days: Long) = activityRegistrationSummary().price(price)
        .start(start.atTime(10, 0)).end(start.plusDays(days - 1).atTime(12, 0)).build()

    @Test
    fun `should fill the fiche identification fields from the form`() {
        // given
        val form = declarationForm().index(1).build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f2002Inkomstenjaar).isEqualTo(form.year)
        assertThat(fiche.f2005Registratienummer).isEqualTo(ownerKbo)
        assertThat(fiche.f2008Typefiche).isEqualTo("28186")
        assertThat(fiche.f2009Volgnummer).isEqualTo("0")
        assertThat(fiche.f2010Referentie).isEqualTo(form.id)
        assertThat(fiche.f862031Certificationautorisation).isEqualTo("2")
    }

    @Test
    fun `should fill the debtor fields from the parent and the form address`() {
        // given
        val parent = contactSummary().name("Doe").firstName("Jane").nis("85031512369").build()
        val form = declarationForm().parent(parent).address(address().street("Dorp").number("5").zipcode("9200").town("Dendermonde").build()).build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f2011Nationaalnr).isEqualTo(parent.nis)
        assertThat(fiche.f2012Geboortedatum).isEqualTo("15-03-1985")
        assertThat(fiche.f2013Naam).isEqualTo(parent.name)
        assertThat(fiche.f2114Voornamen).isEqualTo(parent.firstName)
        assertThat(fiche.f2015Adres).isEqualTo("Dorp 5")
        assertThat(fiche.f2016Postcodebelgisch).isEqualTo("9200")
        assertThat(fiche.f2112Buitenlandspostnummer).isNull()
        assertThat(fiche.f2017Gemeente).isEqualTo("Dendermonde")
        assertThat(fiche.f2018Landwoonplaats).isEqualTo("150")
    }

    @Test
    fun `should derive a 21st century birthdate from the parent nis when the nis year is before the fiscal year`() {
        // given
        val parent = contactSummary().nis("03021012345").build()
        val form = declarationForm().parent(parent).build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f2012Geboortedatum).isEqualTo("10-02-2003")
    }

    @Test
    @Disabled("Possible bug: birthdateFromNis uses the raw month of the nis, so bis numbers (month + 20/40) give an invalid date like 15-43-1985")
    fun `should derive the real birth month when the parent has a bis number`() {
        // given
        val parent = contactSummary().nis("85431512345").build()
        val form = declarationForm().parent(parent).build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f2012Geboortedatum).isEqualTo("15-03-1985")
    }

    @Test
    fun `should fill the child fields from the user`() {
        // given
        val child = userSummary().name("Doe").firstName("Jimmy").nis("15031512383").birthdate(LocalDate.of(2015, 3, 15)).build()
        val form = declarationForm().user(child).build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f862106Childname).isEqualTo(child.name)
        assertThat(fiche.f862107Childfirstname).isEqualTo(child.firstName)
        assertThat(fiche.f862153Nnchild).isEqualTo(child.nis)
        assertThat(fiche.f862163Childbirthdate).isEqualTo("15-03-2015")
        assertThat(fiche.f862101Childcountry).isEqualTo(fiche.f2018Landwoonplaats)
        assertThat(fiche.f862102Childaddress).isEqualTo(fiche.f2015Adres)
        assertThat(fiche.f862139Childpostnr).isEqualTo(fiche.f2016Postcodebelgisch)
        assertThat(fiche.f862140Childmunicipality).isEqualTo(fiche.f2017Gemeente)
    }

    @Test
    fun `should fill the certifier fields and strip ampersands from its name`() {
        // given
        val form = declarationForm().build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f862100Certifierpostnr).isEqualTo("1000")
        assertThat(fiche.f862109Certifiercbenumber).isEqualTo(certifierKbo)
        assertThat(fiche.f862154Certifiermunicipality).isEqualTo("Brussel")
        assertThat(fiche.f862155Certifiername).isEqualTo("Certifier  Partners")
        assertThat(fiche.f862156Certifieradres).isEqualTo("Certstraat 3")
    }

    @Test
    fun `should fill only the first period when the form has one activity`() {
        // given
        val activity = registration(100.0, LocalDate.of(2025, 7, 1), 10)
        val form = declarationForm().activity1(activity).build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f862055Begindate1).isEqualTo("01-07-2025")
        assertThat(fiche.f862056Enddate1).isEqualTo("10-07-2025")
        assertThat(fiche.f862110Numberofday1).isEqualTo("10")
        assertThat(fiche.f862060Amount1).isEqualTo("100.00")
        assertThat(fiche.f862064Totalamount).isEqualTo("100.0")
        assertThat(fiche.f862059Totaalcontrole).isEqualTo("200.0")
        assertThat(fiche.f862093Begindate2).isNull()
        assertThat(fiche.f862061Amount2).isNull()
        assertThat(fiche.f862113Numberofday2).isNull()
        assertThat(fiche.f862115Dailytariff2).isNull()
        assertThat(fiche.f862157Begindate3).isNull()
        assertThat(fiche.f862161Begindate4).isNull()
    }

    @Test
    fun `should fill every period when the form has four activities`() {
        // given
        val activity1 = registration(100.0, LocalDate.of(2025, 2, 1), 2)
        val activity2 = registration(50.0, LocalDate.of(2025, 4, 1), 5)
        val activity3 = registration(30.0, LocalDate.of(2025, 7, 1), 3)
        val activity4 = registration(20.0, LocalDate.of(2025, 10, 30), 4)
        val form = declarationForm().activity1(activity1).activity2(activity2).activity3(activity3).activity4(activity4).build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f862093Begindate2).isEqualTo("01-04-2025")
        assertThat(fiche.f862144Enddate2).isEqualTo("05-04-2025")
        assertThat(fiche.f862113Numberofday2).isEqualTo("5")
        assertThat(fiche.f862061Amount2).isEqualTo("50.00")
        assertThat(fiche.f862157Begindate3).isEqualTo("01-07-2025")
        assertThat(fiche.f862158Enddate3).isEqualTo("03-07-2025")
        assertThat(fiche.f862116Numberofday3).isEqualTo("3")
        assertThat(fiche.f862062Amount3).isEqualTo("30.00")
        assertThat(fiche.f862161Begindate4).isEqualTo("30-10-2025")
        assertThat(fiche.f862162Enddate4).isEqualTo("02-11-2025")
        assertThat(fiche.f862119Numberofday4).isEqualTo("4")
        assertThat(fiche.f862063Amount4).isEqualTo("20.00")
        assertThat(fiche.f862064Totalamount).isEqualTo(form.totalPrice.toString())
    }

    @Test
    fun `should leave the daily tariff empty when it does not exceed the dispatch rate`() {
        // given
        val rate = 14.4
        val form = declarationForm().rate(rate).activity1(registration(rate * 10, LocalDate.of(2025, 7, 1), 10)).build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f862111Dailytariff1).isNull()
    }

    @Test
    fun `should report the daily tariff when it exceeds the dispatch rate`() {
        // given
        val rate = 14.4
        val form = declarationForm().rate(rate)
            .activity1(registration(200.0, LocalDate.of(2025, 7, 1), 10))
            .activity2(registration(200.0, LocalDate.of(2025, 8, 1), 8))
            .build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f862111Dailytariff1).isEqualTo("20.00")
        assertThat(fiche.f862115Dailytariff2).isEqualTo("25.00")
    }

    @Test
    fun `should fail when the child has no nis`() {
        // given
        val form = declarationForm().user(userSummary().build()).build()

        // when / then
        assertThatThrownBy { fiche(form) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("Missing child nis number")
    }

    @Test
    fun `should fail when the parent nis does not have 11 digits`() {
        // given
        val form = declarationForm().parent(contactSummary().nis("1234").build()).build()

        // when / then
        assertThatThrownBy { fiche(form) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("parent nis number")
    }

    @Test
    fun `should fail when the certifier is not located in belgium`() {
        // given
        certifier = certifier().address(address().zipcode("75001").country("FR").build()).build()
        val form = declarationForm().build()

        // when / then
        assertThatThrownBy { fiche(form) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("certifier zipcode")
    }

    @Test
    fun `should fail when the child name exceeds 41 characters`() {
        // given
        val form = declarationForm().user(userSummary().name("n".repeat(42)).nis("15031512383").build()).build()

        // when / then
        assertThatThrownBy { fiche(form) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("child name")
    }

    @ParameterizedTest
    @CsvSource("NL,129", "LU,113", "FR,111", "DE,103", "UK,112")
    fun `should map the country of the form address to the belcotax country code`(country: String, code: String) {
        // given
        val foreignZipcode = "123456789012"
        val form = declarationForm().address(address().zipcode(foreignZipcode).country(country).build()).build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f2018Landwoonplaats).isEqualTo(code)
        assertThat(fiche.f2112Buitenlandspostnummer).isEqualTo(foreignZipcode)
        assertThat(fiche.f2016Postcodebelgisch).isNull()
        assertThat(fiche.f862139Childpostnr).isEqualTo(foreignZipcode)
    }

    @Test
    fun `should fail when the country of the form address is not mapped`() {
        // given
        val form = declarationForm().address(address().zipcode("123456789012").country("US").build()).build()

        // when / then
        assertThatThrownBy { fiche(form) }.isInstanceOf(NotImplementedError::class.java)
    }

    @Test
    @Disabled("Possible bug: the ISO code for the United Kingdom is GB (accepted by CountryCodeValidator), but only the non-ISO 'UK' is mapped")
    fun `should map the iso country code of the united kingdom`() {
        // given
        val form = declarationForm().address(address().zipcode("SW1A 1AA").country("GB").build()).build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f2018Landwoonplaats).isEqualTo("112")
    }

    @Test
    @Disabled("Possible bug: amounts use String.format without locale, so a JVM with a Dutch/French default locale writes '100,00' into the XML")
    fun `should format amounts independent of the default locale`() {
        // given
        Locale.setDefault(Locale.of("nl", "BE"))
        val form = declarationForm().activity1(registration(100.0, LocalDate.of(2025, 7, 1), 10)).build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f862060Amount1).isEqualTo("100.00")
    }

    @Test
    @Disabled("Possible bug: amounts are serialized with Double.toString, so floating point errors leak into the XML (30.299999999999997)")
    fun `should serialize total amounts without floating point artifacts`() {
        // given
        val form = declarationForm()
            .activity1(registration(10.1, LocalDate.of(2025, 7, 1), 1))
            .activity2(registration(20.2, LocalDate.of(2025, 8, 1), 1))
            .build()

        // when
        val fiche = fiche(form)

        // then
        assertThat(fiche.f862064Totalamount).isEqualTo("30.30")
    }
}
