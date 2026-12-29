package be.sgl.backend.activity.domain.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.ManyToOne
import java.time.LocalDateTime

@Entity
class ActivityRegistration() : Registration<Activity>() {
    @Column(name = "user_id")
    var userId: Int = 0
    @ManyToOne
    lateinit var restriction: ActivityRestriction
    lateinit var start: LocalDateTime
    lateinit var end: LocalDateTime

    constructor(activity: Activity, userId: Int, restriction: ActivityRestriction, price: Double, additionalData: String?) : this() {
        this.subscribable = activity
        this.userId = userId
        this.restriction = restriction
        this.start = restriction.alternativeStart ?: restriction.activity.start
        this.end = restriction.alternativeEnd ?: restriction.activity.end
        this.price = price
        this.additionalData = additionalData
    }

    fun calculateDays(): Int {
        return (end.toLocalDate().toEpochDay() - start.toLocalDate().toEpochDay()).toInt() + 1
    }

    companion object {
        const val PAYMENT_OWNER = "ACTIVITY_REGISTRATION"
    }
}
