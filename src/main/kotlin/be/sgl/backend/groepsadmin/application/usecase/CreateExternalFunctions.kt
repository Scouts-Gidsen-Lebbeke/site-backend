package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.ExternalUsecase
import be.sgl.backend.groepsadmin.application.usecase.CheckForInitialRunExternal.Companion.VGA_FUNCTION
import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.groepsadmin.client.model.FunctieInstantie
import be.sgl.backend.groepsadmin.client.model.Lid
import mu.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import java.time.OffsetDateTime

@ExternalUsecase
class CreateExternalFunctions(
    @Value("\${organization.external.id}")
    private val externalOrganizationId: String,
    private val ledenApi: LedenApi
) {

    private val logger = KotlinLogging.logger {}

    fun execute(externalId: String, vararg functionIds: String?) {
        val lidPatch = Lid().apply {
            functies = functionIds.filterNotNull().filter { it != VGA_FUNCTION }.map {
                logger.debug { "Creating external function $it..." }
                FunctieInstantie().apply {
                    groep = externalOrganizationId
                    functie = it
                    begin = OffsetDateTime.now()
                }
            }
            adressen = null
        }
        if (lidPatch.functies.isNotEmpty()) {
            ledenApi.patchLid(externalId, true, lidPatch)
        }
    }
}