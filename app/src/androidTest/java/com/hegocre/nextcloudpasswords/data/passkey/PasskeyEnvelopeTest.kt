package com.hegocre.nextcloudpasswords.data.passkey

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PasskeyEnvelopeTest {
    private val keychain = CSEv1Keychain(mapOf("test-key" to "bc".repeat(32)), "test-key")
    private val passkey = PasskeyMaterial("example.test", "abc", "def", "tester", "fixture-key")

    @Test
    fun roundTripsWithoutExposingPayloadInSerializedEnvelope() {
        val serialized = Json.encodeToString(PasskeyEnvelope.seal(passkey, keychain))
        assertFalse(serialized.contains("fixture-key"))
        val restored = Json.decodeFromString<PasskeyEnvelope>(serialized).open(keychain)
        assertEquals(passkey.relyingPartyId, restored.relyingPartyId)
        assertEquals(passkey.credentialId, restored.credentialId)
        assertEquals(passkey.userHandle, restored.userHandle)
        assertEquals(passkey.userName, restored.userName)
        assertEquals(passkey.privateKeyPkcs8, restored.privateKeyPkcs8)
    }

    @Test
    fun refusesToWriteOrReadWithoutKey() {
        val emptyKeychain = CSEv1Keychain(emptyMap(), "")
        assertThrows(IllegalArgumentException::class.java) {
            PasskeyEnvelope.seal(passkey, emptyKeychain)
        }
        val envelope = PasskeyEnvelope.seal(passkey, keychain)
        assertThrows(IllegalArgumentException::class.java) {
            envelope.open(emptyKeychain)
        }
    }
}
