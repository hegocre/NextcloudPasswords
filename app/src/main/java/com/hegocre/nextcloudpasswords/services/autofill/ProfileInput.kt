package com.hegocre.nextcloudpasswords.services.autofill

import com.hegocre.nextcloudpasswords.services.autofill.ProfileAutofillField.*
import java.util.Locale
import java.util.UUID

/** A single form section. Never combine a card with a contact or infer a card from its suffix. */
internal class ProfileInput private constructor(
    val source: String, val card: Boolean, val fields: Map<ProfileAutofillField, String>
) {
    private fun same(key: ProfileAutofillField, a: String?, b: String): Boolean {
        if (a == null) return false
        return when (key) {
            PHONE -> a.filter(Char::isDigit) == b.filter(Char::isDigit)
            EMAIL -> a.equals(b, ignoreCase = true)
            else -> a.trim() == b
        }
    }

    fun changes(profile: LocalProfile) = fields.filter { (k, v) -> !same(k, profile.fields[k], v) }
    fun matches(profile: LocalProfile) = card == profile.card && changes(profile).isEmpty()
    fun candidates(profiles: List<LocalProfile>) = profiles.filter {
        it.card == card && (!card || it.fields[CARD_NUMBER] == fields[CARD_NUMBER])
    }.sortedBy { changes(it).size }

    fun draft(profile: LocalProfile?): LocalProfile {
        if (profile == null) return LocalProfile(UUID.randomUUID().toString(), "", card, fields)
        require(profile in candidates(listOf(profile)))
        return LocalProfile(profile.id, profile.label, card, profile.fields + changes(profile))
    }

    companion object {
        private fun country(value: String): String? = Locale.getISOCountries().firstOrNull {
            value.equals(it, true) || value.equals(Locale("", it).displayCountry, true) ||
                value.equals(Locale("", it).getDisplayCountry(Locale.ENGLISH), true)
        }

        fun from(source: String, card: Boolean, values: List<Pair<ProfileAutofillField, String>>): ProfileInput? {
            val result = linkedMapOf<ProfileAutofillField, String>()
            var conflict = false
            fun add(key: ProfileAutofillField, value: String?) {
                val v = value?.trim()?.takeIf { it.isNotBlank() && it.length <= 160 } ?: return
                if (v.any { it.isISOControl() || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' }) return
                if (result.put(key, v)?.let { it != v } == true) conflict = true
            }
            fun month(v: String) = add(CARD_MONTH, v.toIntOrNull()?.takeIf { it in 1..12 }?.toString()?.padStart(2,'0'))
            fun year(v: String) = add(CARD_YEAR, when {
                v.matches(Regex("[0-9]{2}")) -> "20$v"
                v.matches(Regex("[0-9]{4}")) -> v
                else -> null
            })
            for ((key, raw) in values) {
                val v = raw.trim()
                if (key.card != card || v.isBlank() || v.length > 320) continue
                when (key) {
                    CARD_NUMBER -> {
                        val pan = v.replace(Regex("[ -]"), "")
                        if (!pan.matches(Regex("[0-9]{12,19}"))) return null
                        add(key, pan)
                    }
                    CARD_MONTH -> month(v)
                    CARD_YEAR -> year(v)
                    CARD_EXPIRY -> {
                        val iso = Regex("""(\d{4})-(\d{2})""").matchEntire(v)
                        val exp = Regex("""(\d{2})\s*/?\s*(\d{2}|\d{4})""").matchEntire(v)
                        if (iso != null) { year(iso.groupValues[1]); month(iso.groupValues[2]) }
                        else if (exp != null) { month(exp.groupValues[1]); year(exp.groupValues[2]) }
                    }
                    NAME -> {
                        val name = v.split(Regex("\\s+"), limit = 2)
                        add(GIVEN_NAME, name.first())
                        add(FAMILY_NAME, name.getOrNull(1))
                    }
                    STREET_ADDRESS -> {
                        val lines = v.lines()
                        add(ADDRESS_LINE_ONE, lines.first())
                        add(ADDRESS_LINE_TWO, lines.drop(1).joinToString(", "))
                    }
                    COUNTRY_CODE, COUNTRY -> add(COUNTRY_CODE, country(v))
                    EMAIL -> if (v.matches(Regex("""[^\s@]+@[^\s@]+"""))) add(key, v)
                    PHONE -> if (v.matches(Regex("""[+0-9 ()./-]+""")) && v.count(Char::isDigit) >= 4) add(key, v)
                    else -> add(key, v)
                }
            }
            if (conflict || result.isEmpty() || (card && CARD_NUMBER !in result)) return null
            return ProfileInput(source, card, result)
        }
    }
}
