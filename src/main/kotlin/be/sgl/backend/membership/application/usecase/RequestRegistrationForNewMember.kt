package be.sgl.backend.membership.application.usecase

import be.sgl.backend.membership.MembershipPaid
import be.sgl.backend.membership.application.RegistrationRequestClaim
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import org.springframework.modulith.events.ApplicationModuleListener

@Usecase
class RequestRegistrationForNewMember(
    private val userApi: UserApi,
    private val registrationRequestClaim: RegistrationRequestClaim,
    private val alertLogger: AlertLogger
) {

    private val logger = KotlinLogging.logger {}

    @ApplicationModuleListener
    fun on(event: MembershipPaid) {
        val member = userApi.findSummary(event.userId)
        if (member == null || member.username != null) return
        if (!registrationRequestClaim.claim(event.membershipId)) {
            logger.warn { "Registration request for membership #${event.membershipId} of user #${event.userId} was already claimed and the user still has no username, skipped." }
            return
        }
        try {
            userApi.acceptRegistration(event.userId)
        } catch (e: Exception) {
            alertLogger.alert(AlertCode.MEMBERSHIP_REGISTRATION_REQUEST_FAILED) {
                "Registration request for membership #${event.membershipId} of user #${event.userId} failed: ${e.message}"
            }
        }
    }
}
