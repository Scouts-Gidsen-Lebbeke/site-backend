package be.sgl.backend.activity

import java.time.LocalDateTime

object ActivityRegistrationSummaryTestMother {

    fun activityRegistrationSummary() = ActivityRegistrationSummaryBuilder()

    class ActivityRegistrationSummaryBuilder {
        private var id = 1
        private var activityId = 1
        private var activityName = "activityName"
        private var userId = 1
        private var start = LocalDateTime.now()
        private var end = LocalDateTime.now()
        private var price = 0.0

        fun id(id: Int) = apply { this.id = id }

        fun activityId(activityId: Int) = apply { this.activityId = activityId }

        fun activityName(activityName: String) = apply { this.activityName = activityName }

        fun userId(userId: Int) = apply { this.userId = userId }

        fun start(start: LocalDateTime) = apply { this.start = start }

        fun end(end: LocalDateTime) = apply { this.end = end }

        fun price(price: Double) = apply { this.price = price }

        fun build() = ActivityRegistrationSummary(id, activityId, activityName, userId, start, end, price)
    }
}
