package be.sgl.backend.people

object ExternalContactDataTestMother {

    fun externalContactData() = ExternalContactDataBuilder()

    class ExternalContactDataBuilder {
        private var externalId = "contactExternalId"
        private var firstName = "contactFirstName"
        private var name = "contactName"
        private var role = ContactRole.MOTHER
        private var addressExternalId: String? = null
        private var mobile: String? = null
        private var email: String? = null

        fun externalId(externalId: String) = apply { this.externalId = externalId }

        fun firstName(firstName: String) = apply { this.firstName = firstName }

        fun name(name: String) = apply { this.name = name }

        fun role(role: ContactRole) = apply { this.role = role }

        fun addressExternalId(addressExternalId: String?) = apply { this.addressExternalId = addressExternalId }

        fun mobile(mobile: String?) = apply { this.mobile = mobile }

        fun email(email: String?) = apply { this.email = email }

        fun build() = ExternalContactData(externalId, firstName, name, role, addressExternalId, mobile, email)
    }
}
