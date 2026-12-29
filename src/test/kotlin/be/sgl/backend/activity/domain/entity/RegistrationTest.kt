package be.sgl.backend.activity.domain.entity

import be.sgl.backend.activity.domain.entity.RegistrableTestMother.event
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.eventRegistration
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.UUID

class RegistrationTest {

    @Test
    fun `should use the registrable name as description`() {
        // given
        val event = event().name("Spaghettiavond").build()
        val registration = eventRegistration().event(event).build()

        // when
        val description = registration.getDescription()

        // then
        assertThat(description).isEqualTo(event.name)
    }

    @Test
    fun `should parse additional data to a map when additional data is present`() {
        // given
        val registration = eventRegistration().additionalData("""{"size":"M","count":2}""").build()

        // when
        val map = registration.getAdditionalDataMap()

        // then
        assertThat(map).isEqualTo(mapOf("size" to "M", "count" to 2))
    }

    @Test
    fun `should return null as additional data map when no additional data is present`() {
        // given
        val registration = eventRegistration().build()

        // when
        val map = registration.getAdditionalDataMap()

        // then
        assertThat(map).isNull()
    }

    @Test
    fun `should be paid when marked paid`() {
        // given
        val registration = activityRegistration().paid(false).build()

        // when
        val result = registration.markPaid()

        // then
        assertThat(result).isSameAs(registration)
        assertThat(registration.paid).isTrue()
    }

    @Test
    fun `should no longer be paid when marked refunded`() {
        // given
        val registration = activityRegistration().paid().build()

        // when
        val result = registration.markRefunded()

        // then
        assertThat(result).isSameAs(registration)
        assertThat(registration.paid).isFalse()
    }

    @Test
    fun `should give every registration its own random cancel token`() {
        // when
        val first = eventRegistration().build()
        val second = eventRegistration().build()

        // then
        assertThat(first.cancelToken).isNotNull().isNotEqualTo(second.cancelToken)
        assertThat(UUID.fromString(first.cancelToken)).isNotNull()
    }

    @Test
    fun `should give every registration its own random confirmation token when created`() {
        // given

        // when
        val tokens = List(3) { activityRegistration().build().confirmationToken }

        // then
        assertThat(tokens).doesNotHaveDuplicates().allSatisfy { assertThat(UUID.fromString(it).version()).isEqualTo(4) }
    }
}
