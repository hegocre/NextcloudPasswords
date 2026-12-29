package com.hegocre.nextcloudpasswords.api

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.utils.network.OkHttpRequest
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert
import org.junit.Before
import org.junit.Test

class ApiControllerTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        with(UserController.getInstance(context)) {
            runBlocking { logIn("", "", "") }
        }
    }

    @Test
    fun ignoreCertificateErrorsTest() {
        PreferencesManager.getInstance(context).setSkipCertificateValidation(true)
        ApiController.getInstance(context)
        val okHttpRequest = OkHttpRequest.getInstance()
        Assert.assertEquals(true, okHttpRequest.allowInsecureRequests)
    }
}