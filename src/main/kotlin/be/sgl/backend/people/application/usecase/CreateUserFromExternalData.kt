package be.sgl.backend.people.application.usecase

import be.sgl.backend.people.ExternalUserData
import be.sgl.backend.people.application.updateFrom
import be.sgl.backend.people.domain.entity.Contact
import be.sgl.backend.people.domain.entity.User
import be.sgl.backend.people.domain.repository.ContactRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.address.Address
import be.sgl.backend.shared.util.Usecase

@Usecase
class CreateUserFromExternalData(
    private val userRepository: UserRepository,
    private val contactRepository: ContactRepository
) {

    fun execute(data: ExternalUserData): Int {
        val newUser = User().apply {
            externalId = data.externalId
            username = data.username
            name = data.name
            firstName = data.firstName
            email = data.email
            sex = data.sex
            birthdate = data.birthdate
            mobile = data.mobile
            accountNo = data.accountNo
            hasHandicap = data.hasHandicap
            hasReduction = data.hasReduction
            memberId = data.memberId
            addresses.addAll(data.addresses.map { Address().updateFrom(it) })
        }
        val user = userRepository.save(newUser)
        data.contacts.map { Contact().updateFrom(it, user) }.forEach(contactRepository::save)
        return user.id!!
    }
}
