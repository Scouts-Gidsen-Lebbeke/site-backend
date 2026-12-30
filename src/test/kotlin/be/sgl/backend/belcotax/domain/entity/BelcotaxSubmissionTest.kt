package be.sgl.backend.belcotax.domain.entity

import be.sgl.backend.belcotax.domain.BulkProblem
import be.sgl.backend.belcotax.domain.SubmissionFailure.LOGIN_FAILED
import be.sgl.backend.belcotax.domain.SubmissionStatus.ACCEPTED
import be.sgl.backend.belcotax.domain.SubmissionStatus.AWAITING_LOGIN
import be.sgl.backend.belcotax.domain.SubmissionStatus.FAILED
import be.sgl.backend.belcotax.domain.SubmissionStatus.IN_PROGRESS
import be.sgl.backend.belcotax.domain.SubmissionStatus.REJECTED
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmissionTestMother.submission
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class BelcotaxSubmissionTest {

    @Test
    fun `should wait for the login when created`() {
        // when
        val testee = submission().build()

        // then
        assertThat(testee.status).isEqualTo(AWAITING_LOGIN)
        assertThat(testee.problems).isEmpty()
    }

    @Test
    fun `should be in progress when belcotax received it`() {
        // given
        val testee = submission().build()

        // when
        testee.received("bulkId")

        // then
        assertThat(testee.status).isEqualTo(IN_PROGRESS)
        assertThat(testee.bulkId).isEqualTo("bulkId")
    }

    @Test
    fun `should be accepted when belcotax accepted it`() {
        // given
        val testee = submission().received("bulkId").build()

        // when
        testee.accepted()

        // then
        assertThat(testee.status).isEqualTo(ACCEPTED)
    }

    @Test
    fun `should keep the problems when belcotax rejected it`() {
        // given
        val testee = submission().received("bulkId").build()
        val problems = listOf(BulkProblem("key", 1, listOf("field"), "message"), BulkProblem(null, null, emptyList(), "other"))

        // when
        testee.rejected(problems)

        // then
        assertThat(testee.status).isEqualTo(REJECTED)
        assertThat(testee.problems).isEqualTo(problems)
    }

    @Test
    fun `should keep the reason when it failed`() {
        // given
        val testee = submission().build()

        // when
        testee.failed(LOGIN_FAILED)

        // then
        assertThat(testee.status).isEqualTo(FAILED)
        assertThat(testee.failure).isEqualTo(LOGIN_FAILED)
    }
}
