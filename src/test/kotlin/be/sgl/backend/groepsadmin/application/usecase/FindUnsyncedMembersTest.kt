package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.HasExternalOpenRegistration
import be.sgl.backend.groepsadmin.application.HasUnmatchedExternalFunctions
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
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.Mockito.times
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class FindUnsyncedMembersTest {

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
    lateinit var checkOutOfSyncExternalFunctions: CheckOutOfSyncExternalFunctions
    @Mock
    lateinit var alertLogger: AlertLogger

    lateinit var testee: FindUnsyncedMembers

    @BeforeEach
    fun setUp() {
        val classifyMember = ClassifyMember(acceptExternalMembershipRequest, checkForNewMemberId, checkOutOfSyncExternalFunctions, alertLogger)
        testee = FindUnsyncedMembers(fetchExternalMembersById, fetchUsersWithExternalOpenRegistrations, membershipApi, userApi, classifyMember)
    }

    private fun givenExternalMembers(vararg members: ExternalMember) {
        given(fetchExternalMembersById.execute()).willReturn(members.associateBy { it.externalId!! }.toMutableMap())
    }

    private fun givenCurrentMembers(vararg profiles: UserProfile, openRegistrations: Map<Int, String> = emptyMap()) {
        given(fetchUsersWithExternalOpenRegistrations.execute()).willReturn(openRegistrations)
        given(membershipApi.findCurrentMemberships()).willReturn(profiles.map { MembershipSummary(it.id, it.id, 1, 1) })
        given(userApi.findProfiles(profiles.map { it.id }.toSet())).willReturn(profiles.associateBy { it.id })
    }

    @Test
    fun `should report every kind of unsynced member`() {
        // given
        val withRegistration = userProfile().id(1).build()
        val withMemberId = userProfile().id(2).externalId("e2").memberId("2").build()
        val withNewMemberId = userProfile().id(3).externalId("e3").build()
        val withoutMemberId = userProfile().id(4).externalId("e4").build()
        val outOfSync = userProfile().id(5).username("u5").externalId("e5").build()
        val inSync = userProfile().id(6).username("u6").externalId("e6").build()
        val unlinked = userProfile().id(7).build()
        val unlinkedWithAccount = userProfile().id(8).username("u8").build()
        val stale = externalMember().externalId("e9").build()
        givenExternalMembers(externalMember().externalId("e2").build(), externalMember().externalId("e5").build(), stale)
        givenCurrentMembers(withRegistration, withMemberId, withNewMemberId, withoutMemberId, outOfSync, inSync, unlinked,
            unlinkedWithAccount, openRegistrations = mapOf(withRegistration.id to "r1"))
        given(checkForNewMemberId.execute(withNewMemberId, false)).willReturn(true)
        given(checkForNewMemberId.execute(withoutMemberId, false)).willReturn(false)
        given(checkOutOfSyncExternalFunctions.execute(outOfSync, false)).willReturn(OutOfSyncState(listOf("a"), listOf("b")))
        given(checkOutOfSyncExternalFunctions.execute(inSync, false)).willReturn(OutOfSyncState())

        // when
        val result = testee.execute()

        // then
        assertThat(result.map { it.userId }).containsExactly(1, 2, 3, 4, 5, null)
        assertThat(result.first().syncState).isEqualTo(HasExternalOpenRegistration("r1"))
        assertThat(result[4].syncState).isEqualTo(HasUnmatchedExternalFunctions(listOf("a"), listOf("b")))
        assertThat(result.map { it.syncState!!.name }).containsExactly(
            "HAS_EXTERNAL_OPEN_REGISTRATION", "HAS_EXTERNAL_MEMBER_ID_BUT_NO_ACCOUNT", "HAS_NEW_EXTERNAL_MEMBER_ID",
            "HAS_NO_EXTERNAL_MEMBER_ID_YET", "HAS_UNMATCHED_EXTERNAL_FUNCTIONS", "HAS_NO_ACTIVE_MEMBERSHIP")
        assertThat(result.last().externalId).isEqualTo("e9")
        then(alertLogger).should(times(2)).alert(eqValue(AlertCode.ACTIVE_MEMBERSHIP_NO_EXTERNAL_LINK), anyValue<() -> String>())
        then(acceptExternalMembershipRequest).shouldHaveNoInteractions()
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun initI18n() {
            useMessageKeysAsMessages()
        }
    }
}
