package be.sgl.backend.groepsadmin.application

import be.sgl.backend.groepsadmin.application.GroepsadminRegistrationAcceptor.Companion.toLid
import be.sgl.backend.groepsadmin.client.api.LidaanvragenApi
import be.sgl.backend.groepsadmin.client.model.Adres
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.EXTERNAL_ORGANIZATION_ID
import be.sgl.backend.groepsadmin.client.model.LidAanvraag
import be.sgl.backend.groepsadmin.client.model.PersoonsGegevens.GeslachtEnum
import be.sgl.backend.people.ExternalAddressTestMother.externalAddress
import be.sgl.backend.people.UserProfileTestMother.userProfile
import be.sgl.backend.shared.Sex
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class GroepsadminRegistrationAcceptorTest {

    @Mock
    lateinit var lidaanvragenApi: LidaanvragenApi

    lateinit var testee: GroepsadminRegistrationAcceptor

    @BeforeEach
    fun setUp() {
        testee = GroepsadminRegistrationAcceptor(EXTERNAL_ORGANIZATION_ID, lidaanvragenApi)
    }

    @Nested
    inner class Accept {

        @Test
        fun `should post a membership request with the user data and first address when accepted`() {
            // given
            val firstAddress = externalAddress().externalId("addr-1").street("First").build()
            val profile = userProfile().firstName("John").name("Doe").email("john@doe.com").sex(Sex.FEMALE).mobile("0470")
                .hasReduction().addresses(firstAddress, externalAddress().street("Second").build()).build()
            val captor = argumentCaptor<LidAanvraag>()

            // when
            testee.accept(profile)

            // then
            then(lidaanvragenApi).should().postNieuweAanvragen(captureValue(captor))
            val request = captor.value
            assertThat(request).extracting("groepsnummer", "voornaam", "achternaam", "geboortedatum", "email", "verminderdlidgeld")
                .containsExactly(EXTERNAL_ORGANIZATION_ID, "John", "Doe", profile.birthdate, "john@doe.com", true)
            assertThat(request.persoonsgegevens.geslacht).isEqualTo(GeslachtEnum.VROUW)
            assertThat(request.persoonsgegevens.gsm).isEqualTo("0470")
            assertThat(request.adres).extracting("id", "straat", "status").containsExactly("addr-1", "First", Adres.StatusEnum.NORMAAL)
        }

        @Test
        fun `should fail when the user has no address`() {
            // given
            val profile = userProfile().build()

            // when / then
            assertThatThrownBy { testee.accept(profile) }.isInstanceOf(NoSuchElementException::class.java)
            then(lidaanvragenApi).shouldHaveNoInteractions()
        }
    }

    @Nested
    inner class ToLid {

        @ParameterizedTest
        @CsvSource("MALE,MAN", "FEMALE,VROUW", "UNKNOWN,ANDERE")
        fun `should translate the sex of the user when mapped`(sex: Sex, expected: GeslachtEnum) {
            // given
            val profile = userProfile().sex(sex).build()

            // when
            val lid = profile.toLid()

            // then
            assertThat(lid.persoonsgegevens.geslacht).isEqualTo(expected)
        }

        @Test
        fun `should map the user data to the external member when mapped`() {
            // given
            val address = externalAddress().externalId("addr-1").subPremise("b").description("home").postalAddress().build()
            val profile = userProfile().firstName("John").name("Doe").email("john@doe.com").mobile("0470").accountNo("BE00")
                .nis("nis").hasHandicap().hasReduction().addresses(address).build()

            // when
            val lid = profile.toLid()

            // then
            assertThat(lid.persoonsgegevens).extracting("gsm", "rekeningnummer", "rijksregisternummer")
                .containsExactly("0470", "BE00", "nis")
            assertThat(lid.vgagegevens).extracting("voornaam", "achternaam", "beperking", "verminderdlidgeld", "geboortedatum", "verhoogdekinderbijslag")
                .containsExactly("John", "Doe", true, true, profile.birthdate, false)
            assertThat(lid.email).isEqualTo("john@doe.com")
            assertThat(lid.adressen.single()).extracting("id", "land", "postcode", "gemeente", "straat", "nummer", "bus", "postadres", "omschrijving", "status")
                .containsExactly("addr-1", address.country, address.zipcode, address.town, address.street, address.number, "b", true, "home", Adres.StatusEnum.NORMAAL)
            assertThat(lid.contacten).isEmpty()
        }
    }
}
