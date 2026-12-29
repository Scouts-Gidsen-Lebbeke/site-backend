package be.sgl.backend.shared.event

import be.sgl.backend.shared.alert.AlertCode
import be.sgl.backend.shared.alert.AlertLogger
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.eqValue
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.modulith.events.EventPublication
import org.springframework.modulith.events.IncompleteEventPublications
import java.time.Duration
import java.time.Instant
import java.util.function.Predicate

@ExtendWith(MockitoExtension::class)
class ResubmitIncompletePublicationsTest {

    @Mock
    lateinit var incompleteEventPublications: IncompleteEventPublications
    @Mock
    lateinit var alertLogger: AlertLogger
    @Mock
    lateinit var recentPublication: EventPublication
    @Mock
    lateinit var oldPublication: EventPublication
    @Mock
    lateinit var stalePublication: EventPublication

    lateinit var testee: ResubmitIncompletePublications

    @BeforeEach
    fun setUp() {
        testee = ResubmitIncompletePublications(incompleteEventPublications, alertLogger)
    }

    private fun offer(vararg publications: EventPublication): List<Boolean> {
        val results = mutableListOf<Boolean>()
        given(incompleteEventPublications.resubmitIncompletePublications(anyValue<Predicate<EventPublication>>())).will { invocation ->
            val predicate = invocation.getArgument<Predicate<EventPublication>>(0)
            publications.forEach { results.add(predicate.test(it)) }
        }
        return results
    }

    private fun publishedAgo(publication: EventPublication, age: Duration) {
        given(publication.publicationDate).willReturn(Instant.now().minus(age))
    }

    @Test
    fun `should resubmit only publications older than the resubmit delay when it runs`() {
        // given
        publishedAgo(recentPublication, Duration.ofMinutes(5))
        publishedAgo(oldPublication, Duration.ofMinutes(30))
        val results = offer(recentPublication, oldPublication)

        // when
        testee.execute()

        // then
        assertThat(results).containsExactly(false, true)
    }

    @Test
    fun `should alert when publications are still incomplete after the alert delay`() {
        // given
        publishedAgo(stalePublication, Duration.ofHours(2))
        offer(stalePublication)

        // when
        testee.execute()

        // then
        then(alertLogger).should().alert(eqValue(AlertCode.STALE_EVENT_PUBLICATIONS), anyValue<() -> String>())
    }

    @Test
    fun `should not alert when no publication is stale`() {
        // given
        publishedAgo(oldPublication, Duration.ofMinutes(30))
        offer(oldPublication)

        // when
        testee.execute()

        // then
        then(alertLogger).shouldHaveNoInteractions()
    }
}
