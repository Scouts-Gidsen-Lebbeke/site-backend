package be.sgl.backend.entity

import be.sgl.backend.shared.persistence.Auditable
import jakarta.persistence.*

@MappedSuperclass
abstract class Purchase : Auditable() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Int? = null
    var paid: Boolean = false
    var price: Double = 0.0

    abstract fun getDescription(): String

    fun markPaid() = apply {
        paid = true
    }

    fun markRefunded() = apply {
        paid = false
    }
}
