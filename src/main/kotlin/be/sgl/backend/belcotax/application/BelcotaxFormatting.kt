package be.sgl.backend.belcotax.application

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal fun LocalDate.asBelcotaxDate(): String = this.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))

internal fun LocalDateTime.asBelcotaxDate() = toLocalDate().asBelcotaxDate()

internal fun Double?.pricePrecision() = this?.let { String.format("%.2f", it) }

internal fun String.toCountryCode() = when (this) {
    "BE" -> "150"
    "NL" -> "129"
    "UK" -> "112"
    "LU" -> "113"
    "FR" -> "111"
    "DE" -> "103"
    else -> TODO("Find out which stupid country mapping system our stupid Belgian government uses.")
}

// No charset defined in the xsd, but this is from experience.
// FOD Justitie lets you create a company with it, but FOD Financiën doesn't accept declarations with it, big fun.
internal fun String.escaped() = replace("&", "")

internal fun String?.assertLength(field: String, length: Int) = apply {
    checkNotNull(this) { "Missing $field" }
    check(this.length == length) { "Invalid $field length (should be $length): $this!" }
}

internal fun String.assertMaxLength(field: String, maxLength: Int) = apply {
    check(this.length <= maxLength) { "Invalid $field length (max $maxLength): $this!" }
}
