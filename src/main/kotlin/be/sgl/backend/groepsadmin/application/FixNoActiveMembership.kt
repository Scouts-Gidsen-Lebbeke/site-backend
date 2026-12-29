package be.sgl.backend.groepsadmin.application

import be.sgl.backend.groepsadmin.web.ExternalMember

@ExternalUsecase
class FixNoActiveMembership(
    private val removeAllExternalFunctions: RemoveAllExternalFunctions
) {

    fun execute(externalMember: ExternalMember) {
        removeAllExternalFunctions.execute(externalMember)
    }
}
