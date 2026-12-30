package be.sgl.backend.membership.domain.entity

import java.time.LocalDate

object MembershipRestrictionTestMother {

    fun membershipRestriction() = MembershipRestrictionBuilder()

    class MembershipRestrictionBuilder {

        private var id: Int? = 1
        private var period = MembershipPeriodTestMother.membershipPeriod().build()
        private var branchId: Int? = null
        private var alternativeStart: LocalDate? = null
        private var alternativePrice: Double? = null
        private var registrationLimit: Int? = null

        fun id(id: Int?) = apply { this.id = id }

        fun period(period: MembershipPeriod) = apply { this.period = period }

        fun branchId(branchId: Int) = apply { this.branchId = branchId }

        fun alternativeStart(start: LocalDate) = apply { this.alternativeStart = start }

        fun alternativePrice(price: Double) = apply { this.alternativePrice = price }

        fun registrationLimit(limit: Int) = apply { this.registrationLimit = limit }

        fun build(): MembershipRestriction {
            val restriction = MembershipRestriction()
            restriction.id = this.id
            restriction.period = period
            restriction.branchId = branchId
            restriction.alternativeStart = alternativeStart
            restriction.alternativePrice = alternativePrice
            restriction.registrationLimit = registrationLimit
            return restriction
        }
    }
}