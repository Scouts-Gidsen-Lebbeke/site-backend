package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.ExternalUsecase
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.util.I18nUtil.Companion.i18n
import mu.KotlinLogging
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

@ExternalUsecase
class SyncUsers(
    private val userApi: UserApi,
    private val fetchExternalMembersById: FetchExternalMembersById,
    private val fetchExternalData: FetchExternalData,
    private val createUserForExternalMember: CreateUserForExternalMember
) {

    private val logger = KotlinLogging.logger {}

    fun execute(sseEmitter: SseEmitter) {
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
}
