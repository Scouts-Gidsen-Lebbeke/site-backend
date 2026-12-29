package be.sgl.backend.people.application.usecase

import be.sgl.backend.people.ExternalUserUpdate
import be.sgl.backend.people.application.updateFrom
import be.sgl.backend.people.domain.entity.Contact
import be.sgl.backend.people.domain.entity.User
import be.sgl.backend.people.domain.repository.ContactRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.address.Address
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.util.Usecase
import org.springframework.data.repository.findByIdOrNull

@Usecase
class ApplyExternalUserData(
    private val userRepository: UserRepository,
    private val contactRepository: ContactRepository
) {

    fun execute(userId: Int, update: ExternalUserUpdate) {
        val user = userRepository.findByIdOrNull(userId) ?: throw UserNotFoundException(userId.toString())
        user.mobile = update.mobile
        user.accountNo = update.accountNo
        user.username?.let { user.memberId = update.memberId }
        update.addresses.forEach { external ->
            val address = user.addresses.firstOrNull { it.externalId == external.externalId }
                ?: Address().also(user.addresses::add)
            address.updateFrom(external)
        }
        userRepository.save(user)
        applyContacts(user, update)
    }

    private fun applyContacts(user: User, update: ExternalUserUpdate) {
        val unmatchedContacts = contactRepository.findContactsByUser(user).toMutableList()
        update.contacts.map { data ->
            val contact = unmatchedContacts.firstOrNull { it.externalId != null && it.externalId == data.externalId }
                ?: unmatchedContacts.firstOrNull { it.externalId == null && it.firstName == data.firstName && it.name == data.name }
                ?: Contact()
            unmatchedContacts.remove(contact)
            contact.updateFrom(data, user)
        }.forEach(contactRepository::save)
        contactRepository.deleteAll(unmatchedContacts.filter { it.externalId != null })
    }
}
