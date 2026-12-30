package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.BelcotaxApiProperties
import be.sgl.backend.belcotax.application.BelcotaxLoginClient
import be.sgl.backend.belcotax.application.BelcotaxLogins
import be.sgl.backend.belcotax.application.BelcotaxService
import be.sgl.backend.belcotax.application.PERSON_KEY_PREFIX
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.ACCEPTANCE
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.PRODUCTION
import be.sgl.backend.belcotax.domain.SubmissionFailure.SENDING_FAILED
import be.sgl.backend.belcotax.domain.SubmissionFailure.SUPERSEDED
import be.sgl.backend.belcotax.domain.SubmissionStatus.AWAITING_LOGIN
import be.sgl.backend.belcotax.domain.SubmissionStatus.IN_PROGRESS
import be.sgl.backend.belcotax.domain.SubmissionStatus.SENDING
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmission
import be.sgl.backend.belcotax.domain.repository.BelcotaxSubmissionRepository
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.Usecase
import be.sgl.backend.shared.util.WhenNotBlank
import org.springframework.dao.OptimisticLockingFailureException
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.LocalDateTime

@Usecase
@WhenNotBlank("belcotax.api.client-id")
class StartSubmission(
    private val properties: BelcotaxApiProperties,
    private val belcotaxService: BelcotaxService,
    private val organizationApi: OrganizationApi,
    private val submissionRepository: BelcotaxSubmissionRepository,
    private val loginClient: BelcotaxLoginClient,
    private val logins: BelcotaxLogins,
    private val belcotaxClock: Clock
) {

    fun execute(year: Int): URI {
        check(properties.environment == PRODUCTION) { "Member data can only be submitted to the production environment!" }
        finishEarlierSubmissions(year)
        val file = belcotaxService.getDispatch(year)
        val enterpriseNumber = checkNotNull(organizationApi.owner().kbo) { "Missing KBO number for the owner!" }
        return start(year, file, enterpriseNumber)
    }

    fun executeTest(file: ByteArray, enterpriseNumber: String): URI {
        check(properties.environment == ACCEPTANCE) { "Test files can only be submitted to the acceptance environment!" }
        if (!enterpriseNumber.matches(ENTERPRISE_NUMBER)) {
            throw LocalizedException("belcotax.submission.test.enterprise.number")
        }
        if (containsRealData(file, enterpriseNumber)) {
            throw LocalizedException("belcotax.submission.test.real.data")
        }
        val year = file.ficheYears().firstOrNull() ?: throw LocalizedException("belcotax.submission.test.file")
        finishEarlierSubmissions(year)
        return start(year, file, enterpriseNumber)
    }

    private fun containsRealData(file: ByteArray, enterpriseNumber: String): Boolean {
        val content = String(file)
        val ownerNumber = if (organizationApi.ownerExists()) organizationApi.owner().kbo else null
        val belongsToOwner = ownerNumber != null && (enterpriseNumber == ownerNumber || ownerNumber in content)
        return belongsToOwner || EXPORTED_PERSON_KEY.containsMatchIn(content)
    }

    private fun finishEarlierSubmissions(year: Int) {
        val unfinished = submissionRepository.findByYearAndEnvironmentAndStatusIn(year, properties.environment, UNFINISHED)
        if (unfinished.any { it.status == IN_PROGRESS || it.isBeingSent() }) {
            submissionInProgress(year)
        }
        unfinished.forEach { it.failed(if (it.status == SENDING) SENDING_FAILED else SUPERSEDED) }
        try {
            submissionRepository.saveAll(unfinished)
        } catch (_: OptimisticLockingFailureException) {
            submissionInProgress(year)
        }
    }

    private fun BelcotaxSubmission.isBeingSent(): Boolean {
        val interruptedBefore = LocalDateTime.now(belcotaxClock).minus(MAXIMAL_SENDING_TIME)
        return status == SENDING && lastModifiedDate?.isBefore(interruptedBefore) != true
    }

    private fun submissionInProgress(year: Int): Nothing = throw LocalizedException("belcotax.submission.in.progress", year.toString())

    private fun start(year: Int, file: ByteArray, enterpriseNumber: String): URI {
        val submission = submissionRepository.save(BelcotaxSubmission(year, properties.environment, enterpriseNumber, file.ficheYears().size))
        val login = loginClient.start(enterpriseNumber)
        logins.remember(submission.id!!, login, file)
        return login.url
    }

    private fun ByteArray.ficheYears() = FICHE_SCHEMA.findAll(String(this)).map { it.groupValues[1].toInt() }.toList()

    companion object {
        private val UNFINISHED = setOf(AWAITING_LOGIN, SENDING, IN_PROGRESS)
        private val MAXIMAL_SENDING_TIME = Duration.ofMinutes(5)
        private val EXPORTED_PERSON_KEY = Regex("""$PERSON_KEY_PREFIX\d{11}""")
        private val ENTERPRISE_NUMBER = Regex("""\d{10}""")
        private val FICHE_SCHEMA = Regex(""""[$]s"\s*:\s*"urn:f:d:(\d{4}):""")
    }
}
