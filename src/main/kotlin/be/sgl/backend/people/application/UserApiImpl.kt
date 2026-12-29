package be.sgl.backend.people.application

import be.sgl.backend.people.ContactSummary
import be.sgl.backend.people.ExternalUserData
import be.sgl.backend.people.ExternalUserUpdate
import be.sgl.backend.people.MedicalStatus
import be.sgl.backend.people.NewUserRegistration
import be.sgl.backend.people.RegistrationAcceptor
import be.sgl.backend.people.StaffMember
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserDTO
import be.sgl.backend.people.UserDeleting
import be.sgl.backend.people.UserProfile
import be.sgl.backend.people.UserSummary
import be.sgl.backend.people.application.usecase.ApplyExternalUserData
import be.sgl.backend.people.application.usecase.CreateUserFromExternalData
import be.sgl.backend.people.domain.entity.StaffData
import be.sgl.backend.people.domain.entity.User
import be.sgl.backend.people.domain.repository.ContactRepository
import be.sgl.backend.people.domain.repository.MedicalRecordRepository
import be.sgl.backend.people.domain.repository.SiblingRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.config.CustomUserDetails
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import org.springframework.context.ApplicationEventPublisher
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
    private val contactRepository: ContactRepository,
    private val registrationAcceptor: RegistrationAcceptor,
    private val applyExternalUserData: ApplyExternalUserData,
    private val createUserFromExternalData: CreateUserFromExternalData,
    private val eventPublisher: ApplicationEventPublisher,
    @Lazy private val userLevelProvider: UserLevelProvider
) : UserApi {

    override fun findIdByUsername(username: String): Int? {
        return userRepository.findByUsername(username)?.id
    }

    override fun countUsers(): Long {
        return userRepository.count()
    }

    override fun findStaff(userIds: Collection<Int>, branchId: Int): List<StaffMember> {
        return userRepository.findAllById(userIds).mapNotNull { toStaffMember(it, branchId) }
    }

    @Transactional(readOnly = true)
    override fun findSummary(userId: Int): UserSummary? {
        return userRepository.findByIdOrNull(userId)?.let(::toSummary)
    }

    @Transactional(readOnly = true)
    override fun findSummaryByUsername(username: String): UserSummary? {
        return userRepository.findByUsername(username)?.let(::toSummary)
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

    @Transactional(readOnly = true)
    override fun findProfile(userId: Int): UserProfile? {
        return userRepository.findByIdOrNull(userId)?.let(::toProfile)
    }

    @Transactional(readOnly = true)
    override fun findProfileByUsername(username: String): UserProfile? {
        return userRepository.findByUsername(username)?.let(::toProfile)
    }

    @Transactional(readOnly = true)
    override fun findProfiles(userIds: Collection<Int>): Map<Int, UserProfile> {
        return userRepository.findAllById(userIds).map(::toProfile).associateBy(UserProfile::id)
    }

    @Transactional(readOnly = true)
    override fun findAllProfiles(): List<UserProfile> {
        return userRepository.findAll().map(::toProfile)
    }

    @Transactional(readOnly = true)
    override fun findIdByNameFirstNameAndEmail(name: String, firstName: String, email: String): Int? {
        return userRepository.findByNameAndFirstNameAndEmail(name, firstName, email)?.id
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

    @Transactional
    override fun createFromExternal(data: ExternalUserData): Int {
        return createUserFromExternalData.execute(data)
    }

    @Transactional
    override fun createFromLogin(userDetails: CustomUserDetails): Int {
        val user = User()
        user.name = userDetails.lastName
        user.firstName = userDetails.firstName
        user.email = userDetails.email
        user.username = userDetails.username
        user.birthdate = LocalDate.now()
        return userRepository.save(user).id!!
    }

    @Transactional
    override fun applyExternalData(userId: Int, update: ExternalUserUpdate) {
        applyExternalUserData.execute(userId, update)
    }

    @Transactional
    override fun linkExternalId(userId: Int, externalId: String) {
        val user = getUser(userId)
        user.externalId = externalId
        userRepository.save(user)
    }

    @Transactional
    override fun setMemberId(userId: Int, memberId: String) {
        val user = getUser(userId)
        user.memberId = memberId
        userRepository.save(user)
    }

    @Transactional(readOnly = true)
    override fun siblingIdsOf(userId: Int): List<Int> {
        val user = userRepository.findByIdOrNull(userId) ?: return emptyList()
        return siblingRepository.getByUser(user).map { it.sibling.id!! }
    }

    @Transactional(readOnly = true)
    override fun findContactsWithNis(userId: Int): List<ContactSummary> {
        val user = userRepository.findByIdOrNull(userId) ?: return emptyList()
        return contactRepository.findContactsByUserAndNisNotNull(user).map { ContactSummary(it.name, it.firstName, it.nis) }
    }

    @Transactional(readOnly = true)
    override fun findMedicalStatus(userId: Int): MedicalStatus? {
        val user = userRepository.findByIdOrNull(userId) ?: return null
        val record = medicalRecordRepository.findMedicalRecordByUser(user) ?: return null
        return MedicalStatus(record.lastModifiedDate, record.isUpToDate)
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    override fun acceptRegistration(userId: Int) {
        registrationAcceptor.accept(findProfile(userId)!!)
    }

    @Transactional
    override fun deleteUnregistered(userId: Int) {
        val user = userRepository.getReferenceById(userId)
        check(user.username == null) { "User $userId has a username and cannot be deleted" }
        eventPublisher.publishEvent(UserDeleting(userId))
        userRepository.delete(user)
    }

    private fun getUser(userId: Int): User {
        return userRepository.findByIdOrNull(userId) ?: throw UserNotFoundException(userId.toString())
    }

    private fun toProfile(user: User): UserProfile {
        return UserProfile(
            user.id!!, user.username, user.externalId, user.memberId, user.name, user.firstName, user.email,
            user.birthdate, user.sex, user.mobile, user.accountNo, user.nis, user.hasHandicap, user.hasReduction,
            user.addresses.map { it.toExternalAddress() }
        )
    }

    private fun toSummary(user: User): UserSummary {
        return UserSummary(
            user.id!!, user.username, user.name, user.firstName, user.email, user.birthdate, user.sex,
            user.ageDeviation, user.hasReduction, user.hasHandicap, user.nis, user.getHomeAddress(), user.customerId
        )
    }

    private fun toStaffMember(user: User, branchId: Int): StaffMember? {
        val staffData: StaffData? = user.staffData
        if (staffData == null) return null
        return StaffMember(user.name, user.firstName, user.image, staffData.nicknames[branchId], staffData.totem)
    }
}
