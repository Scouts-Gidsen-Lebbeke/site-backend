package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.activity.ActivityRegistrationSummaryTestMother.activityRegistrationSummary
import be.sgl.backend.belcotax.domain.DeclarationFormTestMother.declarationForm
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate

class CreateFicheLineTest {

    private val testee = CreateFicheLine()

    private val schemaId = "urn:f:d:2026:86:9"
    private val ownerKbo = "0417035068"
    private val certifierKbo = "0123456789"
    private val user = userSummary().id(7).name("Janssens").firstName("Jan").nis("15031512383").build()

    private fun registration(price: Double, start: LocalDate, days: Long) = activityRegistrationSummary().price(price)
        .start(start.atTime(10, 0)).end(start.plusDays(days - 1).atTime(12, 0)).build()

    @Test
    fun `should describe every period when the form has two activities`() {
        // given
        val form = declarationForm().user(user).rate(17.3)
            .activity1(registration(160.0, LocalDate.of(2026, 7, 1), 7))
            .activity2(registration(30.3, LocalDate.of(2026, 8, 1), 3)).build()

        // when
        val line = testee.execute(form, schemaId, ownerKbo, certifierKbo)

        // then
        assertThat(line.content).isEqualTo(mapOf(
            "\$s" to schemaId, "k" to "F86-2026-7-1", "2010" to form.id, "2031" to "2",
            "4101" to listOf(
                mapOf("2055" to "2026-07-01", "2056" to "2026-07-07", "2110" to 7, "2111" to BigDecimal("22.86"), "2060" to BigDecimal("160.00")),
                mapOf("2055" to "2026-08-01", "2056" to "2026-08-03", "2110" to 3, "2060" to BigDecimal("30.30"))),
            "b" to "PERSON-85031512369", "childRef" to "PERSON-15031512383",
            "c" to "CONTACT-$ownerKbo", "d" to "ORG-$ownerKbo", "certRef" to "ORG-$certifierKbo"))
    }

    @Test
    fun `should describe four periods when the form has four activities`() {
        // given
        val registrations = (1..4).map { registration(100.0 * it, LocalDate.of(2026, it, 1), 2) }
        val form = declarationForm().user(user).activity1(registrations[0]).activity2(registrations[1])
            .activity3(registrations[2]).activity4(registrations[3]).build()

        // when
        val line = testee.execute(form, schemaId, ownerKbo, certifierKbo)

        // then
        val periods = line.content["4101"] as List<*>
        assertThat(periods.map { (it as Map<*, *>)["2060"] })
            .isEqualTo(registrations.map { BigDecimal.valueOf(it.price).setScale(2) })
    }

    @Test
    fun `should label the line with the member and reference when created`() {
        // given
        val form = declarationForm().user(user).activity1(registration(100.0, LocalDate.of(2026, 7, 1), 7)).build()

        // when
        val line = testee.execute(form, schemaId, ownerKbo, certifierKbo)

        // then
        assertThat(line.label).isEqualTo("Janssens Jan (F86-2026-7-1)")
    }
}
