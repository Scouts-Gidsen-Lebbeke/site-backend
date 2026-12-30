package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.activity.ActivityRegistrationSummaryTestMother.activityRegistrationSummary
import be.sgl.backend.belcotax.application.DispatchSchemas
import be.sgl.backend.belcotax.domain.DeclarationForm
import be.sgl.backend.belcotax.domain.DeclarationFormTestMother.declarationForm
import be.sgl.backend.belcotax.domain.DispatchLine
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.organization.OrganizationSummaryTestMother.organizationSummary
import be.sgl.backend.organization.RepresentativeTestMother.representative
import be.sgl.backend.people.ContactSummaryTestMother.contactSummary
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.shared.address.AddressTestMother.address
import be.sgl.backend.shared.exception.LocalizedException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.catchThrowableOfType
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import tools.jackson.databind.json.JsonMapper
import java.time.LocalDateTime

@ExtendWith(MockitoExtension::class)
class ValidateDispatchLinesTest {

    @Mock
    lateinit var organizationApi: OrganizationApi

    private val schemas = DispatchSchemas(JsonMapper())
    private val testee = ValidateDispatchLines(schemas)
    private val start = LocalDateTime.of(2026, 7, 1, 10, 0)
    private var ownerKbo = "0417035068"
    private var ownerAddress = address().build()
    private var ownerEmail: String? = "info@scouts.be"

    @BeforeEach
    fun setUp() {
        given(organizationApi.owner()).willAnswer { organizationSummary().name("Scouts Lebbeke").kbo(ownerKbo).address(ownerAddress).email(ownerEmail).mobile("0471234567").build() }
        given(organizationApi.certifier()).willReturn(organizationSummary().name("Certifier").kbo("0123456749").build())
        given(organizationApi.representative()).willReturn(representative().build())
    }

    private fun activity(price: Double = 160.0) = activityRegistrationSummary().price(price).start(start).end(start.plusDays(6)).build()

    private fun form() = declarationForm().activity1(activity())

    private fun linesOf(vararg forms: DeclarationForm) =
        CreateDispatchLines(organizationApi, CreateFicheLine()).execute(forms.toList(), schemas.ficheSchemaId(2026))

    private fun problemsOf(lines: List<DispatchLine>): List<String> {
        val exception = catchThrowableOfType(LocalizedException::class.java) { testee.execute(lines) }
        assertThat(exception).hasMessage("belcotax.service.dispatch.invalid")
        return (exception.params.single() as String).lines()
    }

    @Test
    fun `should accept the lines when all data is valid`() {
        // given
        val lines = linesOf(form().build())

        // when / then
        assertThatCode { testee.execute(lines) }.doesNotThrowAnyException()
    }

    @Test
    fun `should report the period when an amount is zero`() {
        // given
        val form = form().activity1(activity(0.0)).build()

        // when
        val problems = problemsOf(linesOf(form))

        // then
        assertThat(problems).singleElement().asString().contains("Doe John (${form.reference})", "/4101/0/2060")
    }

    @Test
    fun `should report the date when it does not exist`() {
        // given
        val period = mapOf("2055" to "2026-13-01", "2056" to "2026-07-07", "2110" to 7, "2060" to 160)
        val lines = linesOf(form().build())
        val fiche = lines.last().let { it.copy(content = it.content + ("4101" to listOf(period))) }

        // when
        val problems = problemsOf(lines.dropLast(1) + fiche)

        // then
        assertThat(problems).singleElement().asString().contains(fiche.label, "/4101/0/2055")
    }

    @Test
    fun `should report every person when their country is not supported`() {
        // given
        val form = form().address(address().country("XX").build()).build()

        // when
        val problems = problemsOf(linesOf(form))

        // then
        assertThat(problems).hasSize(2).allMatch { "/a" in it }
        assertThat(problems.last()).contains("Doe John")
    }

    @Test
    fun `should report the contact when the owner has no email`() {
        // given
        ownerEmail = null

        // when
        val problems = problemsOf(linesOf(form().build()))

        // then
        assertThat(problems).singleElement().asString().contains("Jan Peeters", "'e'")
    }

    @Test
    fun `should report the child when the parent has the same national number`() {
        // given
        val form = form().parent(contactSummary().nis("15031512383").build()).build()

        // when
        val problems = problemsOf(linesOf(form))

        // then
        assertThat(problems).singleElement().asString().contains("Doe John", "contactName")
    }

    @Test
    fun `should not reveal national numbers when one is invalid`() {
        // given
        val invalidNis = "85991512369"
        val form = form().parent(contactSummary().nis(invalidNis).build()).build()

        // when
        val problems = problemsOf(linesOf(form))

        // then
        assertThat(problems).singleElement().asString().contains("contactName", "/i/ssin").doesNotContain(invalidNis)
    }

    @Test
    fun `should report both members when they have the same national number`() {
        // given
        val otherMember = userSummary().id(2).name("Doe").firstName("Piet").nis("15031512383").build()

        // when
        val problems = problemsOf(linesOf(form().build(), form().user(otherMember).build()))

        // then
        assertThat(problems).singleElement().asString().contains("Doe Piet", "Doe John").doesNotContain("15031512383")
    }

    @Test
    fun `should report the member when a national number has wrong check digits`() {
        // given
        val member = userSummary().name("Doe").firstName("Piet").nis("15031512384").build()

        // when
        val problems = problemsOf(linesOf(form().user(member).build()))

        // then
        assertThat(problems).singleElement().asString().contains("Doe Piet", "rijksregisternummer").doesNotContain("15031512384")
    }

    @Test
    fun `should report the organisation when its kbo number has wrong check digits`() {
        // given
        ownerKbo = "0417035069"

        // when
        val problems = problemsOf(linesOf(form().build()))

        // then
        assertThat(problems).singleElement().asString().contains("Scouts Lebbeke", "ondernemingsnummer")
    }

    @Test
    fun `should report the owner when its address is incomplete`() {
        // given
        ownerAddress = address().street("").build()

        // when
        val problems = problemsOf(linesOf(form().build()))

        // then
        assertThat(problems).singleElement().asString().contains("Scouts Lebbeke", "adres")
    }
}
