package be.sgl.backend.membership.application.usecase

import be.sgl.backend.membership.MembershipPaid
import be.sgl.backend.membership.application.RegistrationRequestClaim
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.eqValue
import org.assertj.core.api.Assertions.assertThatCode
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.BDDMockito.willThrow
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class RequestRegistrationForNewMemberTest {

    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var registrationRequestClaim: RegistrationRequestClaim
    @Mock
    lateinit var alertLogger: AlertLogger
    @InjectMocks
    lateinit var testee: RequestRegistrationForNewMember

    private val newMember = userSummary().id(5).username(null).build()
    private val event = MembershipPaid(3, newMember.id, 7)

    @Test
    fun `should request registration once when user has no username`() {
        // given
        given(userApi.findSummary(newMember.id)).willReturn(newMember)
        given(registrationRequestClaim.claim(event.membershipId)).willReturn(true)

        // when
        testee.on(event)

        // then
        then(userApi).should().acceptRegistration(newMember.id)
        then(alertLogger).shouldHaveNoInteractions()
    }

    @Test
    fun `should skip when registration already claimed`() {
        // given
        given(userApi.findSummary(newMember.id)).willReturn(newMember)
        given(registrationRequestClaim.claim(event.membershipId)).willReturn(false)

        // when
        testee.on(event)

        // then
        then(userApi).should().findSummary(newMember.id)
        then(userApi).shouldHaveNoMoreInteractions()
        then(alertLogger).shouldHaveNoInteractions()
    }

    @Test
    fun `should skip when user has a username`() {
        // given
        val member = userSummary().id(newMember.id).username("username").build()
        given(userApi.findSummary(member.id)).willReturn(member)

        // when
        testee.on(event)

        // then
        then(registrationRequestClaim).shouldHaveNoInteractions()
        then(userApi).shouldHaveNoMoreInteractions()
    }

    @Test
    fun `should skip when the user no longer exists`() {
        // given
        given(userApi.findSummary(newMember.id)).willReturn(null)

        // when
        testee.on(event)

        // then
        then(registrationRequestClaim).shouldHaveNoInteractions()
        then(userApi).shouldHaveNoMoreInteractions()
    }

    @Test
    fun `should alert and not rethrow when the request fails`() {
        // given
        given(userApi.findSummary(newMember.id)).willReturn(newMember)
        given(registrationRequestClaim.claim(event.membershipId)).willReturn(true)
        willThrow(IllegalStateException("groepsadmin down")).given(userApi).acceptRegistration(newMember.id)

        // when / then
        assertThatCode { testee.on(event) }.doesNotThrowAnyException()
        then(alertLogger).should().alert(eqValue(AlertCode.MEMBERSHIP_REGISTRATION_REQUEST_FAILED), anyValue<() -> String>())
    }
}
