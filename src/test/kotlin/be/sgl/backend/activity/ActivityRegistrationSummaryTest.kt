package be.sgl.backend.activity

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class ActivityRegistrationSummaryTest {

    @Test
    fun `should count one day when start and end are on the same day`() {
        // given
        val summary = summary(LocalDateTime.of(2025, 7, 1, 9, 0), LocalDateTime.of(2025, 7, 1, 17, 0))

        // when
        val days = summary.calculateDays()

        // then
        assertThat(days).isEqualTo(1)
    }

    @Test
    fun `should count calendar days when the activity spans midnight in less than 24 hours`() {
        // given
        val summary = summary(LocalDateTime.of(2025, 12, 31, 20, 0), LocalDateTime.of(2026, 1, 1, 2, 0))

        // when
        val days = summary.calculateDays()

        // then
        assertThat(days).isEqualTo(2)
    }

    private fun summary(start: LocalDateTime, end: LocalDateTime) = ActivityRegistrationSummary(1, 2, "Kamp", 3, start, end, 100.0)
}
