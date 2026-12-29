package be.sgl.backend.activity.domain.entity

import jakarta.persistence.Entity

@Entity
class Event : Registrable() {
    var needsMobile: Boolean = false
}