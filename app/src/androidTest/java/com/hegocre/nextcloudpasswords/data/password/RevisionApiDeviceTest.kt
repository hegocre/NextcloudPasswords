package com.hegocre.nextcloudpasswords.data.password

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.api.ApiController
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import com.hegocre.nextcloudpasswords.utils.common.Result
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class RevisionApiDeviceTest {
    @Test fun restoreServerField() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("vaultFixture") == "isolated")
        assumeTrue(Build.HARDWARE in setOf("ranchu", "goldfish"))
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(ctx.packageName.endsWith(".debug"))
        val user = UserController.getInstance(ctx)
        check(!user.isLoggedIn)
        user.logIn("https://127.0.0.1:18443", "fixture", "fixture")
        PreferencesManager.getInstance(ctx).setSkipCertificateValidation(true)
        val api = ApiController.getInstance(ctx)
        check(api.openSession(null))
        val current = (api.listPasswords() as Result.Success).data.single()
        check(current.id == "sample-entry")
        val response = (api.revisionHistory(current.id) as Result.Success).data
        val history = fieldHistory(current, parseRevisions(current, response), null)
        check(!history.incomplete && !history.stale)
        val key = HistoryField(HistoryKind.USERNAME)
        val update = current.restoreField(key, history.changes.getValue(key).single(), 40)
        assertTrue(api.updatePassword(update))
        val saved = (api.listPasswords() as Result.Success).data.single()
        assertTrue(saved.revision == "r3" && saved.username == "previous" &&
            current.password == saved.password && current.notes == saved.notes)
        assertFalse(api.updatePassword(update))
    }
}
