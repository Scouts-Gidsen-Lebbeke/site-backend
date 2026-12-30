package be.sgl.backend.people.application

import be.sgl.backend.people.UserProfileTestMother.userProfile
import be.sgl.backend.people.domain.repository.UserRepository
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class InternalRegistrationAcceptorTest {

    @Mock
    lateinit var userRepository: UserRepository
    @InjectMocks
    lateinit var testee: InternalRegistrationAcceptor

    @Test
    fun `should set username to name dot first name when accepted`() {
        // given
        val profile = userProfile().id(4).name("Doe").firstName("John").build()

        // when
        testee.accept(profile)

        // then
        then(userRepository).should().updateUsername(profile.id, "Doe.John")
    }

    @Test
    fun `should fail when user already has a username`() {
        // given
        val profile = userProfile().username("jdoe").build()

        // when / then
        assertThatThrownBy { testee.accept(profile) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("Registration acceptance should not be performed on already known users!")
        then(userRepository).shouldHaveNoInteractions()
    }
}
