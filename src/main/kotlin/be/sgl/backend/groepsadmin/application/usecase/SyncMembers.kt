package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.ExternalUsecase
import be.sgl.backend.membership.MembershipApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.util.I18nUtil.Companion.i18n
import mu.KotlinLogging
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

@ExternalUsecase
class SyncMembers(
    private val fetchExternalMembersById: FetchExternalMembersById,
    private val fetchUsersWithExternalOpenRegistrations: FetchUsersWithExternalOpenRegistrations,
    private val membershipApi: MembershipApi,
    private val userApi: UserApi,
    private val classifyMember: ClassifyMember,
    private val removeAllExternalFunctions: RemoveAllExternalFunctions
) {

    private val logger = KotlinLogging.logger {}

    fun execute(sseEmitter: SseEmitter) {
        logger.info { "Syncing members..." }
        val externalMembers = fetchExternalMembersById.execute()
        val openRegistrations = fetchUsersWithExternalOpenRegistrations.execute()
        val memberships = membershipApi.findCurrentMemberships()
        val profiles = userApi.findProfiles(memberships.map { it.userId }.toSet())
        memberships.forEach { membership ->
            val profile = profiles[membership.userId] ?: return@forEach
            sseEmitter.send(i18n("sync.members.check.membership", profile.id, membership.id))
            classifyMember.execute(profile, openRegistrations, externalMembers, true) { sseEmitter.send(it) }
        }
        for ((externalId, externalMember) in externalMembers) {
            sseEmitter.send(i18n("sync.members.no.membership", externalId))
            removeAllExternalFunctions.execute(externalMember)
            sseEmitter.send(i18n("sync.members.external.functions.removed"))
        }
    }
}
