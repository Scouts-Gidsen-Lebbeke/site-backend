package be.sgl.backend.membership.domain.entity

import java.time.LocalDateTime

object MembershipTestMother {

    fun membership() = MembershipBuilder()

    class MembershipBuilder {
        private var id: Int? = 1
        private var paid = false
        private var registrationRequested = false
        private var price = 0.0
        private var createdDate: LocalDateTime? = LocalDateTime.of(2024, 1, 1, 10, 0)
        private var userId = 1
        private var period = MembershipPeriodTestMother.membershipPeriod().build()
        private var branchId = 1

        fun id(id: Int?) = apply { this.id = id }

        fun paid(paid: Boolean) = apply { this.paid = paid }

        fun paid() = paid(true)

        fun registrationRequested() = apply { this.registrationRequested = true }

        fun price(price: Double) = apply { this.price = price }

        fun createdDate(createdDate: LocalDateTime?) = apply { this.createdDate = createdDate }

        fun userId(userId: Int) = apply { this.userId = userId }

        fun period(period: MembershipPeriod) = apply { this.period = period }

        fun branchId(branchId: Int) = apply { this.branchId = branchId }

        fun build(): Membership {
            val membership = Membership()
            membership.id = id
            membership.paid = paid
            membership.registrationRequested = registrationRequested
            membership.price = price
            membership.createdDate = createdDate
            membership.userId = userId
            membership.period = period
            membership.branchId = branchId
            return membership
        }
    }
}
