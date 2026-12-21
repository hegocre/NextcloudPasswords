package com.hegocre.nextcloudpasswords

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.utils.OkHttpRequest
import com.hegocre.nextcloudpasswords.utils.OkHttpRequest.Companion.LocalNetworkAccessPermissionRequiredException
import org.junit.After
import org.junit.Assume
import org.junit.Before
import org.junit.Test

/**
 * Unit test to check TLS Validation on different OkHttpRequest modes as well as LocalNetwork permission.
 */

class OkHttpDeniedLocalNetworkAccessTest {

    /**
     * A context that always reports ACCESS_LOCAL_NETWORK as denied.
     *
     * The gate in [OkHttpRequest] consults
     * `ContextCompat.checkSelfPermission(context, ACCESS_LOCAL_NETWORK)`
     * with the context handed to `initClient`, and it runs *before* any
     * connection is attempted -- so no local server needs to exist on
     * 10.0.2.2:9999 for these tests.
     *
     * Forcing the answer this way (instead of revoking the runtime
     * permission) is necessary for two reasons:
     *  - OkHttpAllowedLocalNetworkAccessTest's GrantPermissionRule grants
     *    the permission and never revokes it, so in a full-suite run the
     *    grant leaks into this class and a system-level check would see
     *    PERMISSION_GRANTED.
     *  - Revoking a runtime permission via UiAutomation kills the app
     *    process, and instrumentation runs in that same process, which
     *    aborts the whole test run.
     */
    private class LocalNetworkDenyingContext(base: Context) : ContextWrapper(base) {
        // OkHttpRequest is a singleton and initClient stacks a new
        // interceptor capturing this context on every call, so the denial
        // must be switchable off after the test or it would leak into
        // later tests (e.g. the Allowed ones) in the same process.
        var denyLocalNetwork = true

        override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
            if (denyLocalNetwork && permission == Manifest.permission.ACCESS_LOCAL_NETWORK) {
                PackageManager.PERMISSION_DENIED
            } else {
                super.checkPermission(permission, pid, uid)
            }

        override fun checkSelfPermission(permission: String): Int =
            if (denyLocalNetwork && permission == Manifest.permission.ACCESS_LOCAL_NETWORK) {
                PackageManager.PERMISSION_DENIED
            } else {
                super.checkSelfPermission(permission)
            }
    }

    private var denyingContext: LocalNetworkDenyingContext? = null

    @Before
    fun assumeApi37OrHigher() {
        // The local-network gate is a no-op below API 37.
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 37)
    }

    @After
    fun disableDenyingContext() {
        denyingContext?.denyLocalNetwork = false
        denyingContext = null
    }

    private fun denyingContext(): LocalNetworkDenyingContext =
        LocalNetworkDenyingContext(
            InstrumentationRegistry.getInstrumentation().targetContext
        ).also { denyingContext = it }

    @Test(expected = LocalNetworkAccessPermissionRequiredException::class)
    fun deniedSecureLocalNetworkConnectionTest() {
        val okHttpRequest = OkHttpRequest.getInstance()
        okHttpRequest.initClient(denyingContext())
        okHttpRequest.get("http://10.0.2.2:9999")
    }

    @Test(expected = LocalNetworkAccessPermissionRequiredException::class)
    fun deniedInsecureLocalNetworkConnectionTest() {
        val okHttpRequest = OkHttpRequest.getInstance()
        okHttpRequest.initClient(denyingContext())
        okHttpRequest.allowInsecureRequests = true
        okHttpRequest.get("http://10.0.2.2:9999")
    }
}
