package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.people.UserDeleting
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

@Component
class DeleteAssignmentsOnUserDeleting(private val userRoleRepository: UserRoleRepository) {

    @EventListener
    fun on(event: UserDeleting) {
        userRoleRepository.deleteByUserId(event.userId)
    }
}
