package be.sgl.backend.activity.domain

import jakarta.persistence.Entity

@Entity
class Event : Registrable() {
    var needsMobile: Boolean = false
}