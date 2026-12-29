package be.sgl.backend.service.membership

import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.dto.customerOf
import be.sgl.backend.dto.membership.MembershipDTO
import be.sgl.backend.dto.membership.UserRegistrationDTO
import be.sgl.backend.organization.domain.Branch
import be.sgl.backend.entity.membership.Membership
import be.sgl.backend.people.domain.User
import be.sgl.backend.organization.domain.BranchRepository
import be.sgl.backend.repository.membership.MembershipPeriodRepository
import be.sgl.backend.repository.membership.MembershipRepository
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.shared.exception.BranchNotFoundException
import be.sgl.backend.shared.exception.MembershipNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.PaymentApi
import jakarta.transaction.Transactional
import mu.KotlinLogging
import org.springframework.stereotype.Service

@Service
@Transactional
class MembershipService(
    private val membershipRepository: MembershipRepository,
    private val membershipPeriodRepository: MembershipPeriodRepository,
    private val branchRepository: BranchRepository,
    private val userRepository: UserRepository,
    private val alertLogger: AlertLogger,
    private val validateAndCreateMembership: ValidateAndCreateMembership,
    private val createCertificateForMembership: CreateCertificateForMembership,
    private val paymentApi: PaymentApi
) {

    private val logger = KotlinLogging.logger {}

    fun getAllMembershipsForUser(username: String): List<MembershipDTO> {
        val user = userRepository.findByUsername(username) ?: throw UserNotFoundException(username)
        return membershipRepository.getMembershipsByUser(user).map(MembershipDTO::of)
    }

    fun getCurrentMembershipForUser(username: String): MembershipDTO? {
        val user = userRepository.findByUsername(username) ?: throw UserNotFoundException(username)
        return membershipRepository.getCurrentByUser(user)?.run(MembershipDTO::of)
    }

    fun getCurrentMembershipsForBranch(branchId: Int?): List<MembershipDTO> {
        if (branchId == null) {
            return membershipRepository.getCurrent().map(MembershipDTO::of)
        }
        val branch = getBranchById(branchId)
        return membershipRepository.getCurrentByBranch(branch).map(MembershipDTO::of)
    }

    fun getMembershipDTOById(id: Int): MembershipDTO? {
        return membershipRepository.findById(id).map(MembershipDTO::of).orElse(null)
    }

    fun createMembershipForExistingUser(username: String): String {
        logger.debug { "New membership creation request for user $username..." }
        val user = userRepository.findByUsername(username) ?: throw UserNotFoundException(username)
        membershipRepository.getCurrentByUser(user)?.let {
            logger.error { "Active membership found for $username on creation request" }
            throw IllegalStateException("There is already an active membership for $username!")
        }
        return createMembershipForUser(user)
    }

    fun createMembershipForNewUser(registration: UserRegistrationDTO): String {
        logger.debug { "New membership creation request for new user..." }
        userRepository.findByNameAndFirstNameAndBirthdate(registration.name!!, registration.firstName!!, registration.birthdate!!)?.let {
            it.username?.let {
                logger.error { "User creation request for already existing user $it" }
                throw IllegalStateException("This user already exists, contact the organization to retrieve the login!")
            }
            val membershipInProgress = membershipRepository.getCurrentPossiblyUnpaidByUser(it)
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
        val newUser = User()
        registration.name?.let { newUser.name = it }
        registration.firstName?.let { newUser.firstName = it }
        registration.email?.let { newUser.email = it }
        registration.birthdate?.let { newUser.birthdate = it }
        registration.mobile?.let { newUser.mobile = it }
        registration.sex?.let { newUser.sex = it }
        newUser.hasReduction = registration.hasReduction
        //newUser.hasHandicap = registration.hasHandicap
        registration.address?.let { newUser.addresses.add(it.toEntity()) }
        userRepository.save(newUser)
        return createMembershipForUser(newUser)
    }

    private fun createMembershipForUser(user: User): String {
        val currentPeriod = membershipPeriodRepository.getActivePeriod()
        val membership = membershipRepository.save(validateAndCreateMembership.execute(currentPeriod, user))
        logger.info { "Created membership #${membership.id}" }
        val checkoutUrl = paymentApi.startCheckout(CheckoutRequest(Membership.PAYMENT_OWNER, membership.id!!, membership.price,
            membership.getDescription(), customerOf(user), "memberships", currentPeriod.id))
        logger.info { "Redirecting user to payment url $checkoutUrl" }
        return checkoutUrl
    }

    fun getCertificateForMembership(id: Int): ByteArray {
        val membership = getMembershipById(id)
        return createCertificateForMembership.execute(membership)
    }

    private fun getMembershipById(id: Int): Membership {
        return membershipRepository.findById(id).orElseThrow { MembershipNotFoundException() }
    }

    private fun getBranchById(id: Int): Branch {
        return branchRepository.findById(id).orElseThrow { BranchNotFoundException() }
    }
}