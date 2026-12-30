package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserProfileTestMother.userProfile
import be.sgl.backend.shared.exception.UserNotFoundException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class FixNewExternalMemberIdTest {

    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var checkForNewMemberId: CheckForNewMemberId
    @InjectMocks
    lateinit var testee: FixNewExternalMemberId

    @Test
    fun `should save the new member id of the user`() {
        // given
        val profile = userProfile().build()
        given(userApi.findProfile(1)).willReturn(profile)
        given(checkForNewMemberId.execute(profile, true)).willReturn(true)

        // when
        val result = testee.execute(1)

        // then
        assertThat(result).isTrue()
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
