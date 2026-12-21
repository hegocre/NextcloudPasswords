package com.hegocre.nextcloudpasswords

import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.utils.OkHttpRequest
import org.junit.Assert
import org.junit.Test
import java.net.SocketException
import javax.net.ssl.SSLHandshakeException

/**
 * Unit test to check TLS Validation on different OkHttpRequest modes as well as LocalNetwork permission.
 */

class OkHttpTlsValidationTest {
    @Test
    fun secureGetConnectionTest() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val okHttpRequest = OkHttpRequest.getInstance()
        okHttpRequest.initClient(context)
        okHttpRequest.allowInsecureRequests = false
        val request = okHttpRequest.get("https://tls-v1-2.badssl.com:1012/")
        Assert.assertEquals(200, request.code)
    }

    @Test
    fun insecureGetDisallowedConnectionTest() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val okHttpRequest = OkHttpRequest.getInstance()
        okHttpRequest.initClient(context)
        okHttpRequest.allowInsecureRequests = false
        try {
            okHttpRequest.get("https://self-signed.badssl.com/")
            Assert.fail("Expected the self-signed certificate to be rejected")
        } catch (_: SSLHandshakeException) {
            // Expected: handshake aborted locally due to untrusted certificate.
        } catch (_: SocketException) {
            // Also observed on API 37: the server resets the connection
            // while Conscrypt is aborting the handshake, which surfaces as
            // SocketException("Connection reset") instead of an
            // SSLHandshakeException. Either way the secure client refused
            // to complete the connection, which is what is being tested.
        }
    }

    @Test
    fun insecureGetAllowedConnectionTest() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val okHttpRequest = OkHttpRequest.getInstance()
        okHttpRequest.initClient(context)
        okHttpRequest.allowInsecureRequests = true
        val request = okHttpRequest.get("https://self-signed.badssl.com/")
        Assert.assertEquals(200, request.code)
    }
}