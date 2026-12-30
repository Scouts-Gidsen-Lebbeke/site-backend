package be.sgl.backend.people.application

import be.sgl.backend.people.ExternalAddress
import be.sgl.backend.shared.address.Address

internal fun Address.updateFrom(external: ExternalAddress) = apply {
    externalId = external.externalId
    street = external.street
    number = external.number
    subPremise = external.subPremise
    zipcode = external.zipcode
    town = external.town
    country = external.country
    postalAdress = external.postalAdress
}

internal fun Address.toExternalAddress() =
    ExternalAddress(externalId, street, number, subPremise, zipcode, town, country, postalAdress, description)
