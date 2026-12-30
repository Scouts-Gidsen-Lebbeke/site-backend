package be.sgl.backend.belcotax.application

import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.belcotax.application.usecase.CreateDispatchLines
import be.sgl.backend.belcotax.application.usecase.CreateForm
import be.sgl.backend.belcotax.application.usecase.FilterIntoValidFormData
import be.sgl.backend.belcotax.application.usecase.FindRelevantRegistrations
import be.sgl.backend.belcotax.application.usecase.FindRelevantUserRegistrations
import be.sgl.backend.belcotax.application.usecase.ValidateDispatchLines
import be.sgl.backend.belcotax.domain.DeclarationForm
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummary
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.exception.UserNotFoundException
import mu.KotlinLogging
import org.springframework.stereotype.Service
import tools.jackson.databind.json.JsonMapper

@Service
class BelcotaxService(
    private val findRelevantRegistrations: FindRelevantRegistrations,
    private val filterIntoValidFormData: FilterIntoValidFormData,
    private val userApi: UserApi,
    private val findRelevantUserRegistrations: FindRelevantUserRegistrations,
    private val createDispatchLines: CreateDispatchLines,
    private val validateDispatchLines: ValidateDispatchLines,
    private val dispatchSchemas: DispatchSchemas,
    private val createForm: CreateForm,
    private val jsonMapper: JsonMapper
) {

    private val logger = KotlinLogging.logger {}

    fun getDispatch(year: Int): ByteArray {
        logger.info { "Creating dispatch for fiscal year $year..." }
        val ficheSchemaId = dispatchSchemas.ficheSchemaId(year)
        val forms = createValidForms(findRelevantRegistrations.forYear(year))
        if (forms.isEmpty()) {
            throw LocalizedException("belcotax.service.dispatch.no.activities")
        }
        logger.info { "Mapped registrations to dispatch data, ${forms.size} forms left." }
        val lines = createDispatchLines.execute(forms, ficheSchemaId)
        validateDispatchLines.execute(lines)
        return lines.joinToString("") { "${jsonMapper.writeValueAsString(it.content)}\n" }.toByteArray()
    }

    fun getFormsForUserAndPreviousYear(username: String): List<ByteArray> {
        val user = userApi.findSummaryByUsername(username) ?: throw UserNotFoundException(username)
        val registrations = findRelevantUserRegistrations.forPreviousYear(user)
        val forms = filterIntoValidFormData.execute(user, registrations)
        if (forms.isEmpty()) {
            throw LocalizedException("belcotax.service.forms.user.no.activities")
        }
        return forms.map(createForm::execute)
    }

    fun getFormsForPreviousYear(): Map<UserSummary, List<ByteArray>> {
        logger.info { "Creating forms for latest fiscal year..." }
        return createValidForms(findRelevantRegistrations.forPreviousYear()).groupBy(DeclarationForm::user, createForm::execute)
    }

    private fun createValidForms(registrations: List<ActivityRegistrationSummary>): List<DeclarationForm> {
        val users = userApi.findSummaries(registrations.map { it.userId }.distinct())
        return registrations.groupBy { it.userId }
            .flatMap { (userId, userRegistrations) -> filterIntoValidFormData.execute(users.getValue(userId), userRegistrations) }
    }
}
