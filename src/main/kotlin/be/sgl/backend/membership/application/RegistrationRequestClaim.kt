package be.sgl.backend.membership.application

import be.sgl.backend.membership.domain.repository.MembershipRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

@Component
class RegistrationRequestClaim(private val membershipRepository: MembershipRepository) {

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun claim(membershipId: Int): Boolean {
        return membershipRepository.claimRegistrationRequest(membershipId) == 1
    }
}
