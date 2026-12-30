package be.sgl.backend.organization.web

import be.sgl.backend.access.domain.entity.UserRoleTestMother.userRole
import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.organization.domain.entity.BranchTestMother.branch
import be.sgl.backend.organization.domain.entity.Role
import be.sgl.backend.organization.domain.entity.RoleTestMother.staffRole
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.util.IntegrationTest
import be.sgl.backend.shared.util.PersistedUsers
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@IntegrationTest
class RoleControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var roleRepository: RoleRepository
    @Autowired
    private lateinit var branchRepository: BranchRepository
    @Autowired
    private lateinit var userRoleRepository: UserRoleRepository
    @Autowired
    private lateinit var userRepository: UserRepository

    private val users by lazy { PersistedUsers(userRepository, roleRepository, userRoleRepository) }

    @AfterEach
    fun cleanUp() {
        users.deleteAll()
        branchRepository.deleteAll()
    }

    private fun persistedStaffRole(): Role {
        val branch = branchRepository.save(branch().id(null).build())
        return roleRepository.save(staffRole(branch).id(null).build())
    }

    @Test
    fun `should delete role and its user roles when an admin deletes an assigned role`() {
        // given
        users.admin(ADMIN)
        val role = persistedStaffRole()
        val staff = userRepository.save(user().id(null).username(STAFF).build())
        userRoleRepository.save(userRole().userId(staff.id!!).roleId(role.id!!).build())

        // when
        val result = mockMvc.perform(delete("/roles/${role.id}").with(jwt().jwt { it.subject(ADMIN) }))

        // then
        result.andExpect(status().isOk)
        assertThat(userRoleRepository.findByRoleId(role.id!!)).isEmpty()
        assertThat(roleRepository.existsById(role.id!!)).isFalse()
    }

    @Test
    fun `should return 403 when a non-admin deletes a role`() {
        // given
        users.withoutRoles(MEMBER)
        val role = persistedStaffRole()

        // when
        val result = mockMvc.perform(delete("/roles/${role.id}").with(jwt().jwt { it.subject(MEMBER) }))

        // then
        result.andExpect(status().isForbidden)
        assertThat(roleRepository.existsById(role.id!!)).isTrue()
    }

    @Test
    fun `should return branch with id name and image when an admin lists roles`() {
        // given
        users.admin(ADMIN)
        val role = persistedStaffRole()
        val branch = role.staffBranch!!

        // when
        val result = mockMvc.perform(get("/roles").with(jwt().jwt { it.subject(ADMIN) }))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$[?(@.id == ${role.id})].staffBranch.id").value(branch.id))
            .andExpect(jsonPath("$[?(@.id == ${role.id})].staffBranch.name").value(branch.name))
            .andExpect(jsonPath("$[?(@.id == ${role.id})].staffBranch.image").value(branch.image))
    }

    companion object {
        private const val ADMIN = "admin"
        private const val MEMBER = "member"
        private const val STAFF = "staff"
    }
}
