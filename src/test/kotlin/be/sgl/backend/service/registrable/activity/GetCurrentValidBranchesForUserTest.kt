package be.sgl.backend.service.registrable.activity

import be.sgl.backend.membership.MembershipApi
import be.sgl.backend.membership.MembershipSummary
import be.sgl.backend.organization.domain.BranchTestMother.branch
import be.sgl.backend.shared.Sex
import be.sgl.backend.people.domain.UserTestMother.user
import be.sgl.backend.organization.domain.BranchRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDate
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class GetCurrentValidBranchesForUserTest {

    @Mock
    lateinit var membershipApi: MembershipApi
    @Mock
    lateinit var branchRepository: BranchRepository
    @InjectMocks
    lateinit var testee: GetCurrentValidBranchesForUser

    private val user = user().sex(Sex.MALE).birthdate(LocalDate.now().minusYears(30)).build()

    @Test
    fun `should return the branch of the active membership and matching passive branches`() {
        // given
        val branch = branch().id(1).build()
        val passiveBranch = branch().id(2).passive().sex(Sex.MALE).minimumAge(18).build()
        given(membershipApi.findCurrentMembership(user.id!!)).willReturn(MembershipSummary(3, user.id!!, branch.id!!, 1))
        given(branchRepository.findById(branch.id!!)).willReturn(Optional.of(branch))
        given(branchRepository.getPassiveBranches()).willReturn(listOf(passiveBranch))

        // when
        val branches = testee.execute(user)

        // then
        assertThat(branches).containsExactly(branch, passiveBranch)
    }

    @Test
    fun `should return no branches when the user has no membership and no passive branch matches`() {
        // given
        val tooOldBranch = branch().id(2).passive().sex(Sex.MALE).minimumAge(40).build()
        given(membershipApi.findCurrentMembership(user.id!!)).willReturn(null)
        given(branchRepository.getPassiveBranches()).willReturn(listOf(tooOldBranch))

        // when
        val branches = testee.execute(user)

        // then
        assertThat(branches).isEmpty()
    }

    @Test
    fun `should return only matching passive branches when the user has no membership`() {
        // given
        val passiveBranch = branch().id(2).passive().sex(Sex.MALE).minimumAge(18).build()
        val otherSexBranch = branch().id(3).passive().sex(Sex.FEMALE).build()
        given(membershipApi.findCurrentMembership(user.id!!)).willReturn(null)
        given(branchRepository.getPassiveBranches()).willReturn(listOf(passiveBranch, otherSexBranch))

        // when
        val branches = testee.execute(user)

        // then
        assertThat(branches).containsExactly(passiveBranch)
    }

    @Test
    fun `should add the age deviation to the age of the user when matching passive branches`() {
        // given
        val minimumAge = 8
        val deviatingUser = user().sex(Sex.MALE).birthdate(LocalDate.now().minusYears(minimumAge - 1L)).ageDeviation(1).build()
        val passiveBranch = branch().id(2).passive().sex(Sex.MALE).minimumAge(minimumAge).build()
        given(membershipApi.findCurrentMembership(deviatingUser.id!!)).willReturn(null)
        given(branchRepository.getPassiveBranches()).willReturn(listOf(passiveBranch))

        // when
        val branches = testee.execute(deviatingUser)

        // then
        assertThat(branches).containsExactly(passiveBranch)
    }

    @Test
    fun `should skip the membership branch when it no longer exists`() {
        // given
        val missingBranchId = 9
        given(membershipApi.findCurrentMembership(user.id!!)).willReturn(MembershipSummary(3, user.id!!, missingBranchId, 1))
        given(branchRepository.findById(missingBranchId)).willReturn(Optional.empty())
        given(branchRepository.getPassiveBranches()).willReturn(emptyList())

        // when
        val branches = testee.execute(user)

        // then
        assertThat(branches).isEmpty()
    }
}
