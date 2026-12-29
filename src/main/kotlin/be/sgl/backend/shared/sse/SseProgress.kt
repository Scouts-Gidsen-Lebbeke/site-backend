package be.sgl.backend.shared.sse

import mu.KotlinLogging
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

private val logger = KotlinLogging.logger {}

fun SseEmitter.sendProgress(message: String) {
    runCatching { send(message) }.onFailure { logger.debug { "Progress stream is gone, continuing without it: ${it.message}" } }
}
