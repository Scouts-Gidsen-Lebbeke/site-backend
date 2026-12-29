package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.organization.RoleSummaryTestMother.adminRoleSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.config.CustomUserDetailsTestMother.userDetails
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class CheckForInitialRunInternalTest {

    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var roleApi: RoleApi
    @Mock
    lateinit var accessApi: AccessApi
    @InjectMocks
    lateinit var testee: CheckForInitialRunInternal

    @Test
    fun `should return null when users already exist`() {
        // given
        given(userApi.countUsers()).willReturn(1L)
        testee.checkInitialRun()

        // when
        val result = testee.execute(userDetails().build())

        // then
        assertThat(result).isNull()
        then(userApi).should().countUsers()
        then(userApi).shouldHaveNoMoreInteractions()
        then(roleApi).shouldHaveNoInteractions()
        then(accessApi).shouldHaveNoInteractions()
    }

    @Test
    fun `should create a user from the login details when it is the initial run`() {
        // given
        val details = userDetails().username("jdoe").build()
        given(userApi.countUsers()).willReturn(0L)
        given(userApi.createFromLogin(details)).willReturn(USER_ID)
        testee.checkInitialRun()

        // when
        val result = testee.execute(details)

        // then
        assertThat(result).isEqualTo(USER_ID)
    }

    @Test
    fun `should only create a user once when executed twice during the initial run`() {
        // given
        val details = userDetails().build()
        given(userApi.countUsers()).willReturn(0L)
        given(userApi.createFromLogin(details)).willReturn(USER_ID)
        testee.checkInitialRun()
        testee.execute(details)

        // when
        val second = testee.execute(userDetails().username("other").build())

        // then
        assertThat(second).isNull()
        then(userApi).should().createFromLogin(details)
        then(userApi).shouldHaveNoMoreInteractions()
    }

    @Test
    fun `should assign the admin role to the new user when an admin role is ensured`() {
        // given
        val details = userDetails().build()
        given(userApi.countUsers()).willReturn(0L)
        given(roleApi.ensureAdminRole(null, null)).willReturn(adminRoleSummary().id(ADMIN_ROLE_ID).build())
        given(userApi.createFromLogin(details)).willReturn(USER_ID)
        testee.checkInitialRun()

        // when
        testee.execute(details)

        // then
        then(accessApi).should().assign(USER_ID, ADMIN_ROLE_ID)
    }

    @Test
    fun `should not assign a role when no admin role is available`() {
        // given
        val details = userDetails().build()
        given(userApi.countUsers()).willReturn(0L)
        given(roleApi.ensureAdminRole(null, null)).willReturn(null)
        given(userApi.createFromLogin(details)).willReturn(USER_ID)
        testee.checkInitialRun()

        // when
        testee.execute(details)

        // then
        then(accessApi).shouldHaveNoInteractions()
    }

    companion object {
        private const val USER_ID = 5
        private const val ADMIN_ROLE_ID = 9
    }
}
