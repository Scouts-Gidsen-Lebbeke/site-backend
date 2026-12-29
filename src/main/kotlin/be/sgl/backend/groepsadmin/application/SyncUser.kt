package be.sgl.backend.groepsadmin.application

import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.UserNotFoundException

@ExternalUsecase
class SyncUser(
    private val userApi: UserApi,
    private val fetchExternalData: FetchExternalData
) {

    fun execute(username: String) {
        val profile = userApi.findProfileByUsername(username) ?: throw UserNotFoundException(username)
        fetchExternalData.execute(profile)
    }
}
