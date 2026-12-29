package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserProfileTestMother.userProfile
import be.sgl.backend.shared.exception.UserNotFoundException
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class SyncUserTest {

    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var fetchExternalData: FetchExternalData
    @InjectMocks
    lateinit var testee: SyncUser

    @Test
    fun `should fetch the external data of the user`() {
        // given
        val profile = userProfile().username("jdoe").build()
        given(userApi.findProfileByUsername("jdoe")).willReturn(profile)

        // when
        testee.execute("jdoe")

        // then
        then(fetchExternalData).should().execute(profile)
    }

    @Test
    fun `should throw when the user does not exist`() {
        // given
        given(userApi.findProfileByUsername("jdoe")).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute("jdoe") }
            .isInstanceOf(UserNotFoundException::class.java)
            .hasMessage("User jdoe not found")
    }
}
