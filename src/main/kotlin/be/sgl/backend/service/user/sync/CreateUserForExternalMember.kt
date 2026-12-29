package be.sgl.backend.service.user.sync

import be.sgl.backend.access.AccessApi
import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.groepsadmin.client.model.FunctieInstantie
import be.sgl.backend.groepsadmin.client.model.PersoonsGegevens
import be.sgl.backend.organization.domain.Role
import be.sgl.backend.organization.domain.RoleRepository
import be.sgl.backend.people.ExternalUserData
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.Sex
import mu.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime

@ExternalUsecase
class CreateUserForExternalMember(
    private val ledenApi: LedenApi,
    private val userApi: UserApi,
    @Value("\${organization.external.id}")
    private var externalOrganizationId: String,
    private val roleRepository: RoleRepository,
    private val accessApi: AccessApi
) {

    private val logger = KotlinLogging.logger {}

    @Transactional
    fun execute(externalId: String): Int {
        logger.info { "Creating new user based on external id $externalId..." }
        val externalMember = ledenApi.getLid(externalId)
        val roles = externalMember.functies.mapNotNull(::translateFunction)
        val userId = userApi.createFromExternal(ExternalUserData(
            externalId = externalMember.id,
            username = externalMember.gebruikersnaam,
            name = externalMember.vgagegevens.achternaam,
            firstName = externalMember.vgagegevens.voornaam,
            email = externalMember.email,
            sex = when (externalMember.persoonsgegevens.geslacht) {
                PersoonsGegevens.GeslachtEnum.MAN -> Sex.MALE
                PersoonsGegevens.GeslachtEnum.VROUW -> Sex.FEMALE
                else -> Sex.UNKNOWN
            },
            birthdate = externalMember.vgagegevens.geboortedatum,
            mobile = externalMember.persoonsgegevens.gsm,
            accountNo = externalMember.persoonsgegevens.rekeningnummer,
            hasHandicap = externalMember.vgagegevens.beperking,
            hasReduction = externalMember.vgagegevens.verminderdlidgeld,
            memberId = externalMember.verbondsgegevens.lidnummer,
            addresses = externalMember.adressen.map { it.toExternalAddress() },
            contacts = externalMember.contacten.map { it.toContactData() }
        ))
        roles.forEach { accessApi.assign(userId, it.id!!) }
        return userId
    }

    private fun translateFunction(function: FunctieInstantie): Role? {
        if (function.groep != externalOrganizationId) return null
        if (function.einde?.isBefore(OffsetDateTime.now()) == true) return null
        return roleRepository.getRoleByExternalIdEquals(function.functie)
    }
}
