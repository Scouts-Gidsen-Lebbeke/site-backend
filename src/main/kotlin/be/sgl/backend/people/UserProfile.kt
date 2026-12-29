package be.sgl.backend.people

import be.sgl.backend.shared.Sex
import java.time.LocalDate

data class UserProfile(
    val id: Int,
    val username: String?,
    val externalId: String?,
    val memberId: String?,
    val name: String,
    val firstName: String,
    val email: String,
    val birthdate: LocalDate,
    val sex: Sex,
    val mobile: String?,
    val accountNo: String?,
    val nis: String?,
    val hasHandicap: Boolean,
    val hasReduction: Boolean,
    val addresses: List<ExternalAddress>
)
