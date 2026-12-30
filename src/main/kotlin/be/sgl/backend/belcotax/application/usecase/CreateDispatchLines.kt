package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.asBelcotaxAddress
import be.sgl.backend.belcotax.application.asInternationalPhoneNumber
import be.sgl.backend.belcotax.application.contactKey
import be.sgl.backend.belcotax.application.jsonObjectOf
import be.sgl.backend.belcotax.application.organisationKey
import be.sgl.backend.belcotax.application.personKey
import be.sgl.backend.belcotax.domain.DeclarationForm
import be.sgl.backend.belcotax.domain.DispatchLine
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.organization.OrganizationSummary
import be.sgl.backend.organization.Representative
import be.sgl.backend.shared.address.Address
import be.sgl.backend.shared.util.Usecase
import org.springframework.context.i18n.LocaleContextHolder
import java.time.LocalDate

@Usecase
class CreateDispatchLines(
    private val organizationApi: OrganizationApi,
    private val createFicheLine: CreateFicheLine
) {

    fun execute(forms: List<DeclarationForm>, ficheSchemaId: String): List<DispatchLine> {
        val owner = organizationApi.owner()
        val ownerKbo = owner.requiredKbo()
        val certifier = organizationApi.certifier()
        val certifierKbo = certifier.requiredKbo()
        val resources = listOf(
            organisationLine(owner, ownerKbo),
            organisationLine(certifier, certifierKbo),
            contactLine(owner, ownerKbo, organizationApi.representative())
        )
        val parents = forms.map(::parentLine)
        val children = forms.distinctBy { it.user.id }.map(::childLine)
        val fiches = forms.map { createFicheLine.execute(it, ficheSchemaId, ownerKbo, certifierKbo) }
        return (resources + parents).distinctBy { it.content["k"] } + children + fiches
    }

    private fun OrganizationSummary.requiredKbo() = checkNotNull(kbo) { "Missing KBO number for $name!" }

    private fun organisationLine(organization: OrganizationSummary, kbo: String) = DispatchLine(organization.name, jsonObjectOf(
        "\$s" to ORGANISATION_SCHEMA,
        "k" to organisationKey(kbo),
        "i" to mapOf("cbein" to kbo),
        "n" to mapOf("nl" to organization.name),
        "a" to organization.address.asBelcotaxAddress()
    ))

    private fun contactLine(owner: OrganizationSummary, ownerKbo: String, representative: Representative) =
        DispatchLine("${representative.fullName} (${owner.name})", jsonObjectOf(
            "\$s" to CONTACT_SCHEMA,
            "k" to contactKey(ownerKbo),
            "ln" to listOf(representative.fullName),
            "e" to owner.email,
            "p" to jsonObjectOf("m" to owner.mobile?.asInternationalPhoneNumber()),
            "l" to currentLanguage()
        ))

    private fun parentLine(form: DeclarationForm) =
        personLine(form.parent.nis, form.parent.firstName, form.parent.name, form.address)

    private fun childLine(form: DeclarationForm) =
        personLine(form.user.nis, form.user.firstName, form.user.name, form.address, form.user.birthdate)

    private fun personLine(nis: String?, firstName: String, name: String, address: Address, birthdate: LocalDate? = null) =
        DispatchLine("$name $firstName", jsonObjectOf(
            "\$s" to PERSON_SCHEMA,
            "k" to personKey(nis),
            "i" to jsonObjectOf("ssin" to nis),
            "fn" to listOf(firstName),
            "ln" to listOf(name),
            "bd" to birthdate?.toString(),
            "a" to address.asBelcotaxAddress()
        ))

    private fun currentLanguage() = LocaleContextHolder.getLocale().language.takeIf { it in SUPPORTED_LANGUAGES } ?: "nl"

    companion object {
        const val ORGANISATION_SCHEMA = "urn:r:d:o:1"
        const val CONTACT_SCHEMA = "urn:r:d:c:1"
        const val PERSON_SCHEMA = "urn:r:d:p:1"
        private val SUPPORTED_LANGUAGES = setOf("nl", "fr", "de")
    }
}
