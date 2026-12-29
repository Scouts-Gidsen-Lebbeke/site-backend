package be.sgl.backend.groepsadmin.application

import be.sgl.backend.groepsadmin.client.api.LidaanvragenApi
import be.sgl.backend.groepsadmin.client.model.Adres
import be.sgl.backend.groepsadmin.client.model.Lid
import be.sgl.backend.groepsadmin.client.model.LidAanvraag
import be.sgl.backend.groepsadmin.client.model.PersoonsGegevens
import be.sgl.backend.groepsadmin.client.model.VgaGegevens
import be.sgl.backend.people.ExternalAddress
import be.sgl.backend.people.RegistrationAcceptor
import be.sgl.backend.people.UserProfile
import be.sgl.backend.shared.Sex
import be.sgl.backend.shared.util.ForExternalOrganization
import mu.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service

@Service
@ForExternalOrganization
class GroepsadminRegistrationAcceptor(
    @Value("\${organization.external.id}")
    private val externalOrganizationId: String,
    private val lidaanvragenApi: LidaanvragenApi
) : RegistrationAcceptor {

    private val logger = KotlinLogging.logger {}

    override fun accept(profile: UserProfile) {
        logger.debug { "Accepting registration for user ${profile.id}..." }
        val address = profile.addresses.first()
        val lidAanvraag = LidAanvraag().apply {
            groepsnummer = externalOrganizationId
            opmerkingen = "Generated via sgl-backend"
            voornaam = profile.firstName
            achternaam = profile.name
            geboortedatum = profile.birthdate
            persoonsgegevens = PersoonsGegevens().apply {
                geslacht = profile.sex.toDto()
                gsm = profile.mobile
            }
            email = profile.email
            adres = address.toAdres()
            verminderdlidgeld = profile.hasReduction
        }
        lidaanvragenApi.postNieuweAanvragen(lidAanvraag)
        logger.debug { "External registration finished: request created and ready to be approved!" }
    }

    companion object {

        fun UserProfile.toLid() = Lid().apply {
            persoonsgegevens = PersoonsGegevens().apply {
                geslacht = sex.toDto()
                gsm = mobile
                rekeningnummer = accountNo
                rijksregisternummer = nis
            }
            vgagegevens = VgaGegevens().apply {
                voornaam = firstName
                achternaam = name
                beperking = hasHandicap
                verminderdlidgeld = hasReduction
                geboortedatum = birthdate
                verhoogdekinderbijslag = false
            }
            email = this@toLid.email
            adressen = addresses.map { it.toAdres() }
        }

        fun ExternalAddress.toAdres() = Adres().apply {
            id = externalId
            land = country
            postcode = zipcode
            gemeente = town
            straat = street
            nummer = number
            bus = subPremise
            postadres = postalAdress
            omschrijving = description
            status = Adres.StatusEnum.NORMAAL
        }

        fun Sex.toDto(): PersoonsGegevens.GeslachtEnum {
            return when (this) {
                Sex.MALE -> PersoonsGegevens.GeslachtEnum.MAN
                Sex.FEMALE -> PersoonsGegevens.GeslachtEnum.VROUW
                else -> PersoonsGegevens.GeslachtEnum.ANDERE
            }
        }
    }
}
