package be.sgl.backend.belcotax.application

import be.sgl.backend.shared.exception.LocalizedException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.Mockito.times
import org.mockito.junit.jupiter.MockitoExtension
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS

@ExtendWith(MockitoExtension::class)
class BelcotaxLoginsTest {

    @Mock
    private lateinit var loginClient: BelcotaxLoginClient
    @Mock
    private lateinit var clock: Clock
    private lateinit var testee: BelcotaxLogins

    private val start = Instant.parse("2027-02-01T10:00:00Z")
    private val login = PendingLogin(URI("https://login.be"), "state", "nonce", "codeVerifier", "0800342347")
    private val file = "file".toByteArray()

    @BeforeEach
    fun setUp() {
        testee = BelcotaxLogins(loginClient, clock)
        at(Duration.ZERO)
    }

    @Test
    fun `should return a login only once when it is taken`() {
        // given
        testee.remember(1, login, file)

        // when
        val taken = List(2) { testee.take("state") }

        // then
        assertThat(taken.first()!!.submissionId).isEqualTo(1)
        assertThat(taken.first()!!.login).isEqualTo(login)
        assertThat(taken.first()!!.file).isEqualTo(file)
        assertThat(taken.last()).isNull()
    }

    @Test
    fun `should not return a login when the state is unknown`() {
        // given
        testee.remember(1, login, file)

        // when
        val taken = testee.take("other")

        // then
        assertThat(taken).isNull()
    }

    @Test
    fun `should not return a login when more than ten minutes have passed`() {
        // given
        testee.remember(1, login, file)
        at(Duration.ofMinutes(10).plusSeconds(1))

        // when
        val taken = testee.take("state")

        // then
        assertThat(taken).isNull()
    }

    @Test
    fun `should return the access token when it is still valid`() {
        // given
        testee.open(1, tokens("accessToken", Duration.ofSeconds(31)))

        // when
        val accessToken = testee.accessToken(1)

        // then
        assertThat(accessToken).isEqualTo("accessToken")
        assertThat(testee.isOpen(1)).isTrue()
        assertThat(testee.accessToken(2)).isNull()
        assertThat(testee.isOpen(2)).isFalse()
    }

    @Test
    fun `should refresh with the newest refresh token when the access token expires`() {
        // given
        val first = tokens("accessToken1", Duration.ofSeconds(29))
        val second = tokens("accessToken2", Duration.ofSeconds(29))
        val third = tokens("accessToken3", Duration.ofSeconds(300))
        given(loginClient.refresh(first)).willReturn(second)
        given(loginClient.refresh(second)).willReturn(third)
        testee.open(1, first)

        // when
        val accessTokens = List(3) { testee.accessToken(1) }

        // then
        assertThat(accessTokens).containsExactly("accessToken2", "accessToken3", "accessToken3")
    }

    @Test
    fun `should refresh once when the access token is requested simultaneously`() {
        // given
        val expired = tokens("accessToken1", Duration.ZERO)
        given(loginClient.refresh(expired)).willReturn(tokens("accessToken2", Duration.ofSeconds(300)))
        testee.open(1, expired)
        val startSignal = CountDownLatch(1)

        // when
        val accessTokens = Executors.newFixedThreadPool(4).use { executor ->
            val requests = List(4) { executor.submit<String?> { startSignal.await(); testee.accessToken(1) } }
            startSignal.countDown()
            requests.map { it.get(10, SECONDS) }
        }

        // then
        assertThat(accessTokens).containsOnly("accessToken2")
        then(loginClient).should(times(1)).refresh(expired)
    }

    @Test
    fun `should close the session when refreshing fails`() {
        // given
        val expired = tokens("accessToken", Duration.ZERO)
        given(loginClient.refresh(expired)).willAnswer { throw LocalizedException("belcotax.login.failed") }
        testee.open(1, expired)

        // when
        val accessToken = testee.accessToken(1)

        // then
        assertThat(accessToken).isNull()
        assertThat(testee.isOpen(1)).isFalse()
    }

    @Test
    fun `should close the session when an hour has passed`() {
        // given
        testee.open(1, tokens("accessToken", Duration.ofHours(2)))
        at(Duration.ofHours(1).plusSeconds(1))

        // when
        val accessToken = testee.accessToken(1)

        // then
        assertThat(accessToken).isNull()
        assertThat(testee.isOpen(1)).isFalse()
    }

    private fun at(elapsed: Duration) {
        given(clock.instant()).willReturn(start.plus(elapsed))
    }

    private fun tokens(accessToken: String, validity: Duration) = BelcotaxTokens(accessToken, "refresh-$accessToken", start.plus(validity))
}
