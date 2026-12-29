package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.people.UserDeleting
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class DeleteAssignmentsOnUserDeletingTest {

    @Mock
    lateinit var userRoleRepository: UserRoleRepository
    @InjectMocks
    lateinit var testee: DeleteAssignmentsOnUserDeleting

    private val userId = 3

    @Test
    fun `should delete the assignments of the user when a user is being deleted`() {
        // given
        val event = UserDeleting(userId)

        // when
        testee.on(event)

        // then
        then(userRoleRepository).should().deleteByUserId(userId)
    }
}
