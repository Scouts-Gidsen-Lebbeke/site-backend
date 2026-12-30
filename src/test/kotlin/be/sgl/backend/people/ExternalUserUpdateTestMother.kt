package be.sgl.backend.people

object ExternalUserUpdateTestMother {

    fun externalUserUpdate() = ExternalUserUpdateBuilder()

    class ExternalUserUpdateBuilder {
        private var mobile: String? = null
        private var accountNo: String? = null
        private var memberId: String? = null
        private val addresses = mutableListOf<ExternalAddress>()
        private val contacts = mutableListOf<ExternalContactData>()

        fun mobile(mobile: String?) = apply { this.mobile = mobile }

        fun accountNo(accountNo: String?) = apply { this.accountNo = accountNo }

        fun memberId(memberId: String?) = apply { this.memberId = memberId }

        fun addresses(vararg addresses: ExternalAddress) = apply { this.addresses.addAll(addresses) }

        fun contacts(vararg contacts: ExternalContactData) = apply { this.contacts.addAll(contacts) }

        fun build() = ExternalUserUpdate(mobile, accountNo, memberId, addresses.toList(), contacts.toList())
    }
}
