package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.belcotax.application.asAmount
import be.sgl.backend.belcotax.application.contactKey
import be.sgl.backend.belcotax.application.jsonObjectOf
import be.sgl.backend.belcotax.application.organisationKey
import be.sgl.backend.belcotax.application.personKey
import be.sgl.backend.belcotax.domain.DeclarationForm
import be.sgl.backend.belcotax.domain.DispatchLine
import be.sgl.backend.shared.util.Usecase

@Usecase
class CreateFicheLine {

    fun execute(form: DeclarationForm, schemaId: String, ownerKbo: String, certifierKbo: String): DispatchLine {
        val activities = listOfNotNull(form.activity1, form.activity2, form.activity3, form.activity4)
        val content = jsonObjectOf(
            "\$s" to schemaId,
            "k" to form.reference,
            "2010" to form.id,
            "2031" to CERTIFIED_BY_LOCAL_AUTHORITY,
            "4101" to activities.map { form.periodOf(it) },
            "b" to personKey(form.parent.nis),
            "childRef" to personKey(form.user.nis),
            "c" to contactKey(ownerKbo),
            "d" to organisationKey(ownerKbo),
            "certRef" to organisationKey(certifierKbo)
        )
        return DispatchLine("${form.user.name} ${form.user.firstName} (${form.reference})", content)
    }

    private fun DeclarationForm.periodOf(activity: ActivityRegistrationSummary) = jsonObjectOf(
        "2055" to activity.start.toLocalDate().toString(),
        "2056" to activity.end.toLocalDate().toString(),
        "2110" to activity.calculateDays(),
        "2111" to dailyPrice(activity)?.asAmount(),
        "2060" to activity.price.asAmount()
    )

    companion object {
        private const val CERTIFIED_BY_LOCAL_AUTHORITY = "2"
    }
}
