package be.sgl.backend.service.belcotax

import be.sgl.backend.dto.DeclarationForm
import be.sgl.backend.people.domain.User
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.exception.UserNotFoundException
import generated.Verzendingen
import mu.KotlinLogging
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class BelcotaxService(
    private val findRelevantRegistrations: FindRelevantRegistrations,
    private val filterIntoValidFormData: FilterIntoValidFormData,
    private val userRepository: UserRepository,
    private val findRelevantUserRegistrations: FindRelevantUserRegistrations,
    private val dispatchService: DispatchService,
    private val formService: FormService,
    private val mailService: MailService
) {

    private val logger = KotlinLogging.logger {}

    fun getDispatchForPreviousYear(): Verzendingen {
        logger.info { "Creating dispatch for latest fiscal year..." }
        val forms = findValidForms()
        if (forms.isEmpty()) {
            throw LocalizedException("belcotax.service.dispatch.no.activities")
        }
        logger.info { "Mapped registrations to dispatch data, ${forms.size} forms left." }
        return dispatchService.createDispatch(forms)
    }

    fun getFormsForUserAndPreviousYear(username: String): List<ByteArray> {
        val user = userRepository.findByUsername(username) ?: throw UserNotFoundException(username)
        val registrations = findRelevantUserRegistrations.forPreviousYear(user)
        val forms = filterIntoValidFormData.execute(user, registrations)
        if (forms.isEmpty()) {
            throw LocalizedException("belcotax.service.forms.user.no.activities")
        }
        return forms.map(formService::createForm)
    }

    fun getFormsForPreviousYear(): Map<User, List<ByteArray>> {
        logger.info { "Creating forms for latest fiscal year..." }
        return findValidForms().groupBy(DeclarationForm::user, formService::createForm)
    }

    private fun findValidForms(): List<DeclarationForm> {
        val registrations = findRelevantRegistrations.forPreviousYear()
        val users = userRepository.findAllById(registrations.map { it.userId }.distinct()).associateBy { it.id!! }
        return registrations.groupBy { it.userId }
            .flatMap { (userId, userRegistrations) -> filterIntoValidFormData.execute(users.getValue(userId), userRegistrations) }
    }

    fun mailFormsToUser(user: User, forms: List<ByteArray>) {
        val fiscalYear = LocalDateTime.now().year - 1
        val params = mapOf(
            "member" to user.firstName,
            "fiscalYear" to fiscalYear
        )
        val mailBuilder = mailService.builder()
            .to(user.email)
            .subject("Fiscaal attest kinderopvang $fiscalYear")
            .template("declaration-form-confirmation.html", params)
        forms.forEach { mailBuilder.addAttachment(it, "form.pdf", "application/pdf") }
        mailBuilder.send()
    }
}