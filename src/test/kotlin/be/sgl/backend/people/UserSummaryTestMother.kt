package be.sgl.backend.people

import be.sgl.backend.shared.Sex
import be.sgl.backend.shared.address.Address
import java.time.LocalDate

object UserSummaryTestMother {

    fun userSummary() = UserSummaryBuilder()

    class UserSummaryBuilder {
        private var id = 1
        private var username: String? = null
        private var name = "lastName"
        private var firstName = "firstName"
        private var email = "firstName.lastName@corp.com"
        private var birthdate = LocalDate.of(2004, 1, 27)
        private var sex = Sex.UNKNOWN
        private var ageDeviation = 0
        private var hasReduction = false
        private var hasHandicap = false
        private var nis: String? = null
        private var homeAddress: Address? = null
        private var customerId: String? = null

        fun id(id: Int) = apply { this.id = id }

        fun username(username: String?) = apply { this.username = username }

        fun name(name: String) = apply { this.name = name }

        fun firstName(firstName: String) = apply { this.firstName = firstName }

        fun email(email: String) = apply { this.email = email }

        fun birthdate(birthdate: LocalDate) = apply { this.birthdate = birthdate }

        fun sex(sex: Sex) = apply { this.sex = sex }

        fun ageDeviation(ageDeviation: Int) = apply { this.ageDeviation = ageDeviation }

        fun hasReduction() = apply { this.hasReduction = true }

        fun hasHandicap() = apply { this.hasHandicap = true }

        fun nis(nis: String) = apply { this.nis = nis }

        fun homeAddress(homeAddress: Address) = apply { this.homeAddress = homeAddress }

        fun customerId(customerId: String) = apply { this.customerId = customerId }

        fun build() = UserSummary(id, username, name, firstName, email, birthdate, sex, ageDeviation, hasReduction, hasHandicap,
            nis, homeAddress, customerId)
    }
}
