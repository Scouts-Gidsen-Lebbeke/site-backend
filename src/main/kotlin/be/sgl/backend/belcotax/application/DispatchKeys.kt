package be.sgl.backend.belcotax.application

internal fun organisationKey(kbo: String) = "ORG-$kbo"

internal fun contactKey(kbo: String) = "CONTACT-$kbo"

internal fun personKey(nis: String?) = "PERSON-$nis"
