package be.sgl.backend.groepsadmin.application

import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.UserNotFoundException

@ExternalUsecase
class FixOpenExternalRegistration(
    private val userApi: UserApi,
    private val acceptExternalMembershipRequest: AcceptExternalMembershipRequest
) {

    fun execute(userId: Int, requestId: String): Boolean {
        val profile = userApi.findProfile(userId) ?: throw UserNotFoundException(userId.toString())
        return acceptExternalMembershipRequest.execute(profile, requestId)
    }
}
