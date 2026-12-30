package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.ExternalUsecase
import be.sgl.backend.groepsadmin.web.dto.ExternalMember

@ExternalUsecase
class FixNoActiveMembership(
    private val removeAllExternalFunctions: RemoveAllExternalFunctions
) {

    fun execute(externalMember: ExternalMember) {
        removeAllExternalFunctions.execute(externalMember)
    }
}
