package com.hegocre.nextcloudpasswords

import com.goterl.lazysodium.interfaces.AEAD
import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import com.hegocre.nextcloudpasswords.api.encryption.PWDv1Challenge
import com.hegocre.nextcloudpasswords.api.exceptions.PWDv1ChallengeMasterKeyNeededException
import com.hegocre.nextcloudpasswords.api.exceptions.PWDv1ChallengePasswordException
import com.hegocre.nextcloudpasswords.utils.Error
import com.hegocre.nextcloudpasswords.utils.LazySodiumUtils
import com.hegocre.nextcloudpasswords.utils.Result
import com.hegocre.nextcloudpasswords.utils.decryptValue
import com.hegocre.nextcloudpasswords.utils.encryptValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SodiumTest {

    // salts: [password salt | generic-hash key | password-hash salt]
    // The PwHash salt must be 16 bytes (32 hex chars) for Argon2id13 and the
    // generic-hash key must be 16-64 bytes; the previous version of this test
    // used empty strings for all three plus an empty password, then asserted
    // the derived secret was "" -- a placeholder assertion that could never
    // pass, since libsodium deterministically derives a 32-byte hash.
    // EXPECTED_SECRET below was computed independently with the host
    // libsodium (crypto_generichash + crypto_pwhash, interactive limits,
    // Argon2id13) for exactly these inputs.
    private val testSalts = arrayOf(
        "00112233445566778899aabbccddeeff",
        "0000000000000000000000000000000000000000000000000000000000000000",
        "ffeeddccbbaa99887766554433221100"
    )

    private val testPassword = "correcthorsebatterystaple"

    private val expectedSecret =
        "20416f7e3b54cb6c70c0bbbe8e53d40ea10fc68a751aa02375782681f613c705"

    @Test
    fun testSodiumSolve() {
        val result = PWDv1Challenge(testSalts).solve(testPassword)

        assertTrue(result is Result.Success)
        assertEquals(expectedSecret, (result as Result.Success<String>).data)
    }

    @Test
    fun testSodiumSolve_isDeterministic() {
        val challenge = PWDv1Challenge(testSalts)

        assertEquals(challenge.solve(testPassword), challenge.solve(testPassword))
    }

    @Test
    fun testSodiumSolve_differentPasswordGivesDifferentSecret() {
        val challenge = PWDv1Challenge(testSalts)

        assertNotEquals(
            challenge.solve(testPassword),
            challenge.solve("correcthorsebatterystaple!")
        )
    }

    @Test
    fun testSodiumSolve_wrongNumberOfSaltsReturnsError() {
        val result = PWDv1Challenge(arrayOf("00", "00")).solve(testPassword)

        assertTrue(result is Result.Error)
        assertEquals(Error.API_NO_CSE, (result as Result.Error).code)
    }

    @Test
    fun testSodiumSolve_missingPasswordThrows() {
        try {
            PWDv1Challenge(testSalts).solve(null)
            fail("Expected PWDv1ChallengeMasterKeyNeededException")
        } catch (_: PWDv1ChallengeMasterKeyNeededException) {
            // expected
        }
    }

    @Test
    fun testSodiumSolve_shortPasswordThrows() {
        try {
            PWDv1Challenge(testSalts).solve("short")
            fail("Expected PWDv1ChallengePasswordException")
        } catch (_: PWDv1ChallengePasswordException) {
            // expected
        }
    }

    @Test
    fun decryption_isCorrect() {
        val sodium = LazySodiumUtils.getSodium()
        val key = sodium.keygen(AEAD.Method.AES256GCM)
        val csEv1Keychain = CSEv1Keychain(
            mapOf("test_key" to key.asHexString),
            "test_key"
        )

        val testString = "abcdefg_12345678"
        val encryptedString = testString.encryptValue("test_key", csEv1Keychain)
        val decryptedString = encryptedString.decryptValue("test_key", csEv1Keychain)

        assertEquals(testString, decryptedString)
    }
}