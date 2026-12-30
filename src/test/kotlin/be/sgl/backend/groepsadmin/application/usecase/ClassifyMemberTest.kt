package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.HasExternalMemberIdButNoAccount
import be.sgl.backend.groepsadmin.application.HasExternalOpenRegistration
import be.sgl.backend.groepsadmin.application.HasNewExternalMemberId
import be.sgl.backend.groepsadmin.application.HasNoExternalMemberIdYet
import be.sgl.backend.groepsadmin.application.HasUnmatchedExternalFunctions
import be.sgl.backend.groepsadmin.application.usecase.CheckOutOfSyncExternalFunctions.OutOfSyncState
import be.sgl.backend.groepsadmin.web.dto.ExternalMember
import be.sgl.backend.groepsadmin.web.dto.ExternalMemberTestMother.externalMember
import be.sgl.backend.people.UserProfileTestMother.userProfile
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.eqValue
import be.sgl.backend.shared.util.useMessageKeysAsMessages
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class ClassifyMemberTest {

    @Mock
    lateinit var acceptExternalMembershipRequest: AcceptExternalMembershipRequest
    @Mock
    lateinit var checkForNewMemberId: CheckForNewMemberId
    @Mock
    lateinit var checkOutOfSyncExternalFunctions: CheckOutOfSyncExternalFunctions
    @Mock
    lateinit var alertLogger: AlertLogger
    @InjectMocks
    lateinit var testee: ClassifyMember

    private val reported = mutableListOf<String>()
    private val noExternalMembers = mutableMapOf<String, ExternalMember>()

    private fun shouldHaveAlerted() {
        then(alertLogger).should().alert(eqValue(AlertCode.ACTIVE_MEMBERSHIP_NO_EXTERNAL_LINK), anyValue<() -> String>())
    }

    @Nested
    inner class WithoutAccount {

        @Test
        fun `should return open registration state when user without username has an external request`() {
            // given
            val profile = userProfile().id(USER_ID).build()

            // when
            val result = testee.execute(profile, mapOf(USER_ID to REQUEST_ID), noExternalMembers, false, reported::add)

            // then
            assertThat(result).isEqualTo(HasExternalOpenRegistration(REQUEST_ID))
            assertThat(reported).containsExactly("sync.members.check.external.request", "sync.members.external.request.found")
            then(acceptExternalMembershipRequest).shouldHaveNoInteractions()
        }

        @Test
        fun `should accept request and report accepted when correcting`() {
            // given
            val profile = userProfile().id(USER_ID).build()
            given(acceptExternalMembershipRequest.execute(profile, REQUEST_ID)).willReturn(true)

            // when
            testee.execute(profile, mapOf(USER_ID to REQUEST_ID), noExternalMembers, true, reported::add)

            // then
            assertThat(reported).containsExactly("sync.members.check.external.request", "sync.members.external.request.found",
                "sync.members.external.request.accepted")
        }

        @Test
        fun `should report manual when acceptance fails`() {
            // given
            val profile = userProfile().id(USER_ID).build()
            given(acceptExternalMembershipRequest.execute(profile, REQUEST_ID)).willReturn(false)

            // when
            testee.execute(profile, mapOf(USER_ID to REQUEST_ID), noExternalMembers, true, reported::add)

            // then
            assertThat(reported).containsExactly("sync.members.check.external.request", "sync.members.external.request.found",
                "sync.members.external.request.manual")
        }

        @Test
        fun `should alert and return null when user without username has no external id`() {
            // given
            val profile = userProfile().build()

            // when
            val result = testee.execute(profile, emptyMap(), noExternalMembers, true, reported::add)

            // then
            assertThat(result).isNull()
            assertThat(reported).containsExactly("sync.members.check.external.request", "sync.members.external.request.not.found")
            shouldHaveAlerted()
            then(checkForNewMemberId).shouldHaveNoInteractions()
        }

        @Test
        fun `should return member id but no account state when member id is linked`() {
            // given
            val profile = userProfile().externalId(EXTERNAL_ID).memberId("123").build()

            // when
            val result = testee.execute(profile, emptyMap(), noExternalMembers, true, reported::add)

            // then
            assertThat(result).isInstanceOf(HasExternalMemberIdButNoAccount::class.java)
            assertThat(reported).last().isEqualTo("sync.members.member.id.already.linked")
            then(checkForNewMemberId).shouldHaveNoInteractions()
        }

        @Test
        fun `should return new member id state when a new one exists`() {
            // given
            val profile = userProfile().externalId(EXTERNAL_ID).build()
            given(checkForNewMemberId.execute(profile, true)).willReturn(true)

            // when
            val result = testee.execute(profile, emptyMap(), noExternalMembers, true, reported::add)

            // then
            assertThat(result).isInstanceOf(HasNewExternalMemberId::class.java)
            assertThat(reported).last().isEqualTo("sync.members.new.member.id")
        }

        @Test
        fun `should return no member id yet state when none exists`() {
            // given
            val profile = userProfile().externalId(EXTERNAL_ID).build()
            given(checkForNewMemberId.execute(profile, false)).willReturn(false)

            // when
            val result = testee.execute(profile, emptyMap(), noExternalMembers, false, reported::add)

            // then
            assertThat(result).isInstanceOf(HasNoExternalMemberIdYet::class.java)
            assertThat(reported).last().isEqualTo("sync.members.no.new.member.id")
        }
    }

    @Nested
    inner class WithAccount {

        @Test
        fun `should alert and return null when user with username has no external id`() {
            // given
            val profile = userProfile().username(USERNAME).build()

            // when
            val result = testee.execute(profile, emptyMap(), noExternalMembers, true, reported::add)

            // then
            assertThat(result).isNull()
            assertThat(reported).containsExactly("sync.members.check.external.functions")
            shouldHaveAlerted()
            then(checkOutOfSyncExternalFunctions).shouldHaveNoInteractions()
        }

        @Test
        fun `should return unmatched functions state when functions are out of sync`() {
            // given
            val profile = userProfile().username(USERNAME).externalId(EXTERNAL_ID).build()
            given(checkOutOfSyncExternalFunctions.execute(profile, true)).willReturn(OutOfSyncState(listOf("a"), listOf("b")))

            // when
            val result = testee.execute(profile, emptyMap(), noExternalMembers, true, reported::add)

            // then
            assertThat(result).isEqualTo(HasUnmatchedExternalFunctions(listOf("a"), listOf("b")))
            assertThat(reported).containsExactly("sync.members.check.external.functions", "sync.members.external.functions.corrected")
        }

        @Test
        fun `should return null when functions match`() {
            // given
            val profile = userProfile().username(USERNAME).externalId(EXTERNAL_ID).build()
            given(checkOutOfSyncExternalFunctions.execute(profile, false)).willReturn(OutOfSyncState())

            // when
            val result = testee.execute(profile, emptyMap(), noExternalMembers, false, reported::add)

            // then
            assertThat(result).isNull()
            assertThat(reported).containsExactly("sync.members.check.external.functions", "sync.members.external.functions.okay")
        }
    }

    @Test
    fun `should remove the user's external id from external members`() {
        // given
        val profile = userProfile().username(USERNAME).externalId(EXTERNAL_ID).build()
        val other = externalMember().externalId("other").build()
        val externalMembers = mutableMapOf(EXTERNAL_ID to externalMember().externalId(EXTERNAL_ID).build(), "other" to other)
        given(checkOutOfSyncExternalFunctions.execute(profile, false)).willReturn(OutOfSyncState())

        // when
        testee.execute(profile, emptyMap(), externalMembers, false)

        // then
        assertThat(externalMembers).containsExactlyEntriesOf(mapOf("other" to other))
    }

    companion object {
        private const val USER_ID = 1
        private const val REQUEST_ID = "r1"
        private const val EXTERNAL_ID = "e1"
        private const val USERNAME = "jdoe"

        @JvmStatic
        @BeforeAll
        fun initI18n() {
            useMessageKeysAsMessages()
        }
    }
}
