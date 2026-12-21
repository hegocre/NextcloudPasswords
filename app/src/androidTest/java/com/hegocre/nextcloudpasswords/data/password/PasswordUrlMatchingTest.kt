package com.hegocre.nextcloudpasswords.data.password

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Instrumented tests for the URL-domain branch of [Password.matches], which
 * depends on android.net.Uri (via toUri) and the OkHttp public-suffix list.
 * The label branch is covered on the JVM by PasswordMatchingTest.
 */
class PasswordUrlMatchingTest {

    private fun createPassword(label: String = "My Account", url: String) = Password(
        id = "test-id", label = label, username = "user1", password = "secret",
        url = url, notes = "", customFields = "", status = 0, statusCode = "GOOD",
        hash = "", folder = "root", revision = "rev1", share = null, shared = false,
        cseType = "none", cseKey = "", sseType = "none", client = "app",
        hidden = false, trashed = false, favorite = false, editable = true,
        edited = 0, created = 0, updated = 0
    )

    @Test
    fun matches_exactDomainInQueryUrlReturnsTrue() {
        val password = createPassword(url = "https://sub.example.com/page")
        assertTrue(password.matches("https://sub.example.com"))
    }

    @Test
    fun matches_bareDomainQueryMatchesWwwPasswordUrl() {
        val password = createPassword(url = "https://www.example.com/login")
        assertTrue(password.matches("example.com"))
    }

    @Test
    fun matches_wwwQueryMatchesBarePasswordUrl() {
        val password = createPassword(url = "https://example.com/login")
        assertTrue(password.matches("www.example.com"))
    }

    @Test
    fun matches_unrelatedDomainReturnsFalse() {
        val password = createPassword(url = "https://github.com/login")
        assertFalse(password.matches("gitlab.com"))
    }

    @Test
    fun matches_strictMatchingRejectsSubdomainOfPasswordDomain() {
        val password = createPassword(url = "https://example.com/login")
        assertFalse(password.matches("sub.example.com", strictUrlMatching = true))
    }

    @Test
    fun matches_nonStrictMatchingAcceptsSubdomainViaEffectiveTldPlusOne() {
        val password = createPassword(url = "https://example.co.uk/login")
        assertTrue(password.matches("sub.example.co.uk", strictUrlMatching = false))
    }
}
