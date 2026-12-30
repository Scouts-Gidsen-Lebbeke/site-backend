package be.sgl.backend.organization.application

import be.sgl.backend.organization.RoleDTO
import be.sgl.backend.organization.RoleSummary
import be.sgl.backend.organization.domain.entity.BranchTestMother.branch
import be.sgl.backend.organization.domain.entity.Role
import be.sgl.backend.organization.domain.entity.RoleTestMother.adminRole
import be.sgl.backend.organization.domain.entity.RoleTestMother.memberRole
import be.sgl.backend.organization.domain.entity.RoleTestMother.staffRole
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.shared.exception.BranchNotFoundException
import be.sgl.backend.shared.exception.RoleNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.util.anyValue
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class RoleApiImplTest {

    @Mock
    lateinit var roleRepository: RoleRepository
    @Mock
    lateinit var branchRepository: BranchRepository
    @InjectMocks
    lateinit var testee: RoleApiImpl

    private val branch = branch().id(3).build()

    @Test
    fun `should map role fields when finding roles by id`() {
        // given
        val role = staffRole(branch).id(2).name("Leiding").externalId("ext").backupExternalId("backup").build()
        val ids = listOf(role.id!!)
        given(roleRepository.findAllById(ids)).willReturn(listOf(role))

        // when
        val result = testee.findRoles(ids)

        // then
        assertThat(result).containsExactly(
            RoleSummary(role.id!!, role.name, role.level, null, branch.id, role.externalId, role.backupExternalId)
        )
    }

    @Test
    fun `should return all staff roles when a branch has several`() {
        // given
        val staffLevelRole = staffRole(branch).id(2).build()
        val guestLevelRole = staffRole(branch).id(5).level(RoleLevel.GUEST).build()
        given(roleRepository.findByStaffBranchId(branch.id!!)).willReturn(listOf(staffLevelRole, guestLevelRole))

        // when
        val result = testee.findStaffRoles(branch.id!!)

        // then
        assertThat(result).extracting<Int> { it.id }.containsExactly(staffLevelRole.id, guestLevelRole.id)
    }

    @Test
    fun `should return member role of branch`() {
        // given
        val role = memberRole(branch).id(8).name("Leden").build()
        given(branchRepository.findById(branch.id!!)).willReturn(Optional.of(branch))
        given(roleRepository.getRoleToSyncByBranch(branch)).willReturn(role)

        // when
        val result = testee.findMemberRole(branch.id!!)

        // then
        assertThat(result).isEqualTo(
            RoleSummary(8, "Leden", role.level, branch.id, null, role.externalId, role.backupExternalId)
        )
    }

    @Test
    fun `should return null when branch has no member role`() {
        // given
        given(branchRepository.findById(branch.id!!)).willReturn(Optional.of(branch))
        given(roleRepository.getRoleToSyncByBranch(branch)).willReturn(null)

        // when
        val result = testee.findMemberRole(branch.id!!)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should return only member roles when member roles are requested`() {
        // given
        val member = memberRole(branch).id(8).build()
        val staff = staffRole(branch).id(9).build()
        val admin = adminRole().id(10).build()
        given(roleRepository.findAll()).willReturn(listOf(member, staff, admin))

        // when
        val result = testee.findMemberRoles()

        // then
        assertThat(result).extracting<Int> { it.id }.containsExactly(member.id)
    }

    @Test
    fun `should create admin role when no role exists`() {
        // given
        given(roleRepository.count()).willReturn(0L)
        given(roleRepository.save(anyValue<Role>())).willAnswer { (it.arguments[0] as Role).apply { id = 4 } }

        // when
        val result = testee.ensureAdminRole("vga", "avga")

        // then
        assertThat(result).isEqualTo(RoleSummary(4, "Admin", RoleLevel.ADMIN, null, null, "vga", "avga"))
    }

    @Test
    fun `should return existing admin role when roles exist`() {
        // given
        given(roleRepository.count()).willReturn(2L)
        given(roleRepository.findByLevel(RoleLevel.ADMIN)).willReturn(mutableListOf(adminRole().id(10).build()))

        // when
        val result = testee.ensureAdminRole("vga", "avga")

        // then
        assertThat(result?.id).isEqualTo(10)
        then(roleRepository).should(org.mockito.Mockito.never()).save(anyValue<Role>())
    }

    @Test
    fun `should return null when roles exist but none is admin`() {
        // given
        given(roleRepository.count()).willReturn(2L)
        given(roleRepository.findByLevel(RoleLevel.ADMIN)).willReturn(mutableListOf())

        // when
        val result = testee.ensureAdminRole(null, null)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should find role by external id`() {
        // given
        val role = staffRole(branch).id(6).externalId("ext").build()
        given(roleRepository.getRoleByExternalIdEquals("ext")).willReturn(role)

        // when
        val result = testee.findByExternalId("ext")

        // then
        assertThat(result?.id).isEqualTo(6)
    }

    @Test
    fun `should return null when external id is unknown`() {
        // given
        given(roleRepository.getRoleByExternalIdEquals("unknown")).willReturn(null)

        // when
        val result = testee.findByExternalId("unknown")

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should return admin role when one is configured`() {
        // given
        given(roleRepository.findByLevel(RoleLevel.ADMIN)).willReturn(mutableListOf(adminRole().id(10).build()))

        // when
        val result = testee.findAdminRole()

        // then
        assertThat(result.id).isEqualTo(10)
    }

    @Test
    fun `should throw when admin role is missing`() {
        // given
        given(roleRepository.findByLevel(RoleLevel.ADMIN)).willReturn(mutableListOf())

        // when / then
        assertThatThrownBy { testee.findAdminRole() }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("No admin role configured!")
    }

    @Test
    fun `should return role summary when role id is known`() {
        // given
        given(roleRepository.findById(2)).willReturn(Optional.of(staffRole(branch).id(2).build()))

        // when
        val result = testee.getRole(2)

        // then
        assertThat(result.id).isEqualTo(2)
    }

    @Test
    fun `should throw not found when role id is unknown`() {
        // given
        given(roleRepository.findById(99)).willReturn(Optional.empty())

        // when / then
        assertThatThrownBy { testee.getRole(99) }.isInstanceOf(RoleNotFoundException::class.java)
    }

    @Test
    fun `should return staff role to sync when branch is known`() {
        // given
        given(branchRepository.findById(branch.id!!)).willReturn(Optional.of(branch))
        given(roleRepository.getStaffRoleToSyncByBranch(branch)).willReturn(staffRole(branch).id(7).build())

        // when
        val result = testee.findStaffRoleToSync(branch.id!!)

        // then
        assertThat(result?.id).isEqualTo(7)
    }

    @Test
    fun `should return null when branch has no staff role to sync`() {
        // given
        given(branchRepository.findById(branch.id!!)).willReturn(Optional.of(branch))
        given(roleRepository.getStaffRoleToSyncByBranch(branch)).willReturn(null)

        // when
        val result = testee.findStaffRoleToSync(branch.id!!)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should throw when finding staff role to sync for unknown branch`() {
        // given
        given(branchRepository.findById(99)).willReturn(Optional.empty())

        // when / then
        assertThatThrownBy { testee.findStaffRoleToSync(99) }.isInstanceOf(BranchNotFoundException::class.java)
    }

    @Test
    fun `should map roles to dtos by id when finding role dtos`() {
        // given
        val role = staffRole(branch).id(2).build()
        given(roleRepository.findAllById(listOf(2))).willReturn(listOf(role))

        // when
        val result = testee.findRoleDtos(listOf(2))

        // then
        assertThat(result).containsOnly(org.assertj.core.api.Assertions.entry(2, RoleDTO.of(role)))
    }
}
