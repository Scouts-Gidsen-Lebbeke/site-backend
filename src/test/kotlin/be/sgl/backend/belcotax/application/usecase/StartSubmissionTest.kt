package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.BelcotaxApiProperties
import be.sgl.backend.belcotax.application.BelcotaxApiPropertiesTestMother.acceptanceProperties
import be.sgl.backend.belcotax.application.BelcotaxApiPropertiesTestMother.productionProperties
import be.sgl.backend.belcotax.application.BelcotaxLoginClient
import be.sgl.backend.belcotax.application.BelcotaxLogins
import be.sgl.backend.belcotax.application.BelcotaxService
import be.sgl.backend.belcotax.application.PendingLogin
import be.sgl.backend.belcotax.application.personKey
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.ACCEPTANCE
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.PRODUCTION
import be.sgl.backend.belcotax.domain.SubmissionFailure.SENDING_FAILED
import be.sgl.backend.belcotax.domain.SubmissionFailure.SUPERSEDED
import be.sgl.backend.belcotax.domain.SubmissionStatus.AWAITING_LOGIN
import be.sgl.backend.belcotax.domain.SubmissionStatus.FAILED
import be.sgl.backend.belcotax.domain.SubmissionStatus.IN_PROGRESS
import be.sgl.backend.belcotax.domain.SubmissionStatus.SENDING
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmission
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmissionTestMother.submission
import be.sgl.backend.belcotax.domain.repository.BelcotaxSubmissionRepository
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.organization.OrganizationSummaryTestMother.organizationSummary
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatExceptionOfType
import org.assertj.core.api.Assertions.assertThatIllegalStateException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.dao.OptimisticLockingFailureException
import java.net.URI
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneOffset.UTC

@ExtendWith(MockitoExtension::class)
class StartSubmissionTest {

    @Mock
    private lateinit var belcotaxService: BelcotaxService
    @Mock
    private lateinit var organizationApi: OrganizationApi
    @Mock
    private lateinit var submissionRepository: BelcotaxSubmissionRepository
    @Mock
    private lateinit var loginClient: BelcotaxLoginClient
    @Mock
    private lateinit var logins: BelcotaxLogins

    private val file = """
        {"${'$'}s":"urn:be:fgov:minfin:organisation","k":"a"}
        {"${'$'}s":"urn:f:d:2026:86:9","k":"b"}
        {"k":"c", "${'$'}s" : "urn:f:d:2026:86:9", wrong}
    """.trimIndent().toByteArray()
    private val now = LocalDateTime.of(2027, 2, 1, 10, 0)
    private val login = PendingLogin(URI("https://login.be"), "state", "nonce", "codeVerifier", "0800342347")

    @Test
    fun `should start a login for the owner when production data is submitted`() {
        // given
        val owner = organizationSummary().kbo("0800342347").build()
        given(belcotaxService.getDispatch(2026)).willReturn(file)
        given(organizationApi.owner()).willReturn(owner)
        val saved = givenStart()

        // when
        val url = testee(productionProperties()).execute(2026)

        // then
        assertThat(url).isEqualTo(login.url)
        assertThat(saved.value.year).isEqualTo(2026)
        assertThat(saved.value.environment).isEqualTo(PRODUCTION)
        assertThat(saved.value.enterpriseNumber).isEqualTo("0800342347")
        assertThat(saved.value.ficheCount).isEqualTo(2)
        assertThat(saved.value.status).isEqualTo(AWAITING_LOGIN)
        then(logins).should().remember(5, login, file)
    }

    @Test
    fun `should start a login for the test company when a test file is submitted`() {
        // given
        val saved = givenStart()

        // when
        val url = testee(acceptanceProperties()).executeTest(file, "0800342347")

        // then
        assertThat(url).isEqualTo(login.url)
        assertThat(saved.value.year).isEqualTo(2026)
        assertThat(saved.value.environment).isEqualTo(ACCEPTANCE)
        assertThat(saved.value.ficheCount).isEqualTo(2)
        then(logins).should().remember(5, login, file)
        then(belcotaxService).shouldHaveNoInteractions()
    }

    @Test
    fun `should never use member data when the environment is acceptance`() {
        // when / then
        assertThatIllegalStateException().isThrownBy { testee(acceptanceProperties()).execute(2026) }
        then(belcotaxService).shouldHaveNoInteractions()
        then(loginClient).shouldHaveNoInteractions()
    }

    @Test
    fun `should refuse a test file when the environment is production`() {
        // when / then
        assertThatIllegalStateException().isThrownBy { testee(productionProperties()).executeTest(file, "0800342347") }
        then(loginClient).shouldHaveNoInteractions()
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "080034234", "08003423471", "BE800342347"])
    fun `should refuse a test file when the enterprise number is not ten digits`(enterpriseNumber: String) {
        // when / then
        assertThatExceptionOfType(LocalizedException::class.java)
            .isThrownBy { testee(acceptanceProperties()).executeTest(file, enterpriseNumber) }
            .withMessage("belcotax.submission.test.enterprise.number")
    }

    @Test
    fun `should refuse a test file when it has no fiches`() {
        // when / then
        assertThatExceptionOfType(LocalizedException::class.java)
            .isThrownBy { testee(acceptanceProperties()).executeTest("<xml/>".toByteArray(), "0800342347") }
            .withMessage("belcotax.submission.test.file")
    }

    @Test
    fun `should refuse to start when another submission is in progress`() {
        // given
        givenUnfinished(PRODUCTION, submission().received("bulkId").build())

        // when / then
        assertThatExceptionOfType(LocalizedException::class.java)
            .isThrownBy { testee(productionProperties()).execute(2026) }
            .withMessage("belcotax.submission.in.progress")
        then(belcotaxService).shouldHaveNoInteractions()
    }

    @Test
    fun `should replace an earlier submission when its login was never finished`() {
        // given
        val abandoned = submission().id(4).build()
        givenUnfinished(ACCEPTANCE, abandoned)
        givenStart()

        // when
        testee(acceptanceProperties()).executeTest(file, "0800342347")

        // then
        assertThat(abandoned.status).isEqualTo(FAILED)
        assertThat(abandoned.failure).isEqualTo(SUPERSEDED)
        then(submissionRepository).should().saveAll(listOf(abandoned))
    }

    @Test
    fun `should refuse to start when another submission is being sent`() {
        // given
        givenUnfinished(ACCEPTANCE, submission().build().apply { sending(); lastModifiedDate = now.minusMinutes(5) })

        // when / then
        assertThatExceptionOfType(LocalizedException::class.java)
            .isThrownBy { testee(acceptanceProperties()).executeTest(file, "0800342347") }
            .withMessage("belcotax.submission.in.progress")
    }

    @Test
    fun `should mark sending as failed when it was interrupted`() {
        // given
        val interrupted = submission().id(4).build().apply { sending(); lastModifiedDate = now.minusMinutes(6) }
        givenUnfinished(ACCEPTANCE, interrupted)
        givenStart()

        // when
        testee(acceptanceProperties()).executeTest(file, "0800342347")

        // then
        assertThat(interrupted.failure).isEqualTo(SENDING_FAILED)
        then(submissionRepository).should().saveAll(listOf(interrupted))
    }

    @Test
    fun `should refuse to start when an earlier submission starts sending at the same time`() {
        // given
        val abandoned = submission().id(4).build()
        givenUnfinished(ACCEPTANCE, abandoned)
        given(submissionRepository.saveAll(listOf(abandoned))).willThrow(OptimisticLockingFailureException("changed"))

        // when / then
        assertThatExceptionOfType(LocalizedException::class.java)
            .isThrownBy { testee(acceptanceProperties()).executeTest(file, "0800342347") }
            .withMessage("belcotax.submission.in.progress")
        then(logins).shouldHaveNoInteractions()
    }

    @Test
    fun `should refuse a test file when it contains the number of the owner`() {
        // given
        givenOwner("0123456749")
        val realFile = file + """{"k":"ORG-0123456749"}""".toByteArray()

        // when / then
        assertRealDataRefused(realFile, "0800342347")
    }

    @Test
    fun `should refuse a test file when it is submitted for the owner`() {
        // given
        givenOwner("0123456749")

        // when / then
        assertRealDataRefused(file, "0123456749")
    }

    @Test
    fun `should refuse a test file when it was exported from member data`() {
        // given
        val exportedFile = file + """{"k":"${personKey("85031512369")}"}""".toByteArray()

        // when / then
        assertRealDataRefused(exportedFile, "0800342347")
    }

    private fun assertRealDataRefused(file: ByteArray, enterpriseNumber: String) {
        assertThatExceptionOfType(LocalizedException::class.java)
            .isThrownBy { testee(acceptanceProperties()).executeTest(file, enterpriseNumber) }
            .withMessage("belcotax.submission.test.real.data")
        then(loginClient).shouldHaveNoInteractions()
    }

    private fun givenOwner(kbo: String) {
        given(organizationApi.ownerExists()).willReturn(true)
        val owner = organizationSummary().kbo(kbo).build()
        given(organizationApi.owner()).willReturn(owner)
    }

    private fun givenUnfinished(environment: BelcotaxEnvironment, submission: BelcotaxSubmission) {
        given(submissionRepository.findByYearAndEnvironmentAndStatusIn(2026, environment, setOf(AWAITING_LOGIN, SENDING, IN_PROGRESS)))
            .willReturn(listOf(submission))
    }

    private fun testee(properties: BelcotaxApiProperties) =
        StartSubmission(properties, belcotaxService, organizationApi, submissionRepository, loginClient, logins, Clock.fixed(now.toInstant(UTC), UTC))

    private fun givenStart() = argumentCaptor<BelcotaxSubmission>().also { saved ->
        given(submissionRepository.save(captureValue(saved))).willAnswer { it.getArgument<BelcotaxSubmission>(0).apply { id = 5 } }
        given(loginClient.start("0800342347")).willReturn(login)
    }
}
