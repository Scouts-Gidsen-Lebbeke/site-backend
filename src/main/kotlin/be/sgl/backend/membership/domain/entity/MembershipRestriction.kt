package be.sgl.backend.membership.domain.entity

import be.sgl.backend.shared.persistence.Auditable
import jakarta.persistence.*
import java.time.LocalDate

@Entity
class MembershipRestriction : Auditable() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Int? = null
    @ManyToOne
    lateinit var period: MembershipPeriod
    @Column(name = "branch_id")
    var branchId: Int? = null
    var alternativeStart: LocalDate? = null
    var alternativePrice: Double? = null
    var registrationLimit: Int? = null

    val isTimeRestriction: Boolean
        get() = alternativeStart != null

    fun validate() {
        if (isTimeRestriction) {
            check(alternativeStart!! in period.start..period.end) { "The start date of a time related restriction must be in its period boundaries!" }
            check(registrationLimit == null) { "A time related restriction can't have a registration limit!" }
            checkNotNull(alternativePrice) { "A time related restriction should have an alternative price!" }
        } else {
            checkNotNull(branchId) { "If a restriction is not time related, a linked branch is required!" }
            check(alternativePrice != null || registrationLimit != null) { "If a restriction is not time related, it should have either an alternative price or a limit to be useful!" }
        }
    }
}
