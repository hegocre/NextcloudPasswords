package com.hegocre.nextcloudpasswords.utils

import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import com.hegocre.nextcloudpasswords.data.folder.Folder
import com.hegocre.nextcloudpasswords.data.password.Password
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for decryption gating (unencrypted / no keychain / missing key),
 * the empty-value short-circuit in encrypt/decryptValue, [String.sha1Hash],
 * [ListDecryptionState] defaults and [CSEv1Keychain.fromJson].
 *
 * The actual sodium encrypt/decrypt round-trip is covered by SodiumTest.
 */
class DecryptionGatingTest {

    private fun password(cseType: String = "none", cseKey: String = "") = Password(
        id = "id-1", label = "Label", username = "user", password = "secret",
        url = "https://example.com", notes = "", customFields = "",
        status = 0, statusCode = "GOOD", hash = "", folder = "root",
        revision = "rev", share = null, shared = false,
        cseType = cseType, cseKey = cseKey, sseType = "none", client = "test",
        hidden = false, trashed = false, favorite = false, editable = true,
        edited = 0, created = 0, updated = 0
    )

    private fun folder(cseType: String = "none", cseKey: String = "") = Folder(
        id = "folder-1", label = "Folder", revision = "rev",
        cseType = cseType, cseKey = cseKey, sseType = "none", client = "test",
        hidden = false, trashed = false, favorite = false,
        created = 0, updated = 0, edited = 0
    )

    // --- sha1Hash ---

    @Test
    fun sha1Hash_matchesKnownVectors() {
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", "".sha1Hash())
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", "abc".sha1Hash())
        assertEquals("5baa61e4c9b93f3f0682250b6cf8331b7ee68fd8", "password".sha1Hash())
    }

    @Test
    fun sha1Hash_isLowercaseHexOf40Chars() {
        val hash = "Nextcloud".sha1Hash()
        assertEquals(40, hash.length)
        assertTrue(hash.all { it in '0'..'9' || it in 'a'..'f' })
    }

    // --- ListDecryptionState ---

    @Test
    fun listDecryptionState_defaultsToEmptyAndLoading() {
        val state = ListDecryptionState<String>()
        assertTrue(state.decryptedList.isEmpty())
        assertTrue(state.isLoading)
    }

    // --- Password.decrypt gating ---

    @Test
    fun passwordDecrypt_unencryptedReturnsSameInstance() = runBlocking {
        val plain = password(cseType = "none")
        assertSame(plain, plain.decrypt())
        assertSame(plain, plain.decrypt(keychain()))
    }

    @Test
    fun passwordDecrypt_encryptedWithoutKeychainReturnsNull() = runBlocking {
        val encrypted = password(cseType = "CSEv1", cseKey = "key-1")
        assertNull(encrypted.decrypt(null))
    }

    @Test
    fun passwordDecrypt_encryptedWithMissingKeyReturnsNull() = runBlocking {
        val encrypted = password(cseType = "CSEv1", cseKey = "key-1")
        assertNull(encrypted.decrypt(keychain(keys = mapOf("other" to "00"))))
        assertNull(encrypted.decrypt(keychain(keys = emptyMap())))
    }

    // --- Folder.decrypt gating ---

    @Test
    fun folderDecrypt_unencryptedReturnsSameInstance() {
        val plain = folder(cseType = "none")
        assertSame(plain, plain.decrypt())
        assertSame(plain, plain.decrypt(keychain()))
    }

    @Test
    fun folderDecrypt_encryptedWithoutKeychainOrKeyReturnsNull() {
        val encrypted = folder(cseType = "CSEv1", cseKey = "key-1")
        assertNull(encrypted.decrypt(null))
        assertNull(encrypted.decrypt(keychain(keys = emptyMap())))
    }

    // --- Batch decryption filters undecryptable items ---

    @Test
    fun decryptPasswords_dropsItemsThatCannotBeDecrypted() = runBlocking {
        val plain = password(cseType = "none")
        val encrypted = password(cseType = "CSEv1", cseKey = "key-1")

        val result = listOf(plain, encrypted).decryptPasswords()

        assertEquals(listOf(plain), result)
    }

    @Test
    fun decryptFolders_dropsItemsThatCannotBeDecrypted() = runBlocking {
        val plain = folder(cseType = "none")
        val encrypted = folder(cseType = "CSEv1", cseKey = "key-1")

        val result = listOf(encrypted, plain).decryptFolders(keychain(keys = emptyMap()))

        assertEquals(listOf(plain), result)
    }

    // --- encrypt/decryptValue short-circuit (no sodium / key lookup) ---

    @Test
    fun encryptDecryptValue_emptyValueOrKeyShortCircuits() {
        val emptyKeychain = keychain(keys = emptyMap())

        assertEquals("", "".encryptValue("missing-key", emptyKeychain))
        assertEquals("", "".decryptValue("missing-key", emptyKeychain))
        assertEquals("value", "value".encryptValue("", emptyKeychain))
        assertEquals("value", "value".decryptValue("", emptyKeychain))
    }

    // --- CSEv1Keychain.fromJson ---

    @Test
    fun keychainFromJson_parsesKeysAndCurrent() {
        val keychain = CSEv1Keychain.fromJson(
            """{"keys":{"k1":"abc","k2":"def"},"current":"k2"}"""
        )
        assertEquals(mapOf("k1" to "abc", "k2" to "def"), keychain.keys)
        assertEquals("k2", keychain.current)
    }

    @Test
    fun keychainFromJson_missingMembersDefaultToEmpty() {
        val keychain = CSEv1Keychain.fromJson("{}")
        assertTrue(keychain.keys.isEmpty())
        assertEquals("", keychain.current)
    }

    @Test
    fun keychainFromJson_missingKeysKeepsCurrent() {
        val keychain = CSEv1Keychain.fromJson("""{"current":"k9"}""")
        assertTrue(keychain.keys.isEmpty())
        assertEquals("k9", keychain.current)
    }

    private fun keychain(keys: Map<String, String> = mapOf("key-1" to "00")) =
        CSEv1Keychain(keys, "key-1")
}
