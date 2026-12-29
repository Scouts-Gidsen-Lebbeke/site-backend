package be.sgl.backend.people.web

import be.sgl.backend.access.domain.entity.UserRoleTestMother.userRole
import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.organization.domain.entity.BranchTestMother.branch
import be.sgl.backend.organization.domain.entity.RoleTestMother.staffRole
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.config.CustomUserDetailsTestMother.userDetails
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.util.IntegrationTest
import be.sgl.backend.shared.util.PersistedUsers
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@IntegrationTest
class UserControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var roleRepository: RoleRepository
    @Autowired
    private lateinit var userRoleRepository: UserRoleRepository
    @Autowired
    private lateinit var branchRepository: BranchRepository

    private val users by lazy { PersistedUsers(userRepository, roleRepository, userRoleRepository) }

    @AfterEach
    fun cleanUp() {
        users.deleteAll()
        branchRepository.deleteAll()
    }

    @Test
    fun `should return the role level when a staff user fetches their profile`() {
        // given
        val staffId = userRepository.save(user().id(null).username(STAFF).build()).id!!
        val branch = branchRepository.save(branch().id(null).build())
        val staffRoleId = roleRepository.save(staffRole(branch).id(null).build()).id!!
        userRoleRepository.save(userRole().userId(staffId).roleId(staffRoleId).build())

        // when
        val result = mockMvc.perform(get("/users/profile").with(authenticatedAs(STAFF)))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.username").value(STAFF))
            .andExpect(jsonPath("$.level").value(RoleLevel.STAFF.name))
    }

    @Test
    fun `should return guest level when a user without roles fetches their profile`() {
        // given
        users.withoutRoles(MEMBER)

        // when
        val result = mockMvc.perform(get("/users/profile").with(authenticatedAs(MEMBER)))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.level").value(RoleLevel.GUEST.name))
    }

    private fun authenticatedAs(username: String) = userDetails().username(username).build().let {
        authentication(UsernamePasswordAuthenticationToken(it, null, it.authorities))
    }

    companion object {
        private const val STAFF = "staff"
        private const val MEMBER = "member"
    }
}
