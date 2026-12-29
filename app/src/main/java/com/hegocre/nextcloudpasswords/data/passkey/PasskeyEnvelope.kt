package com.hegocre.nextcloudpasswords.data.passkey

import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import com.hegocre.nextcloudpasswords.utils.crypto.decryptValue
import com.hegocre.nextcloudpasswords.utils.crypto.encryptValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Versioned ciphertext for storing a passkey in a Nextcloud Passwords record. */
@Serializable
internal class PasskeyEnvelope private constructor(
    private val version: Int,
    private val keyId: String,
    private val ciphertext: String,
) {
    fun open(keychain: CSEv1Keychain): PasskeyMaterial {
        require(version == CURRENT_VERSION)
        require(keyId.isNotBlank() && keychain.keys.containsKey(keyId))
        require(ciphertext.isNotBlank())
        val content = ciphertext.decryptValue(keyId, keychain)
        require(content.startsWith(PAYLOAD_PREFIX))
        return Json.decodeFromString(content.removePrefix(PAYLOAD_PREFIX))
    }

    companion object {
        private const val CURRENT_VERSION = 1
        private const val PAYLOAD_PREFIX = "nextcloud-passwords:passkey:v1:"

        fun seal(passkey: PasskeyMaterial, keychain: CSEv1Keychain): PasskeyEnvelope {
            val keyId = keychain.current
            require(keyId.isNotBlank() && keychain.keys.containsKey(keyId))
            val content = PAYLOAD_PREFIX + Json.encodeToString(passkey)
            return PasskeyEnvelope(CURRENT_VERSION, keyId, content.encryptValue(keyId, keychain))
        }
    }
}

/** Server-independent WebAuthn credential data. Binary fields are base64url without padding. */
@Serializable
internal class PasskeyMaterial(
    val relyingPartyId: String,
    val credentialId: String,
    val userHandle: String,
    val userName: String,
    val privateKeyPkcs8: String,
    val backupEligible: Boolean = true,
    val backedUp: Boolean = false,
    val algorithm: Int = ALGORITHM_ES256,
    val prfSecret: String? = null,
) {
    companion object {
        const val ALGORITHM_ES256 = -7
        const val ALGORITHM_EDDSA = -8
    }
}
