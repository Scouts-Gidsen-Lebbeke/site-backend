package be.sgl.backend.belcotax.application

import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.WhenNotBlank
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

@Component
@WhenNotBlank("belcotax.api.client-id")
class BelcotaxLogins(
    private val loginClient: BelcotaxLoginClient,
    private val belcotaxClock: Clock
) {

    private val rememberedLogins = ConcurrentHashMap<String, RememberedLogin>()
    private val sessions = ConcurrentHashMap<Int, Session>()

    fun remember(submissionId: Int, login: PendingLogin, file: ByteArray?) {
        removeExpired()
        rememberedLogins[login.state] = RememberedLogin(submissionId, login, file, belcotaxClock.instant().plus(LOGIN_VALIDITY))
    }

    fun take(state: String): RememberedLogin? {
        removeExpired()
        return rememberedLogins.remove(state)
    }

    fun open(submissionId: Int, tokens: BelcotaxTokens) {
        sessions[submissionId] = Session(tokens, belcotaxClock.instant().plus(SESSION_VALIDITY))
    }

    fun isOpen(submissionId: Int): Boolean {
        removeExpired()
        return sessions.containsKey(submissionId)
    }

    fun accessToken(submissionId: Int): String? {
        removeExpired()
        val session = sessions[submissionId] ?: return null
        return synchronized(session) {
            try {
                if (!belcotaxClock.instant().plus(MINIMAL_TOKEN_VALIDITY).isBefore(session.tokens.expiresAt)) {
                    session.tokens = loginClient.refresh(session.tokens)
                }
                session.tokens.accessToken
            } catch (_: LocalizedException) {
                sessions.remove(submissionId, session)
                null
            }
        }
    }

    private fun removeExpired() {
        val now = belcotaxClock.instant()
        rememberedLogins.values.removeIf { it.expiresAt.isBefore(now) }
        sessions.values.removeIf { it.expiresAt.isBefore(now) }
    }

    class RememberedLogin(val submissionId: Int, val login: PendingLogin, val file: ByteArray?, val expiresAt: Instant)

    private class Session(var tokens: BelcotaxTokens, val expiresAt: Instant)

    companion object {
        private val LOGIN_VALIDITY = Duration.ofMinutes(10)
        private val SESSION_VALIDITY = Duration.ofHours(1)
        private val MINIMAL_TOKEN_VALIDITY = Duration.ofSeconds(30)
    }
}
