package be.sgl.backend.service.membership

import be.sgl.backend.access.AccessApi
import be.sgl.backend.entity.membership.Membership
import be.sgl.backend.organization.domain.RoleRepository
import be.sgl.backend.payment.PaymentCompleted
import be.sgl.backend.people.application.UserDataProvider
import be.sgl.backend.repository.membership.MembershipRepository
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class MarkMembershipPaid(
    private val membershipRepository: MembershipRepository,
    private val roleRepository: RoleRepository,
    private val accessApi: AccessApi,
    private val userDataProvider: UserDataProvider,
    private val mailService: MailService,
    private val alertLogger: AlertLogger
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: PaymentCompleted) {
        if (event.ownerType != Membership.PAYMENT_OWNER) return
        val membership = membershipRepository.findById(event.ownerId).orElse(null)
        if (membership == null) {
            logger.warn { "Membership #${event.ownerId} not found for completed payment!" }
            return
        }
        execute(membership)
    }

    fun execute(membership: Membership) {
        if (membership.paid) {
            logger.info { "Membership #${membership.id} is already paid, skipped." }
            return
        }
        membership.markPaid()
        membershipRepository.save(membership)
        roleRepository.getRoleToSyncByBranch(membership.branch)?.let {
            logger.info { "Membership ${membership.id} to branch ${membership.branch} requires role ${it.name}, assigning it..." }
            if (!accessApi.assign(membership.user.id!!, it.id!!)) {
                logger.warn { "User ${membership.user.id} already has the role ${it.name}, assignment skipped." }
            }
        }
        val params = mapOf(
            "member" to membership.user.firstName,
            "price" to membership.price,
            "periodName" to membership.period.toString(),
            "branchName" to membership.branch.name
        )
        val mailBuilder = mailService.builder()
            .to(membership.user.email)
            .subject("Bevestiging inschrijving")
        if (membership.user.username == null) {
            logger.debug { "Membership for new user, also accepting linked registration..." }
            mailBuilder.template("membership-new-user-confirmation.html", params)
            try {
                userDataProvider.acceptRegistration(membership.user)
            } catch (e: Exception) {
                alertLogger.alert(AlertCode.MEMBERSHIP_REGISTRATION_REQUEST_FAILED) {
                    "Registration request for membership #${membership.id} of user #${membership.user.id} failed: ${e.message}"
                }
            }
        } else {
            mailBuilder.template("membership-confirmation.html", params)
        }
        mailBuilder.send()
    }
}
