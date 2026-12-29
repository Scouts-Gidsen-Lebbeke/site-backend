package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.entity.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserDTO
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.shared.exception.BranchNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class ActivityDtoAssemblerTest {

    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var branchApi: BranchApi
    @InjectMocks
    lateinit var testee: ActivityDtoAssembler

    @Test
    fun `should fill the branch of every restriction when mapping an activity`() {
        // given
        val restriction = activityRestriction().id(7).branchId(3).build()
        val activity = activity().restrictions(restriction).build()
        val branch = BranchSummary(3, "Welpen", "welpen.png")
        given(branchApi.findSummaries(listOf(3))).willReturn(mapOf(branch.id to branch))

        // when
        val result = testee.toDto(activity)

        // then
        assertThat(result.restrictions).singleElement().satisfies({ assertThat(it.branch).isEqualTo(branch) })
    }

    @Test
    fun `should fail when the branch of a registration restriction is unknown`() {
        // given
        val registration = activityRegistration().build()
        val userDto = UserDTO.of(user().id(registration.userId).build(), RoleLevel.MEMBER)
        given(userApi.findUserDtos(listOf(registration.userId))).willReturn(mapOf(registration.userId to userDto))
        given(branchApi.findSummaries(listOf(registration.restriction.branchId))).willReturn(emptyMap())

        // when / then
        assertThatThrownBy { testee.toDtos(listOf(registration)) }
            .isInstanceOf(BranchNotFoundException::class.java)
    }
}
