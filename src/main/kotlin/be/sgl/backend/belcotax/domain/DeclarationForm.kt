package be.sgl.backend.belcotax.domain

import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.shared.address.Address
import be.sgl.backend.people.ContactSummary
import be.sgl.backend.people.UserSummary
import java.time.format.DateTimeFormatter

data class DeclarationForm(
    val user: UserSummary,
    val address: Address,
    val parent: ContactSummary,
    val activity1: ActivityRegistrationSummary,
    val activity2: ActivityRegistrationSummary?,
    val activity3: ActivityRegistrationSummary?,
    val activity4: ActivityRegistrationSummary?,
    val rate: Double,
    private val index: Int
) {
    val year: String
        get() = activity1.start.year.toString()
    val id: String
        get() = "${user.name[0]}${user.firstName[0]}${user.birthdate.format(ID_DATE_FORMAT)}-$year-${index + 1}"
    val reference: String
        get() = "F86-$year-${user.id}-${index + 1}"
    val totalPrice: Double
        get() = activity1.price + (activity2?.price ?: 0.0) + (activity3?.price ?: 0.0) + (activity4?.price ?: 0.0)

    fun dailyPrice(activity: ActivityRegistrationSummary?) = activity?.price?.div(activity.calculateDays())?.takeIf { it > rate }

    companion object {
        val ID_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("ddMMyyyy")
    }
}
