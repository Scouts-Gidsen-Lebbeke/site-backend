package be.sgl.backend.people.application

import be.sgl.backend.people.RegistrationAcceptor
import be.sgl.backend.people.UserProfile
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.util.ForInternalOrganization
import mu.KotlinLogging
import org.springframework.stereotype.Service

@Service
@ForInternalOrganization
class InternalRegistrationAcceptor(private val userRepository: UserRepository) : RegistrationAcceptor {

    private val logger = KotlinLogging.logger {}

    override fun accept(profile: UserProfile) {
        logger.debug { "Accepting registration for user ${profile.id}..." }
        check(profile.username == null) { "Registration acceptance should not be performed on already known users!" }
        // TODO: This is completely wrong. This should trigger an account creation request in the auth provider instead
        val username = "${profile.name}.${profile.firstName}"
        userRepository.updateUsername(profile.id, username)
        logger.debug { "Internal registration finished: username $username created for user ${profile.id}!" }
    }
}
