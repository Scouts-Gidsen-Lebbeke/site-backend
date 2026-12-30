package be.sgl.backend.belcotax.application

import be.sgl.backend.shared.address.AddressTestMother.address
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.math.BigDecimal

class DispatchFormattingTest {

    @Test
    fun `should leave out absent and blank values when an object is created`() {
        // given
        val entries = arrayOf("a" to "x", "b" to null, "c" to " ", "d" to emptyMap<String, Any>())

        // when
        val result = jsonObjectOf(*entries)

        // then
        assertThat(result).isEqualTo(mapOf("a" to "x"))
    }

    @Test
    fun `should round to cents when an amount has floating point artifacts`() {
        // given
        val price = 10.1 + 20.2

        // when
        val amount = price.asAmount()

        // then
        assertThat(amount).isEqualTo(BigDecimal("30.30"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["0471234567", "0471/23.45.67", "+32 471 23 45 67", "0032471234567"])
    fun `should format as international number when the phone number is belgian`(number: String) {
        // given

        // when
        val result = number.asInternationalPhoneNumber()

        // then
        assertThat(result).isEqualTo("+32471234567")
    }

    @ParameterizedTest
    @ValueSource(strings = ["abc", "123", ""])
    fun `should return nothing when the phone number is not valid`(number: String) {
        // given

        // when
        val result = number.asInternationalPhoneNumber()

        // then
        assertThat(result).isNull()
    }

    @ParameterizedTest
    @CsvSource("BE,150", "NL,129", "GB,112", "UK,112", "LU,113", "FR,111", "DE,103", "XX,")
    fun `should map to the belcotax country code when the country is known`(country: String, code: String?) {
        // given

        // when
        val result = country.asBelcotaxCountry()

        // then
        assertThat(result).isEqualTo(code)
    }

    @Test
    fun `should leave out the box when the address has an empty one`() {
        // given
        val address = address().subPremise("").build()

        // when
        val result = address.asBelcotaxAddress()

        // then
        assertThat(result).isEqualTo(mapOf("s" to "Kerkstraat", "n" to "1", "p" to "9280", "c" to "Lebbeke", "l" to "150"))
    }

    @Test
    fun `should contain the box when the address has one`() {
        // given
        val address = address().subPremise("A").build()

        // when
        val result = address.asBelcotaxAddress()

        // then
        assertThat(result).containsEntry("b", "A")
    }
}
