package be.sgl.backend.service.user.inital

import be.sgl.backend.shared.config.CustomUserDetails
import be.sgl.backend.shared.address.AddressDTO
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.organization.OwnerRegistration
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.people.CheckForInitialRun
import be.sgl.backend.groepsadmin.client.api.GroepenApi
import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.groepsadmin.client.model.Groep
import be.sgl.backend.people.domain.UserRepository
import be.sgl.backend.shared.exception.IncompleteConfigurationException
import be.sgl.backend.service.user.sync.CreateUserForExternalMember
import be.sgl.backend.service.user.sync.ExternalUsecase
import jakarta.annotation.PostConstruct
import org.springframework.beans.factory.annotation.Value

@ExternalUsecase
class CheckForInitialRunExternal(
    private val userRepository: UserRepository,
    private val roleApi: RoleApi,
    private val groepenApi: GroepenApi,
    @Value("\${organization.external.id}")
    private val externalOrganizationId: String,
    private val organizationApi: OrganizationApi,
    private val ledenApi: LedenApi,
    private val createUserForExternalMember: CreateUserForExternalMember
) : CheckForInitialRun {

    private var isInitialRun = false

    @PostConstruct
    fun checkInitialRun() {
        isInitialRun = userRepository.count() == 0L
    }

    override fun execute(userDetails: CustomUserDetails): Int? {
        if (!isInitialRun) return null
        createOrganizationIfNeeded()
        val externalUser = ledenApi.getLid(userDetails.externalId)
        if (externalUser != null && externalUser.functies.any { it.groep == externalOrganizationId && it.functie == VGA_FUNCTION }) {
            roleApi.ensureAdminRole(VGA_FUNCTION, AVGA_FUNCTION)
            val userId = createUserForExternalMember.execute(externalUser.id)
            isInitialRun = false
            return userId
        }
        return null
    }

    private fun createOrganizationIfNeeded() {
        if (organizationApi.ownerExists()) return
        val group = groepenApi.getGroep(externalOrganizationId)
            ?: throw IncompleteConfigurationException("No valid external organization found!")
        organizationApi.createOwner(translateGroup(group))
    }

    private fun translateGroup(group: Groep): OwnerRegistration {
        val externalAdress = group.adressen?.firstOrNull() ?: throw IncompleteConfigurationException("No external organization address configured!")
        val address = AddressDTO(null, externalAdress.straat, externalAdress.nummer, externalAdress.bus, externalAdress.postcode,
            externalAdress.gemeente, externalAdress.land, externalAdress.omschrijving, externalAdress.postadres)
        return OwnerRegistration(group.naam, group.vrijeInfo, address, externalAdress.id, group.email, group.adressen[0].telefoon)
    }

    companion object {
        const val VGA_FUNCTION = "d5f75b320b812440010b812555970393"
        const val AVGA_FUNCTION = "8a95af9385ad9b880185c035ee740010"
    }
}
