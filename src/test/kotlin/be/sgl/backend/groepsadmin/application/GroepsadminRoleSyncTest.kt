package be.sgl.backend.groepsadmin.application

import be.sgl.backend.groepsadmin.application.usecase.CreateExternalFunctions
import be.sgl.backend.groepsadmin.application.usecase.EndExternalFunctions
import be.sgl.backend.organization.RoleSummaryTestMother.memberRoleSummary
import be.sgl.backend.organization.RoleSummaryTestMother.staffRoleSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserProfileTestMother.userProfile
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class GroepsadminRoleSyncTest {

    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var createExternalFunctions: CreateExternalFunctions
    @Mock
    lateinit var endExternalFunctions: EndExternalFunctions
    @InjectMocks
    lateinit var testee: GroepsadminRoleSync

    private val userId = 7

    @Nested
    inner class Started {

        @Test
        fun `should create external functions when role is not a member role`() {
            // given
            val role = staffRoleSummary(4).externalId("func").backupExternalId("backup").build()
            given(userApi.findProfile(userId)).willReturn(userProfile().id(userId).externalId("ext-1").build())

            // when
            testee.started(userId, role)

            // then
            then(createExternalFunctions).should().execute("ext-1", "func", "backup")
        }

        @Test
        fun `should skip external functions when role is a member role`() {
            // given
            val role = memberRoleSummary(4).build()

            // when
            testee.started(userId, role)

            // then
            then(createExternalFunctions).shouldHaveNoInteractions()
            then(userApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should skip when user has no external id`() {
            // given
            val role = staffRoleSummary(4).externalId("func").build()
            given(userApi.findProfile(userId)).willReturn(userProfile().id(userId).externalId(null).build())

            // when
            testee.started(userId, role)

            // then
            then(createExternalFunctions).shouldHaveNoInteractions()
        }
    }

    @Nested
    inner class Ended {

        @Test
        fun `should end external functions when role ends`() {
            // given
            val role = staffRoleSummary(4).externalId("func").backupExternalId("backup").build()
            given(userApi.findProfile(userId)).willReturn(userProfile().id(userId).externalId("ext-1").build())

            // when
            testee.ended(userId, role)

            // then
            then(endExternalFunctions).should().execute("ext-1", "func", "backup")
        }

        @Test
        fun `should end external functions when a member role ends`() {
            // given
            val role = memberRoleSummary(4).build()
            given(userApi.findProfile(userId)).willReturn(userProfile().id(userId).externalId("ext-1").build())

            // when
            testee.ended(userId, role)

            // then
            then(endExternalFunctions).should().execute("ext-1", "memberExternalId", null)
        }

        @Test
        fun `should skip when user has no external id`() {
            // given
            val role = staffRoleSummary(4).externalId("func").build()
            given(userApi.findProfile(userId)).willReturn(userProfile().id(userId).externalId(null).build())

            // when
            testee.ended(userId, role)

            // then
            then(endExternalFunctions).shouldHaveNoInteractions()
        }
    }
}
