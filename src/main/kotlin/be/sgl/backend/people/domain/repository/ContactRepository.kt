package be.sgl.backend.people.domain.repository

import be.sgl.backend.people.domain.entity.Contact
import be.sgl.backend.people.domain.entity.User
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface ContactRepository : JpaRepository<Contact, Int> {
    fun findContactsByUser(user: User): List<Contact>
    fun findContactsByUserAndNisNotNull(user: User): List<Contact>
}