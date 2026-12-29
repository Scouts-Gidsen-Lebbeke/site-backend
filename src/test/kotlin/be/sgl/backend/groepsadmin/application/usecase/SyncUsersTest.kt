package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.web.dto.ExternalMemberTestMother.externalMember
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserProfileTestMother.userProfile
import be.sgl.backend.shared.util.useMessageKeysAsMessages
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

@ExtendWith(MockitoExtension::class)
class SyncUsersTest {

    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var fetchExternalMembersById: FetchExternalMembersById
    @Mock
    lateinit var fetchExternalData: FetchExternalData
    @Mock
    lateinit var createUserForExternalMember: CreateUserForExternalMember
    @Mock
    lateinit var sseEmitter: SseEmitter
    @InjectMocks
    lateinit var testee: SyncUsers

    @Test
    fun `should update known users and create users for unknown external members when syncing users`() {
        // given
        val linked = userProfile().id(1).externalId("e1").build()
        val unlinked = userProfile().id(2).build()
        val members = listOf(externalMember().externalId("e1").build(), externalMember().externalId("e2").build())
        given(fetchExternalMembersById.execute()).willReturn(members.associateBy { it.externalId!! }.toMutableMap())
        given(userApi.findAllProfiles()).willReturn(listOf(linked, unlinked))

        // when
        testee.execute(sseEmitter)

        // then
        then(fetchExternalData).should().execute(linked)
        then(fetchExternalData).should().execute(unlinked)
        then(createUserForExternalMember).should().execute("e2")
        then(createUserForExternalMember).should(never()).execute("e1")
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun initI18n() {
            useMessageKeysAsMessages()
        }
    }
}
