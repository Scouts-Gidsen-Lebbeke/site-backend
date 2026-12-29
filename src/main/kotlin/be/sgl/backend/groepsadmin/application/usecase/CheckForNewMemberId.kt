package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.ExternalUsecase
import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserProfile
import be.sgl.backend.shared.mail.MailService
import mu.KotlinLogging

@ExternalUsecase
class CheckForNewMemberId(
    private val ledenApi: LedenApi,
    private val userApi: UserApi,
    private val mailService: MailService
) {

    private val logger = KotlinLogging.logger {}

    fun execute(profile: UserProfile, saveAndNotifyUser: Boolean): Boolean {
        logger.info { "Checking if ${profile.username} has a new external member id ..." }
        val externalId = profile.externalId ?: run {
            logger.info { "User is not linked to Groepsadmin" }
            return false
        }
        val newMemberId = ledenApi.getLid(externalId).verbondsgegevens.lidnummer
        if (newMemberId == null) {
            logger.info { "User has no external member id yet" }
            return false
        }
        if (profile.memberId == newMemberId) {
            logger.info { "User is already linked to the same external member id...." }
            return false
        }
        if (!saveAndNotifyUser) {
            logger.info { "User has a new member id $newMemberId, but checked with save flag off" }
            return true
        }
        logger.info { "Saving externally generated member id $newMemberId, linking it internally..." }
        userApi.setMemberId(profile.id, newMemberId)
        val params = mapOf(
            "member" to profile.firstName,
            "memberId" to newMemberId
        )
        mailService.builder()
            .to(profile.email)
            .subject("Bevestiging aanmaak lidnummer")
            .template("member-id-confirmation.html", params)
            .send()
        logger.info { "Sent mail for account creation to user" }
        return true
    }
}
