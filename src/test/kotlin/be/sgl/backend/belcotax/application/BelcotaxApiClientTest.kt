package be.sgl.backend.belcotax.application

import be.sgl.backend.belcotax.application.BelcotaxApiPropertiesTestMother.acceptanceProperties
import be.sgl.backend.belcotax.domain.BulkProblem
import be.sgl.backend.belcotax.domain.BulkStatus
import be.sgl.backend.belcotax.domain.SubmitResult
import be.sgl.backend.shared.exception.LocalizedException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatExceptionOfType
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.http.HttpMethod.GET
import org.springframework.http.HttpMethod.POST
import org.springframework.http.HttpStatus.BAD_REQUEST
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON
import org.springframework.http.MediaType.TEXT_HTML
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withException
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper
import java.io.IOException

class BelcotaxApiClientTest {

    private val apiUrl = acceptanceProperties().apiUrl
    private val restClientBuilder = RestClient.builder()
    private val server = MockRestServiceServer.bindTo(restClientBuilder).build()
    private val testee = BelcotaxApiClient(acceptanceProperties(), restClientBuilder.build(), JsonMapper())

    @Test
    fun `should return the bulk id when belcotax receives the file`() {
        // given
        server.expect(requestTo("$apiUrl/bulks/submit"))
            .andExpect(method(POST))
            .andExpect(header("Authorization", "Bearer accessToken"))
            .andExpect(content().string(containsString("name=\"content\"; filename=\"belcotax.jsonl\"")))
            .andExpect(content().string(containsString("fileContent")))
            .andRespond(withSuccess("""{"id":"123","count":4}""", APPLICATION_JSON))

        // when
        val result = testee.submit("accessToken", "fileContent".toByteArray())

        // then
        assertThat(result).isEqualTo(SubmitResult.Accepted("123", 4))
        server.verify()
    }

    @Test
    fun `should return the problems when belcotax refuses the file`() {
        // given
        val feedback = """{"type":"urn:problem-type:belcotax:feedback","title":"Bulk feedback","status":400,"issues":[
            {"type":"urn:problem-type:belcotax:issue:uNDEFINED:rule02","title":"rule02",
             "detail":"Als zone 2079 is ingevuld, moet zone 2138 ook worden ingevuld.",
             "inputs":[{"in":"body","name":"${'$'}.2079"},{"in":"body","name":"${'$'}.2138"}],"line":1,"key":"4546jhkh"}]}"""
        server.expect(requestTo("$apiUrl/bulks/submit"))
            .andRespond(withStatus(BAD_REQUEST).contentType(APPLICATION_PROBLEM_JSON).body(feedback))

        // when
        val result = testee.submit("accessToken", ByteArray(1))

        // then
        assertThat(result).isEqualTo(SubmitResult.Refused(listOf(
            BulkProblem("4546jhkh", 1, listOf("\$.2079", "\$.2138"), "Als zone 2079 is ingevuld, moet zone 2138 ook worden ingevuld.")
        )))
    }

    @Test
    fun `should leave out submitted values when reading problems`() {
        // given
        val feedback = """{"issues":[
            {"detail":"Value Janssens is wrong","name":"${'$'}.ln","value":"Janssens"},
            {"detail":"85031512369 and 85.03.15-123.69 are wrong"},
            {"title":"titleOnly","inputs":[{"name":"${'$'}.a","value":{"b":"c"}}]},
            {"type":"typeOnly","key":"PERSON-85031512369","name":"85031512369"}]}"""
        server.expect(requestTo("$apiUrl/bulks/123/validations/last/feedback"))
            .andExpect(method(GET))
            .andExpect(header("Authorization", "Bearer accessToken"))
            .andRespond(withSuccess(feedback, APPLICATION_JSON))

        // when
        val problems = testee.feedback("accessToken", "123")

        // then
        assertThat(problems).containsExactly(
            BulkProblem(null, null, listOf("\$.ln"), "Value … is wrong"),
            BulkProblem(null, null, emptyList(), "… and … are wrong"),
            BulkProblem(null, null, listOf("\$.a"), "titleOnly"),
            BulkProblem("PERSON-…", null, listOf("…"), "typeOnly")
        )
    }

    @ParameterizedTest
    @CsvSource("accepted,ACCEPTED", "rejected,REJECTED", "inProgress,IN_PROGRESS")
    fun `should return the status when belcotax knows the bulk`(value: String, expected: BulkStatus) {
        // given
        server.expect(requestTo("$apiUrl/bulks/123/validations/last"))
            .andRespond(withSuccess("""{"id":"1","requestDateTime":"2023-10-10T10:00:00Z","status":"$value"}""", APPLICATION_JSON))

        // when
        val status = testee.status("accessToken", "123")

        // then
        assertThat(status).isEqualTo(expected)
    }

    @ParameterizedTest
    @ValueSource(ints = [400, 401, 403, 500])
    fun `should report belcotax as unavailable when it answers with an error`(httpStatus: Int) {
        // given
        server.expect(requestTo("$apiUrl/bulks/submit"))
            .andRespond(withStatus(HttpStatusCode.valueOf(httpStatus)).contentType(TEXT_HTML).body("<html>error</html>"))

        // when / then
        assertThatExceptionOfType(LocalizedException::class.java)
            .isThrownBy { testee.submit("accessToken", ByteArray(1)) }
            .matches { it.messageKey == "belcotax.api.unavailable" && it.params.single() == "$httpStatus" }
    }

    @ParameterizedTest
    @ValueSource(strings = ["<html>login</html>", """{"status":"unknown"}""", "{}"])
    fun `should report belcotax as unavailable when it answers with something else`(body: String) {
        // given
        server.expect(requestTo("$apiUrl/bulks/123/validations/last")).andRespond(withSuccess(body, TEXT_HTML))

        // when / then
        assertThatExceptionOfType(LocalizedException::class.java)
            .isThrownBy { testee.status("accessToken", "123") }
            .withMessage("belcotax.api.unavailable")
    }

    @Test
    fun `should report belcotax as unreachable when the connection drops`() {
        // given
        server.expect(requestTo("$apiUrl/bulks/submit")).andRespond(withException(IOException("reset")))

        // when / then
        assertThatExceptionOfType(LocalizedException::class.java)
            .isThrownBy { testee.submit("accessToken", ByteArray(1)) }
            .withMessage("belcotax.api.unreachable")
    }
}
