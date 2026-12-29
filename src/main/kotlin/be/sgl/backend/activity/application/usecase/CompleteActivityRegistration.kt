package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.ActivityRegistrationNotFoundException
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import java.time.LocalDateTime

@Usecase
class CompleteActivityRegistration(
    private val registrationRepository: ActivityRegistrationRepository,
    private val mailService: MailService,
    private val userApi: UserApi
) {

    private val logger = KotlinLogging.logger {}

    fun execute(id: Int) {
        logger.info { "Marking registration #$id as completed..." }
        val registration = registrationRepository.findById(id).orElseThrow { ActivityRegistrationNotFoundException() }
        check(registration.paid) { "Only a paid activity can be marked as completed!" }
        if (registration.completed) {
            logger.warn { "Registration is already marked as completed!" }
            return
        }
        check(registration.start.minusHours(1).isBefore(LocalDateTime.now())) { "Registrations can only be completed starting one hour before the activity!" }
        registration.completed = true
        registrationRepository.save(registration)
        if (registration.subscribable.sendCompleteConfirmation) {
            logger.info { "Linked activity requires completion confirmation, sending mail..." }
            val user = userApi.findSummary(registration.userId) ?: throw UserNotFoundException("#${registration.userId}")
            val params = mapOf(
                "member" to user.firstName,
                "activityName" to registration.subscribable.name
            )
            val mailBuilder = mailService.builder()
                .to(user.email)
                .subject("Afwerking inschrijving")
                .template("activity-completion.html", params)
            registration.subscribable.communicationCC?.let { mailBuilder.cc(it) }
            mailBuilder.send()
        }
        logger.info { "Registration #$id successfully marked as completed" }
    }
}
