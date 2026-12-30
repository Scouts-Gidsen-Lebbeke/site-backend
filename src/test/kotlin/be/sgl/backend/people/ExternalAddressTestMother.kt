package be.sgl.backend.people

object ExternalAddressTestMother {

    fun externalAddress() = ExternalAddressBuilder()

    class ExternalAddressBuilder {
        private var externalId: String? = "addressExternalId"
        private var street = "Kerkstraat"
        private var number = "1"
        private var subPremise: String? = null
        private var zipcode = "9280"
        private var town = "Lebbeke"
        private var country = "BE"
        private var postalAdress = false
        private var description: String? = null

        fun externalId(externalId: String?) = apply { this.externalId = externalId }

        fun street(street: String) = apply { this.street = street }

        fun number(number: String) = apply { this.number = number }

        fun subPremise(subPremise: String?) = apply { this.subPremise = subPremise }

        fun zipcode(zipcode: String) = apply { this.zipcode = zipcode }

        fun town(town: String) = apply { this.town = town }

        fun country(country: String) = apply { this.country = country }

        fun postalAddress() = apply { this.postalAdress = true }

        fun description(description: String?) = apply { this.description = description }

        fun build() = ExternalAddress(externalId, street, number, subPremise, zipcode, town, country, postalAdress, description)
    }
}
