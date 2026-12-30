package be.sgl.backend.people

import be.sgl.backend.shared.Sex
import java.time.LocalDate

object UserProfileTestMother {

    fun userProfile() = UserProfileBuilder()

    class UserProfileBuilder {
        private var id = 1
        private var username: String? = null
        private var externalId: String? = null
        private var memberId: String? = null
        private var name = "lastName"
        private var firstName = "firstName"
        private var email = "firstName.lastName@corp.com"
        private var birthdate: LocalDate = LocalDate.of(2004, 1, 27)
        private var sex = Sex.UNKNOWN
        private var mobile: String? = null
        private var accountNo: String? = null
        private var nis: String? = null
        private var hasHandicap = false
        private var hasReduction = false
        private val addresses = mutableListOf<ExternalAddress>()

        fun id(id: Int) = apply { this.id = id }

        fun username(username: String?) = apply { this.username = username }

        fun externalId(externalId: String?) = apply { this.externalId = externalId }

        fun memberId(memberId: String?) = apply { this.memberId = memberId }

        fun name(name: String) = apply { this.name = name }

        fun firstName(firstName: String) = apply { this.firstName = firstName }

        fun email(email: String) = apply { this.email = email }

        fun birthdate(birthdate: LocalDate) = apply { this.birthdate = birthdate }

        fun sex(sex: Sex) = apply { this.sex = sex }

        fun mobile(mobile: String?) = apply { this.mobile = mobile }

        fun accountNo(accountNo: String?) = apply { this.accountNo = accountNo }

        fun nis(nis: String?) = apply { this.nis = nis }

        fun hasHandicap() = apply { this.hasHandicap = true }

        fun hasReduction() = apply { this.hasReduction = true }

        fun addresses(vararg addresses: ExternalAddress) = apply { this.addresses.addAll(addresses) }

        fun build() = UserProfile(
            id, username, externalId, memberId, name, firstName, email, birthdate, sex, mobile, accountNo, nis,
            hasHandicap, hasReduction, addresses.toList()
        )
    }
}
