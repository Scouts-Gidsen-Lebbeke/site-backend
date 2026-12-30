package be.sgl.backend.activity.application.usecase

import be.sgl.backend.membership.MembershipApi
import be.sgl.backend.membership.MembershipSummary
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.Sex
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDate

@ExtendWith(MockitoExtension::class)
class GetCurrentValidBranchesForUserTest {

    @Mock
    lateinit var membershipApi: MembershipApi
    @Mock
    lateinit var branchApi: BranchApi
    @InjectMocks
    lateinit var testee: GetCurrentValidBranchesForUser

    private val age = 30
    private val user = userSummary().sex(Sex.MALE).birthdate(LocalDate.now().minusYears(age.toLong())).build()

    @Test
    fun `should return the branch of the active membership and matching passive branches`() {
        // given
        val branchId = 1
        val passiveBranchId = 2
        given(membershipApi.findCurrentMembership(user.id)).willReturn(MembershipSummary(3, user.id, branchId, 1))
        given(branchApi.findMatchingPassiveBranchIds(Sex.MALE, age)).willReturn(listOf(passiveBranchId))

        // when
        val branches = testee.execute(user)

        // then
        assertThat(branches).containsExactly(branchId, passiveBranchId)
    }

    @Test
    fun `should return no branches when the user has no membership and no passive branch matches`() {
        // given
        given(membershipApi.findCurrentMembership(user.id)).willReturn(null)
        given(branchApi.findMatchingPassiveBranchIds(Sex.MALE, age)).willReturn(emptyList())

        // when
        val branches = testee.execute(user)

        // then
        assertThat(branches).isEmpty()
    }

    @Test
    fun `should return only matching passive branches when the user has no membership`() {
        // given
        val passiveBranchId = 2
        given(membershipApi.findCurrentMembership(user.id)).willReturn(null)
        given(branchApi.findMatchingPassiveBranchIds(Sex.MALE, age)).willReturn(listOf(passiveBranchId))

        // when
        val branches = testee.execute(user)

        // then
        assertThat(branches).containsExactly(passiveBranchId)
    }

    @Test
    fun `should add the age deviation to the age of the user when matching passive branches`() {
        // given
        val minimumAge = 8
        val passiveBranchId = 2
        val deviatingUser = userSummary().sex(Sex.MALE).birthdate(LocalDate.now().minusYears(minimumAge - 1L)).ageDeviation(1).build()
        given(membershipApi.findCurrentMembership(deviatingUser.id)).willReturn(null)
        given(branchApi.findMatchingPassiveBranchIds(Sex.MALE, minimumAge)).willReturn(listOf(passiveBranchId))

        // when
        val branches = testee.execute(deviatingUser)

        // then
        assertThat(branches).containsExactly(passiveBranchId)
    }
}
