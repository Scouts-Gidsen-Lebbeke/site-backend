package be.sgl.backend.shared.event

import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import mu.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import org.springframework.modulith.events.IncompleteEventPublications
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant

@Component
class ResubmitIncompletePublications(
    private val incompleteEventPublications: IncompleteEventPublications,
    private val alertLogger: AlertLogger,
    @Value("\${sgl.events.resubmit-after:PT15M}") private val resubmitAfter: Duration = Duration.ofMinutes(15),
    @Value("\${sgl.events.alert-after:PT1H}") private val alertAfter: Duration = Duration.ofHours(1)
) {

    private val logger = KotlinLogging.logger {}

    @Scheduled(fixedDelayString = "\${sgl.events.resubmit-interval:PT15M}")
    fun execute() {
        logger.debug { "Resubmitting incomplete event publications older than $resubmitAfter..." }
        val now = Instant.now()
        val resubmitCutoff = now.minus(resubmitAfter)
        val alertCutoff = now.minus(alertAfter)
        var stale = 0
        incompleteEventPublications.resubmitIncompletePublications { publication ->
            if (publication.publicationDate.isBefore(alertCutoff)) stale++
            publication.publicationDate.isBefore(resubmitCutoff)
        }
        if (stale > 0) {
            alertLogger.alert(AlertCode.STALE_EVENT_PUBLICATIONS) {
                "$stale event publication(s) are still incomplete after more than $alertAfter."
            }
        }
    }
}
