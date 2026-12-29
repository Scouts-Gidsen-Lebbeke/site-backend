package be.sgl.backend.people

import be.sgl.backend.shared.Sex
import java.time.LocalDate

object ExternalUserDataTestMother {

    fun externalUserData() = ExternalUserDataBuilder()

    class ExternalUserDataBuilder {
        private var externalId = "externalId"
        private var username: String? = null
        private var name = "lastName"
        private var firstName = "firstName"
        private var email = "firstName.lastName@corp.com"
        private var sex = Sex.UNKNOWN
        private var birthdate: LocalDate = LocalDate.of(2004, 1, 27)
        private var mobile: String? = null
        private var accountNo: String? = null
        private var hasHandicap = false
        private var hasReduction = false
        private var memberId: String? = null
        private val addresses = mutableListOf<ExternalAddress>()
        private val contacts = mutableListOf<ExternalContactData>()

        fun externalId(externalId: String) = apply { this.externalId = externalId }

        fun username(username: String?) = apply { this.username = username }

        fun name(name: String) = apply { this.name = name }

        fun firstName(firstName: String) = apply { this.firstName = firstName }

        fun email(email: String) = apply { this.email = email }

        fun sex(sex: Sex) = apply { this.sex = sex }

        fun birthdate(birthdate: LocalDate) = apply { this.birthdate = birthdate }

        fun mobile(mobile: String?) = apply { this.mobile = mobile }

        fun accountNo(accountNo: String?) = apply { this.accountNo = accountNo }

        fun hasHandicap() = apply { this.hasHandicap = true }

        fun hasReduction() = apply { this.hasReduction = true }

        fun memberId(memberId: String?) = apply { this.memberId = memberId }

        fun addresses(vararg addresses: ExternalAddress) = apply { this.addresses.addAll(addresses) }

        fun contacts(vararg contacts: ExternalContactData) = apply { this.contacts.addAll(contacts) }

        fun build() = ExternalUserData(
            externalId, username, name, firstName, email, sex, birthdate, mobile, accountNo,
            hasHandicap, hasReduction, memberId, addresses.toList(), contacts.toList()
        )
    }
}
