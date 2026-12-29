package be.sgl.backend.activity.domain

import be.sgl.backend.shared.persistence.Auditable
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Lob
import jakarta.persistence.ManyToOne
import jakarta.persistence.MappedSuperclass
import tools.jackson.databind.json.JsonMapper

@MappedSuperclass
abstract class Registration<T : Registrable> : Auditable() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Int? = null
    var paid: Boolean = false
    var price: Double = 0.0
    @ManyToOne
    lateinit var subscribable: T
    var completed = false
    @Lob
    var additionalData: String? = null

    fun getDescription(): String {
        return subscribable.name
    }

    fun getAdditionalDataMap() = additionalData?.let { JsonMapper().readValue(it, Map::class.java) }

    fun markPaid() = apply {
        paid = true
    }

    fun markRefunded() = apply {
        paid = false
    }
}
