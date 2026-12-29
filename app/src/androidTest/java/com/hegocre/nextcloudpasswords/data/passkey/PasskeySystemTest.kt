package com.hegocre.nextcloudpasswords.data.passkey

import android.util.Base64
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import com.hegocre.nextcloudpasswords.utils.common.Result
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PasskeySystemTest {
    @Test
    fun createsAndUsesPasskeyThroughSystemPicker() = runBlocking {
        val keychain = CSEv1Keychain(mapOf("fixture" to "bc".repeat(32)), "fixture")
        val envelopes = mutableListOf<PasskeyEnvelope>()
        PasskeyEnvironment.testStore = object : PasskeyStore {
            override suspend fun save(passkey: PasskeyMaterial): Result<Unit> {
                envelopes += PasskeyEnvelope.seal(passkey, keychain)
                return Result.Success(Unit)
            }

            override suspend fun list(relyingPartyId: String): Result<List<PasskeyMaterial>> =
                Result.Success(envelopes.map { it.open(keychain) }
                    .filter { it.relyingPartyId == relyingPartyId })
        }
        PasskeyEnvironment.testOrigin = { caller, rp ->
            check(caller.packageName == "com.hegocre.nextcloudpasswords.debug" && rp == "example.test")
            "android:apk-key-hash:fixture"
        }
        try {
            val scenario = ActivityScenario.launch(PasskeyTestActivity::class.java)
            val ready = CompletableDeferred<PasskeyTestActivity>()
            scenario.onActivity { ready.complete(it) }
            val activity = ready.await()
            try {
                val manager = CredentialManager.create(activity)
                withTimeout(100_000) {
                    withContext(Dispatchers.Main) {
                        val created = manager.createCredential(activity, CreatePublicKeyCredentialRequest(
                            """{"extensions":{"prf":{"eval":{"first":"AQ"}}},"rp":{"id":"example.test","name":"Fixture"},"user":{"id":"AQ","name":"fixture","displayName":"Fixture"},"challenge":"AQIDBA","pubKeyCredParams":[{"type":"public-key","alg":-7}]}"""
                        )) as CreatePublicKeyCredentialResponse
                        val id = JSONObject(created.registrationResponseJson).getString("id")
                        val createdPrf = JSONObject(created.registrationResponseJson)
                            .getJSONObject("clientExtensionResults").getJSONObject("prf")
                        check(createdPrf.getBoolean("enabled"))
                        assertEquals(1, envelopes.size)
                        val found = manager.getCredential(activity, GetCredentialRequest(listOf(
                            GetPublicKeyCredentialOption(
                                """{"extensions":{"prf":{"eval":{"first":"AQ"}}},"rpId":"example.test","challenge":"BQYHCA==","allowCredentials":[{"type":"public-key","id":"$id"}]}"""
                            )
                        ))).credential as PublicKeyCredential
                        assertEquals(id, JSONObject(found.authenticationResponseJson).getString("id"))
                        val signedData = JSONObject(found.authenticationResponseJson)
                            .getJSONObject("response").getString("clientDataJSON")
                        val client = JSONObject(Base64.decode(signedData, Base64.URL_SAFE).decodeToString())
                        assertEquals("BQYHCA", client.getString("challenge"))
                        assertEquals("android:apk-key-hash:fixture", client.getString("origin"))
                        assertEquals("webauthn.get", client.getString("type"))
                        val loginPrf = JSONObject(found.authenticationResponseJson)
                            .getJSONObject("clientExtensionResults").getJSONObject("prf")
                        check(createdPrf.getJSONObject("results").getString("first") ==
                            loginPrf.getJSONObject("results").getString("first"))
                    }
                }
            } finally {
                withContext(Dispatchers.Main) { activity.finish() }
            }
        } finally {
            PasskeyEnvironment.testStore = null
            PasskeyEnvironment.testOrigin = null
        }
    }
}
