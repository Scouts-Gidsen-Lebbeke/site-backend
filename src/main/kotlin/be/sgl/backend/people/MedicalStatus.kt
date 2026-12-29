package be.sgl.backend.people

import java.time.LocalDateTime

data class MedicalStatus(val lastModifiedDate: LocalDateTime?, val upToDate: Boolean)
