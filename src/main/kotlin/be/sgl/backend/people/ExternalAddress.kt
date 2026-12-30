package be.sgl.backend.people

data class ExternalAddress(
    val externalId: String?,
    val street: String,
    val number: String,
    val subPremise: String?,
    val zipcode: String,
    val town: String,
    val country: String,
    val postalAdress: Boolean,
    val description: String? = null
)
