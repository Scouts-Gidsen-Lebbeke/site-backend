package be.sgl.backend.groepsadmin.application

import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.UserNotFoundException

@ExternalUsecase
class FixUnmatchedExternalFunctions(
    private val userApi: UserApi,
    private val checkOutOfSyncExternalFunctions: CheckOutOfSyncExternalFunctions
) {

    fun execute(userId: Int) {
        val profile = userApi.findProfile(userId) ?: throw UserNotFoundException(userId.toString())
        checkOutOfSyncExternalFunctions.execute(profile, true)
    }
}
