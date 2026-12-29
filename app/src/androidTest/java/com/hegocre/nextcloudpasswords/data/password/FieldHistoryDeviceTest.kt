package com.hegocre.nextcloudpasswords.data.password

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.window.DialogProperties
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import com.hegocre.nextcloudpasswords.ui.components.HistoryDialog
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import com.hegocre.nextcloudpasswords.utils.crypto.LazySodiumUtils
import com.hegocre.nextcloudpasswords.utils.crypto.encryptValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class FieldHistoryDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ctx = instrumentation.targetContext
    private val now = Password(
        "demo", "Demo", "demo", "current", "https://example.org", "notes", "",
        0, "GOOD", "", "root", "head", null, false, "none", "", "", "",
        false, false, false, true, 10, 1, 200
    )

    @Test fun decryptEachRevisionWithItsOwnKey() = runBlocking {
        val sodium = LazySodiumUtils.getSodium()
        val keys = CSEv1Keychain(listOf("one", "two").associateWith {
            sodium.sodiumBin2Hex(sodium.randomBytesBuf(32))
        }, "two")
        val past = listOf("two", "one").mapIndexed { i, key ->
            now.copy(cseType = "CSEv1r1", cseKey = key, label = "", username = "", url = "", notes = "",
                password = "test-$i".encryptValue(key, keys), revision = key, created = 100 - i)
        }
        val values = fieldHistory(now, "head" to past, keys).changes.getValue(HistoryField(HistoryKind.PASSWORD))
        assertTrue(values.map { it.text } == listOf("test-0", "test-1"))
    }

    private fun capture(file: String) {
        if (InstrumentationRegistry.getArguments().getString("demo") != "fixture") return
        compose.waitForIdle()
        Thread.sleep(700)
        ctx.openFileOutput(file, 0).use {
            check(instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun maskedUntilRevealedAndConfirmed() {
        val older = now.copy(password = "example", username = "previous", revision = "r1",
            created = 1747213200, notes = "prior notes", url = "https://old.example.org",
            customFields = """[{"label":"E-Mail","type":"email","value":"demo@example.org"}]""")
        val first = older.copy(revision = "r0", password = "earlier", created = 1742212200)
        val history = runBlocking { fieldHistory(now, "head" to listOf(older, first), null) }
        var restored: UpdatedPassword? = null
        compose.setContent {
            NextcloudPasswordsTheme {
                // In-memory synthetic values only. Real entry dialogs enforce SecureOn.
                HistoryDialog(history, emptyMap(), false, false, true, {}, {}, DialogProperties()) { key, value ->
                    restored = now.restoreField(key, value, 40)
                }
            }
        }
        capture("fields.png")
        compose.onNodeWithText(ctx.getString(R.string.password_attr_password)).performClick()
        compose.onNodeWithText("example").assertDoesNotExist()
        capture("previous.png")
        compose.onAllNodesWithContentDescription(ctx.getString(R.string.history_show))[0].performClick()
        compose.onNodeWithText("example").assertIsDisplayed()
        compose.onAllNodesWithText(ctx.getString(R.string.history_use))[0].performClick()
        compose.onNodeWithText(ctx.getString(R.string.history_explain)).assertIsDisplayed()
        assertNull(restored)
        compose.onAllNodesWithText(ctx.getString(R.string.history_use)).onLast().performClick()
        compose.runOnIdle {
            assertTrue(restored?.password == "example" && restored?.username == now.username)
        }
    }
}
