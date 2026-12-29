package be.sgl.backend.activity.domain.entity

import be.sgl.backend.shared.persistence.Auditable
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.ManyToOne
import java.time.LocalDateTime

@Entity
class ActivityRestriction : Auditable() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Int? = null
    @ManyToOne
    lateinit var activity: Activity
    @Column(name = "branch_id")
    var branchId: Int = 0
    // TODO: introduce optional role specification for staff roles
    var name: String? = null
    var alternativeStart: LocalDateTime? = null
    var alternativeEnd: LocalDateTime? = null
    var alternativePrice: Double? = null
    var alternativeLimit: Int? = null
}
