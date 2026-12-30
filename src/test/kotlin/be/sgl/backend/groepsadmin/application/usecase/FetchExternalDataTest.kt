package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.groepsadmin.client.model.Contact.RolEnum
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.adres
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.contact
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.lid
import be.sgl.backend.people.ContactRole
import be.sgl.backend.people.ExternalAddress
import be.sgl.backend.people.ExternalContactData
import be.sgl.backend.people.ExternalUserUpdate
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserProfileTestMother.userProfile
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import be.sgl.backend.shared.util.eqValue
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class FetchExternalDataTest {

    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var ledenApi: LedenApi
    @InjectMocks
    lateinit var testee: FetchExternalData

    private fun appliedUpdate(): ExternalUserUpdate {
        val captor = argumentCaptor<ExternalUserUpdate>()
        then(userApi).should().applyExternalData(eqValue(USER_ID), captureValue(captor))
        return captor.value
    }

    @Test
    fun `should do nothing when the user has no external id`() {
        // given
        val profile = userProfile().id(USER_ID).build()

        // when
        testee.execute(profile)

        // then
        then(ledenApi).shouldHaveNoInteractions()
        then(userApi).shouldHaveNoInteractions()
    }

    @Test
    fun `should pass mobile, account and member id when the external member is fetched`() {
        // given
        val profile = userProfile().id(USER_ID).externalId("ext-1").build()
        given(ledenApi.getLid("ext-1")).willReturn(lid().gsm("0470").rekeningnummer("BE00").lidnummer("new").build())

        // when
        testee.execute(profile)

        // then
        assertThat(appliedUpdate()).extracting("mobile", "accountNo", "memberId").containsExactly("0470", "BE00", "new")
    }

    @Test
    fun `should pass a blank bus as no sub premise when the external member has addresses`() {
        // given
        val profile = userProfile().id(USER_ID).externalId("ext-1").build()
        val adres = adres().id("a-1").straat("Nieuwstraat").bus(" ").omschrijving("thuis").postadres().build()
        given(ledenApi.getLid("ext-1")).willReturn(lid().adressen(adres).build())

        // when
        testee.execute(profile)

        // then
        assertThat(appliedUpdate().addresses).containsExactly(
            ExternalAddress("a-1", adres.straat, adres.nummer, null, adres.postcode, adres.gemeente, adres.land, true)
        )
    }

    @Test
    fun `should keep the bus as sub premise when it is not blank`() {
        // given
        val profile = userProfile().id(USER_ID).externalId("ext-1").build()
        given(ledenApi.getLid("ext-1")).willReturn(lid().adressen(adres().bus("b").build()).build())

        // when
        testee.execute(profile)

        // then
        assertThat(appliedUpdate().addresses.single().subPremise).isEqualTo("b")
    }

    @Test
    fun `should pass the external contacts when the external member has contacts`() {
        // given
        val profile = userProfile().id(USER_ID).externalId("ext-1").build()
        given(ledenApi.getLid("ext-1")).willReturn(lid().contacten(contact().id("c-1").voornaam("Papa").achternaam("Doe")
            .rol(RolEnum.VADER).adres("a-1").gsm("0470").email("p@doe.com").build()).build())

        // when
        testee.execute(profile)

        // then
        assertThat(appliedUpdate().contacts).containsExactly(
            ExternalContactData("c-1", "Papa", "Doe", ContactRole.FATHER, "a-1", "0470", "p@doe.com")
        )
    }

    @ParameterizedTest
    @CsvSource("VADER,FATHER", "MOEDER,MOTHER", "VOOGD,GUARDIAN", "OPVOEDINGSVERANTWOORDELIJKE,RESPONSIBLE")
    fun `should translate the contact role when the external member has contacts`(external: RolEnum, expected: ContactRole) {
        // given
        val profile = userProfile().id(USER_ID).externalId("ext-1").build()
        given(ledenApi.getLid("ext-1")).willReturn(lid().contacten(contact().rol(external).build()).build())

        // when
        testee.execute(profile)

        // then
        assertThat(appliedUpdate().contacts.single().role).isEqualTo(expected)
    }

    companion object {
        private const val USER_ID = 3
    }
}
