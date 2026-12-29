package be.sgl.backend.people

object ContactSummaryTestMother {

    fun contactSummary() = ContactSummaryBuilder()

    class ContactSummaryBuilder {
        private var name = "contactName"
        private var firstName = "contactFirstName"
        private var nis: String? = "85031512369"

        fun name(name: String) = apply { this.name = name }

        fun firstName(firstName: String) = apply { this.firstName = firstName }

        fun nis(nis: String?) = apply { this.nis = nis }

        fun build() = ContactSummary(name, firstName, nis)
    }
}
