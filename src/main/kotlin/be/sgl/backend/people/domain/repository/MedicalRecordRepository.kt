package be.sgl.backend.people.domain.repository

import be.sgl.backend.people.domain.entity.MedicalRecord
import be.sgl.backend.people.domain.entity.User
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface MedicalRecordRepository : JpaRepository<MedicalRecord, Int> {
    fun findMedicalRecordByUser(user: User): MedicalRecord?
}