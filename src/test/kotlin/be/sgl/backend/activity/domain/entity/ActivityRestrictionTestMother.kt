package be.sgl.backend.activity.domain.entity

import java.time.LocalDateTime

object ActivityRestrictionTestMother {

    fun activityRestriction() = ActivityRestrictionBuilder()

    class ActivityRestrictionBuilder {

        private var id: Int? = 1
        private var activity = RegistrableTestMother.activity().build()
        private var branchId = 1
        private var name: String? = null
        private var alternativeStart: LocalDateTime? = null
        private var alternativeEnd: LocalDateTime? = null
        private var alternativePrice: Double? = null
        private var alternativeLimit: Int? = null

        fun id(id: Int?) = apply { this.id = id }

        fun activity(activity: Activity) = apply { this.activity = activity }

        fun branchId(branchId: Int) = apply { this.branchId = branchId }

        fun name(name: String) = apply { this.name = name }

        fun alternativeStart(start: LocalDateTime) = apply { this.alternativeStart = start }

        fun alternativeEnd(end: LocalDateTime) = apply { this.alternativeEnd = end }

        fun alternativePrice(price: Double) = apply { this.alternativePrice = price }

        fun alternativeLimit(limit: Int) = apply { this.alternativeLimit = limit }

        fun build(): ActivityRestriction {
            val restriction = ActivityRestriction()
            restriction.id = id
            restriction.activity = activity
            restriction.branchId = branchId
            restriction.name = name
            restriction.alternativeStart = alternativeStart
            restriction.alternativeEnd = alternativeEnd
            restriction.alternativePrice = alternativePrice
            restriction.alternativeLimit = alternativeLimit
            return restriction
        }
    }
}
