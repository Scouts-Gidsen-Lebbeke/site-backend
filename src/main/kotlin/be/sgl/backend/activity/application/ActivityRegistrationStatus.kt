package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.activity.domain.entity.ActivityRestriction
import java.time.LocalDateTime

data class ActivityRegistrationStatus(
    val currentRegistration: ActivityRegistration? = null,
    val activeMembership: Boolean = true,
    val openOptions: List<ActivityRestriction> = emptyList(),
    val closedOptions: List<ActivityRestriction> = emptyList(),
    val medicsDate: LocalDateTime? = null,
    val medicalsUpToDate: Boolean = false
)