package com.hegocre.nextcloudpasswords.utils.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Instrumented tests for the Android-backed validators in [android.text.TextUtils]
 * (`android.util.Patterns` / `android.webkit.URLUtil` are unavailable on the JVM).
 */
class TextUtilsTest {

    @Test
    fun isValidEmail_blankInputIsAccepted() {
        // Blank is accepted so fields can stay empty while editing.
        assertTrue("".isValidEmail())
        assertTrue("   ".isValidEmail())
    }

    @Test
    fun isValidEmail_validAddressesAreAccepted() {
        assertTrue("alice@example.com".isValidEmail())
        assertTrue("bob.smith+tag@sub.example.co.uk".isValidEmail())
        assertTrue("a@b.io".isValidEmail())
    }

    @Test
    fun isValidEmail_malformedAddressesAreRejected() {
        assertFalse("not-an-email".isValidEmail())
        assertFalse("alice@".isValidEmail())
        assertFalse("@example.com".isValidEmail())
        assertFalse("alice bob@example.com".isValidEmail())
        assertFalse("alice@@example.com".isValidEmail())
    }

    @Test
    fun isValidURL_blankInputIsAccepted() {
        assertTrue("".isValidURL())
        assertTrue("  ".isValidURL())
    }

    @Test
    fun isValidURL_fullyQualifiedUrlsAreAccepted() {
        assertTrue("https://example.com/login".isValidURL())
        assertTrue("http://sub.example.co.uk:8443/path?q=1".isValidURL())
    }

    @Test
    fun isValidURL_bareHostNamesAreAcceptedViaHttpPrefix() {
        // URLUtil rejects schemeless hosts, so isValidURL retries with an http:// prefix.
        assertTrue("example.com".isValidURL())
        assertTrue("www.example.com/login".isValidURL())
    }

    // NOTE: there is no "malformed URL" test case because
    // android.webkit.URLUtil.isValidUrl returns true for every malformed
    // input probed on API 37 ("http://", "::::", spaces in host, ...), so
    // isValidURL() currently never rejects a non-blank string. See the
    // Blocked / Needs Refactor list in the test-run summary.
}
