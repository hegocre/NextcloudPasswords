package com.hegocre.nextcloudpasswords.data.otp

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.data.passkey.PasskeyTestActivity
import com.hegocre.nextcloudpasswords.data.password.Password
import com.hegocre.nextcloudpasswords.ui.components.PasswordItemContent
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeePassOtpTest {
    // Public test input from RFC 6238, never a live credential.
    private val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
    private val uri = "otpauth://totp/Demo:sample?secret=$secret&issuer=Demo&digits=6&period=30"
    private val item = Password(
        "test", "KeePass · Demo", "sample@example.test", "example", "https://example.test",
        "Testkonto\n\notp: $uri", "", 0, "GOOD", "", "", "", null, false, "none", "", "",
        "", false, false, false, true, 0, 0, 0
    )

    @Test fun migratedNoteMatchesIndependentTotpCalculation() {
        val (code, expiry) = item.getOTP()
        val slot = requireNotNull(expiry) / 30000
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec("12345678901234567890".toByteArray(), "HmacSHA1"))
        val digest = mac.doFinal(ByteBuffer.allocate(8).putLong(slot).array())
        val offset = digest.last().toInt() and 15
        val expected = (ByteBuffer.wrap(digest, offset, 4).int and Int.MAX_VALUE) % 1000000
        check(code == expected.toString().padStart(6, '0'))
        assertTrue(expiry >= System.currentTimeMillis() - 1000)
        assertEquals("Testkonto", KeePassOtp.displayNotes(item.notes))
    }

    @Test fun readsLegacyFieldsAndRespectsNativeOverride() {
        val legacy = item.copy(notes = "TimeOtp-Secret-Base32: $secret\nTimeOtp-Length: 8\nTimeOtp-Algorithm: HMAC-SHA-256")
        assertEquals("sha256", legacy.otpConfig()?.algorithm)
        assertEquals(8, legacy.getOTP().first?.length)
        val native = """[{"label":"client.ios.otp","type":"data","value":"{\"secret\":\"$secret\",\"digits\":7}"}]"""
        assertEquals(7, item.copy(customFields = native).getOTP().first?.length)
        assertNull(item.copy(notes = "otp: bad").otpConfig())
        assertNull(item.copy(notes = "otp: $uri\notp: $uri").otpConfig())
        assertNull(item.copy(notes = "otp: " + uri.replace("totp", "hotp") + "&counter=0").otpConfig())
    }

    @Test fun showDetails() {
        val scenario = ActivityScenario.launch(PasskeyTestActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                NextcloudPasswordsTheme {
                    Surface(Modifier.fillMaxSize().systemBarsPadding()) {
                        PasswordItemContent(item, listOf("KeePass"), null, null, null, { _, _, _, _ -> })
                    }
                }
            }
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        Thread.sleep(2200)
        val screen = instrumentation.uiAutomation.takeScreenshot()
        instrumentation.targetContext.openFileOutput("otp-demo.png", 0).use {
            check(screen.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
        scenario.onActivity { it.finish() }
    }
}
