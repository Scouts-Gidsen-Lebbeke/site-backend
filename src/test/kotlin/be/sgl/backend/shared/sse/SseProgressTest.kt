package be.sgl.backend.shared.sse

import org.assertj.core.api.Assertions.assertThatCode
import org.junit.jupiter.api.Test
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

class SseProgressTest {

    @Test
    fun `should not fail when the stream is already closed`() {
        // given
        val testee = SseEmitter().apply { complete() }

        // when / then
        assertThatCode { testee.sendProgress("Sending email 2 of 3") }.doesNotThrowAnyException()
    }

    @Test
    fun `should not fail when the stream is open`() {
        // given
        val testee = SseEmitter()

        // when / then
        assertThatCode { testee.sendProgress("Sending email 1 of 3") }.doesNotThrowAnyException()
    }
}
