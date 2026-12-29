package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.groepsadmin.client.api.LidaanvragenApi
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.EXTERNAL_ORGANIZATION_ID
import be.sgl.backend.groepsadmin.client.model.GroepsadminTestMother.lid
import be.sgl.backend.groepsadmin.client.model.Lid
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.organization.RoleSummary
import be.sgl.backend.organization.RoleSummaryTestMother.memberRoleSummary
import be.sgl.backend.organization.RoleSummaryTestMother.staffRoleSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserProfileTestMother.userProfile
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import be.sgl.backend.shared.util.eqValue
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.isNull
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class AcceptExternalMembershipRequestTest {

    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var lidaanvragenApi: LidaanvragenApi
    @Mock
    lateinit var ledenApi: LedenApi
    @Mock
    lateinit var createExternalFunctions: CreateExternalFunctions
    @Mock
    lateinit var roleApi: RoleApi
    @Mock
    lateinit var accessApi: AccessApi

    lateinit var testee: AcceptExternalMembershipRequest

    @BeforeEach
    fun setUp() {
        testee = AcceptExternalMembershipRequest(EXTERNAL_ORGANIZATION_ID, userApi, lidaanvragenApi, ledenApi, createExternalFunctions, roleApi, accessApi)
    }

    private val userId = 1
    private val branchId = 2

    private fun givenRoles(vararg roles: RoleSummary) {
        val roleIds = roles.map { it.id }
        given(accessApi.roleIdsOf(userId)).willReturn(roleIds)
        given(roleApi.findRoles(roleIds)).willReturn(roles.toList())
    }

    @Test
    fun `should not accept when the user has no role for external sync`() {
        // given
        val profile = userProfile().id(userId).build()
        givenRoles(staffRoleSummary(branchId).externalId("staff").build())

        // when
        val result = testee.execute(profile, "r1")

        // then
        assertThat(result).isFalse()
        then(ledenApi).shouldHaveNoInteractions()
        then(lidaanvragenApi).shouldHaveNoInteractions()
    }

    @Test
    fun `should create the external member with the member function and accept the request`() {
        // given
        val profile = userProfile().id(userId).firstName("John").build()
        givenRoles(memberRoleSummary(branchId).externalId("member").build())
        val captor = argumentCaptor<Lid>()
        given(ledenApi.postLid(eqValue(false), captureValue(captor), isNull())).willReturn(lid().id("new-ext").build())

        // when
        val result = testee.execute(profile, "r1")

        // then
        assertThat(result).isTrue()
        then(userApi).should().linkExternalId(userId, "new-ext")
        assertThat(captor.value.vgagegevens.voornaam).isEqualTo("John")
        assertThat(captor.value.functies.single()).extracting("groep", "functie").containsExactly(EXTERNAL_ORGANIZATION_ID, "member")
        then(lidaanvragenApi).should().deleteAanvraag("r1", "ja", false)
        then(createExternalFunctions).shouldHaveNoInteractions()
    }

    @Test
    fun `should add the backup function afterwards when the role has one`() {
        // given
        val profile = userProfile().id(userId).build()
        givenRoles(memberRoleSummary(branchId).externalId("member").backupExternalId("backup").build())
        given(ledenApi.postLid(eqValue(false), anyValue(), isNull())).willReturn(lid().id("new-ext").build())

        // when
        testee.execute(profile, "r1")

        // then
        then(createExternalFunctions).should().execute("new-ext", "backup")
    }
}
