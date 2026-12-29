package com.hegocre.nextcloudpasswords.data.passkey

import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec

@RunWith(AndroidJUnit4::class)
class PasskeyAuthenticatorTest {
    @Test
    fun registrationPublicKeyVerifiesAssertionAndRejectsAnotherRelyingParty() {
        val rp = "example.test"
        val registration = PasskeyAuthenticator.register(rp, "fixture", "AQ", byteArrayOf(1))
        val response = registration.response.getJSONObject("response")
        val attestation = decode(response.getString("attestationObject"))
        val x = BigInteger(1, attestation.copyOfRange(attestation.size - 67, attestation.size - 35))
        val y = BigInteger(1, attestation.takeLast(32).toByteArray())
        val curve = AlgorithmParameters.getInstance("EC").apply {
            init(ECGenParameterSpec("secp256r1"))
        }.getParameterSpec(ECParameterSpec::class.java)
        val publicKey = KeyFactory.getInstance("EC")
            .generatePublic(ECPublicKeySpec(ECPoint(x, y), curve))
        val challenge = byteArrayOf(2)
        val assertion = PasskeyAuthenticator.authenticate(registration.material, rp, challenge)
            .getJSONObject("response")
        val authenticatorData = decode(assertion.getString("authenticatorData"))
        val digest = MessageDigest.getInstance("SHA-256")
        assertArrayEquals(digest.digest(rp.encodeToByteArray()), authenticatorData.copyOf(32))
        val valid = Signature.getInstance("SHA256withECDSA").run {
            initVerify(publicKey)
            update(authenticatorData)
            update(digest.digest(challenge))
            verify(decode(assertion.getString("signature")))
        }
        assertTrue(valid)
        assertThrows(IllegalArgumentException::class.java) {
            PasskeyAuthenticator.authenticate(registration.material, "other.test", challenge)
        }
    }

    @Test
    fun ed25519RegistrationPublicKeyVerifiesAssertion() {
        val rp = "ed-reg.example.test"
        val registration = PasskeyAuthenticator.register(
            rp, "ed-user", "AQ", byteArrayOf(1), PasskeyMaterial.ALGORITHM_EDDSA
        )
        val response = registration.response.getJSONObject("response")
        val attestation = decode(response.getString("attestationObject"))
        val rawPublic = attestation.takeLast(32).toByteArray()
        val challenge = byteArrayOf(3, 4, 5)
        val assertion = PasskeyAuthenticator.authenticate(registration.material, rp, challenge)
            .getJSONObject("response")
        val authenticatorData = decode(assertion.getString("authenticatorData"))
        val digest = MessageDigest.getInstance("SHA-256")
        val message = authenticatorData + digest.digest(challenge)
        val sodium = com.hegocre.nextcloudpasswords.utils.crypto.LazySodiumUtils.getSodium()
        assertTrue(
            sodium.cryptoSignVerifyDetached(
                decode(assertion.getString("signature")),
                message,
                message.size,
                rawPublic
            )
        )
        // Cross-verify with JCA Ed25519 public key? Skipped because AndroidKeyStore intercepts Ed25519 on API 35.
    }

    @Test
    fun nativeChallengesHaveCanonicalEncodingAndPreserveOrigin() {
        val origin = "android:apk-key-hash:fixture"
        for (operation in listOf("create", "get")) {
            for (input in listOf("-_8", "-_8=", "+/8=", "+/8")) {
                val options = JSONObject().put("challenge", input)
                val data = JSONObject(clientData(operation, options, origin, null).decodeToString())
                assertEquals("-_8", data.getString("challenge"))
                assertEquals("webauthn.$operation", data.getString("type"))
                assertEquals(origin, data.getString("origin"))
                assertFalse(data.getBoolean("crossOrigin"))
            }
        }
        for (bad in listOf("", "A", "AQ=", "A B", "+_8=", "AB==", 42)) {
            assertThrows(IllegalArgumentException::class.java) {
                clientData("get", JSONObject().put("challenge", bad), origin, null)
            }
        }
        assertEquals("{}", clientData("get", JSONObject(), "https://example.test", ByteArray(32))
            .decodeToString())
    }

    @Test
    fun prfCapabilityQueryDoesNotReturnAnEmptyResultDuringAuthentication() {
        val request = JSONObject("""{"extensions":{"prf":{}}}""")
        val created = PasskeyAuthenticator.register("example.test", "fixture", "AQ", byteArrayOf(1),
            request = request)
        assertTrue(created.response.getJSONObject("clientExtensionResults").getJSONObject("prf")
            .getBoolean("enabled"))
        val assertion = PasskeyAuthenticator.authenticate(created.material, "example.test",
            byteArrayOf(2), request = request)
        assertFalse(assertion.getJSONObject("clientExtensionResults").has("prf"))
    }

    private fun decode(value: String) = Base64.decode(value, Base64.URL_SAFE)
}
