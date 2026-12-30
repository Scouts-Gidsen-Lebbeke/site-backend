package be.sgl.backend.belcotax.domain

import be.sgl.backend.activity.ActivityRegistrationSummaryTestMother.activityRegistrationSummary
import be.sgl.backend.belcotax.domain.DeclarationFormTestMother.declarationForm
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class DeclarationFormTest {

    private val activity = activityRegistrationSummary().start(LocalDateTime.of(2026, 7, 1, 10, 0)).build()

    @Test
    fun `should build the reference from year, user id and index`() {
        // given
        val form = declarationForm().user(userSummary().id(7).build()).activity1(activity).index(1).build()

        // when
        val reference = form.reference

        // then
        assertThat(reference).isEqualTo("F86-2026-7-2")
    }

    @Test
    fun `should give twins with the same initials different references when their other data is equal`() {
        // given
        val form = declarationForm().user(userSummary().id(7).build()).activity1(activity).build()
        val twinForm = declarationForm().user(userSummary().id(8).build()).activity1(activity).build()

        // when
        val references = listOf(form.reference, twinForm.reference)

        // then
        assertThat(form.id).isEqualTo(twinForm.id)
        assertThat(references).doesNotHaveDuplicates()
    }
}
