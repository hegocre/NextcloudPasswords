package com.hegocre.nextcloudpasswords.data.passkey

import com.hegocre.nextcloudpasswords.api.PasswordsApi
import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import com.hegocre.nextcloudpasswords.data.password.NewPassword
import com.hegocre.nextcloudpasswords.data.password.Password
import com.hegocre.nextcloudpasswords.utils.common.Result
import com.hegocre.nextcloudpasswords.utils.crypto.sha1Hash
import kotlinx.serialization.json.Json
import java.util.UUID

internal interface PasskeyStore {
    suspend fun save(passkey: PasskeyMaterial): Result<Unit>
    suspend fun list(relyingPartyId: String): Result<List<PasskeyMaterial>>
}

/** Storage for a dedicated passkey folder in an unlocked CSE session. */
internal class PasskeySync(
    private val api: PasswordsApi,
    private val session: String,
    private val keychain: CSEv1Keychain,
    private val folderId: UUID,
) : PasskeyStore {
    init {
        require(session.isNotBlank())
        require(folderId != UUID(0, 0))
        require(keychain.current.isNotBlank() && keychain.keys.containsKey(keychain.current))
    }

    override suspend fun save(passkey: PasskeyMaterial): Result<Unit> =
        api.create(encode(passkey), session)

    override suspend fun list(relyingPartyId: String): Result<List<PasskeyMaterial>> =
        when (val result = api.list(session)) {
            is Result.Error -> result
            is Result.Success -> Result.Success(
                result.data.mapNotNull { decode(it) }
                    .filter { it.relyingPartyId == relyingPartyId }
            )
        }

    /** Copies a compatible credential into CSE storage; never changes the source record. */
    suspend fun importMaterial(material: PasskeyMaterial): Result<Unit> {
        return when (val current = list(material.relyingPartyId)) {
            is Result.Error -> current
            is Result.Success -> {
                val matching = current.data.filter { it.credentialId == material.credentialId }
                check(matching.size <= 1)
                val existing = matching.singleOrNull()
                if (existing == null) save(material) else {
                    check(existing.privateKeyPkcs8 == material.privateKeyPkcs8 &&
                        existing.userHandle == material.userHandle && existing.prfSecret == material.prfSecret)
                    Result.Success(Unit)
                }
            }
        }
    }

    private fun encode(passkey: PasskeyMaterial): NewPassword {
        val placeholder = UUID.randomUUID().toString()
        val envelope = Json.encodeToString(PasskeyEnvelope.seal(passkey, keychain))
        return NewPassword(
            password = placeholder,
            label = "Passkey",
            username = "",
            url = "",
            notes = RECORD_PREFIX + envelope,
            customFields = "",
            hash = placeholder.sha1Hash(),
            cseType = "",
            cseKey = "",
            folder = folderId.toString(),
            edited = (System.currentTimeMillis() / 1000).toInt(),
            hidden = false,
            favorite = false,
        ).encrypt(keychain.current, keychain)
    }

    private suspend fun decode(record: Password): PasskeyMaterial? {
        if (record.folder != folderId.toString() || record.trashed ||
            record.shared || record.share != null || record.cseType != "CSEv1r1"
        ) return null
        val notes = record.decrypt(keychain)?.notes ?: return null
        if (!notes.startsWith(RECORD_PREFIX)) return null
        return Json.decodeFromString<PasskeyEnvelope>(notes.removePrefix(RECORD_PREFIX))
            .open(keychain)
    }

    private companion object {
        const val RECORD_PREFIX = "nextcloud-passwords:passkey-record:v1:"
    }
}
