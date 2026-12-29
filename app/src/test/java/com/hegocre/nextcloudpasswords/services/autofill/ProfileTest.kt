package com.hegocre.nextcloudpasswords.services.autofill

import com.hegocre.nextcloudpasswords.services.autofill.ProfileAutofillField.*
import org.junit.Assert.*
import org.junit.Test
import java.time.YearMonth

class ProfileTest {
    @Test fun chromiumTokensAndSections() {
        val a = ProfileAutofillField.parse(arrayOf("section-A", "shipping", "address-line1"), null)!!
        val b = ProfileAutofillField.parse(null, "section-a billing address-line1")!!
        assertNotEquals(a.first, b.first)
        assertEquals(ADDRESS_LINE_ONE, a.second)
        assertEquals(EMAIL, ProfileAutofillField.parse(null, "home email")?.second)
        assertEquals(CARD_NUMBER, ProfileAutofillField.parse(arrayOf("cc-number"), null)?.second)
        for (blocked in listOf("off", "cc-csc", "cc-type", "one-time-code", "username",
            "current-password", "email cc-number", "new-password", "off name")) {
            assertNull(ProfileAutofillField.parse(arrayOf("name"), blocked))
        }
    }

    private val now = YearMonth.of(2026, 12)
    private fun card(pan: String = "4242424242424242", month: String = "09", year: String = "2030") =
        LocalProfile("a", "Test", true, mapOf(CARD_NUMBER to pan, CARD_MONTH to month, CARD_YEAR to year))

    @Test fun expirationAndNumbers() {
        assertTrue(card().valid(now))
        assertFalse(card("4242424242424243").valid(now))
        assertFalse(card("0000000000000000").valid(now))
        assertFalse(card(month = "13").valid(now))
        assertFalse(card(year = "2024").valid(now))
        assertEquals("09/30", card().value(CARD_EXPIRY))
        assertEquals("2030-09", card().value(CARD_EXPIRY, monthInput = true))
        assertEquals("30", card().value(CARD_YEAR, 2))
        assertNull(card().value(CARD_NUMBER, 4))
        assertNull(card().value(NAME))
    }

    @Test fun contactsAreNotCards() {
        val contact = LocalProfile("b", "Home", false, mapOf(GIVEN_NAME to "Kim",
            FAMILY_NAME to "Test", ADDRESS_LINE_ONE to "Weg 1", ADDRESS_LINE_TWO to "OG",
            EMAIL to "kim@example.invalid", COUNTRY_CODE to "DE"))
        assertTrue(contact.valid(now))
        assertEquals("Kim Test", contact.value(NAME))
        assertEquals("Weg 1\nOG", contact.value(STREET_ADDRESS))
        assertEquals("DE", contact.value(COUNTRY_CODE))
        assertNull(contact.value(CARD_NUMBER))
        assertNull(contact.value(PHONE))
    }

    @Test fun singleFieldAndFallbacks() {
        assertEquals(EMAIL, ProfileHints.web(null, mapOf("type" to "email"))?.second)
        assertEquals(CITY, ProfileHints.web(null, mapOf("name" to "Stadt"))?.second)
        assertEquals(POSTAL_CODE, ProfileHints.web(null, mapOf("ua-autofill-hints" to "ADDRESS_HOME_ZIP"))?.second)
        assertEquals(PHONE, ProfileHints.android(arrayOf("phoneNumber")))
        assertNull(ProfileHints.android(arrayOf("creditCardSecurityCode")))
        assertNull(ProfileHints.android(arrayOf("username", "emailAddress")))
        for (hint in listOf("off", "username", "one-time-code", "cc-csc"))
            assertNull(ProfileHints.web(arrayOf(hint), mapOf("type" to "tel")))
        assertNull(ProfileHints.web(null, mapOf("type" to "tel", "id" to "otp")))
        assertNull(ProfileHints.web(null, mapOf("name" to "card_number")))
        assertEquals(ProfileAutofillField.parse(null, "shipping mobile tel")!!.first,
            ProfileAutofillField.parse(null, "shipping address-line1")!!.first)
    }

    @Test fun partialChangesPreserveMissingFields() {
        val p = LocalProfile("home", "Home", false, mapOf(CITY to "Bonn", PHONE to "+49 1234", GIVEN_NAME to "Kim"))
        val same = ProfileInput.from("test", false, listOf(PHONE to "+49-1234"))!!
        assertTrue(same.matches(p))
        val changed = ProfileInput.from("test", false, listOf(CITY to "Ulm", GIVEN_NAME to "", CARD_NUMBER to "1234"))!!
        assertEquals(mapOf(CITY to "Ulm"), changed.changes(p))
        assertEquals("Kim", changed.draft(p).value(GIVEN_NAME))
        assertEquals("Bonn", p.value(CITY))
        assertNotEquals(p.id, changed.draft(null).id)
        assertNull(ProfileInput.from("test", false, listOf(CITY to "Bonn", CITY to "Ulm")))
        assertNull(ProfileInput.from("test", false, listOf(EMAIL to " ")))
    }

    @Test fun cardInputAndIsolation() {
        val p = card()
        for (expiry in listOf("09/30","2030-09","0930","09 / 2030")) {
            val data = ProfileInput.from("test", true, listOf(CARD_EXPIRY to expiry,
                CARD_NUMBER to "4242 4242 4242 4242", CITY to "Bonn"))!!
            assertTrue(data.matches(p))
            assertNull(data.fields[CITY])
            assertTrue(data.candidates(listOf(card("4111111111111111"))).isEmpty())
        }
        assertNull(ProfileInput.from("test", true, listOf(CARD_NUMBER to "****4242")))
        assertNull(ProfileInput.from("test", true, listOf(CARD_MONTH to "12")))
    }
}
