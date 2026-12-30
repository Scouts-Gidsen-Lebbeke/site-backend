package be.sgl.backend.belcotax.application

import be.sgl.backend.shared.address.Address
import java.math.BigDecimal
import java.math.RoundingMode

private val PHONE_SEPARATORS = Regex("[\\s/.()-]")
private val INTERNATIONAL_PHONE_NUMBER = Regex("^\\+[0-9]{9,15}$")

internal fun jsonObjectOf(vararg entries: Pair<String, Any?>): Map<String, Any> = buildMap {
    entries.forEach { (key, value) -> if (value != null && !value.isEmptyJson()) put(key, value) }
}

private fun Any.isEmptyJson() = (this is String && isBlank()) || (this is Map<*, *> && isEmpty())

internal fun Double.asAmount(): BigDecimal = BigDecimal.valueOf(this).setScale(2, RoundingMode.HALF_UP)

internal fun String.asInternationalPhoneNumber(): String? {
    val digits = replace(PHONE_SEPARATORS, "")
    val number = when {
        digits.startsWith("00") -> "+${digits.drop(2)}"
        digits.startsWith("0") -> "+32${digits.drop(1)}"
        else -> digits
    }
    return number.takeIf(INTERNATIONAL_PHONE_NUMBER::matches)
}

internal fun String.asBelcotaxCountry() = when (this) {
    "BE" -> "150"
    "NL" -> "129"
    "GB", "UK" -> "112"
    "LU" -> "113"
    "FR" -> "111"
    "DE" -> "103"
    else -> null
}

internal fun Address.asBelcotaxAddress() = jsonObjectOf(
    "s" to street,
    "n" to number,
    "b" to subPremise,
    "p" to zipcode,
    "c" to town,
    "l" to country.asBelcotaxCountry()
)
