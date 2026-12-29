package be.sgl.backend.groepsadmin.application

import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.UserNotFoundException

@ExternalUsecase
class FixNewExternalMemberId(
    private val userApi: UserApi,
    private val checkForNewMemberId: CheckForNewMemberId
) {

    fun execute(userId: Int): Boolean {
        val profile = userApi.findProfile(userId) ?: throw UserNotFoundException(userId.toString())
        return checkForNewMemberId.execute(profile, true)
    }
}
