package be.sgl.backend.activity.domain.entity

import java.time.LocalDateTime

object RegistrationTestMother {

    fun activityRegistration() = ActivityRegistrationBuilder()

    fun eventRegistration() = EventRegistrationBuilder()

    abstract class RegistrationBuilder<T : RegistrationBuilder<T, R, S>, R : Registration<S>, S : Registrable> {
        private var id: Int? = 1
        private var paid = false
        private var price: Double = 0.0
        private var createdDate: LocalDateTime? = LocalDateTime.of(2024, 1, 1, 10, 0)
        private var completed = true
        private var additionalData: String? = null

        fun id(id: Int?): T {
            this.id = id
            return self()
        }

        fun paid(paid: Boolean): T {
            this.paid = paid
            return self()
        }

        fun price(price: Double): T {
            this.price = price
            return self()
        }

        fun paid(): T = paid(true)

        fun createdDate(createdDate: LocalDateTime?): T {
            this.createdDate = createdDate
            return self()
        }

        abstract fun self(): T

        protected abstract fun create(): R

        open fun build(): R {
            val registration = create()
            registration.id = id
            registration.paid = paid
            registration.price = price
            registration.createdDate = createdDate
            registration.completed = completed
            registration.additionalData = additionalData
            return registration
        }

        fun completed(completed: Boolean): T {
            this.completed = completed
            return self()
        }

        fun additionalData(additionalData: String): T {
            this.additionalData = additionalData
            return self()
        }
    }

    class ActivityRegistrationBuilder : RegistrationBuilder<ActivityRegistrationBuilder, ActivityRegistration, Activity>() {

        private var activity = RegistrableTestMother.activity().build()
        private var userId = 1
        private var restriction = ActivityRestrictionTestMother.activityRestriction().build()
        private var start = LocalDateTime.now()
        private var end = LocalDateTime.now()

        fun activity(activity: Activity): ActivityRegistrationBuilder {
            this.activity = activity
            return this
        }

        fun userId(userId: Int): ActivityRegistrationBuilder {
            this.userId = userId
            return this
        }

        fun restriction(restriction: ActivityRestriction): ActivityRegistrationBuilder {
            this.restriction = restriction
            return this
        }

        fun start(start: LocalDateTime): ActivityRegistrationBuilder {
            this.start = start
            return this
        }

        fun end(end: LocalDateTime): ActivityRegistrationBuilder {
            this.end = end
            return this
        }

        override fun self() = this

        override fun create() = ActivityRegistration()

        override fun build(): ActivityRegistration {
            val registration = super.build()
            registration.subscribable = activity
            registration.userId = userId
            registration.restriction = restriction
            registration.start = start
            registration.end = end
            return registration
        }
    }

    class EventRegistrationBuilder : RegistrationBuilder<EventRegistrationBuilder, EventRegistration, Event>() {

        private var event = RegistrableTestMother.event().build()
        private var userId: Int? = null
        private var name = "lastName"
        private var firstName = "firstName"
        private var email = "email@domain.com"
        private var mobile: String? = null

        fun event(event: Event): EventRegistrationBuilder {
            this.event = event
            return this
        }

        fun userId(userId: Int): EventRegistrationBuilder {
            this.userId = userId
            return this
        }

        fun name(name: String): EventRegistrationBuilder {
            this.name = name
            return this
        }

        fun firstName(firstName: String): EventRegistrationBuilder {
            this.firstName = firstName
            return this
        }

        fun email(email: String): EventRegistrationBuilder {
            this.email = email
            return this
        }

        fun mobile(mobile: String): EventRegistrationBuilder {
            this.mobile = mobile
            return this
        }

        override fun create() = EventRegistration()

        override fun self() = this

        override fun build(): EventRegistration {
            val registration = super.build()
            registration.subscribable = event
            registration.userId = userId
            registration.name = name
            registration.firstName = firstName
            registration.email = email
            registration.mobile = mobile
            return registration
        }
    }
}
