package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.ExternalUsecase
import be.sgl.backend.groepsadmin.application.HasExternalMemberIdButNoAccount
import be.sgl.backend.groepsadmin.application.HasExternalOpenRegistration
import be.sgl.backend.groepsadmin.application.HasNewExternalMemberId
import be.sgl.backend.groepsadmin.application.HasNoExternalMemberIdYet
import be.sgl.backend.groepsadmin.application.HasUnmatchedExternalFunctions
import be.sgl.backend.groepsadmin.application.SyncState
import be.sgl.backend.groepsadmin.web.dto.ExternalMember
import be.sgl.backend.people.UserProfile
import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.util.I18nUtil.Companion.i18n

@ExternalUsecase
class ClassifyMember(
    private val acceptExternalMembershipRequest: AcceptExternalMembershipRequest,
    private val checkForNewMemberId: CheckForNewMemberId,
    private val checkOutOfSyncExternalFunctions: CheckOutOfSyncExternalFunctions,
    private val alertLogger: AlertLogger
) {

    fun execute(profile: UserProfile, openRegistrations: Map<Int, String>, externalMembers: MutableMap<String, ExternalMember>,
                correct: Boolean, report: (String) -> Unit = {}): SyncState? {
        val username = profile.username ?: return classifyWithoutAccount(profile, openRegistrations, externalMembers, correct, report)
        report(i18n("sync.members.check.external.functions", username))
        val externalId = profile.externalId ?: run {
            alertLogger.alert(AlertCode.ACTIVE_MEMBERSHIP_NO_EXTERNAL_LINK) {
                "User #${profile.id} with active membership and username $username could not be found externally!" }
            return null
        }
        externalMembers.remove(externalId)
        val outOfSyncState = checkOutOfSyncExternalFunctions.execute(profile, correct)
        if (outOfSyncState.isOutOfSync()) {
            report(i18n("sync.members.external.functions.corrected", outOfSyncState.functionsToAssign, outOfSyncState.functionsToDeassign))
            return HasUnmatchedExternalFunctions(outOfSyncState.functionsToAssign, outOfSyncState.functionsToDeassign)
        }
        report(i18n("sync.members.external.functions.okay"))
        return null
    }

    private fun classifyWithoutAccount(profile: UserProfile, openRegistrations: Map<Int, String>,
                                       externalMembers: MutableMap<String, ExternalMember>, correct: Boolean,
                                       report: (String) -> Unit): SyncState? {
        report(i18n("sync.members.check.external.request"))
        openRegistrations[profile.id]?.let { requestId ->
            report(i18n("sync.members.external.request.found", requestId))
            if (correct) {
                if (acceptExternalMembershipRequest.execute(profile, requestId)) {
                    report(i18n("sync.members.external.request.accepted"))
                } else {
                    report(i18n("sync.members.external.request.manual"))
                }
            }
            return HasExternalOpenRegistration(requestId)
        }
        report(i18n("sync.members.external.request.not.found"))
        val externalId = profile.externalId ?: run {
            alertLogger.alert(AlertCode.ACTIVE_MEMBERSHIP_NO_EXTERNAL_LINK) {
                "User #${profile.id} with active membership and no username could not be found externally!" }
            return null
        }
        externalMembers.remove(externalId)
        if (profile.memberId != null) {
            report(i18n("sync.members.member.id.already.linked"))
            return HasExternalMemberIdButNoAccount()
        }
        if (checkForNewMemberId.execute(profile, correct)) {
            report(i18n("sync.members.new.member.id"))
            return HasNewExternalMemberId()
        }
        report(i18n("sync.members.no.new.member.id"))
        return HasNoExternalMemberIdYet()
    }
}
