package be.sgl.backend.service.user.inital

import be.sgl.backend.shared.config.CustomUserDetailsTestMother.userDetails
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.organization.OwnerRegistration
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.shared.exception.IncompleteConfigurationException
import be.sgl.backend.groepsadmin.client.api.GroepenApi
import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.EXTERNAL_ORGANIZATION_ID
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.adres
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.functie
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.groep
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.lid
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.service.user.inital.CheckForInitialRunExternal.Companion.AVGA_FUNCTION
import be.sgl.backend.service.user.inital.CheckForInitialRunExternal.Companion.VGA_FUNCTION
import be.sgl.backend.service.user.sync.CreateUserForExternalMember
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class CheckForInitialRunExternalTest {

    @Mock
    lateinit var userRepository: UserRepository
    @Mock
    lateinit var roleApi: RoleApi
    @Mock
    lateinit var groepenApi: GroepenApi
    @Mock
    lateinit var organizationApi: OrganizationApi
    @Mock
    lateinit var ledenApi: LedenApi
    @Mock
    lateinit var createUserForExternalMember: CreateUserForExternalMember

    lateinit var testee: CheckForInitialRunExternal

    @BeforeEach
    fun setUp() {
        testee = CheckForInitialRunExternal(userRepository, roleApi, groepenApi, EXTERNAL_ORGANIZATION_ID,
            organizationApi, ledenApi, createUserForExternalMember)
    }

    private fun startInitialRun() {
        given(userRepository.count()).willReturn(0L)
        testee.checkInitialRun()
    }

    @Nested
    inner class Execute {

        @Test
        fun `should return null without calling Groepsadmin when users already exist`() {
            // given
            given(userRepository.count()).willReturn(3L)
            testee.checkInitialRun()

            // when
            val result = testee.execute(userDetails().build())

            // then
            assertThat(result).isNull()
            then(ledenApi).shouldHaveNoInteractions()
            then(organizationApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should create the user and the admin role when the external member is VGA of the organization`() {
            // given
            startInitialRun()
            val details = userDetails().externalId("ext-1").build()
            given(organizationApi.ownerExists()).willReturn(true)
            given(ledenApi.getLid("ext-1")).willReturn(lid().id("ext-1").functies(functie().functie(VGA_FUNCTION).build()).build())
            given(createUserForExternalMember.execute("ext-1")).willReturn(CREATED_USER_ID)

            // when
            val result = testee.execute(details)

            // then
            assertThat(result).isEqualTo(CREATED_USER_ID)
            then(roleApi).should().ensureAdminRole(VGA_FUNCTION, AVGA_FUNCTION)
        }

        @Test
        fun `should end the initial run once the VGA user is created`() {
            // given
            startInitialRun()
            val details = userDetails().externalId("ext-1").build()
            given(organizationApi.ownerExists()).willReturn(true)
            given(ledenApi.getLid("ext-1")).willReturn(lid().id("ext-1").functies(functie().functie(VGA_FUNCTION).build()).build())
            given(createUserForExternalMember.execute("ext-1")).willReturn(CREATED_USER_ID)
            testee.execute(details)

            // when
            val second = testee.execute(details)

            // then
            assertThat(second).isNull()
            then(createUserForExternalMember).should().execute("ext-1")
        }

        @Test
        fun `should return null when the external member is VGA of another group`() {
            // given
            startInitialRun()
            given(organizationApi.ownerExists()).willReturn(true)
            given(ledenApi.getLid("externalId")).willReturn(lid().functies(functie().groep("OTHER").functie(VGA_FUNCTION).build()).build())

            // when
            val result = testee.execute(userDetails().build())

            // then
            assertThat(result).isNull()
            then(createUserForExternalMember).shouldHaveNoInteractions()
            then(roleApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should return null and keep the initial run when the external member has another function`() {
            // given
            startInitialRun()
            given(organizationApi.ownerExists()).willReturn(true)
            given(ledenApi.getLid("externalId")).willReturn(lid().functies(functie().functie(AVGA_FUNCTION).build()).build())

            // when
            val result = testee.execute(userDetails().build())

            // then
            assertThat(result).isNull()
            then(createUserForExternalMember).shouldHaveNoInteractions()
        }
    }

    @Nested
    inner class CreateOrganization {

        @Test
        fun `should create the owner organization from the external group when none exists`() {
            // given
            startInitialRun()
            val captor = argumentCaptor<OwnerRegistration>()
            val group = groep().naam("Scouts Lebbeke").email("info@sgl.be").vrijeInfo("info")
                .adressen(adres().id("a-1").straat("Kerkstraat").telefoon("052").postadres().build()).build()
            given(organizationApi.ownerExists()).willReturn(false)
            given(groepenApi.getGroep(EXTERNAL_ORGANIZATION_ID)).willReturn(group)
            given(ledenApi.getLid("externalId")).willReturn(lid().build())

            // when
            testee.execute(userDetails().build())

            // then
            then(organizationApi).should().createOwner(captureValue(captor))
            val registration = captor.value
            assertThat(registration).extracting("name", "description", "addressExternalId", "email", "mobile")
                .containsExactly("Scouts Lebbeke", "info", "a-1", "info@sgl.be", "052")
            assertThat(registration.address).extracting("street", "postalAdress").containsExactly("Kerkstraat", true)
        }

        @Test
        fun `should not fetch the external group when the owner organization already exists`() {
            // given
            startInitialRun()
            given(organizationApi.ownerExists()).willReturn(true)
            given(ledenApi.getLid("externalId")).willReturn(lid().build())

            // when
            testee.execute(userDetails().build())

            // then
            then(groepenApi).shouldHaveNoInteractions()
            then(organizationApi).should(never()).createOwner(anyValue())
        }

        @Test
        fun `should fail when the external group has no address`() {
            // given
            startInitialRun()
            given(organizationApi.ownerExists()).willReturn(false)
            given(groepenApi.getGroep(EXTERNAL_ORGANIZATION_ID)).willReturn(groep().noAdressen().build())

            // when / then
            assertThatThrownBy { testee.execute(userDetails().build()) }
                .isInstanceOf(IncompleteConfigurationException::class.java)
                .hasMessage("No external organization address configured!")
        }
    }

    companion object {
        private const val CREATED_USER_ID = 7
    }
}
