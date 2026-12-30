package be.sgl.backend.people.application

import be.sgl.backend.people.CheckForInitialRun
import be.sgl.backend.people.UserDTO
import be.sgl.backend.people.domain.entity.User
import be.sgl.backend.people.domain.repository.SiblingRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.config.CustomUserDetails
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.image.ImageService
import be.sgl.backend.shared.image.ImageService.ImageDirectory.PROFILE_PICTURE
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import java.nio.file.Path

@Service
class UserService(
    private val checkForInitialRun: CheckForInitialRun,
    private val userRepository: UserRepository,
    private val imageService: ImageService,
    private val siblingRepository: SiblingRepository,
    private val userLevelProvider: UserLevelProvider
) {

    fun getProfile(username: String): UserDTO {
        return toDto(userRepository.getByUsername(username))
    }

    fun getUserWithDetails(userDetails: CustomUserDetails): UserDTO {
        val user = userRepository.findByUsername(userDetails.username)
            ?: userRepository.findByNameAndFirstNameAndEmail(userDetails.lastName, userDetails.firstName, userDetails.email)
                ?.takeIf { it.username == null }
            ?: checkForInitialRun.execute(userDetails)?.let(userRepository::findByIdOrNull)
            ?: throw UserNotFoundException(userDetails.username)
        if (user.username == null) {
            userRepository.updateUsername(user.id!!, userDetails.username)
            user.username = userDetails.username
        }
        return toDto(user)
    }

    fun uploadProfilePicture(username: String, image: MultipartFile): Path {
        val user = userRepository.getByUsername(username)
        val path = imageService.replace(PROFILE_PICTURE, user.image, image)
        user.image = path.fileName.toString()
        userRepository.save(user)
        return path
    }

    fun getByQuery(query: String): List<UserDTO> {
        return toDtos(userRepository.findByQuery(query))
    }

    fun getSiblings(username: String): List<UserDTO> {
        val user = userRepository.getByUsername(username)
        return toDtos(siblingRepository.getByUser(user).map { it.sibling })
    }

    private fun toDto(user: User): UserDTO {
        val level = user.username?.let(userLevelProvider::levelOf) ?: userLevelProvider.levelsOf(listOf(user.id!!))[user.id]
        return UserDTO.of(user, level ?: RoleLevel.GUEST)
    }

    private fun toDtos(users: List<User>): List<UserDTO> {
        val levels = userLevelProvider.levelsOf(users.map { it.id!! })
        return users.map { UserDTO.of(it, levels[it.id] ?: RoleLevel.GUEST) }
    }
}