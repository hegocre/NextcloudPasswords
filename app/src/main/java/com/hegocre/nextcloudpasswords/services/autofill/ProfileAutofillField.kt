package com.hegocre.nextcloudpasswords.services.autofill

import java.util.Locale
import java.time.YearMonth

/** Keep persisted enum names stable. Only explicitly marked fields are eligible. */
internal enum class ProfileAutofillField(val token: String, val card: Boolean = false) {
    NAME("name"), GIVEN_NAME("given-name"), FAMILY_NAME("family-name"),
    ORGANIZATION("organization"), EMAIL("email"), PHONE("tel"),
    STREET_ADDRESS("street-address"), ADDRESS_LINE_ONE("address-line1"),
    ADDRESS_LINE_TWO("address-line2"), CITY("address-level2"), REGION("address-level1"),
    POSTAL_CODE("postal-code"), COUNTRY("country-name"), COUNTRY_CODE("country"),
    CARDHOLDER("cc-name", true), CARD_NUMBER("cc-number", true),
    CARD_EXPIRY("cc-exp", true), CARD_MONTH("cc-exp-month", true), CARD_YEAR("cc-exp-year", true);

    companion object {
        val editable = entries - setOf(NAME, STREET_ADDRESS, COUNTRY, CARD_EXPIRY)
        private val grammar = Regex(
            """(?:(section-[^\s]+) )?(?:(shipping|billing) )?(?:(home|work|mobile) )?([a-z0-9-]+)(?: webauthn)?"""
        )

        fun parse(hints: Array<String>?, autocomplete: String?): Pair<String, ProfileAutofillField>? {
            // Chromium provides autocomplete tokens as individual Android hints.
            val raw = autocomplete ?: hints?.joinToString(" ") ?: return null
            val tokens = raw.lowercase(Locale.ROOT).trim().replace(Regex("\\s+"), " ")
            val match = grammar.matchEntire(tokens) ?: return null
            val field = entries.singleOrNull { it.token == match.groupValues[4] } ?: return null
            return match.groupValues.subList(1, 3).joinToString(" ") + " " to field
        }
    }
}

internal class LocalProfile(val id: String, val label: String, val card: Boolean,
                            val fields: Map<ProfileAutofillField, String>) {
    fun value(field: ProfileAutofillField, maxLength: Int = 0, monthInput: Boolean = false): String? {
        if (field.card != card) return null
        fun get(f: ProfileAutofillField) = fields[f].orEmpty()
        val year = get(ProfileAutofillField.CARD_YEAR)
        val month = get(ProfileAutofillField.CARD_MONTH)
        val result = when (field) {
            ProfileAutofillField.NAME -> listOf(get(ProfileAutofillField.GIVEN_NAME),
                get(ProfileAutofillField.FAMILY_NAME)).joinToString(" ").trim()
            ProfileAutofillField.STREET_ADDRESS -> listOf(get(ProfileAutofillField.ADDRESS_LINE_ONE),
                get(ProfileAutofillField.ADDRESS_LINE_TWO)).joinToString("\n").trim()
            ProfileAutofillField.COUNTRY -> get(ProfileAutofillField.COUNTRY_CODE).takeIf { it.isNotBlank() }
                ?.let { Locale("", it).displayCountry }.orEmpty()
            ProfileAutofillField.CARD_YEAR -> if (maxLength == 2) year.takeLast(2) else year
            ProfileAutofillField.CARD_EXPIRY -> when {
                monthInput -> "$year-$month"
                maxLength == 4 -> month + year.takeLast(2)
                maxLength == 7 -> "$month/$year"
                else -> "$month/${year.takeLast(2)}"
            }
            else -> get(field)
        }
        return result.takeIf { it.isNotBlank() && (maxLength <= 0 || it.length <= maxLength) }
    }

    fun valid(now: YearMonth): Boolean {
        if (label.isBlank() || label.length > 48 || fields.none { it.value.isNotBlank() } ||
            fields.any { it.key.card != card || it.key !in ProfileAutofillField.editable || it.value.length > 160 }) return false
        if (!card) return fields[ProfileAutofillField.COUNTRY_CODE].let {
            it.isNullOrEmpty() || it in Locale.getISOCountries()
        }
        val pan = fields[ProfileAutofillField.CARD_NUMBER] ?: return false
        if (!pan.matches(Regex("[0-9]{12,19}")) || pan.toSet().size == 1) return false
        val sum = pan.reversed().mapIndexed { i, c ->
            val n = c.digitToInt() * (1 + i % 2)
            n / 10 + n % 10
        }.sum()
        val month = fields[ProfileAutofillField.CARD_MONTH]?.toIntOrNull() ?: return false
        val year = fields[ProfileAutofillField.CARD_YEAR]?.toIntOrNull() ?: return false
        return sum % 10 == 0 && month in 1..12 && year in now.year..9999 && YearMonth.of(year, month) >= now
    }

    val title get() = if (card) "$label  •••• ${fields[ProfileAutofillField.CARD_NUMBER]?.takeLast(4)}" else label
}
