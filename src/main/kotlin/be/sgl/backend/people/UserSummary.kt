package be.sgl.backend.people

import be.sgl.backend.shared.Sex
import be.sgl.backend.shared.address.Address
import java.time.LocalDate
import java.time.Period

data class UserSummary(
    val id: Int,
    val username: String?,
    val name: String,
    val firstName: String,
    val email: String,
    val birthdate: LocalDate,
    val sex: Sex,
    val ageDeviation: Int,
    val hasReduction: Boolean,
    val hasHandicap: Boolean,
    val nis: String?,
    val homeAddress: Address?,
    val customerId: String?
) {
    val fullName: String
        get() = "$firstName $name"

    fun ageOn(date: LocalDate): Int {
        return Period.between(birthdate, date).years
    }
}
