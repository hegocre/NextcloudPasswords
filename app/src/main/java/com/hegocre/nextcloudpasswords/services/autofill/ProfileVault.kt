package com.hegocre.nextcloudpasswords.services.autofill

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import androidx.annotation.RequiresApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Local to this Android user and app installation. Never sent to the password API. */
@RequiresApi(30)
internal class ProfileVault(context: Context, private val alias: String = "local-profiles-v1") {
    private val file = AtomicFile(File(context.noBackupFilesDir, alias))
    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        check(create && !file.baseFile.exists())
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(60, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
            .build()
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    fun read(): List<LocalProfile> = synchronized(lock) {
        if (!file.baseFile.exists()) return emptyList()
        val bytes = file.readFully()
        require(bytes.size in 28..1_000_000)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, bytes, 0, 12))
        val plain = cipher.doFinal(bytes, 12, bytes.size - 12)
        val array = try { JSONArray(plain.decodeToString()) } finally { plain.fill(0) }
        List(array.length()) { i ->
            val obj = array.getJSONObject(i)
            val card = obj.getBoolean("card")
            LocalProfile(obj.getString("id"), obj.getString("label"), card,
                ProfileAutofillField.editable.filter { it.card == card && obj.has(it.name) }
                    .associateWith { obj.getString(it.name) })
        }
    }

    fun update(id: String, replacement: LocalProfile?): List<LocalProfile> = synchronized(lock) {
        val list = read().filterNot { it.id == id } + listOfNotNull(replacement)
        require(list.size <= 64)
        val array = JSONArray()
        for (profile in list) {
            val obj = JSONObject().put("id", profile.id).put("label", profile.label).put("card", profile.card)
            profile.fields.forEach { (field, value) -> obj.put(field.name, value) }
            array.put(obj)
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        check(cipher.iv.size == 12)
        val plain = array.toString().encodeToByteArray()
        val bytes = try { cipher.iv + cipher.doFinal(plain) } finally { plain.fill(0) }
        val out = file.startWrite()
        try {
            out.write(bytes)
            file.finishWrite(out)
        } catch (error: Exception) {
            file.failWrite(out)
            throw error
        }
        list
    }

    companion object { private val lock = Any() }
}
