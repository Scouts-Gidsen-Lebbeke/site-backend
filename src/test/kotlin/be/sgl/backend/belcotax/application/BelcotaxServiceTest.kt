package be.sgl.backend.belcotax.application

import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.activity.ActivityRegistrationSummaryTestMother.activityRegistrationSummary
import be.sgl.backend.belcotax.application.usecase.CreateDispatchLines
import be.sgl.backend.belcotax.application.usecase.CreateForm
import be.sgl.backend.belcotax.application.usecase.FilterIntoValidFormData
import be.sgl.backend.belcotax.application.usecase.FindRelevantRegistrations
import be.sgl.backend.belcotax.application.usecase.FindRelevantUserRegistrations
import be.sgl.backend.belcotax.application.usecase.ValidateDispatchLines
import be.sgl.backend.belcotax.domain.DeclarationFormTestMother.declarationForm
import be.sgl.backend.belcotax.domain.DispatchLine
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.exception.UserNotFoundException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Spy
import org.mockito.junit.jupiter.MockitoExtension
import tools.jackson.databind.json.JsonMapper
import java.math.BigDecimal

@ExtendWith(MockitoExtension::class)
class BelcotaxServiceTest {

    @Mock
    lateinit var findRelevantRegistrations: FindRelevantRegistrations
    @Mock
    lateinit var filterIntoValidFormData: FilterIntoValidFormData
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var findRelevantUserRegistrations: FindRelevantUserRegistrations
    @Mock
    lateinit var createDispatchLines: CreateDispatchLines
    @Mock
    lateinit var validateDispatchLines: ValidateDispatchLines
    @Mock
    lateinit var dispatchSchemas: DispatchSchemas
    @Spy
    var jsonMapper = JsonMapper()
    @Mock
    lateinit var createForm: CreateForm
    @InjectMocks
    lateinit var testee: BelcotaxService

    private val user1 = userSummary().id(1).build()
    private val user2 = userSummary().id(2).build()
    private val registration1 = activityRegistrationSummary().id(1).userId(user1.id).build()
    private val registration2 = activityRegistrationSummary().id(2).userId(user2.id).build()
    private val registration3 = activityRegistrationSummary().id(3).userId(user1.id).build()

    @Nested
    inner class GetDispatch {

        private val year = 2026
        private val schemaId = "urn:f:d:2026:86:9"
        private val lines = listOf(DispatchLine("FOD", mapOf("n" to "Financiën")), DispatchLine("fiche", mapOf("2060" to BigDecimal("100.00"))))

        private fun givenLinesOfTwoUsers() {
            val form1 = declarationForm().user(user1).build()
            val form2 = declarationForm().user(user2).build()
            given(dispatchSchemas.ficheSchemaId(year)).willReturn(schemaId)
            given(findRelevantRegistrations.forYear(year)).willReturn(listOf(registration1, registration2, registration3))
            givenUsersOf(registration1, registration2, registration3)
            given(filterIntoValidFormData.execute(user1, listOf(registration1, registration3))).willReturn(listOf(form1))
            given(filterIntoValidFormData.execute(user2, listOf(registration2))).willReturn(listOf(form2))
            given(createDispatchLines.execute(listOf(form1, form2), schemaId)).willReturn(lines)
        }

        @Test
        fun `should write one utf-8 line per item when relevant registrations exist`() {
            // given
            givenLinesOfTwoUsers()

            // when
            val result = testee.getDispatch(year)

            // then
            assertThat(result.toString(Charsets.UTF_8)).isEqualTo("{\"n\":\"Financiën\"}\n{\"2060\":100.00}\n")
            then(validateDispatchLines).should().execute(lines)
        }

        @Test
        fun `should fail when the lines are not valid`() {
            // given
            val invalid = LocalizedException("belcotax.service.dispatch.invalid", "problem")
            givenLinesOfTwoUsers()
            given(validateDispatchLines.execute(lines)).willAnswer { throw invalid }

            // when / then
            assertThatThrownBy { testee.getDispatch(year) }.isSameAs(invalid)
        }

        @Test
        fun `should throw localized exception when no valid forms remain`() {
            // given
            given(dispatchSchemas.ficheSchemaId(year)).willReturn(schemaId)
            given(findRelevantRegistrations.forYear(year)).willReturn(listOf(registration1))
            givenUsersOf(registration1)
            given(filterIntoValidFormData.execute(user1, listOf(registration1))).willReturn(emptyList())

            // when / then
            assertThatThrownBy { testee.getDispatch(year) }
                .isInstanceOf(LocalizedException::class.java)
                .hasMessage("belcotax.service.dispatch.no.activities")
            then(createDispatchLines).shouldHaveNoInteractions()
        }

        @Test
        fun `should throw localized exception when there are no relevant registrations`() {
            // given
            given(dispatchSchemas.ficheSchemaId(year)).willReturn(schemaId)
            given(findRelevantRegistrations.forYear(year)).willReturn(emptyList())

            // when / then
            assertThatThrownBy { testee.getDispatch(year) }
                .isInstanceOf(LocalizedException::class.java)
                .hasMessage("belcotax.service.dispatch.no.activities")
        }

        @Test
        fun `should not search registrations when the year is not supported`() {
            // given
            val unsupported = LocalizedException("belcotax.service.dispatch.unsupported.year", "2025")
            given(dispatchSchemas.ficheSchemaId(2025)).willAnswer { throw unsupported }

            // when / then
            assertThatThrownBy { testee.getDispatch(2025) }.isSameAs(unsupported)
            then(findRelevantRegistrations).shouldHaveNoInteractions()
        }
    }

    @Nested
    inner class GetFormsForUserAndPreviousYear {

        private val username = "username"

        @Test
        fun `should throw user not found when username is unknown`() {
            // given
            given(userApi.findSummaryByUsername(username)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.getFormsForUserAndPreviousYear(username) }
                .isInstanceOf(UserNotFoundException::class.java)
                .hasMessageContaining(username)
        }

        @Test
        fun `should throw localized exception when user has no valid forms`() {
            // given
            given(userApi.findSummaryByUsername(username)).willReturn(user1)
            given(findRelevantUserRegistrations.forPreviousYear(user1)).willReturn(listOf(registration1))
            given(filterIntoValidFormData.execute(user1, listOf(registration1))).willReturn(emptyList())

            // when / then
            assertThatThrownBy { testee.getFormsForUserAndPreviousYear(username) }
                .isInstanceOf(LocalizedException::class.java)
                .hasMessage("belcotax.service.forms.user.no.activities")
        }

        @Test
        fun `should create a pdf per form when user has valid forms`() {
            // given
            val form1 = declarationForm().user(user1).index(0).build()
            val form2 = declarationForm().user(user1).index(1).build()
            val pdf1 = byteArrayOf(1)
            val pdf2 = byteArrayOf(2)
            given(userApi.findSummaryByUsername(username)).willReturn(user1)
            given(findRelevantUserRegistrations.forPreviousYear(user1)).willReturn(listOf(registration1))
            given(filterIntoValidFormData.execute(user1, listOf(registration1))).willReturn(listOf(form1, form2))
            given(createForm.execute(form1)).willReturn(pdf1)
            given(createForm.execute(form2)).willReturn(pdf2)

            // when
            val result = testee.getFormsForUserAndPreviousYear(username)

            // then
            assertThat(result).containsExactly(pdf1, pdf2)
        }
    }

    @Nested
    inner class GetFormsForPreviousYear {

        @Test
        fun `should group the created pdfs per user when several users have forms`() {
            // given
            val form1 = declarationForm().user(user1).index(0).build()
            val form2 = declarationForm().user(user1).index(1).build()
            val form3 = declarationForm().user(user2).build()
            val pdf1 = byteArrayOf(1)
            val pdf2 = byteArrayOf(2)
            val pdf3 = byteArrayOf(3)
            given(findRelevantRegistrations.forPreviousYear()).willReturn(listOf(registration1, registration2))
            givenUsersOf(registration1, registration2)
            given(filterIntoValidFormData.execute(user1, listOf(registration1))).willReturn(listOf(form1, form2))
            given(filterIntoValidFormData.execute(user2, listOf(registration2))).willReturn(listOf(form3))
            given(createForm.execute(form1)).willReturn(pdf1)
            given(createForm.execute(form2)).willReturn(pdf2)
            given(createForm.execute(form3)).willReturn(pdf3)

            // when
            val result = testee.getFormsForPreviousYear()

            // then
            assertThat(result).containsOnlyKeys(user1, user2)
            assertThat(result[user1]).containsExactly(pdf1, pdf2)
            assertThat(result[user2]).containsExactly(pdf3)
        }

        @Test
        fun `should return empty map when there are no relevant registrations`() {
            // given
            given(findRelevantRegistrations.forPreviousYear()).willReturn(emptyList())

            // when
            val result = testee.getFormsForPreviousYear()

            // then
            assertThat(result).isEmpty()
        }
    }

    private fun givenUsersOf(vararg registrations: ActivityRegistrationSummary) {
        val users = listOf(user1, user2).associateBy { it.id }
        val userIds = registrations.map { it.userId }.distinct()
        given(userApi.findSummaries(userIds)).willReturn(users.filterKeys(userIds::contains))
    }
}
