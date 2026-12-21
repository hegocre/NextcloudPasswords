package com.hegocre.nextcloudpasswords.data.otp

import com.hegocre.nextcloudpasswords.data.otp.OTP.Companion.formatOtp
import com.hegocre.nextcloudpasswords.data.otp.OTP.Companion.isValidSecret
import dev.turingcomplete.kotlinonetimepassword.HmacAlgorithm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for OTP helpers not covered by [OTPTest] (URL parsing):
 * code formatting, secret validation, algorithm mapping and code generation.
 */
class OTPHelpersTest {

    // RFC 4226 test secret: ASCII "12345678901234567890"
    private val rfcSecret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"

    // --- formatOtp ---

    @Test
    fun formatOtp_sixDigitsGroupedByThreeByDefault() {
        assertEquals("755 224", "755224".formatOtp())
    }

    @Test
    fun formatOtp_eightDigitsGroupedByFourByDefault() {
        assertEquals("1234 5678", "12345678".formatOtp())
    }

    @Test
    fun formatOtp_nineDigitsGroupedByThreeByDefault() {
        assertEquals("123 456 789", "123456789".formatOtp())
    }

    @Test
    fun formatOtp_explicitChunkSizeIsHonoured() {
        assertEquals("12 34 56", "123456".formatOtp(chunkSize = 2))
        assertEquals("123456", "123456".formatOtp(chunkSize = 6))
    }

    @Test
    fun formatOtp_nonDigitCharactersAreStripped() {
        assertEquals("755 224", "755-224".formatOtp())
        assertEquals("755 224", " 755 224 ".formatOtp())
        assertEquals("", "abcdef".formatOtp())
        assertEquals("", "".formatOtp())
    }

    // --- isValidSecret ---

    @Test
    fun isValidSecret_canonicalSecretIsAccepted() {
        assertTrue("JBSWY3DPEHPK3PXP".isValidSecret())
        assertTrue(rfcSecret.isValidSecret())
    }

    @Test
    fun isValidSecret_caseSpacesHyphensAndPaddingAreNormalized() {
        assertTrue("jbsw y3dp-ehpk3pxp".isValidSecret())
        assertTrue("JBSWY3DPEHPK3PXP====".isValidSecret())
    }

    @Test
    fun isValidSecret_emptyOrTooShortSecretsAreRejected() {
        assertFalse("".isValidSecret())
        assertFalse("    ".isValidSecret())
        // Decodes to only a few bytes, below the 10-byte minimum.
        assertFalse("JBSWY===".isValidSecret())
    }

    @Test
    fun isValidSecret_nonBase32CharactersAreRejected() {
        assertFalse("INVALID1".isValidSecret())
        assertFalse("JBSWY3DP!".isValidSecret())
    }

    // --- Algorithm mapping ---

    @Test
    fun toHmacAlgorithm_mapsKnownAlgorithms() {
        assertEquals(HmacAlgorithm.SHA1, OTP.Companion.Algorithm.toHmacAlgorithm("sha1"))
        assertEquals(HmacAlgorithm.SHA256, OTP.Companion.Algorithm.toHmacAlgorithm("sha256"))
        assertEquals(HmacAlgorithm.SHA512, OTP.Companion.Algorithm.toHmacAlgorithm("sha512"))
    }

    @Test
    fun toHmacAlgorithm_unknownAlgorithmsFallBackToSha1() {
        assertEquals(HmacAlgorithm.SHA1, OTP.Companion.Algorithm.toHmacAlgorithm("md5"))
        assertEquals(HmacAlgorithm.SHA1, OTP.Companion.Algorithm.toHmacAlgorithm(""))
        // Matching is exact/lowercase only.
        assertEquals(HmacAlgorithm.SHA1, OTP.Companion.Algorithm.toHmacAlgorithm("SHA256"))
    }

    // --- getNext ---

    @Test
    fun getNext_incrementsCounterOnly() {
        val otp = OTP(
            secret = rfcSecret, type = "hotp", algorithm = "sha256",
            digits = 8, counter = 41L, period = 60, issuer = "Example", accountName = "alice"
        )

        val next = otp.getNext()

        assertEquals(42L, next.counter)
        assertEquals(41L, otp.counter)
        assertEquals(otp.copy(counter = 42L), next)
    }

    // --- getCurrent ---

    @Test
    fun getCurrent_hotpMatchesRfc4226Vectors() {
        val counter0 = OTP(secret = rfcSecret, type = "hotp", counter = 0L)
        val counter1 = OTP(secret = rfcSecret, type = "hotp", counter = 1L)

        assertEquals("755224", counter0.getCurrent().first)
        assertEquals("287082", counter1.getCurrent().first)
        assertNull(counter0.getCurrent().second)
    }

    @Test
    fun getCurrent_unknownTypeReturnsNullPair() {
        val otp = OTP(secret = rfcSecret, type = "steam")

        val (code, expiry) = otp.getCurrent()

        assertNull(code)
        assertNull(expiry)
    }

    @Test
    fun getCurrent_totpReturnsDigitCodeWithExpiryWithinCurrentPeriod() {
        // timeslotStart() returns epoch milliseconds, so expiry is a millisecond timestamp.
        val beforeMs = System.currentTimeMillis()
        val (code, expiry) = OTP(secret = rfcSecret, type = "totp", period = 30).getCurrent()

        assertTrue(code != null && code.length == 6 && code.all { it.isDigit() })
        assertTrue(expiry != null && expiry >= beforeMs - 1_000 && expiry <= beforeMs + 30_000)
    }
}
