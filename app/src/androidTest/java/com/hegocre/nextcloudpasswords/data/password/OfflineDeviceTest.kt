package com.hegocre.nextcloudpasswords.data.password

import android.content.Context
import com.goterl.lazysodium.interfaces.PwHash
import com.goterl.lazysodium.interfaces.SecretBox
import com.goterl.lazysodium.utils.Key
import com.hegocre.nextcloudpasswords.utils.crypto.LazySodiumUtils
import org.json.JSONObject
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.api.ApiController
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Only run on a disposable emulator with a loopback Passwords fixture. */
class OfflineDeviceTest {
    private fun fixture(): Context {
        assumeTrue(InstrumentationRegistry.getArguments().getString("vaultFixture") == "isolated")
        assumeTrue(Build.HARDWARE in setOf("ranchu", "goldfish"))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName.endsWith(".debug"))
        return context
    }

    @Test fun draft() = runBlocking {
        val ctx = fixture()
        assertFalse(ctx.hasConnection())
        val user = UserController.getInstance(ctx)
        check(!user.isLoggedIn)
        user.logIn("https://127.0.0.1:18443", "fixture", "fixture")
        val prefs = PreferencesManager.getInstance(ctx)
        prefs.setSkipCertificateValidation(true)
        val vault = OfflineVault.get(ctx)
        assertTrue(vault.enable(true))
        val controller = PasswordController.getInstance(ctx)
        val api = ApiController.getInstance(ctx)
        for ((strength, length) in listOf(3 to 24, 4 to 32)) {
            assertEquals(length, withTimeout(2000) { api.generatePassword(strength, true, true) }.length)
        }
        assertTrue(controller.save(NewPassword("synthetic", "Test", "demo", "https://example.org",
            "", "[]", "", "none", "", "00000000-0000-0000-0000-000000000000", 1, false, false)))
        val draft = vault.changes.value.single()
        assertTrue(controller.save(draft.updateBody().copy(label = "Offline Demo")))
        assertEquals("Offline Demo", controller.getPasswords().first().single().label)
        assertFalse(vault.enable(false))
        assertEquals(1, vault.changes.value.size)
    }

    @Test fun verify() = runBlocking {
        val ctx = fixture()
        check(UserController.getInstance(ctx).getServer().url == "https://127.0.0.1:18443")
        val vault = OfflineVault.get(ctx)
        assertTrue(vault.changes.value.isEmpty())
        val controller = PasswordController.getInstance(ctx)
        val restored = controller.getPasswords().first().single()
        assertEquals("Offline Demo", restored.label)
        assertEquals("r1", restored.revision)
        assertTrue(vault.enable(false))
    }

    @Test fun encryptedCache() = runBlocking {
        val ctx = fixture()
        assertFalse(ctx.hasConnection())
        val user = UserController.getInstance(ctx)
        check(!user.isLoggedIn)
        user.logIn("https://127.0.0.1:18443", "fixture", "fixture")
        val prefs = PreferencesManager.getInstance(ctx)
        val sodium = LazySodiumUtils.getSodium()
        val password = LocalPasswordGenerator.generate(4, true, true)
        val salt = sodium.randomBytesBuf(PwHash.SALTBYTES)
        val nonce = sodium.randomBytesBuf(SecretBox.NONCEBYTES)
        val input = sodium.bytes(password)
        val derived = ByteArray(SecretBox.KEYBYTES)
        check(sodium.cryptoPwHash(derived, derived.size, input, input.size, salt,
            PwHash.OPSLIMIT_INTERACTIVE, PwHash.MEMLIMIT_INTERACTIVE, PwHash.Alg.PWHASH_ALG_ARGON2ID13))
        val data = JSONObject().put("current", "fixture")
            .put("keys", JSONObject().put("fixture", sodium.sodiumBin2Hex(sodium.randomBytesBuf(32))))
        val payload = sodium.sodiumBin2Hex(salt + nonce) +
            sodium.cryptoSecretBoxEasy(data.toString(), nonce, Key.fromBytes(derived))
        val wrapped = JSONObject().put("keys", JSONObject().put("CSEv1r1", payload)).toString()
        assertTrue(prefs.setCSEv1Keychain(wrapped))
        val vault = OfflineVault.get(ctx)
        assertTrue(vault.enable(true))
        val api = ApiController.getInstance(ctx)
        api.closeSession()
        assertTrue(api.unlockLocal(password))
        val keys = checkNotNull(api.csEv1Keychain.value)
        val controller = PasswordController.getInstance(ctx)
        val change = NewPassword("synthetic", "Private Demo", "demo", "https://example.org",
            "", "[]", "", "none", "", "00000000-0000-0000-0000-000000000000", 1, false, false)
        assertTrue(controller.save(change.encrypt(keys.current, keys)))
        assertFalse(prefs.offlineJournal().contains("Private Demo"))
        assertTrue(controller.getPasswords().first().single().decrypt(keys)?.label == "Private Demo")
        prefs.setMasterPassword(password)
        assertTrue(prefs.offlineJournal().isNotBlank())
    }
}
