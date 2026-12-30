package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.repository.EventRegistrationRepository
import be.sgl.backend.shared.exception.EventRegistrationNotFoundException
import be.sgl.backend.shared.mail.MailService
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging
import java.time.LocalDateTime

@Usecase
class CompleteEventRegistration(
    private val registrationRepository: EventRegistrationRepository,
    private val mailService: MailService
) {

    private val logger = KotlinLogging.logger {}

    fun execute(id: Int) {
        logger.info { "Marking registration #$id as completed..." }
        val registration = registrationRepository.findById(id).orElseThrow { EventRegistrationNotFoundException() }
        check(registration.paid) { "Only a paid event can be marked as completed!" }
        if (registration.completed) {
            logger.warn { "Registration is already marked as completed!" }
            return
        }
        check(registration.subscribable.start.minusHours(1).isBefore(LocalDateTime.now())) { "Registrations can only be completed starting one hour before the event!" }
        registration.completed = true
        registrationRepository.save(registration)
        if (registration.subscribable.sendCompleteConfirmation) {
            logger.info { "Linked event requires completion confirmation, sending mail..." }
            val params = mapOf(
                "customer" to "${registration.firstName} ${registration.name}",
                "eventName" to registration.subscribable.name
            )
            val mailBuilder = mailService.builder()
                .to(registration.email)
                .subject("Afwerking registratie")
                .template("event-completion.html", params)
            registration.subscribable.communicationCC?.let { mailBuilder.cc(it) }
            mailBuilder.send()
        }
        logger.info { "Registration #$id successfully marked as completed" }
    }
}
