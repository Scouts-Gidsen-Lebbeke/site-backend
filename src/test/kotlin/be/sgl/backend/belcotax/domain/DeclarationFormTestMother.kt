package be.sgl.backend.belcotax.domain

import be.sgl.backend.shared.address.Address
import be.sgl.backend.shared.address.AddressTestMother
import be.sgl.backend.activity.ActivityRegistrationSummaryTestMother
import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.people.ContactSummary
import be.sgl.backend.people.ContactSummaryTestMother
import be.sgl.backend.people.UserSummary
import be.sgl.backend.people.UserSummaryTestMother
import java.time.LocalDate
import java.time.LocalDateTime

object DeclarationFormTestMother {

    fun declarationForm() = DeclarationFormBuilder()

    class DeclarationFormBuilder {
        private var user = UserSummaryTestMother.userSummary()
            .name("Doe")
            .firstName("John")
            .birthdate(LocalDate.of(2015, 3, 15))
            .nis("15031512383")
            .build()
        private var address = AddressTestMother.address().postalAddress().build()
        private var parent = ContactSummaryTestMother.contactSummary().nis("85031512369").build()
        private var activity1 = ActivityRegistrationSummaryTestMother.activityRegistrationSummary()
            .userId(user.id)
            .price(100.0)
            .start(LocalDateTime.of(2025, 7, 1, 10, 0))
            .end(LocalDateTime.of(2025, 7, 10, 12, 0))
            .build()
        private var activity2: ActivityRegistrationSummary? = null
        private var activity3: ActivityRegistrationSummary? = null
        private var activity4: ActivityRegistrationSummary? = null
        private var rate = 14.4
        private var index = 0

        fun user(user: UserSummary) = apply { this.user = user }

        fun address(address: Address) = apply { this.address = address }

        fun parent(parent: ContactSummary) = apply { this.parent = parent }

        fun activity1(activity1: ActivityRegistrationSummary) = apply { this.activity1 = activity1 }

        fun activity2(activity2: ActivityRegistrationSummary) = apply { this.activity2 = activity2 }

        fun activity3(activity3: ActivityRegistrationSummary) = apply { this.activity3 = activity3 }

        fun activity4(activity4: ActivityRegistrationSummary) = apply { this.activity4 = activity4 }

        fun rate(rate: Double) = apply { this.rate = rate }

        fun index(index: Int) = apply { this.index = index }

        fun build() = DeclarationForm(user, address, parent, activity1, activity2, activity3, activity4, rate, index)
    }
}
