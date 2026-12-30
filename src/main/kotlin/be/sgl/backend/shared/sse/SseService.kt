package be.sgl.backend.shared.sse

import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.time.Duration
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

@Component
class SseService {

    private val emitters: MutableMap<String, SseEmitter> = ConcurrentHashMap()

    fun schedule(runnable: (SseEmitter) -> Unit): String {
        val emitter = SseEmitter(TIMEOUT.toMillis())
        val emitterId = UUID.randomUUID().toString()
        emitters[emitterId] = emitter
        Executors.newSingleThreadExecutor().submit {
            try {
                runnable.invoke(emitter)
                emitter.complete()
            } catch (e: Exception) {
                emitter.sendProgress("Error occurred: ${e.message}")
                emitter.completeWithError(e)
            } finally {
                emitters.remove(emitterId)
            }
        }
        return emitterId
    }

    fun getEmitter(emitterId: String): SseEmitter? {
        return emitters[emitterId]
    }

    companion object {
        private val TIMEOUT = Duration.ofHours(1)
    }
}