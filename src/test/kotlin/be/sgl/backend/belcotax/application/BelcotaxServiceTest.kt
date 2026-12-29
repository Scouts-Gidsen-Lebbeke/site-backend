package be.sgl.backend.belcotax.application

import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.activity.ActivityRegistrationSummaryTestMother.activityRegistrationSummary
import be.sgl.backend.belcotax.application.usecase.CreateDispatch
import be.sgl.backend.belcotax.application.usecase.CreateForm
import be.sgl.backend.belcotax.application.usecase.FilterIntoValidFormData
import be.sgl.backend.belcotax.application.usecase.FindRelevantRegistrations
import be.sgl.backend.belcotax.application.usecase.FindRelevantUserRegistrations
import be.sgl.backend.belcotax.domain.DeclarationFormTestMother.declarationForm
import be.sgl.backend.belcotax.xml.Verzendingen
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
import org.mockito.junit.jupiter.MockitoExtension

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
    lateinit var createDispatch: CreateDispatch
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
    inner class GetDispatchForPreviousYear {

        @Test
        fun `should create a dispatch with the forms of every user when relevant registrations exist`() {
            // given
            val form1 = declarationForm().user(user1).build()
            val form2 = declarationForm().user(user2).build()
            val dispatch = Verzendingen()
            given(findRelevantRegistrations.forPreviousYear()).willReturn(listOf(registration1, registration2, registration3))
            givenUsersOf(registration1, registration2, registration3)
            given(filterIntoValidFormData.execute(user1, listOf(registration1, registration3))).willReturn(listOf(form1))
            given(filterIntoValidFormData.execute(user2, listOf(registration2))).willReturn(listOf(form2))
            given(createDispatch.execute(listOf(form1, form2))).willReturn(dispatch)

            // when
            val result = testee.getDispatchForPreviousYear()

            // then
            assertThat(result).isSameAs(dispatch)
        }

        @Test
        fun `should throw localized exception when no valid forms remain`() {
            // given
            given(findRelevantRegistrations.forPreviousYear()).willReturn(listOf(registration1))
            givenUsersOf(registration1)
            given(filterIntoValidFormData.execute(user1, listOf(registration1))).willReturn(emptyList())

            // when / then
            assertThatThrownBy { testee.getDispatchForPreviousYear() }
                .isInstanceOf(LocalizedException::class.java)
                .hasMessage("belcotax.service.dispatch.no.activities")
            then(createDispatch).shouldHaveNoInteractions()
        }

        @Test
        fun `should throw localized exception when there are no relevant registrations`() {
            // given
            given(findRelevantRegistrations.forPreviousYear()).willReturn(emptyList())

            // when / then
            assertThatThrownBy { testee.getDispatchForPreviousYear() }
                .isInstanceOf(LocalizedException::class.java)
                .hasMessage("belcotax.service.dispatch.no.activities")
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
