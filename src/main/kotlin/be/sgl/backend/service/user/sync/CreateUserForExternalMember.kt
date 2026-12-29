package be.sgl.backend.service.user.sync

import be.sgl.backend.access.AccessApi
import be.sgl.backend.shared.Sex
import be.sgl.backend.shared.address.Address
import be.sgl.backend.people.domain.*
import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.groepsadmin.client.model.FunctieInstantie
import be.sgl.backend.groepsadmin.client.model.PersoonsGegevens
import be.sgl.backend.organization.domain.Role
import be.sgl.backend.organization.domain.RoleRepository
import be.sgl.backend.people.domain.ContactRepository
import be.sgl.backend.people.domain.UserRepository
import jakarta.persistence.EntityManager
import mu.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime

@ExternalUsecase
class CreateUserForExternalMember(
    private val ledenApi: LedenApi,
    private val userRepository: UserRepository,
    @Value("\${organization.external.id}")
    private var externalOrganizationId: String,
    private val roleRepository: RoleRepository,
    private val contactRepository: ContactRepository,
    private val accessApi: AccessApi,
    private val entityManager: EntityManager
) {

    private val logger = KotlinLogging.logger {}

    @Transactional
    fun execute(externalId: String): User {
        logger.info { "Creating new user based on external id $externalId..." }
        val externalMember = ledenApi.getLid(externalId)
        val roles = externalMember.functies.mapNotNull(::translateFunction)
        var newUser = User().apply {
            this.externalId = externalMember.id
            name = externalMember.vgagegevens.achternaam
            firstName = externalMember.vgagegevens.voornaam
            email = externalMember.email
            sex = when(externalMember.persoonsgegevens.geslacht) {
                PersoonsGegevens.GeslachtEnum.MAN -> Sex.MALE
                PersoonsGegevens.GeslachtEnum.VROUW -> Sex.FEMALE
                else -> Sex.UNKNOWN
            }
            username = externalMember.gebruikersnaam
            mobile = externalMember.persoonsgegevens.gsm
            hasHandicap = externalMember.vgagegevens.beperking
            hasReduction = externalMember.vgagegevens.verminderdlidgeld
            accountNo = externalMember.persoonsgegevens.rekeningnummer
            birthdate = externalMember.vgagegevens.geboortedatum
            memberId = externalMember.verbondsgegevens.lidnummer
            addresses.addAll(externalMember.adressen.map { a -> Address().apply {
                this.externalId = a.id
                street = a.straat
                number = a.nummer
                subPremise = a.bus
                zipcode = a.postcode
                town = a.gemeente
                country = a.land
                postalAdress = a.postadres
            } } )
        }
        newUser = userRepository.save(newUser)
        if (roles.isNotEmpty()) {
            roles.forEach { accessApi.assign(newUser.id!!, it.id!!) }
            entityManager.flush()
            entityManager.refresh(newUser)
        }
        externalMember.contacten.map { Contact().updateFrom(it, newUser) }.forEach(contactRepository::save)
        return newUser
    }

    private fun translateFunction(function: FunctieInstantie): Role? {
        if (function.groep != externalOrganizationId) return null
        if (function.einde?.isBefore(OffsetDateTime.now()) == true) return null
        return roleRepository.getRoleByExternalIdEquals(function.functie)
    }
}