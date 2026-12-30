package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.BelcotaxApiProperties
import be.sgl.backend.belcotax.application.BelcotaxLoginClient
import be.sgl.backend.belcotax.application.BelcotaxLogins
import be.sgl.backend.belcotax.application.BelcotaxService
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.ACCEPTANCE
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.PRODUCTION
import be.sgl.backend.belcotax.domain.SubmissionFailure.SUPERSEDED
import be.sgl.backend.belcotax.domain.SubmissionStatus.AWAITING_LOGIN
import be.sgl.backend.belcotax.domain.SubmissionStatus.IN_PROGRESS
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmission
import be.sgl.backend.belcotax.domain.repository.BelcotaxSubmissionRepository
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.Usecase
import be.sgl.backend.shared.util.WhenNotBlank
import java.net.URI

@Usecase
@WhenNotBlank("belcotax.api.client-id")
class StartSubmission(
    private val properties: BelcotaxApiProperties,
    private val belcotaxService: BelcotaxService,
    private val organizationApi: OrganizationApi,
    private val submissionRepository: BelcotaxSubmissionRepository,
    private val loginClient: BelcotaxLoginClient,
    private val logins: BelcotaxLogins
) {

    fun execute(year: Int): URI {
        check(properties.environment == PRODUCTION) { "Member data can only be submitted to the production environment!" }
        checkNoneInProgress(year)
        val file = belcotaxService.getDispatch(year)
        val enterpriseNumber = checkNotNull(organizationApi.owner().kbo) { "Missing KBO number for the owner!" }
        return start(year, file, enterpriseNumber)
    }

    fun executeTest(file: ByteArray, enterpriseNumber: String): URI {
        check(properties.environment == ACCEPTANCE) { "Test files can only be submitted to the acceptance environment!" }
        if (!enterpriseNumber.matches(ENTERPRISE_NUMBER)) {
            throw LocalizedException("belcotax.submission.test.enterprise.number")
        }
        val year = file.ficheYears().firstOrNull() ?: throw LocalizedException("belcotax.submission.test.file")
        checkNoneInProgress(year)
        return start(year, file, enterpriseNumber)
    }

    private fun checkNoneInProgress(year: Int) {
        if (submissionRepository.existsByYearAndEnvironmentAndStatus(year, properties.environment, IN_PROGRESS)) {
            throw LocalizedException("belcotax.submission.in.progress", year.toString())
        }
    }

    private fun start(year: Int, file: ByteArray, enterpriseNumber: String): URI {
        val abandoned = submissionRepository.findByYearAndEnvironmentAndStatus(year, properties.environment, AWAITING_LOGIN)
        submissionRepository.saveAll(abandoned.onEach { it.failed(SUPERSEDED) })
        val submission = submissionRepository.save(BelcotaxSubmission(year, properties.environment, enterpriseNumber, file.ficheYears().size))
        val login = loginClient.start(enterpriseNumber)
        logins.remember(submission.id!!, login, file)
        return login.url
    }

    private fun ByteArray.ficheYears() = FICHE_SCHEMA.findAll(String(this)).map { it.groupValues[1].toInt() }.toList()

    companion object {
        private val ENTERPRISE_NUMBER = Regex("""\d{10}""")
        private val FICHE_SCHEMA = Regex(""""[$]s"\s*:\s*"urn:f:d:(\d{4}):""")
    }
}
