package be.sgl.backend.activity.domain.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import java.util.UUID

@Entity
class EventRegistration : Registration<Event>() {
    @Column(name = "user_id")
    var userId: Int? = null
    lateinit var name: String
    lateinit var firstName: String
    lateinit var email: String
    var mobile: String? = null
    @Column(unique = true, updatable = false, length = 36)
    var cancelToken: String? = UUID.randomUUID().toString()

    companion object {
        const val PAYMENT_OWNER = "EVENT_REGISTRATION"
    }
}
