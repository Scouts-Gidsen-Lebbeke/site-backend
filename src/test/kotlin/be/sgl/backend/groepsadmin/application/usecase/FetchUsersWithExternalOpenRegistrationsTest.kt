package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.client.api.LidaanvragenApi
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.lidAanvraag
import be.sgl.backend.groepsadmin.client.model.LidAanvragen
import be.sgl.backend.people.UserApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class FetchUsersWithExternalOpenRegistrationsTest {

    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var lidaanvragenApi: LidaanvragenApi
    @InjectMocks
    lateinit var testee: FetchUsersWithExternalOpenRegistrations

    @Test
    fun `should map known users to their open request and skip unknown requests`() {
        // given
        val requests = LidAanvragen().apply {
            aanvragen = mutableListOf(
                lidAanvraag().id("r1").voornaam("John").achternaam("Doe").email("john@doe.com").build(),
                lidAanvraag().id("r2").voornaam("Jane").achternaam("Doe").email("jane@doe.com").build())
        }
        given(lidaanvragenApi.aanvragen).willReturn(requests)
        given(userApi.findIdByNameFirstNameAndEmail("Doe", "John", "john@doe.com")).willReturn(KNOWN_USER_ID)
        given(userApi.findIdByNameFirstNameAndEmail("Doe", "Jane", "jane@doe.com")).willReturn(null)

        // when
        val result = testee.execute()

        // then
        assertThat(result).containsExactlyEntriesOf(mapOf(KNOWN_USER_ID to "r1"))
    }

    @Test
    fun `should return an empty map when there are no open requests`() {
        // given
        given(lidaanvragenApi.aanvragen).willReturn(LidAanvragen())

        // when
        val result = testee.execute()

        // then
        assertThat(result).isEmpty()
    }

    companion object {
        private const val KNOWN_USER_ID = 3
    }
}
