package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.asBelcotaxDate
import be.sgl.backend.belcotax.application.assertLength
import be.sgl.backend.belcotax.application.assertMaxLength
import be.sgl.backend.belcotax.application.escaped
import be.sgl.backend.belcotax.application.toCountryCode
import be.sgl.backend.belcotax.domain.DeclarationForm
import be.sgl.backend.belcotax.xml.Aangifte
import be.sgl.backend.belcotax.xml.Aangiften
import be.sgl.backend.belcotax.xml.Opgaven
import be.sgl.backend.belcotax.xml.Verzending
import be.sgl.backend.belcotax.xml.Verzendingen
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.shared.util.Usecase
import org.springframework.context.i18n.LocaleContextHolder
import java.time.LocalDate

@Usecase
class CreateDispatch(
    private val organizationApi: OrganizationApi,
    private val createFiche: CreateFiche
) {

    /**
     * Generate the dispatch for the listed [forms] in the official [Verzendingen] format.
     * Only the validity relevant for this specific dispatch is enforced.
     * This means that some things are NOT checked here:
     *  - The logical grouping of declarations on members in chunks of four.
     *  - The age restriction of participating members.
     *  - The validity of nis numbers (both on organization level and on user level).
     */
    fun execute(forms: List<DeclarationForm>, previous: String? = null) : Verzendingen {
        check(forms.isNotEmpty()) { "At least one declaration should be present!" }
        val owner = organizationApi.owner()
        val representative = organizationApi.representative()
        val certifier = organizationApi.certifier()
        val dispatch = Verzending()
        dispatch.v0002Inkomstenjaar = forms.first().year
        dispatch.v0010Bestandtype = "BELCOTAX"
        dispatch.v0011Aanmaakdatum = LocalDate.now().asBelcotaxDate()
        // dispatch.v0012Sequentieelnr => Not used for this form
        // dispatch.v0013Hoofdkantoor => Not used for this form
        dispatch.v0014Naam = owner.name.escaped().assertMaxLength("organization name", 41)
        dispatch.v0015Adres = owner.address.getStreetAdress().assertMaxLength("street address", 32)
        val zipcode = owner.address.zipcode
        if (owner.address.country == "BE") {
            dispatch.v0016Postcode = zipcode.assertLength("organization zipcode", 4)
        } else {
            dispatch.v0027Postcodebuitenl = zipcode.assertLength("organization zipcode", 12)
        }
        dispatch.v0017Gemeente = owner.address.town.assertMaxLength("organization town", 27)
        dispatch.v0018Telefoonnummer = owner.mobile?.assertMaxLength("organization phone number", 12)
        // dispatch.v0019Faxnummer => outdated
        dispatch.v0020Identificatie = "BConv86" // Identify as their shitty mapping application
        dispatch.v0021Contactpersoon = representative.fullName.assertMaxLength("representative", 34)
        dispatch.v0022Taalcode = getCurrentUserLanguage()
        dispatch.v0023Emailadres = owner.email?.assertMaxLength("organization phone number", 44)
        dispatch.v0024Nationaalnr = owner.kbo.assertLength("organization national number", 10)
        dispatch.v0025Typeenvoi = previous?.let { "1" } ?: "0"
        dispatch.v0026Referte = previous
        dispatch.v0028Landwoonplaats = owner.address.country.toCountryCode()
        // dispatch.v0030Nationaalnummer => outdated
        dispatch.aangiften = Aangiften()
        dispatch.aangiften.aangifte.add(Aangifte().apply {
            a1002Inkomstenjaar = dispatch.v0002Inkomstenjaar
            // a1003Gewestdirectie => Not used for this form
            // a1004Ontvangkantoor => Not used for this form
            a1005Registratienummer = dispatch.v0024Nationaalnr
            // a1007Division => Not used for this form
            // a1010Schrappingcode => Not used for this form
            a1017Telefoonnummer = dispatch.v0018Telefoonnummer
            // a1018Faxnummer = dispatch.v0019Faxnummer
            a1019Contactpersoon = dispatch.v0021Contactpersoon
            a1020Taalcode = dispatch.v0022Taalcode
            if (a1020Taalcode == "1") {
                a1011Naamnl1 = dispatch.v0014Naam.take(28)
                a1012Naamnl2 = dispatch.v0014Naam.takeIf { it.length > 28 }?.substring(28)
                a1013Adresnl = dispatch.v0015Adres
                a1015Gemeente = dispatch.v0017Gemeente
            } else if (a1020Taalcode == "2") {
                a1027Naamfr1 = dispatch.v0014Naam.take(28)
                a1028Naamfr2 = dispatch.v0014Naam.takeIf { it.length > 28 }?.substring(28)
                a1029Adresfr = dispatch.v0015Adres
                a1030Gemeentefr = dispatch.v0017Gemeente
            } else {
                a1032Naamde1 = dispatch.v0014Naam.take(28)
                a1033Naamde2 = dispatch.v0014Naam.takeIf { it.length > 28 }?.substring(28)
                a1034Adresde = dispatch.v0015Adres
                a1035Gemeentede = dispatch.v0017Gemeente
            }
            a1014Postcodebelgisch = dispatch.v0016Postcode
            a1016Landwoonplaats = dispatch.v0028Landwoonplaats
            a1026Postcodebuitenl = dispatch.v0027Postcodebuitenl
            // a1021Ontvangkantoor => Not used for this form
            // a1022Naamtaxatiedienst => Not used for this form
            // a1023Taxatiedienst => Not used for this form
            // a1024Bijkantoor => Not used for this form
            // a1025Aansluitingsnr => Not used for this form
            // a1031Taalfr => One language is more than enough
            // a1036Taalde => One language is more than enough
            // a1037Nationaalnr => Only used for personal dispatches
            a1038Emailadres = dispatch.v0023Emailadres
            // a1039Foreignvat => Not used for this form
            opgaven = Opgaven()
            opgaven.opgave32500OrOpgave32501OrOpgave32510.addAll(forms.mapIndexed { index, formDTO ->
                createFiche.execute(index, formDTO, certifier, dispatch.v0024Nationaalnr)
            })
            r8002Inkomstenjaar = a1002Inkomstenjaar
            // r8003Gewestelijkedirectie => Not used for this form
            // r8004Ontvangkantoor => Not used for this form
            r8005Registratienummer = a1005Registratienummer
            // r8007Division => Not used for this form
            r8010Aantalrecords = (forms.size + 2).toString() // Don't search an explanation
            r8011Controletotaal = (forms.size * (forms.size - 1) / 2).toString() // Sum of all sequence numbers
            r8012Controletotaal = forms.sumOf { it.totalPrice * 2 }.toString() // Sum of all f86_2059_totaalcontrole fields
            r8013Totaalvoorheffingen = "0" // Don't search an explanation
        })
        dispatch.r9002Inkomstenjaar = dispatch.v0002Inkomstenjaar
        dispatch.r9010Aantallogbestanden = "3" // Don't search an explanation
        dispatch.r9011Totaalaantalrecords = (forms.size + 4).toString() // Don't search an explanation
        dispatch.aangiften.aangifte[0].let { // since we use only one declaration in each dispatch
            dispatch.r9012Controletotaal = it.r8011Controletotaal
            dispatch.r9013Controletotaal = it.r8012Controletotaal
            dispatch.r9014Controletotaal = it.r8013Totaalvoorheffingen
        }
        return Verzendingen().apply { verzending = dispatch }
    }

    private fun getCurrentUserLanguage() = when (LocaleContextHolder.getLocale().language) {
        "de" -> "3"
        "fr" -> "2"
        else -> "1"
    }
}
