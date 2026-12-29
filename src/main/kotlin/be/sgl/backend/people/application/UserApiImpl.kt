package be.sgl.backend.people.application

import be.sgl.backend.people.MedicalStatus
import be.sgl.backend.people.NewUserRegistration
import be.sgl.backend.people.StaffMember
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserDTO
import be.sgl.backend.people.UserSummary
import be.sgl.backend.people.domain.MedicalRecordRepository
import be.sgl.backend.people.domain.SiblingRepository
import be.sgl.backend.people.domain.StaffData
import be.sgl.backend.people.domain.User
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import org.springframework.context.annotation.Lazy
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

@Component
class UserApiImpl(
    private val userRepository: UserRepository,
    private val siblingRepository: SiblingRepository,
    private val medicalRecordRepository: MedicalRecordRepository,
    private val userDataProvider: UserDataProvider,
    @Lazy private val userLevelProvider: UserLevelProvider
) : UserApi {

    override fun findIdByUsername(username: String): Int? {
        return userRepository.findByUsername(username)?.id
    }

    override fun findStaff(userIds: Collection<Int>, branchId: Int): List<StaffMember> {
        return userRepository.findAllById(userIds).mapNotNull { toStaffMember(it, branchId) }
    }

    @Transactional(readOnly = true)
    override fun findSummary(userId: Int): UserSummary? {
        return userRepository.findByIdOrNull(userId)?.let(::toSummary)
    }

    @Transactional(readOnly = true)
    override fun findSummaries(userIds: Collection<Int>): Map<Int, UserSummary> {
        return userRepository.findAllById(userIds).map(::toSummary).associateBy(UserSummary::id)
    }

    @Transactional(readOnly = true)
    override fun findUserDtos(userIds: Collection<Int>): Map<Int, UserDTO> {
        val users = userRepository.findAllById(userIds)
        val levels = userLevelProvider.levelsOf(users.map { it.id!! })
        return users.associate { it.id!! to UserDTO.of(it, levels[it.id] ?: RoleLevel.GUEST) }
    }

    @Transactional(readOnly = true)
    override fun findByNameAndBirthdate(name: String, firstName: String, birthdate: LocalDate): UserSummary? {
        return userRepository.findByNameAndFirstNameAndBirthdate(name, firstName, birthdate)?.let(::toSummary)
    }

    @Transactional
    override fun register(registration: NewUserRegistration): Int {
        val user = User()
        user.name = registration.name
        user.firstName = registration.firstName
        user.email = registration.email
        user.birthdate = registration.birthdate
        user.mobile = registration.mobile
        user.sex = registration.sex
        user.hasReduction = registration.hasReduction
        user.addresses.add(registration.address.toEntity())
        return userRepository.save(user).id!!
    }

    @Transactional(readOnly = true)
    override fun siblingIdsOf(userId: Int): List<Int> {
        val user = userRepository.findByIdOrNull(userId) ?: return emptyList()
        return siblingRepository.getByUser(user).map { it.sibling.id!! }
    }

    @Transactional(readOnly = true)
    override fun findMedicalStatus(userId: Int): MedicalStatus? {
        val user = userRepository.findByIdOrNull(userId) ?: return null
        val record = medicalRecordRepository.findMedicalRecordByUser(user) ?: return null
        return MedicalStatus(record.lastModifiedDate, record.isUpToDate)
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    override fun acceptRegistration(userId: Int) {
        userDataProvider.acceptRegistration(userRepository.getReferenceById(userId))
    }

    @Transactional
    override fun deleteUnregistered(userId: Int) {
        val user = userRepository.getReferenceById(userId)
        check(user.username == null) { "User $userId has a username and cannot be deleted" }
        userRepository.delete(user)
    }

    private fun toSummary(user: User): UserSummary {
        return UserSummary(
            user.id!!, user.username, user.name, user.firstName, user.email, user.birthdate, user.sex,
            user.ageDeviation, user.hasReduction, user.nis, user.getHomeAddress(), user.customerId
        )
    }

    private fun toStaffMember(user: User, branchId: Int): StaffMember? {
        val staffData: StaffData? = user.staffData
        if (staffData == null) return null
        return StaffMember(user.name, user.firstName, user.image, staffData.nicknames[branchId], staffData.totem)
    }
}
