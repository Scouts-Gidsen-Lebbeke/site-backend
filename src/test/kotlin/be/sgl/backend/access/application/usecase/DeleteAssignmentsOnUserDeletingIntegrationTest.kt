package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.domain.entity.UserRole
import be.sgl.backend.access.domain.entity.UserRoleTestMother.userRole
import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.organization.domain.entity.RoleTestMother.adminRole
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.util.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

@IntegrationTest
class DeleteAssignmentsOnUserDeletingIntegrationTest {

    @Autowired
    private lateinit var userApi: UserApi
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var roleRepository: RoleRepository
    @Autowired
    private lateinit var userRoleRepository: UserRoleRepository

    private val cleanUps = mutableListOf<() -> Unit>()

    @AfterEach
    fun cleanUp() {
        cleanUps.reversed().forEach { it() }
        cleanUps.clear()
    }

    private fun persistedRoleId() = roleRepository.save(adminRole().id(null).build()).id!!
        .also { cleanUps += { roleRepository.deleteById(it) } }

    private fun persistedUserId() = userRepository.save(user().id(null).build()).id!!
        .also { cleanUps += { userRepository.deleteById(it) } }

    private fun assign(userId: Int, roleId: Int) {
        userRoleRepository.save(userRole().userId(userId).roleId(roleId).build())
        cleanUps += { userRoleRepository.deleteById(UserRole.Key(userId, roleId)) }
    }

    @Test
    fun `should delete only the user and their roles when an unregistered user has a role`() {
        // given
        val roleId = persistedRoleId()
        val userId = persistedUserId()
        val otherUserId = persistedUserId()
        assign(userId, roleId)
        assign(otherUserId, roleId)

        // when
        userApi.deleteUnregistered(userId)

        // then
        assertThat(userRepository.existsById(userId)).isFalse()
        assertThat(userRoleRepository.findByRoleId(roleId)).extracting<Int> { it.userId }.containsExactly(otherUserId)
    }
}
