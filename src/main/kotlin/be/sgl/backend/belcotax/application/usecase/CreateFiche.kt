package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.asBelcotaxDate
import be.sgl.backend.belcotax.application.assertLength
import be.sgl.backend.belcotax.application.assertMaxLength
import be.sgl.backend.belcotax.application.escaped
import be.sgl.backend.belcotax.application.pricePrecision
import be.sgl.backend.belcotax.application.toCountryCode
import be.sgl.backend.belcotax.domain.DeclarationForm
import be.sgl.backend.belcotax.xml.Fiche28186
import be.sgl.backend.organization.OrganizationSummary
import be.sgl.backend.shared.util.Usecase

@Usecase
class CreateFiche {

    fun execute(index: Int, formDTO: DeclarationForm, certifier: OrganizationSummary, nis: String) = Fiche28186().apply {
        f2002Inkomstenjaar = formDTO.year
        // f2003Gewestdirectie => Not used for this form
        // f2004Ontvangkantoor => Not used for this form
        f2005Registratienummer = nis
        // f2007Division => Not used for this form
        f2008Typefiche = "28186"
        f2009Volgnummer = index.toString()
        f2010Referentie = formDTO.id
        f2011Nationaalnr = formDTO.parent.nis.assertLength("parent nis number for $f2010Referentie", 11)
        f2012Geboortedatum = f2011Nationaalnr.birthdateFromNis(f2002Inkomstenjaar)
        f2013Naam = formDTO.parent.name.assertMaxLength("parent name for $f2010Referentie", 41)
        // f2014Naampartner => Not used for this form
        f2015Adres = formDTO.address.getStreetAdress().assertMaxLength("street address for $f2010Referentie", 32)
        if (formDTO.address.country == "BE") {
            f2016Postcodebelgisch = formDTO.address.zipcode.assertLength("zipcode for $f2010Referentie", 4)
        } else {
            f2112Buitenlandspostnummer = formDTO.address.zipcode.assertLength("zipcode for $f2010Referentie", 12)
        }
        f2017Gemeente = formDTO.address.town.assertMaxLength("town for $f2010Referentie", 27)
        f2018Landwoonplaats = formDTO.address.country.toCountryCode()
        // f2019Burgerlijkstand => Not used for this form
        // f2020Echtgenote => Not used for this form
        // f2021Aantalkinderen => Not used for this form
        // f2022Anderentlaste => Not used for this form
        // f2023Diverse => Not used for this form
        // f2024Echtgehandicapt => Not used for this form
        // f2026Verkrghandicap => Not used for this form
        // f2027Taalcode => Not used for this form
        // f2028Typetraitement => Not used for this form
        // f2029Enkelopgave325 => Not used for this form
        // f2105Birthplace => Not used for this form
        f2114Voornamen = formDTO.parent.firstName.assertMaxLength("parent first name for $f2010Referentie", 30)
        f862031Certificationautorisation = "2" // Local association
        f862055Begindate1 = formDTO.activity1.start.asBelcotaxDate()
        f862056Enddate1 = formDTO.activity1.end.asBelcotaxDate()
        f862059Totaalcontrole = (2 * formDTO.totalPrice).toString()
        f862060Amount1 = formDTO.activity1.price.pricePrecision()
        f862061Amount2 = formDTO.activity2?.price.pricePrecision()
        f862062Amount3 = formDTO.activity3?.price.pricePrecision()
        f862063Amount4 = formDTO.activity4?.price.pricePrecision()
        f862064Totalamount = formDTO.totalPrice.toString()
        f862093Begindate2 = formDTO.activity2?.start?.asBelcotaxDate()
        f862100Certifierpostnr = certifier.address.zipcode.assertLength("certifier zipcode", 4) // Only belgian certifiers are allowed
        f862101Childcountry = f2018Landwoonplaats // This should be correct for 99.9% of all cases
        f862102Childaddress = f2015Adres // This should be correct for 99.9% of all cases
        f862106Childname = formDTO.user.name.assertMaxLength("child name for $f2010Referentie", 41)
        f862107Childfirstname = formDTO.user.firstName.assertMaxLength("child first name for $f2010Referentie", 30)
        f862109Certifiercbenumber = certifier.kbo.assertLength("organization national number", 10)
        f862110Numberofday1 = formDTO.activity1.calculateDays().toString()
        f862111Dailytariff1 = formDTO.dailyPrice(formDTO.activity1).pricePrecision()
        f862113Numberofday2 = formDTO.activity2?.calculateDays()?.toString()
        f862115Dailytariff2 = formDTO.dailyPrice(formDTO.activity2).pricePrecision()
        f862116Numberofday3 = formDTO.activity3?.calculateDays()?.toString()
        f862117Dailytariff3 = formDTO.dailyPrice(formDTO.activity3).pricePrecision()
        f862119Numberofday4 = formDTO.activity4?.calculateDays()?.toString()
        f862120Dailytariff4 = formDTO.dailyPrice(formDTO.activity4).pricePrecision()
        f862139Childpostnr = f2016Postcodebelgisch ?: f2112Buitenlandspostnummer // This should be correct for 99.9% of all cases
        f862140Childmunicipality = f2017Gemeente // This should be correct for 99.9% of all cases
        f862144Enddate2 = formDTO.activity2?.end?.asBelcotaxDate()
        f862153Nnchild = formDTO.user.nis.assertLength("child nis number for $f2010Referentie", 11)
        f862154Certifiermunicipality = certifier.address.town.assertMaxLength("certifier town", 27)
        f862155Certifiername = certifier.name.escaped().assertMaxLength("certifier name", 41)
        f862156Certifieradres = certifier.address.getStreetAdress().assertMaxLength("certifier street address", 32)
        f862157Begindate3 = formDTO.activity3?.start?.asBelcotaxDate()
        f862158Enddate3 = formDTO.activity3?.end?.asBelcotaxDate()
        f862161Begindate4 = formDTO.activity4?.start?.asBelcotaxDate()
        f862162Enddate4 = formDTO.activity4?.end?.asBelcotaxDate()
        f862163Childbirthdate = formDTO.user.birthdate.asBelcotaxDate()
        // f862164Beginvaliditycertification => Not required, and assume the organisation is certified the whole year
        // f862171Endvaliditycertification => Not required, and assume the organisation is certified the whole year
    }

    private fun String.birthdateFromNis(formYear: String): String {
        val day = substring(4, 6)
        val month = substring(2, 4)
        val year = substring(0, 2)
        val yearPrefix = if (formYear.substring(2).toInt() > year.toInt()) {
            formYear.substring(0, 2)
        } else {
            formYear.substring(0, 2).toInt().minus(1).toString()
        }
        return "$day-$month-$yearPrefix$year"
    }
}
