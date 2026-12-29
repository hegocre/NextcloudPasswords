package com.hegocre.nextcloudpasswords.services.autofill

import org.junit.Test
import org.junit.Assert.*

class OtpFieldTest {
    @Test fun focusedCode() {
        assertTrue(OtpField.matches("com.instagram.android", listOf("Code"), true, false))
        assertTrue(OtpField.matches("com.instagram.android", emptyList(), true, true))
        assertTrue(OtpField.matches("test", listOf("one-time-code"), false, false))
        assertTrue(OtpField.matches("test", listOf("smsOTPCode"), true, false))
    }

    @Test fun skipAmbiguousFields() {
        assertFalse(OtpField.matches("test", listOf("Code"), true, true))
        assertFalse(OtpField.matches("com.instagram.android", emptyList(), true, false))
        for (blocked in listOf("pin", "password", "postalCode", "creditCardSecurityCode", "cvv")) {
            assertFalse(OtpField.matches("com.instagram.android", listOf(blocked, "Code"), true, true))
        }
    }
}
