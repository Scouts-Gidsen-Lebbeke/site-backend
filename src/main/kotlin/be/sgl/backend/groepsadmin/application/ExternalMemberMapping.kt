package be.sgl.backend.groepsadmin.application

import be.sgl.backend.groepsadmin.client.model.Adres
import be.sgl.backend.people.ContactRole
import be.sgl.backend.people.ExternalAddress
import be.sgl.backend.people.ExternalContactData
import be.sgl.backend.groepsadmin.client.model.Contact as ExternalContact

fun Adres.toExternalAddress(subPremise: String? = bus) =
    ExternalAddress(id, straat, nummer, subPremise, postcode, gemeente, land, postadres)

fun ExternalContact.toContactData() = ExternalContactData(
    externalId = id,
    firstName = voornaam,
    name = achternaam,
    role = when (rol) {
        ExternalContact.RolEnum.VADER -> ContactRole.FATHER
        ExternalContact.RolEnum.MOEDER -> ContactRole.MOTHER
        ExternalContact.RolEnum.VOOGD -> ContactRole.GUARDIAN
        else -> ContactRole.RESPONSIBLE
    },
    addressExternalId = adres,
    mobile = gsm,
    email = email
)
