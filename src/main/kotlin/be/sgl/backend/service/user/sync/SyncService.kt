package be.sgl.backend.service.user.sync

import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.dto.user.ExternalMember
import be.sgl.backend.membership.MembershipApi
import be.sgl.backend.membership.MembershipSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.domain.User
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.util.ForExternalOrganization
import be.sgl.backend.shared.util.I18nUtil.Companion.i18n
import mu.KotlinLogging
import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

@Component
@ForExternalOrganization
class SyncService(
    private val fetchExternalData: FetchExternalData,
    private val createUserForExternalMember: CreateUserForExternalMember,
    private val fetchExternalMembersById: FetchExternalMembersById,
    private val fetchUsersWithExternalOpenRegistrations: FetchUsersWithExternalOpenRegistrations,
    private val membershipApi: MembershipApi,
    private val checkForNewMemberId: CheckForNewMemberId,
    private val acceptExternalMembershipRequest: AcceptExternalMembershipRequest,
    private val removeAllExternalFunctions: RemoveAllExternalFunctions,
    private val checkOutOfSyncExternalFunctions: CheckOutOfSyncExternalFunctions,
    private val userRepository: UserRepository,
    private val userApi: UserApi,
    private val alertLogger: AlertLogger
) {

    private val logger = KotlinLogging.logger {}

    fun syncUser(username: String) {
        val profile = userApi.findProfileByUsername(username) ?: throw UserNotFoundException(username)
        fetchExternalData.execute(profile)
    }

    fun syncUsers(sseEmitter: SseEmitter) {
        logger.info { "Syncing users..." }
        val externalMembers = fetchExternalMembersById.execute()
        userApi.findAllProfiles().forEach { profile ->
            sseEmitter.send(i18n("sync.users.update.user", profile.id))
            fetchExternalData.execute(profile)
            profile.externalId?.let(externalMembers::remove)
        }
        externalMembers.forEach { (externalId, _) ->
            sseEmitter.send(i18n("sync.users.create.user", externalId))
            createUserForExternalMember.execute(externalId)
        }
    }

    fun syncMembers(sseEmitter: SseEmitter) {
        logger.info { "Syncing members..." }
        val externalMembers = fetchExternalMembersById.execute()
        val usersWithOpenRegistrations = fetchUsersWithExternalOpenRegistrations.execute()
        currentMembers().forEach { (membership, user) ->
            sseEmitter.send(i18n("sync.members.check.membership", user.id, membership.id))
            if (user.username == null) {
                sseEmitter.send(i18n("sync.members.check.external.request"))
                usersWithOpenRegistrations[user]?.let { requestId ->
                    sseEmitter.send(i18n("sync.members.external.request.found", requestId))
                    if (acceptExternalMembershipRequest.execute(user, requestId)) {
                        sseEmitter.send(i18n("sync.members.external.request.accepted"))
                    } else {
                        sseEmitter.send(i18n("sync.members.external.request.manual"))
                    }
                    return@forEach
                }
                sseEmitter.send(i18n("sync.members.external.request.not.found"))
                if (user.externalId == null) {
                    alertLogger.alert(AlertCode.ACTIVE_MEMBERSHIP_NO_EXTERNAL_LINK) {
                        "User #${user.id} with active membership and no username could not be found externally!" }
                    return@forEach
                }
                externalMembers.remove(user.externalId)
                if (user.memberId != null) {
                    sseEmitter.send(i18n("sync.members.member.id.already.linked"))
                } else if (checkForNewMemberId.execute(user, true)) {
                    sseEmitter.send(i18n("sync.members.new.member.id"))
                } else {
                    sseEmitter.send(i18n("sync.members.no.new.member.id"))
                }
            } else {
                sseEmitter.send(i18n("sync.members.check.external.functions", user.username))
                if (user.externalId == null) {
                    alertLogger.alert(AlertCode.ACTIVE_MEMBERSHIP_NO_EXTERNAL_LINK) {
                        "User #${user.id} with active membership and username ${user.username} could not be found externally!" }
                    return@forEach
                }
                externalMembers.remove(user.externalId)
                val outOfSyncState = checkOutOfSyncExternalFunctions.execute(user, true)
                if (outOfSyncState.isOutOfSync()) {
                    sseEmitter.send(i18n("sync.members.external.functions.corrected",
                        outOfSyncState.functionsToAssign, outOfSyncState.functionsToDeassign))
                } else {
                    sseEmitter.send(i18n("sync.members.external.functions.okay"))
                }
            }
        }
        for ((externalId, externalMember) in externalMembers) {
            sseEmitter.send(i18n("sync.members.no.membership", externalId))
            removeAllExternalFunctions.execute(externalMember)
            sseEmitter.send(i18n("sync.members.external.functions.removed"))
        }
    }

    fun getUnsyncedMembers(): List<ExternalMember> {
        val unsyncedMembers = mutableListOf<ExternalMember>()
        val externalMembers = fetchExternalMembersById.execute()
        val usersWithOpenRegistrations = fetchUsersWithExternalOpenRegistrations.execute()
        currentMembers().forEach { (_, user) ->
            if (user.username == null) {
                usersWithOpenRegistrations[user]?.let { requestId ->
                    unsyncedMembers += ExternalMember.fromUser(user, HasExternalOpenRegistration(requestId))
                    return@forEach
                }
                if (user.externalId == null) {
                    alertLogger.alert(AlertCode.ACTIVE_MEMBERSHIP_NO_EXTERNAL_LINK) {
                        "User #${user.id} with active membership and no username could not be found externally!" }
                    return@forEach
                }
                externalMembers.remove(user.externalId)
                if (user.memberId != null) {
                    unsyncedMembers += ExternalMember.fromUser(user, HasExternalMemberIdButNoAccount())
                } else if (checkForNewMemberId.execute(user, false)) {
                    unsyncedMembers += ExternalMember.fromUser(user, HasNewExternalMemberId())
                } else {
                    unsyncedMembers += ExternalMember.fromUser(user, HasNoExternalMemberIdYet())
                }
            } else {
                if (user.externalId == null) {
                    alertLogger.alert(AlertCode.ACTIVE_MEMBERSHIP_NO_EXTERNAL_LINK) {
                        "User #${user.id} with active membership and username ${user.username} could not be found externally!" }
                    return@forEach
                }
                externalMembers.remove(user.externalId)
                val outOfSyncState = checkOutOfSyncExternalFunctions.execute(user, false)
                if (outOfSyncState.isOutOfSync()) {
                    unsyncedMembers += ExternalMember.fromUser(user, HasUnmatchedExternalFunctions(
                        outOfSyncState.functionsToAssign, outOfSyncState.functionsToDeassign))
                }
            }
        }
        for ((_, externalMember) in externalMembers) {
            unsyncedMembers += externalMember.apply { syncState = HasNoActiveMembership() }
        }
        return unsyncedMembers
    }

    private fun currentMembers(): List<Pair<MembershipSummary, User>> {
        val memberships = membershipApi.findCurrentMemberships()
        val users = userRepository.findAllById(memberships.map { it.userId }.toSet()).associateBy { it.id!! }
        return memberships.mapNotNull { membership -> users[membership.userId]?.let { membership to it } }
    }

    fun syncMemberWithExternalOpenRegistration(userId: Int, requestId: String): Boolean {
        val user = userRepository.findById(userId).orElseThrow { UserNotFoundException(userId.toString()) }
        return acceptExternalMembershipRequest.execute(user, requestId)
    }

    fun synMemberWithNewExternalMemberId(userId: Int): Boolean {
        val user = userRepository.findById(userId).orElseThrow { UserNotFoundException(userId.toString()) }
        return checkForNewMemberId.execute(user, true)
    }

    fun syncMemberWithUnmatchedExternalFunctions(userId: Int) {
        val user = userRepository.findById(userId).orElseThrow { UserNotFoundException(userId.toString()) }
        checkOutOfSyncExternalFunctions.execute(user, true)
    }

    fun syncMemberWithNoActiveMembership(externalMember: ExternalMember) {
        removeAllExternalFunctions.execute(externalMember)
    }
}