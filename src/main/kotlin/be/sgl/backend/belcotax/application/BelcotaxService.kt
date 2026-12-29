package be.sgl.backend.belcotax.application

import be.sgl.backend.belcotax.application.usecase.CreateDispatch
import be.sgl.backend.belcotax.application.usecase.CreateForm
import be.sgl.backend.belcotax.application.usecase.FilterIntoValidFormData
import be.sgl.backend.belcotax.application.usecase.FindRelevantRegistrations
import be.sgl.backend.belcotax.application.usecase.FindRelevantUserRegistrations
import be.sgl.backend.belcotax.domain.DeclarationForm
import be.sgl.backend.belcotax.xml.Verzendingen
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummary
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.exception.UserNotFoundException
import mu.KotlinLogging
import org.springframework.stereotype.Service

@Service
class BelcotaxService(
    private val findRelevantRegistrations: FindRelevantRegistrations,
    private val filterIntoValidFormData: FilterIntoValidFormData,
    private val userApi: UserApi,
    private val findRelevantUserRegistrations: FindRelevantUserRegistrations,
    private val createDispatch: CreateDispatch,
    private val createForm: CreateForm
) {

    private val logger = KotlinLogging.logger {}

    fun getDispatchForPreviousYear(): Verzendingen {
        logger.info { "Creating dispatch for latest fiscal year..." }
        val forms = findValidForms()
        if (forms.isEmpty()) {
            throw LocalizedException("belcotax.service.dispatch.no.activities")
        }
        logger.info { "Mapped registrations to dispatch data, ${forms.size} forms left." }
        return createDispatch.execute(forms)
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
        return findValidForms().groupBy(DeclarationForm::user, createForm::execute)
    }

    private fun findValidForms(): List<DeclarationForm> {
        val registrations = findRelevantRegistrations.forPreviousYear()
        val users = userApi.findSummaries(registrations.map { it.userId }.distinct())
        return registrations.groupBy { it.userId }
            .flatMap { (userId, userRegistrations) -> filterIntoValidFormData.execute(users.getValue(userId), userRegistrations) }
    }
}
