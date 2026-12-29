package be.sgl.backend.people

import be.sgl.backend.shared.config.CustomUserDetails
import java.time.LocalDate

interface UserApi {
    fun findIdByUsername(username: String): Int?
    fun countUsers(): Long
    fun findStaff(userIds: Collection<Int>, branchId: Int): List<StaffMember>
    fun findSummary(userId: Int): UserSummary?
    fun findSummaryByUsername(username: String): UserSummary?
    fun findSummaries(userIds: Collection<Int>): Map<Int, UserSummary>
    fun findUserDtos(userIds: Collection<Int>): Map<Int, UserDTO>
    fun findByNameAndBirthdate(name: String, firstName: String, birthdate: LocalDate): UserSummary?
    fun findProfile(userId: Int): UserProfile?
    fun findProfileByUsername(username: String): UserProfile?
    fun findProfiles(userIds: Collection<Int>): Map<Int, UserProfile>
    fun findAllProfiles(): List<UserProfile>
    fun findIdByNameFirstNameAndEmail(name: String, firstName: String, email: String): Int?
    fun register(registration: NewUserRegistration): Int
    fun createFromExternal(data: ExternalUserData): Int
    fun createFromLogin(userDetails: CustomUserDetails): Int
    fun applyExternalData(userId: Int, update: ExternalUserUpdate)
    fun linkExternalId(userId: Int, externalId: String)
    fun setMemberId(userId: Int, memberId: String)
    fun siblingIdsOf(userId: Int): List<Int>
    fun findContactsWithNis(userId: Int): List<ContactSummary>
    fun findMedicalStatus(userId: Int): MedicalStatus?
    fun acceptRegistration(userId: Int)
    fun deleteUnregistered(userId: Int)
}
