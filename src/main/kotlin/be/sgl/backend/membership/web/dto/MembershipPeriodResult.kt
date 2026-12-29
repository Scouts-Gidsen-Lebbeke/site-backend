package be.sgl.backend.membership.web.dto

import be.sgl.backend.membership.domain.entity.MembershipPeriod
import java.time.LocalDate

data class MembershipPeriodResult(
    val id: Int?,
    val start: LocalDate,
    val end: LocalDate,
    val registrationCount: Int,
    val totalPrice: Double
) {
    constructor(period: MembershipPeriod, memberships: List<Double>) :
            this(period.id, period.start, period.end, memberships.count(), memberships.sum())
}