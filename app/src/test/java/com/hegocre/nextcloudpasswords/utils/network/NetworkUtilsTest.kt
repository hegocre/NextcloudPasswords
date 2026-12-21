package com.hegocre.nextcloudpasswords.utils.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * Unit tests for network utility functions in [NetworkUtils.kt].
 */
class NetworkUtilsTest {

    @Test
    fun extractDomain_validHttpAndHttpsUrls_returnsHostName() {
        assertEquals("example.com", extractDomain("https://example.com/login"))
        assertEquals("sub.domain.org", extractDomain("https://sub.domain.org:8443/index.php?q=1"))
        assertEquals("localhost", extractDomain("http://localhost:8080"))
    }

    @Test
    fun extractDomain_plainStringOrMalformedUrl_returnsOriginalString() {
        assertEquals("example.com", extractDomain("example.com"))
        assertEquals("invalid url string", extractDomain("invalid url string"))
    }

    @Test
    fun isDeviceLocalAddress_publicIpAddress_returnsFalse() {
        val googleDns = InetAddress.getByName("8.8.8.8")
        val cloudflareDns = InetAddress.getByName("1.1.1.1")

        assertFalse(googleDns.isDeviceLocalAddress())
        assertFalse(cloudflareDns.isDeviceLocalAddress())
    }

    @Test
    fun isDeviceLocalAddress_loopbackAddress_returnsFalse() {
        val loopback = InetAddress.getByName("127.0.0.1")

        assertFalse(loopback.isDeviceLocalAddress())
    }

    @Test
    fun isDeviceLocalAddress_ipv6Addresses_returnsFalse() {
        val ipv6Loopback = InetAddress.getByName("::1")
        val ipv6Global = InetAddress.getByName("2001:db8::1")

        assertFalse(ipv6Loopback.isDeviceLocalAddress())
        assertFalse(ipv6Global.isDeviceLocalAddress())
    }

    @Test
    fun isDeviceLocalAddress_activeSiteLocalInterface_returnsTrue() {
        val siteLocalInterfaceAddress = NetworkInterface.getNetworkInterfaces().asSequence()
            .filter { !it.isLoopback && it.isUp }
            .flatMap { it.interfaceAddresses }
            .mapNotNull { it.address as? Inet4Address }
            .firstOrNull { it.isSiteLocalAddress }

        if (siteLocalInterfaceAddress != null) {
            assertTrue(siteLocalInterfaceAddress.isDeviceLocalAddress())
        }
    }
}
