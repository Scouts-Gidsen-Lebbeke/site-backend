package be.sgl.backend.people

import be.sgl.backend.shared.Sex
import java.time.LocalDate

data class ExternalUserData(
    val externalId: String,
    val username: String?,
    val name: String,
    val firstName: String,
    val email: String,
    val sex: Sex,
    val birthdate: LocalDate,
    val mobile: String?,
    val accountNo: String?,
    val hasHandicap: Boolean,
    val hasReduction: Boolean,
    val memberId: String?,
    val addresses: List<ExternalAddress>,
    val contacts: List<ExternalContactData>
)
