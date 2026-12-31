package com.hegocre.nextcloudpasswords.data.password

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordMatchingTest {

    private fun createPassword(
        id: String = "test-id",
        label: String = "Github",
        username: String = "user1",
        url: String = "https://github.com/login",
        customFields: String = ""
    ) = Password(
        id = id,
        label = label,
        username = username,
        password = "secretpassword",
        url = url,
        notes = "note",
        customFields = customFields,
        status = 0,
        statusCode = "GOOD",
        hash = "",
        folder = "root",
        revision = "rev1",
        share = null,
        shared = false,
        cseType = "none",
        cseKey = "",
        sseType = "none",
        client = "app",
        hidden = false,
        trashed = false,
        favorite = false,
        editable = true,
        edited = 0,
        created = 0,
        updated = 0
    )

    @Test
    fun matches_blankQuery_returnsTrue() {
        val password = createPassword()
        assertTrue(password.matches(""))
        assertTrue(password.matches("   "))
    }

    @Test
    fun matches_labelContainsQuery_returnsTrue() {
        val password = createPassword(label = "Nextcloud Vault")
        assertTrue(password.matches("Nextcloud"))
        assertTrue(password.matches("vault"))
        assertTrue(password.matches("CLOUD"))
    }

    @Test
    fun matches_labelDoesNotMatchAndUrlInvalid_returnsFalse() {
        val password = createPassword(label = "Github", url = "not-a-valid-url")
        assertFalse(password.matches("Gitlab"))
    }

    // NOTE: URL-domain matching branches of matches() use android.net.Uri and
    // cannot run on the JVM; they are covered by PasswordUrlMatchingTest in androidTest.

    @Test
    fun getOTP_emptyCustomFields_returnsNullPair() {
        val password = createPassword(customFields = "")
        val (otp, period) = password.getOTP()
        assertNull(otp)
        assertNull(period)
    }

    @Test
    fun getOTP_invalidCustomFieldsJson_returnsNullPair() {
        val password = createPassword(customFields = "{malformed-json}")
        val (otp, period) = password.getOTP()
        assertNull(otp)
        assertNull(period)
    }

    @Test
    fun getOTP_validOtpCustomField_returnsOtpValue() {
        // Base32 secret for "12345678901234567890" in Base32 is GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ
        val otpJson = """[{"label":"client.ios.otp","type":"text","value":"{\"secret\":\"GEZDGNBVGY3TQOJQ\"}"}]"""
        val password = createPassword(customFields = otpJson)
        val (otp, period) = password.getOTP()
        // OTP generator should return 6 digit string and remaining seconds long
        assertTrue(otp != null && otp.length == 6)
        assertTrue(period != null && period > 0)
    }
}
