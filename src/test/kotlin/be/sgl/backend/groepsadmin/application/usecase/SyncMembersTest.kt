package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.usecase.CheckOutOfSyncExternalFunctions.OutOfSyncState
import be.sgl.backend.groepsadmin.web.dto.ExternalMember
import be.sgl.backend.groepsadmin.web.dto.ExternalMemberTestMother.externalMember
import be.sgl.backend.membership.MembershipApi
import be.sgl.backend.membership.MembershipSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserProfile
import be.sgl.backend.people.UserProfileTestMother.userProfile
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.eqValue
import be.sgl.backend.shared.util.useMessageKeysAsMessages
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.Mockito.inOrder
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

@ExtendWith(MockitoExtension::class)
class SyncMembersTest {

    @Mock
    lateinit var fetchExternalMembersById: FetchExternalMembersById
    @Mock
    lateinit var fetchUsersWithExternalOpenRegistrations: FetchUsersWithExternalOpenRegistrations
    @Mock
    lateinit var membershipApi: MembershipApi
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var checkForNewMemberId: CheckForNewMemberId
    @Mock
    lateinit var acceptExternalMembershipRequest: AcceptExternalMembershipRequest
    @Mock
    lateinit var removeAllExternalFunctions: RemoveAllExternalFunctions
    @Mock
    lateinit var checkOutOfSyncExternalFunctions: CheckOutOfSyncExternalFunctions
    @Mock
    lateinit var alertLogger: AlertLogger
    @Mock
    lateinit var sseEmitter: SseEmitter

    lateinit var testee: SyncMembers

    @BeforeEach
    fun setUp() {
        val classifyMember = ClassifyMember(acceptExternalMembershipRequest, checkForNewMemberId, checkOutOfSyncExternalFunctions, alertLogger)
        testee = SyncMembers(fetchExternalMembersById, fetchUsersWithExternalOpenRegistrations, membershipApi, userApi,
            classifyMember, removeAllExternalFunctions)
    }

    private fun givenExternalMembers(vararg members: ExternalMember) {
        given(fetchExternalMembersById.execute()).willReturn(members.associateBy { it.externalId!! }.toMutableMap())
    }

    private fun givenCurrentMembers(vararg profiles: UserProfile, openRegistrations: Map<Int, String> = emptyMap()) {
        given(fetchUsersWithExternalOpenRegistrations.execute()).willReturn(openRegistrations)
        given(membershipApi.findCurrentMemberships()).willReturn(profiles.map { MembershipSummary(it.id, it.id, 1, 1) })
        given(userApi.findProfiles(profiles.map { it.id }.toSet())).willReturn(profiles.associateBy { it.id })
    }

    private fun shouldHaveSent(message: String) {
        then(sseEmitter).should().send(message as Any)
    }

    private fun shouldHaveAlerted() {
        then(alertLogger).should().alert(eqValue(AlertCode.ACTIVE_MEMBERSHIP_NO_EXTERNAL_LINK), anyValue<() -> String>())
    }

    @Test
    fun `should accept the open registration of a member without account`() {
        // given
        val profile = userProfile().build()
        givenExternalMembers()
        givenCurrentMembers(profile, openRegistrations = mapOf(profile.id to "r1"))
        given(acceptExternalMembershipRequest.execute(profile, "r1")).willReturn(true)

        // when
        testee.execute(sseEmitter)

        // then
        shouldHaveSent("sync.members.external.request.accepted")
        then(checkForNewMemberId).shouldHaveNoInteractions()
    }

    @Test
    fun `should report manual intervention when the open registration can't be accepted`() {
        // given
        val profile = userProfile().build()
        givenExternalMembers()
        givenCurrentMembers(profile, openRegistrations = mapOf(profile.id to "r1"))
        given(acceptExternalMembershipRequest.execute(profile, "r1")).willReturn(false)

        // when
        testee.execute(sseEmitter)

        // then
        shouldHaveSent("sync.members.external.request.manual")
    }

    @Test
    fun `should alert when a member without account is not linked externally`() {
        // given
        givenExternalMembers()
        givenCurrentMembers(userProfile().build())

        // when
        testee.execute(sseEmitter)

        // then
        shouldHaveAlerted()
        then(checkForNewMemberId).shouldHaveNoInteractions()
    }

    @Test
    fun `should not look for a member id when the member without account already has one`() {
        // given
        val profile = userProfile().externalId("e1").memberId("123").build()
        givenExternalMembers(externalMember().externalId("e1").build())
        givenCurrentMembers(profile)

        // when
        testee.execute(sseEmitter)

        // then
        shouldHaveSent("sync.members.member.id.already.linked")
        then(checkForNewMemberId).shouldHaveNoInteractions()
        then(removeAllExternalFunctions).shouldHaveNoInteractions()
    }

    @Test
    fun `should save a new member id for a member without account`() {
        // given
        val profile = userProfile().externalId("e1").build()
        givenExternalMembers()
        givenCurrentMembers(profile)
        given(checkForNewMemberId.execute(profile, true)).willReturn(true)

        // when
        testee.execute(sseEmitter)

        // then
        shouldHaveSent("sync.members.new.member.id")
    }

    @Test
    fun `should report no new member id for a member without account`() {
        // given
        val profile = userProfile().externalId("e1").build()
        givenExternalMembers()
        givenCurrentMembers(profile)
        given(checkForNewMemberId.execute(profile, true)).willReturn(false)

        // when
        testee.execute(sseEmitter)

        // then
        shouldHaveSent("sync.members.no.new.member.id")
    }

    @Test
    fun `should alert when a member with account is not linked externally`() {
        // given
        givenExternalMembers()
        givenCurrentMembers(userProfile().username("jdoe").build())

        // when
        testee.execute(sseEmitter)

        // then
        shouldHaveAlerted()
        then(checkOutOfSyncExternalFunctions).shouldHaveNoInteractions()
    }

    @Test
    fun `should correct the external functions of a member with account`() {
        // given
        val profile = userProfile().username("jdoe").externalId("e1").build()
        givenExternalMembers(externalMember().externalId("e1").build())
        givenCurrentMembers(profile)
        given(checkOutOfSyncExternalFunctions.execute(profile, true)).willReturn(OutOfSyncState(listOf("a"), emptyList()))

        // when
        testee.execute(sseEmitter)

        // then
        then(sseEmitter).should().send("sync.members.external.functions.corrected" as Any)
        then(removeAllExternalFunctions).shouldHaveNoInteractions()
    }

    @Test
    fun `should report okay when the functions of a member with account are in sync`() {
        // given
        val profile = userProfile().username("jdoe").externalId("e1").build()
        givenExternalMembers()
        givenCurrentMembers(profile)
        given(checkOutOfSyncExternalFunctions.execute(profile, true)).willReturn(OutOfSyncState())

        // when
        testee.execute(sseEmitter)

        // then
        shouldHaveSent("sync.members.external.functions.okay")
    }

    @Test
    fun `should remove all functions of external members without active membership`() {
        // given
        val stale = externalMember().externalId("e9").build()
        givenExternalMembers(stale)
        givenCurrentMembers()

        // when
        testee.execute(sseEmitter)

        // then
        then(removeAllExternalFunctions).should().execute(stale)
    }

    @Test
    fun `should send the progress messages in order when syncing a member and a stale external member`() {
        // given
        val profile = userProfile().externalId("e1").build()
        givenExternalMembers(externalMember().externalId("e1").build(), externalMember().externalId("e9").build())
        givenCurrentMembers(profile)
        given(checkForNewMemberId.execute(profile, true)).willReturn(true)

        // when
        testee.execute(sseEmitter)

        // then
        val inOrder = inOrder(sseEmitter)
        listOf("sync.members.check.membership", "sync.members.check.external.request", "sync.members.external.request.not.found",
            "sync.members.new.member.id", "sync.members.no.membership", "sync.members.external.functions.removed")
            .forEach { inOrder.verify(sseEmitter).send(it as Any) }
        inOrder.verifyNoMoreInteractions()
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun initI18n() {
            useMessageKeysAsMessages()
        }
    }
}
