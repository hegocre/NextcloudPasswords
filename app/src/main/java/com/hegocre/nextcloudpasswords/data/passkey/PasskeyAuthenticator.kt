package com.hegocre.nextcloudpasswords.data.passkey

import android.util.Base64
import com.goterl.lazysodium.interfaces.Sign
import com.hegocre.nextcloudpasswords.utils.crypto.LazySodiumUtils
import org.json.JSONObject
import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec

/**
 * ES256 and Ed25519 authenticator for discoverable, backup-eligible credentials.
 * The caller must enforce WebAuthn origin/RP binding and complete Android user verification
 * before invoking either operation.
 */
internal object PasskeyAuthenticator {
    private const val BASE64_FLAGS = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
    private const val USER_PRESENT_VERIFIED = 0x05
    private const val BACKUP_ELIGIBLE = 0x08
    private const val BACKED_UP = 0x10
    private const val ATTESTED_DATA = 0x40
    private val random = SecureRandom()

    class Registration(val material: PasskeyMaterial, val response: JSONObject)

    fun register(
        relyingPartyId: String,
        userName: String,
        userHandle: String,
        verifiedClientData: ByteArray,
        algorithm: Int = PasskeyMaterial.ALGORITHM_ES256,
        request: JSONObject? = null,
    ): Registration {
        require(decode(userHandle).size in 1..64)
        val credentialId = ByteArray(32).also(random::nextBytes)
        val (privatePkcs8, cose) = when (algorithm) {
            PasskeyMaterial.ALGORITHM_ES256 -> {
                val pair = KeyPairGenerator.getInstance("EC").apply {
                    initialize(ECGenParameterSpec("secp256r1"), random)
                }.generateKeyPair()
                val publicKey = pair.public as ECPublicKey
                // COSE EC2 key: kty=EC2(2), alg=ES256(-7), crv=P-256(1), x and y as 32-byte strings.
                val keyCose = byteArrayOf(
                    0xa5.toByte(), 0x01, 0x02, 0x03, 0x26, 0x20, 0x01, 0x21, 0x58, 0x20
                ) + coordinate(publicKey.w.affineX) + byteArrayOf(0x22, 0x58, 0x20) +
                    coordinate(publicKey.w.affineY)
                pair.private.encoded to keyCose
            }
            PasskeyMaterial.ALGORITHM_EDDSA -> {
                val seed = ByteArray(Sign.ED25519_SEEDBYTES).also(random::nextBytes)
                val publicRaw = ByteArray(Sign.ED25519_PUBLICKEYBYTES)
                val secretKey = ByteArray(Sign.ED25519_SECRETKEYBYTES)
                val sodium = LazySodiumUtils.getSodium()
                check(sodium.cryptoSignSeedKeypair(publicRaw, secretKey, seed)) {
                    "Ed25519 key generation failed"
                }
                secretKey.fill(0)
                // COSE OKP key: kty=OKP(1), alg=EdDSA(-8), crv=Ed25519(6), x as 32-byte string.
                val keyCose = byteArrayOf(
                    0xa4.toByte(), 0x01, 0x01, 0x03, 0x27, 0x20, 0x06, 0x21, 0x58, 0x20
                ) + publicRaw
                (KeePassPasskey.ED25519_PKCS8_PREFIX + seed) to keyCose
            }
            else -> throw IllegalArgumentException("Unsupported COSE algorithm: $algorithm")
        }
        val authData = authenticatorData(relyingPartyId, ATTESTED_DATA or BACKUP_ELIGIBLE) + ByteArray(16) +
            byteArrayOf((credentialId.size ushr 8).toByte(), credentialId.size.toByte()) + credentialId + cose
        // WebAuthn "none" attestation, with an empty attestation statement.
        val attestation = byteArrayOf(0xa3.toByte(), 0x63) + "fmt".encodeToByteArray() +
            byteArrayOf(0x64) + "none".encodeToByteArray() +
            byteArrayOf(0x67) + "attStmt".encodeToByteArray() + byteArrayOf(0xa0.toByte(), 0x68) +
            "authData".encodeToByteArray() + cborBytesHeader(authData.size) + authData
        val material = PasskeyMaterial(
            relyingPartyId = relyingPartyId,
            credentialId = encode(credentialId),
            userHandle = userHandle,
            userName = userName,
            privateKeyPkcs8 = encode(privatePkcs8),
            backupEligible = true,
            backedUp = false,
            algorithm = algorithm,
            prfSecret = if (PasskeyPrf.requested(request)) encode(ByteArray(32).also(random::nextBytes)) else null,
        )
        return Registration(
            material,
            credentialResponse(material.credentialId, JSONObject()
                .put("clientDataJSON", encode(verifiedClientData))
                .put("attestationObject", encode(attestation)))
                .put("clientExtensionResults", PasskeyPrf.results(request, material, create = true))
        )
    }

    fun authenticate(
        material: PasskeyMaterial,
        relyingPartyId: String,
        verifiedClientData: ByteArray,
        clientDataHash: ByteArray? = null,
        request: JSONObject? = null,
    ): JSONObject {
        require(material.relyingPartyId == relyingPartyId)
        require(clientDataHash == null || clientDataHash.size == 32)
        val flags = (if (material.backupEligible) BACKUP_ELIGIBLE else 0) or
            (if (material.backedUp) BACKED_UP else 0)
        val authData = authenticatorData(relyingPartyId, flags)
        val pkcs8 = decode(material.privateKeyPkcs8)
        val isEd25519 = material.algorithm == PasskeyMaterial.ALGORITHM_EDDSA ||
            KeePassPasskey.isEd25519Pkcs8(pkcs8)
        val messageHash = clientDataHash ?: sha256(verifiedClientData)
        val signature = if (isEd25519) {
            val seed = KeePassPasskey.extractEd25519Seed(pkcs8)
            val publicRaw = ByteArray(Sign.ED25519_PUBLICKEYBYTES)
            val secretKey = ByteArray(Sign.ED25519_SECRETKEYBYTES)
            val sodium = LazySodiumUtils.getSodium()
            check(sodium.cryptoSignSeedKeypair(publicRaw, secretKey, seed)) {
                "Invalid Ed25519 seed"
            }
            val message = authData + messageHash
            val sig = ByteArray(Sign.ED25519_BYTES)
            try {
                check(sodium.cryptoSignDetached(sig, message, message.size.toLong(), secretKey)) {
                    "Ed25519 signing failed"
                }
            } finally {
                secretKey.fill(0)
                seed.fill(0)
            }
            sig
        } else {
            val key = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8))
            Signature.getInstance("SHA256withECDSA").run {
                initSign(key)
                update(authData)
                update(messageHash)
                sign()
            }
        }
        return credentialResponse(material.credentialId, JSONObject()
            .put("clientDataJSON", encode(verifiedClientData))
            .put("authenticatorData", encode(authData))
            .put("signature", encode(signature))
            .put("userHandle", material.userHandle))
            .put("clientExtensionResults", PasskeyPrf.results(request, material, create = false))
    }

    private fun cborBytesHeader(length: Int): ByteArray = when {
        length < 24 -> byteArrayOf((0x40 + length).toByte())
        length < 256 -> byteArrayOf(0x58, length.toByte())
        length < 65536 -> byteArrayOf(0x59, (length ushr 8).toByte(), length.toByte())
        else -> throw IllegalArgumentException("CBOR byte string too large: $length")
    }

    private fun authenticatorData(rp: String, extraFlags: Int): ByteArray =
        ByteBuffer.allocate(37)
            .put(sha256(rp.encodeToByteArray()))
            .put((USER_PRESENT_VERIFIED or extraFlags).toByte())
            .putInt(0)
            .array()

    private fun coordinate(value: BigInteger): ByteArray {
        val bytes = value.toByteArray()
        val significant = if (bytes.size == 33 && bytes[0] == 0.toByte()) {
            bytes.copyOfRange(1, bytes.size)
        } else {
            bytes
        }
        require(significant.size <= 32)
        return ByteArray(32 - significant.size) + significant
    }

    private fun credentialResponse(id: String, response: JSONObject): JSONObject = JSONObject()
        .put("id", id)
        .put("rawId", id)
        .put("type", "public-key")
        .put("authenticatorAttachment", "platform")
        .put("response", response)

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
    private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, BASE64_FLAGS)
    private fun decode(value: String): ByteArray = Base64.decode(value, BASE64_FLAGS)
}
