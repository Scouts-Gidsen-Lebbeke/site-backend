package be.sgl.backend.people.domain.repository

import be.sgl.backend.people.domain.entity.SiblingRelation
import be.sgl.backend.people.domain.entity.User
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface SiblingRepository : JpaRepository<SiblingRelation, Int> {
    fun getByUser(user: User): List<SiblingRelation>
}