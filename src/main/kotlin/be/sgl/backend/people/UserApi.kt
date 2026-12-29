package be.sgl.backend.people

import java.time.LocalDate

interface UserApi {
    fun findIdByUsername(username: String): Int?
    fun findStaff(userIds: Collection<Int>, branchId: Int): List<StaffMember>
    fun findSummary(userId: Int): UserSummary?
    fun findSummaries(userIds: Collection<Int>): Map<Int, UserSummary>
    fun findUserDtos(userIds: Collection<Int>): Map<Int, UserDTO>
    fun findByNameAndBirthdate(name: String, firstName: String, birthdate: LocalDate): UserSummary?
    fun register(registration: NewUserRegistration): Int
    fun siblingIdsOf(userId: Int): List<Int>
    fun findMedicalStatus(userId: Int): MedicalStatus?
    fun acceptRegistration(userId: Int)
    fun deleteUnregistered(userId: Int)
}
