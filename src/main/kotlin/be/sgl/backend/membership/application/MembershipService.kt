package be.sgl.backend.membership.application

import be.sgl.backend.membership.application.usecase.CreateCertificateForMembership
import be.sgl.backend.membership.application.usecase.ValidateAndCreateMembership
import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.membership.domain.repository.MembershipPeriodRepository
import be.sgl.backend.membership.domain.repository.MembershipRepository
import be.sgl.backend.membership.web.dto.MembershipDTO
import be.sgl.backend.membership.web.dto.UserRegistrationDTO
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.PaymentApi
import be.sgl.backend.payment.PaymentConfirmationDTO
import be.sgl.backend.people.NewUserRegistration
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummary
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.exception.BranchNotFoundException
import be.sgl.backend.shared.exception.MembershipNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import jakarta.transaction.Transactional
import mu.KotlinLogging
import org.springframework.stereotype.Service

@Service
@Transactional
class MembershipService(
    private val membershipRepository: MembershipRepository,
    private val membershipPeriodRepository: MembershipPeriodRepository,
    private val branchApi: BranchApi,
    private val userApi: UserApi,
    private val alertLogger: AlertLogger,
    private val validateAndCreateMembership: ValidateAndCreateMembership,
    private val createCertificateForMembership: CreateCertificateForMembership,
    private val paymentApi: PaymentApi,
    private val userLevelProvider: UserLevelProvider
) {

    private val logger = KotlinLogging.logger {}

    fun getAllMembershipsForUser(username: String): List<MembershipDTO> {
        val userId = userApi.findIdByUsername(username) ?: throw UserNotFoundException(username)
        return toDtos(membershipRepository.getMembershipsByUserId(userId))
    }

    fun getCurrentMembershipForUser(username: String): MembershipDTO? {
        val userId = userApi.findIdByUsername(username) ?: throw UserNotFoundException(username)
        return membershipRepository.getCurrentByUserId(userId)?.let(::toDto)
    }

    fun getCurrentMembershipsForBranch(branchId: Int?): List<MembershipDTO> {
        if (branchId == null) {
            return toDtos(membershipRepository.getCurrent())
        }
        if (branchApi.findSummaries(listOf(branchId)).isEmpty()) {
            throw BranchNotFoundException()
        }
        return toDtos(membershipRepository.getCurrentByBranchId(branchId))
    }

    fun getConfirmation(confirmationToken: String): PaymentConfirmationDTO {
        val membership = membershipRepository.findByConfirmationToken(confirmationToken) ?: throw MembershipNotFoundException()
        return PaymentConfirmationDTO(membership.getDescription(), membership.price, membership.paid)
    }

    fun createMembershipForExistingUser(username: String): String {
        logger.debug { "New membership creation request for user $username..." }
        val user = userApi.findIdByUsername(username)?.let(userApi::findSummary) ?: throw UserNotFoundException(username)
        membershipRepository.getCurrentByUserId(user.id)?.let {
            logger.error { "Active membership found for $username on creation request" }
            throw IllegalStateException("There is already an active membership for $username!")
        }
        return createMembershipForUser(user)
    }

    fun createMembershipForNewUser(registration: UserRegistrationDTO): String {
        logger.debug { "New membership creation request for new user..." }
        userApi.findByNameAndBirthdate(registration.name!!, registration.firstName!!, registration.birthdate!!)?.let {
            it.username?.let {
                logger.error { "User creation request for already existing user $it" }
                throw IllegalStateException("This user already exists, contact the organization to retrieve the login!")
            }
            val membershipInProgress = membershipRepository.getCurrentPossiblyUnpaidByUserId(it.id)
            if (membershipInProgress == null) {
                alertLogger.alert(AlertCode.NEW_USER_EXISTS_NO_MEMBERSHIP) {
                    "User ${it.id} isn't linked to any membership!"
                }
                throw IllegalStateException("This user already exists as an old unlinked account, " +
                        "contact the organization for help with creating the account!")
            }
            if (membershipInProgress.paid) {
                alertLogger.alert(AlertCode.NEW_USER_EXISTS_PAID_MEMBERSHIP) {
                    "User ${it.id} has active membership #${membershipInProgress.id} but no username!"
                }
                throw IllegalStateException("This user already exists but was not yet linked to an account, " +
                        "check the e-mail you received upon registration to create an account!")
            }
            logger.debug { "Previous registration exists but was unpaid, returning old checkout url" }
            return paymentApi.checkoutUrlOf(Membership.PAYMENT_OWNER, membershipInProgress.id!!)
        }
        val newUserId = userApi.register(NewUserRegistration(
            registration.name!!,
            registration.firstName!!,
            registration.email!!,
            registration.birthdate!!,
            registration.mobile!!,
            registration.sex!!,
            registration.hasReduction,
            registration.address!!
        ))
        val newUser = checkNotNull(userApi.findSummary(newUserId)) { "Registered user #$newUserId not found!" }
        return createMembershipForUser(newUser)
    }

    private fun createMembershipForUser(user: UserSummary): String {
        val currentPeriod = membershipPeriodRepository.getActivePeriod()
        val membership = membershipRepository.save(validateAndCreateMembership.execute(currentPeriod, user))
        logger.info { "Created membership #${membership.id}" }
        val checkoutUrl = paymentApi.startCheckout(CheckoutRequest(Membership.PAYMENT_OWNER, membership.id!!, membership.price,
            membership.getDescription(), Customer(user.fullName, user.email, user.customerId), "memberships", currentPeriod.id, membership.confirmationToken))
        logger.info { "Redirecting user to payment url $checkoutUrl" }
        return checkoutUrl
    }

    fun getCertificateForMembership(id: Int, username: String): ByteArray {
        val membership = getMembershipForOwnerOrStaff(id, username)
        return createCertificateForMembership.execute(membership)
    }

    private fun getMembershipForOwnerOrStaff(id: Int, username: String): Membership {
        val membership = membershipRepository.findById(id).orElseThrow { MembershipNotFoundException() }
        if (membership.userId != userApi.findIdByUsername(username) && !isStaff(username)) {
            logger.warn { "$username tried to access membership #$id of another user!" }
            throw MembershipNotFoundException()
        }
        return membership
    }

    private fun isStaff(username: String): Boolean {
        return (userLevelProvider.levelOf(username) ?: RoleLevel.GUEST) >= RoleLevel.STAFF
    }

    private fun toDto(membership: Membership): MembershipDTO {
        return toDtos(listOf(membership)).single()
    }

    private fun toDtos(memberships: List<Membership>): List<MembershipDTO> {
        if (memberships.isEmpty()) return emptyList()
        val users = userApi.findUserDtos(memberships.map { it.userId }.toSet())
        val branches = branchApi.findSummaries(memberships.map { it.branchId }.toSet())
        return memberships.map { MembershipDTO.of(it, users.getValue(it.userId), branches.getValue(it.branchId)) }
    }
}
