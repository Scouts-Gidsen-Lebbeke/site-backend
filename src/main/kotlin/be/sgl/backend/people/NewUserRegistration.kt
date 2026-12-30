package be.sgl.backend.people

import be.sgl.backend.shared.Sex
import be.sgl.backend.shared.address.AddressDTO
import java.time.LocalDate

data class NewUserRegistration(
    val name: String,
    val firstName: String,
    val email: String,
    val birthdate: LocalDate,
    val mobile: String,
    val sex: Sex,
    val hasReduction: Boolean,
    val address: AddressDTO
)
