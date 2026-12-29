package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.config.CustomUserDetailsTestMother.userDetails
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import be.sgl.backend.shared.util.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

@IntegrationTest
class CheckForInitialRunInternalIntegrationTest {

    @Autowired
    private lateinit var testee: CheckForInitialRunInternal
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var roleRepository: RoleRepository
    @Autowired
    private lateinit var userLevelProvider: UserLevelProvider
    @Autowired
    private lateinit var userRoleRepository: UserRoleRepository

    @AfterEach
    fun cleanUp() {
        userRoleRepository.deleteAll()
        userRepository.deleteAll()
        roleRepository.deleteAll()
    }

    @Test
    fun `should return first user with admin level when no users exist`() {
        // given
        testee.checkInitialRun()

        // when
        val result = testee.execute(userDetails().username("first").build())

        // then
        assertThat(userRepository.findByUsername("first")?.id).isEqualTo(result)
        assertThat(userLevelProvider.levelOf("first")).isEqualTo(RoleLevel.ADMIN)
    }
}
