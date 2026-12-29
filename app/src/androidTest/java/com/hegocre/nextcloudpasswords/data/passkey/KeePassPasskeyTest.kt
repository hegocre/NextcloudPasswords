package com.hegocre.nextcloudpasswords.data.passkey

import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeePassPasskeyTest {
    @Test
    fun opensImportedCredentialAndPreservesIdAndBackupFlags() {
        val fixture = PasskeyAuthenticator.register("example.com", "fixture", "AQ", byteArrayOf(1))
        val material = fixture.material
        val pkcs8 = Base64.decode(material.privateKeyPkcs8, Base64.URL_SAFE)
        val pem = Base64.encodeToString(pkcs8, Base64.NO_WRAP).chunked(64).joinToString("\n")
        val note = """
            Fixture note
            KPEX_PASSKEY_PRIVATE_KEY_PEM: -----BEGIN PRIVATE KEY-----
            ${pem.replace("\n", "\n            ")}
            -----END PRIVATE KEY-----
            KPEX_PASSKEY_CREDENTIAL_ID: ${material.credentialId}
            KPEX_PASSKEY_USER_HANDLE: AQ
            KPEX_PASSKEY_USERNAME: fixture
            KPEX_PASSKEY_RELYING_PARTY: example.com
            KPEX_PASSKEY_FLAG_BE: 1
            KPEX_PASSKEY_FLAG_BS: 1
        """.trimIndent()
        val keychain = CSEv1Keychain(mapOf("fixture" to "bc".repeat(32)), "fixture")
        assertNull(KeePassPasskey.findForRelyingParty(note, "other.test"))
        val detected = requireNotNull(KeePassPasskey.findForRelyingParty(note, "example.com"))
        val reopened = PasskeyEnvelope.seal(detected, keychain).open(keychain)
        assertEquals(material.credentialId, reopened.credentialId)
        assertEquals(material.privateKeyPkcs8, reopened.privateKeyPkcs8)
        val assertion = PasskeyAuthenticator.authenticate(reopened, "example.com", byteArrayOf(2))
        val authData = Base64.decode(
            assertion.getJSONObject("response").getString("authenticatorData"), Base64.URL_SAFE
        )
        assertEquals(0x1d, authData[32].toInt())
        val secret = Base64.encodeToString(ByteArray(32) { it.toByte() }, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val withPrf = KeePassPasskey.read(note + "\nKPEX_PASSKEY_PRF: $secret")
        val restored = PasskeyEnvelope.seal(withPrf, keychain).open(keychain)
        val request = org.json.JSONObject("""
            {"allowCredentials":[{"type":"public-key","id":"${restored.credentialId}"}],
             "extensions":{"prf":{"eval":{"first":"Ag"},"evalByCredential":{
               "${restored.credentialId}":{"first":"AQ","second":"Ag"}}}}}
        """)
        val prf = PasskeyAuthenticator.authenticate(restored, "example.com", byteArrayOf(2), request = request)
            .getJSONObject("clientExtensionResults").getJSONObject("prf").getJSONObject("results")
        assertEquals("_ekHAWeha47SwCiPMUA-F6ol6YB0CHaIpLPwj9sEolI", prf.getString("first"))
        assertEquals("3eykv3WwR-1x7S5kiVw9TuZIe-74ZE4icWnkzEr1fgw", prf.getString("second"))
        assertEquals(0, PasskeyAuthenticator.authenticate(restored, "example.com", byteArrayOf(2))
            .getJSONObject("clientExtensionResults").length())
        request.remove("allowCredentials")
        assertThrows(IllegalArgumentException::class.java) {
            PasskeyAuthenticator.authenticate(restored, "example.com", byteArrayOf(2), request = request)
        }
        assertThrows(IllegalArgumentException::class.java) {
            KeePassPasskey.read(note + "\nKPEX_PASSKEY_PRF: fixture")
        }
    }

    @Test
    fun opensEd25519KeePassCredentialAndSignsValidAssertion() {
        val rp = "ed25519.example.test"
        val sodium = com.hegocre.nextcloudpasswords.utils.crypto.LazySodiumUtils.getSodium()
        val seed = ByteArray(32) { (it + 7).toByte() }
        val publicRaw = ByteArray(32)
        val secretKey = ByteArray(64)
        assertTrue(sodium.cryptoSignSeedKeypair(publicRaw, secretKey, seed))
        val pkcs8 = KeePassPasskey.ED25519_PKCS8_PREFIX + seed
        assertEquals(48, pkcs8.size)
        val pemSingleLine = Base64.encodeToString(pkcs8, Base64.NO_WRAP)
        val credId = Base64.encodeToString(ByteArray(16) { (it + 1).toByte() }, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val handle = Base64.encodeToString(ByteArray(32) { (it + 10).toByte() }, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val note = """
            Synthetic Ed25519 fixture
            KPEX_PASSKEY_CREDENTIAL_ID: $credId
            KPEX_PASSKEY_FLAG_BE: 1
            KPEX_PASSKEY_FLAG_BS: 1
            KPEX_PASSKEY_PRIVATE_KEY_PEM: -----BEGIN PRIVATE KEY-----
            $pemSingleLine
            -----END PRIVATE KEY-----
            KPEX_PASSKEY_RELYING_PARTY: $rp
            KPEX_PASSKEY_USERNAME: ed-fixture
            KPEX_PASSKEY_USER_HANDLE: $handle
        """.trimIndent()

        val detected = requireNotNull(KeePassPasskey.findForRelyingParty(note, rp))
        assertEquals(PasskeyMaterial.ALGORITHM_EDDSA, detected.algorithm)
        assertEquals(credId, detected.credentialId)
        val keychain = CSEv1Keychain(mapOf("fixture" to "bc".repeat(32)), "fixture")
        val reopened = PasskeyEnvelope.seal(detected, keychain).open(keychain)
        assertEquals(PasskeyMaterial.ALGORITHM_EDDSA, reopened.algorithm)

        val clientDataHash = java.security.MessageDigest.getInstance("SHA-256").digest("browser-client-data".encodeToByteArray())
        val assertion = PasskeyAuthenticator.authenticate(reopened, rp, "{}".encodeToByteArray(), clientDataHash)
            .getJSONObject("response")
        val authData = Base64.decode(assertion.getString("authenticatorData"), Base64.URL_SAFE)
        val sig = Base64.decode(assertion.getString("signature"), Base64.URL_SAFE)
        assertEquals(0x1d, authData[32].toInt())
        assertEquals(64, sig.size)

        val message = authData + clientDataHash
        assertTrue(sodium.cryptoSignVerifyDetached(sig, message, message.size, publicRaw))
    }

    @Test
    fun matchesCredentialIgnoresBase64PaddingAndPasskeyBrowsersAssetIsValid() {
        val options = org.json.JSONObject(
            """{"allowCredentials":[{"type":"public-key","id":"AQIDBA=="}]}"""
        )
        assertTrue(matchesCredential(options, "allowCredentials", "AQIDBA", false))
        assertTrue(matchesCredential(options, "allowCredentials", "AQIDBA==", false))
        assertFalse(matchesCredential(options, "allowCredentials", "BQYHCA", false))

        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val allowlist = context.assets.open("passkey_browsers.json").bufferedReader().use { it.readText() }
        val json = org.json.JSONObject(allowlist)
        val apps = json.getJSONArray("apps")
        val packages = (0 until apps.length()).map {
            apps.getJSONObject(it).getJSONObject("info").getString("package_name")
        }
        assertTrue("com.android.chrome" in packages)
        assertTrue("com.brave.browser" in packages)
    }

    @Test
    fun acceptsBrowserRootUrlAndChecksRelyingPartyBoundary() {
        val origin = "https://app.example.org"
        for (url in listOf(origin, "$origin/", "$origin:443/")) {
            assertEquals(origin to "app.example.org", NativePasskeyCaller.browserOriginAndRp(url, null))
            assertEquals(origin to "example.org", NativePasskeyCaller.browserOriginAndRp(url, "example.org"))
        }
        assertEquals("$origin:8443" to "example.org",
            NativePasskeyCaller.browserOriginAndRp("$origin:8443/", "example.org"))
        for (url in listOf("http://example.org", "https://notexample.org/",
            "https://example.org.evil.test/", "https://a@example.org/", "$origin/a",
            "$origin//", "$origin/?a", "$origin/#fragment")) {
            assertThrows(IllegalArgumentException::class.java) {
                NativePasskeyCaller.browserOriginAndRp(url, "example.org")
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            NativePasskeyCaller.browserOriginAndRp(origin, "org")
        }
    }
}
