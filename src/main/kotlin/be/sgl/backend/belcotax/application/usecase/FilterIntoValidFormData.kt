package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.activity.ActivityRegistrationSummary
import be.sgl.backend.belcotax.domain.DeclarationForm
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummary
import be.sgl.backend.setting.SettingApi
import be.sgl.backend.shared.util.Usecase
import mu.KotlinLogging

@Usecase
class FilterIntoValidFormData(
    private val settingApi: SettingApi,
    private val userApi: UserApi
) {
    private val logger = KotlinLogging.logger {}

    fun execute(user: UserSummary, registrations: List<ActivityRegistrationSummary>): List<DeclarationForm> {
        val forms = mutableListOf<DeclarationForm>()
        if (registrations.isEmpty()) return forms
        if (user.nis == null) {
            logger.debug { "User has no nis configured, no forms can be made." }
            return forms
        }
        val address = user.homeAddress
        if (address == null) {
            logger.debug { "User has no linked postal address, no forms can be made." }
            return forms
        }
        val parent = userApi.findContactsWithNis(user.id).firstOrNull()
        if (parent == null) {
            logger.debug { "User has no linked parent with a configured nis, no forms can be made." }
            return forms
        }
        val orderedRegistrations = registrations.sortedWith(compareBy({ it.start }, { it.id }))
        val yearOfActivities = orderedRegistrations.first().start.year
        val rate = getDispatchRateForYear(yearOfActivities)
        for ((index, chunk) in orderedRegistrations.chunked(4).withIndex()) {
            val firstRegistration = chunk.first()
            val secondRegistration = chunk.getOrNull(1)
            val thirdRegistration = chunk.getOrNull(2)
            val fourthRegistration = chunk.getOrNull(3)
            val validForm = DeclarationForm(user, address, parent, firstRegistration, secondRegistration,
                thirdRegistration, fourthRegistration, rate, index)
            forms.add(validForm)
        }
        return forms
    }

    private fun getDispatchRateForYear(year: Int): Double {
        return settingApi.getOrDefault("DISPATCH_RATE_$year", DEFAULT_DISPATCH_RATES[year] ?: DEFAULT_DISPATCH_RATE)
    }

    companion object {
        private const val DEFAULT_DISPATCH_RATE = 14.4
        private val DEFAULT_DISPATCH_RATES = mapOf(2026 to 17.3)
    }
}
