package be.sgl.backend.service.user.sync

import be.sgl.backend.access.AccessApi
import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.groepsadmin.client.model.Contact.RolEnum
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.EXTERNAL_ORGANIZATION_ID
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.adres
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.contact
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.functie
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.lid
import be.sgl.backend.groepsadmin.client.model.PersoonsGegevens.GeslachtEnum
import be.sgl.backend.organization.domain.BranchTestMother.branch
import be.sgl.backend.organization.domain.RoleRepository
import be.sgl.backend.organization.domain.RoleTestMother.memberRole
import be.sgl.backend.people.ContactRole
import be.sgl.backend.people.ExternalAddress
import be.sgl.backend.people.ExternalContactData
import be.sgl.backend.people.ExternalUserData
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.Sex
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDate

@ExtendWith(MockitoExtension::class)
class CreateUserForExternalMemberTest {

    @Mock
    lateinit var ledenApi: LedenApi
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var roleRepository: RoleRepository
    @Mock
    lateinit var accessApi: AccessApi

    lateinit var testee: CreateUserForExternalMember

    @BeforeEach
    fun setUp() {
        testee = CreateUserForExternalMember(ledenApi, userApi, EXTERNAL_ORGANIZATION_ID, roleRepository, accessApi)
    }

    private fun stubCreate() {
        given(userApi.createFromExternal(anyValue())).willReturn(USER_ID)
    }

    private fun createdData(): ExternalUserData {
        val captor = argumentCaptor<ExternalUserData>()
        then(userApi).should().createFromExternal(captureValue(captor))
        return captor.value
    }

    @Test
    fun `should translate the external member data into new user data when creating the user`() {
        // given
        val birthdate = LocalDate.of(2010, 5, 5)
        val adres = adres().id("a-1").straat("Kerkstraat").bus("b").postadres().build()
        given(ledenApi.getLid("ext-1")).willReturn(lid().id("ext-1").gebruikersnaam("jdoe").voornaam("John").achternaam("Doe")
            .email("john@doe.com").geslacht(GeslachtEnum.VROUW).gsm("0470").rekeningnummer("BE00").beperking()
            .verminderdlidgeld().geboortedatum(birthdate).lidnummer("123").adressen(adres).build())
        stubCreate()

        // when
        testee.execute("ext-1")

        // then
        assertThat(createdData()).isEqualTo(ExternalUserData(
            "ext-1", "jdoe", "Doe", "John", "john@doe.com", Sex.FEMALE, birthdate, "0470", "BE00", true, true, "123",
            listOf(ExternalAddress("a-1", adres.straat, adres.nummer, "b", adres.postcode, adres.gemeente, adres.land, true)),
            emptyList()
        ))
    }

    @Test
    fun `should keep a blank bus as sub premise when creating the user`() {
        // given
        given(ledenApi.getLid("ext-1")).willReturn(lid().adressen(adres().bus(" ").build()).build())
        stubCreate()

        // when
        testee.execute("ext-1")

        // then
        assertThat(createdData().addresses.single().subPremise).isEqualTo(" ")
    }

    @ParameterizedTest
    @CsvSource("MAN,MALE", "VROUW,FEMALE", "ANDERE,UNKNOWN", "G,UNKNOWN")
    fun `should translate the sex when creating the user`(external: GeslachtEnum, expected: Sex) {
        // given
        given(ledenApi.getLid("ext-1")).willReturn(lid().geslacht(external).build())
        stubCreate()

        // when
        testee.execute("ext-1")

        // then
        assertThat(createdData().sex).isEqualTo(expected)
    }

    @Test
    fun `should pass the external contacts when creating the user`() {
        // given
        given(ledenApi.getLid("ext-1")).willReturn(lid().contacten(contact().id("c-1").voornaam("Mama").achternaam("Doe")
            .rol(RolEnum.MOEDER).adres("a-1").gsm("0470").email("m@doe.com").build()).build())
        stubCreate()

        // when
        testee.execute("ext-1")

        // then
        assertThat(createdData().contacts).containsExactly(
            ExternalContactData("c-1", "Mama", "Doe", ContactRole.MOTHER, "a-1", "0470", "m@doe.com")
        )
    }

    @Test
    fun `should return the new user id when the user is created`() {
        // given
        given(ledenApi.getLid("ext-1")).willReturn(lid().build())
        stubCreate()

        // when
        val result = testee.execute("ext-1")

        // then
        assertThat(result).isEqualTo(USER_ID)
    }

    @Test
    fun `should only assign roles for known functions of the organization`() {
        // given
        val role = memberRole(branch().build()).externalId("known").build()
        given(ledenApi.getLid("ext-1")).willReturn(lid().functies(
            functie().functie("known").build(),
            functie().functie("unknown").build(),
            functie().functie("known").groep("OTHER").build()
        ).build())
        given(roleRepository.getRoleByExternalIdEquals("known")).willReturn(role)
        given(roleRepository.getRoleByExternalIdEquals("unknown")).willReturn(null)
        stubCreate()

        // when
        testee.execute("ext-1")

        // then
        then(accessApi).should().assign(USER_ID, role.id!!)
        then(accessApi).shouldHaveNoMoreInteractions()
    }

    @Test
    fun `should not assign roles for ended functions`() {
        // given
        given(ledenApi.getLid("ext-1")).willReturn(lid().functies(functie().functie("known").ended().build()).build())
        stubCreate()

        // when
        testee.execute("ext-1")

        // then
        then(roleRepository).shouldHaveNoInteractions()
        then(accessApi).shouldHaveNoInteractions()
    }

    companion object {
        private const val USER_ID = 7
    }
}
