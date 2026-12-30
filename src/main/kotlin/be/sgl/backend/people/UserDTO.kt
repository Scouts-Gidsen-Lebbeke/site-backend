package be.sgl.backend.people

import be.sgl.backend.people.domain.entity.User
import be.sgl.backend.shared.Sex
import be.sgl.backend.shared.security.RoleLevel
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

@Schema(name = "User")
data class UserDTO(
    val username: String?,
    val name: String?,
    val firstName: String?,
    val email: String?,
    val image: String?,
    val level: RoleLevel,
    val memberId: String?,
    val birthdate: LocalDate?,
    val mobile: String?,
    val nis: String?,
    val accountNo: String?,
    val sex: Sex?,
    val hasReduction: Boolean,
    val hasHandicap: Boolean
) {
    companion object {
        fun of(user: User, level: RoleLevel): UserDTO {
            return UserDTO(user.username, user.name, user.firstName, user.email, user.image, level, user.memberId,
                user.birthdate, user.mobile, user.nis, user.accountNo, user.sex, user.hasReduction, user.hasHandicap)
        }
    }
}
