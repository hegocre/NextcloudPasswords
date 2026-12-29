package com.hegocre.nextcloudpasswords.data.password

import org.junit.Assert.*
import org.junit.Test

class UrlPolicyDeviceTest {
    private val draft = OfflineChange.create(NewPassword(
        "synthetic", "Test", "a", "https://login.example.co.uk/account",
        "", "[]", "", "none", "", "root", 1, hidden = false, favorite = false
    ))
    private val row = draft.value.copy(id = "server", revision = "r1")

    @Test fun originsAreNotSubstringMatches() {
        assertTrue(UrlMode.DOMAIN.matches(row.url, "shop.example.co.uk"))
        assertFalse(UrlMode.DOMAIN.matches(row.url, "attacker.co.uk"))
        assertFalse(UrlMode.DOMAIN.matches("alice.github.io", "bob.github.io"))
        assertFalse(UrlMode.DOMAIN.matches("10.0.0.1", "10.0.0.2"))
        assertTrue(UrlMode.HOST.matches(row.url, "LOGIN.example.co.uk"))
        assertFalse(UrlMode.HOST.matches(row.url, "login.example.co.uk:8443"))
        assertFalse(UrlMode.HOST.matches(row.url, "www.login.example.co.uk"))
        assertTrue(UrlMode.SUBDOMAINS.matches(row.url, "a.login.example.co.uk"))
        assertFalse(UrlMode.SUBDOMAINS.matches(row.url, "badlogin.example.co.uk"))
        assertFalse(UrlMode.SUBDOMAINS.matches("co.uk", "example.co.uk"))
        assertFalse(UrlMode.SUBDOMAINS.matches("example.org", "example.org.evil.test"))
        assertTrue(UrlMode.WWW.matches("www.example.org", "example.org"))
        assertFalse(UrlMode.NEVER.matches(row.url, row.url))
        assertTrue(UrlMode.EXACT.matches(row.url, row.url))
        assertFalse(UrlMode.EXACT.matches(row.url, "login.example.co.uk", true))
        assertTrue(UrlMode.PREFIX.matches(row.url, row.url + "/reset"))
        assertFalse(UrlMode.PREFIX.matches("example.org", "example.org.evil.test"))
        assertFalse(row.copy(label = "shop.example.co.uk").matches("shop.example.co.uk", UrlMode.HOST))
        assertTrue(UrlPolicy(UrlMode.HOST, mapOf("server" to UrlMode.DOMAIN)).mode("server") == UrlMode.DOMAIN)
    }

}
