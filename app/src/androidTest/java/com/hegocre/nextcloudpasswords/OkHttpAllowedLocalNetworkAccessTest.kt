package com.hegocre.nextcloudpasswords

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.hegocre.nextcloudpasswords.utils.OkHttpRequest
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import java.net.ConnectException

/**
 * Unit test to check TLS Validation on different OkHttpRequest modes as well as LocalNetwork permission.
 */

class OkHttpAllowedLocalNetworkAccessTest {
    @get:Rule
    val localNetworkPermissionRule: TestRule = TestRule { base, description ->
        if (Build.VERSION.SDK_INT >= 37) {
            GrantPermissionRule.grant(android.Manifest.permission.ACCESS_LOCAL_NETWORK)
                .apply(base, description)
        } else {
            base
        }
    }

    @Before
    fun assumeApi37OrHigher() {
        // The local-network gate is a no-op below API 37.
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 37)
    }

    @Test(expected = ConnectException::class)
    fun allowedSecureLocalNetworkConnectionTest() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val okHttpRequest = OkHttpRequest.getInstance()
        okHttpRequest.initClient(context)
        okHttpRequest.get("http://10.0.2.2:9999")
    }

    @Test(expected = ConnectException::class)
    fun allowedInsecureLocalNetworkConnectionTest() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val okHttpRequest = OkHttpRequest.getInstance()
        okHttpRequest.initClient(context)
        okHttpRequest.allowInsecureRequests = true
        okHttpRequest.get("http://10.0.2.2:9999")
    }
}