package com.hegocre.nextcloudpasswords.data.passkey

import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import com.hegocre.nextcloudpasswords.utils.common.Result
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChromePasskeySystemTest {
    @Test
    fun createsAndRetrievesBrowserCredential() = runBlocking {
        val keychain = CSEv1Keychain(mapOf("fixture" to "bc".repeat(32)), "fixture")
        val created = CompletableDeferred<PasskeyEnvelope>()
        val fetched = CompletableDeferred<Unit>()
        PasskeyEnvironment.testStore = object : PasskeyStore {
            override suspend fun save(passkey: PasskeyMaterial): Result<Unit> {
                check(passkey.relyingPartyId == RP)
                check(created.complete(PasskeyEnvelope.seal(passkey, keychain)))
                return Result.Success(Unit)
            }

            override suspend fun list(relyingPartyId: String): Result<List<PasskeyMaterial>> {
                check(relyingPartyId == RP)
                if (!created.isCompleted) return Result.Success(emptyList())
                fetched.complete(Unit)
                return Result.Success(listOf(created.await().open(keychain)))
            }
        }
        try {
            check(PasskeyEnvironment.testOrigin == null)
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://$RP/"))
                    .setPackage("com.android.chrome")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            withTimeout(180_000) {
                created.await()
                fetched.await()
                // Leave time for the test operator to complete the second picker and see the RP verdict.
                kotlinx.coroutines.delay(35_000)
            }
        } finally {
            PasskeyEnvironment.testStore = null
        }
    }

    private companion object {
        const val RP = "webauthn.io"
    }
}
