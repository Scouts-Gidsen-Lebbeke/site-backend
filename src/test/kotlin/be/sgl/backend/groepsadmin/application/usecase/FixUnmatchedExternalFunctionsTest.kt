package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.usecase.CheckOutOfSyncExternalFunctions.OutOfSyncState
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
class FixUnmatchedExternalFunctionsTest {

    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var checkOutOfSyncExternalFunctions: CheckOutOfSyncExternalFunctions
    @InjectMocks
    lateinit var testee: FixUnmatchedExternalFunctions

    @Test
    fun `should correct the external functions of the user`() {
        // given
        val profile = userProfile().build()
        given(userApi.findProfile(1)).willReturn(profile)
        given(checkOutOfSyncExternalFunctions.execute(profile, true)).willReturn(OutOfSyncState())

        // when
        testee.execute(1)

        // then
        then(checkOutOfSyncExternalFunctions).should().execute(profile, true)
    }

    @Test
    fun `should throw when the user to sync does not exist`() {
        // given
        given(userApi.findProfile(1)).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute(1) }
            .isInstanceOf(UserNotFoundException::class.java)
            .hasMessage("User 1 not found")
    }
}
