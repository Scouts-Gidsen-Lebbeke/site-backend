package be.sgl.backend.organization

import be.sgl.backend.shared.address.Address
import be.sgl.backend.shared.address.AddressTestMother

object OrganizationSummaryTestMother {

    fun organizationSummary() = OrganizationSummaryBuilder()

    class OrganizationSummaryBuilder {
        private var name = "organizationName"
        private var address = AddressTestMother.address().build()
        private var email: String? = null
        private var mobile: String? = null
        private var kbo: String? = "0123456749"

        fun name(name: String) = apply { this.name = name }

        fun address(address: Address) = apply { this.address = address }

        fun email(email: String?) = apply { this.email = email }

        fun mobile(mobile: String?) = apply { this.mobile = mobile }

        fun kbo(kbo: String?) = apply { this.kbo = kbo }

        fun build() = OrganizationSummary(name, address, email, mobile, kbo)
    }
}
