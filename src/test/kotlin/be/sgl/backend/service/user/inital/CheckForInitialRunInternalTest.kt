package be.sgl.backend.service.user.inital

import be.sgl.backend.access.AccessApi
import be.sgl.backend.shared.config.CustomUserDetailsTestMother.userDetails
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.organization.RoleSummaryTestMother.adminRoleSummary
import be.sgl.backend.people.domain.User
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.argThatValue
import be.sgl.backend.shared.util.captureValue
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.inOrder
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class CheckForInitialRunInternalTest {

    @Mock
    lateinit var userRepository: UserRepository
    @Mock
    lateinit var roleApi: RoleApi
    @Mock
    lateinit var accessApi: AccessApi
    @Mock
    lateinit var entityManager: EntityManager
    @InjectMocks
    lateinit var testee: CheckForInitialRunInternal

    @Test
    fun `should return null when users already exist`() {
        // given
        given(userRepository.count()).willReturn(1L)
        testee.checkInitialRun()

        // when
        val result = testee.execute(userDetails().build())

        // then
        assertThat(result).isNull()
        then(userRepository).should().count()
        then(userRepository).shouldHaveNoMoreInteractions()
        then(roleApi).shouldHaveNoInteractions()
        then(accessApi).shouldHaveNoInteractions()
    }

    @Test
    fun `should create a user from the login details when it is the initial run`() {
        // given
        val details = userDetails().username("jdoe").firstName("John").lastName("Doe").email("john@doe.com").build()
        given(userRepository.count()).willReturn(0L)
        given(userRepository.save(anyValue<User>())).willAnswer { (it.arguments[0] as User).apply { id = USER_ID } }
        val captor = argumentCaptor<User>()
        testee.checkInitialRun()

        // when
        val result = testee.execute(details)

        // then
        assertThat(result).isEqualTo(USER_ID)
        then(userRepository).should().save(captureValue(captor))
        assertThat(captor.value).extracting("username", "firstName", "name", "email")
            .containsExactly("jdoe", "John", "Doe", "john@doe.com")
    }

    @Test
    fun `should only create a user once when executed twice during the initial run`() {
        // given
        given(userRepository.count()).willReturn(0L)
        given(userRepository.save(anyValue<User>())).willAnswer { it.arguments[0] }
        testee.checkInitialRun()
        testee.execute(userDetails().build())

        // when
        val second = testee.execute(userDetails().username("other").build())

        // then
        assertThat(second).isNull()
        then(userRepository).should().save(anyValue<User>())
    }

    @Test
    fun `should assign the admin role and then refresh the user when an admin role is ensured`() {
        // given
        given(userRepository.count()).willReturn(0L)
        given(roleApi.ensureAdminRole(null, null)).willReturn(adminRoleSummary().id(ADMIN_ROLE_ID).build())
        given(userRepository.save(anyValue<User>())).willAnswer { (it.arguments[0] as User).apply { id = USER_ID } }
        testee.checkInitialRun()

        // when
        testee.execute(userDetails().build())

        // then
        val order = inOrder(accessApi, entityManager)
        order.verify(accessApi).assign(USER_ID, ADMIN_ROLE_ID)
        order.verify(entityManager).flush()
        order.verify(entityManager).refresh(argThatValue<User> { it.id == USER_ID })
    }

    @Test
    fun `should not assign a role when no admin role is available`() {
        // given
        given(userRepository.count()).willReturn(0L)
        given(roleApi.ensureAdminRole(null, null)).willReturn(null)
        given(userRepository.save(anyValue<User>())).willAnswer { it.arguments[0] }
        testee.checkInitialRun()

        // when
        testee.execute(userDetails().build())

        // then
        then(accessApi).shouldHaveNoInteractions()
        then(entityManager).shouldHaveNoInteractions()
    }

    companion object {
        private const val USER_ID = 5
        private const val ADMIN_ROLE_ID = 9
    }
}
