package com.hegocre.nextcloudpasswords.data.passkey

import android.util.Base64
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.interfaces.ECPrivateKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.PKCS8EncodedKeySpec

internal object KeePassPasskey {
    private val field = Regex("^KPEX_PASSKEY_([A-Z_]+):\\s?(.*)$")
    private val pem = Regex(
        "-----BEGIN PRIVATE KEY-----\\s+([A-Za-z0-9+/=\\r\\n]+)\\s*-----END PRIVATE KEY-----"
    )
    private val base64Url = Regex("[A-Za-z0-9_-]+={0,2}")
    // ASN.1 DER OID 1.3.101.112 (id-Ed25519)
    private val ED25519_OID = byteArrayOf(0x06, 0x03, 0x2b, 0x65, 0x70)
    // RFC 8410 OneAsymmetricKey v1 prefix for a 32-byte Ed25519 seed (16 bytes + 32 = 48 bytes).
    internal val ED25519_PKCS8_PREFIX = byteArrayOf(
        0x30, 0x2e, 0x02, 0x01, 0x00, 0x30, 0x05, 0x06,
        0x03, 0x2b, 0x65, 0x70, 0x04, 0x22, 0x04, 0x20,
    )
    private const val URL_FLAGS = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP

    fun findForRelyingParty(notes: String, relyingPartyId: String): PasskeyMaterial? {
        val target = relyingPartyId.trim()
        val hasMatchingRp = notes.lineSequence().any { raw ->
            val match = field.matchEntire(raw.trimEnd('\r').trim()) ?: return@any false
            match.groupValues[1] == "RELYING_PARTY" && match.groupValues[2].trim() == target
        }
        if (!hasMatchingRp) return null
        return read(notes).takeIf { it.relyingPartyId == target }
    }

    /** Reads the note format used by the KeePass migration. The caller retains the original note. */
    fun read(notes: String): PasskeyMaterial {
        require(notes.length <= 1_000_000)
        val lines = notes.lines().map { it.trimEnd('\r') }
        val fields = mutableMapOf<String, String>()
        for ((index, line) in lines.withIndex()) {
            val match = field.matchEntire(line) ?: continue
            val (key, value) = match.destructured
            require(key !in fields)
            fields[key] = if (key == "PRIVATE_KEY_PEM") {
                val end = lines.indexOfFirstAfter(index, "-----END PRIVATE KEY-----")
                require(end > index && end - index <= 16)
                (listOf(value) + lines.subList(index + 1, end + 1)).joinToString("\n")
            } else value.trim()
        }
        val rp = fields.getValue("RELYING_PARTY")
        val url = "https://$rp".toHttpUrlOrNull()
        require(url != null && url.host == rp && url.topPrivateDomain() != null)
        val credentialId = normalize(fields.getValue("CREDENTIAL_ID"), 1023)
        val handle = normalize(fields.getValue("USER_HANDLE"), 64)
        val encoded = requireNotNull(pem.matchEntire(fields.getValue("PRIVATE_KEY_PEM").trim()))
            .groupValues[1]
        val der = Base64.decode(encoded, Base64.DEFAULT)
        val algorithm = if (isEd25519Pkcs8(der)) {
            extractEd25519Seed(der)
            PasskeyMaterial.ALGORITHM_EDDSA
        } else {
            val privateKey = KeyFactory.getInstance("EC")
                .generatePrivate(PKCS8EncodedKeySpec(der)) as ECPrivateKey
            val expected = AlgorithmParameters.getInstance("EC").apply {
                init(ECGenParameterSpec("secp256r1"))
            }.getParameterSpec(ECParameterSpec::class.java)
            val spec = privateKey.params
            require(spec.curve == expected.curve && spec.generator == expected.generator &&
                spec.order == expected.order && spec.cofactor == expected.cofactor)
            PasskeyMaterial.ALGORITHM_ES256
        }
        val eligible = flag(fields["FLAG_BE"]) ?: true
        val backedUp = flag(fields["FLAG_BS"]) ?: false
        require(!backedUp || eligible)
        return PasskeyMaterial(
            relyingPartyId = rp,
            credentialId = credentialId,
            userHandle = handle,
            userName = fields["USERNAME"].orEmpty(),
            privateKeyPkcs8 = Base64.encodeToString(der, URL_FLAGS),
            backupEligible = eligible,
            backedUp = backedUp,
            algorithm = algorithm,
            prfSecret = fields["PRF"]?.let(PasskeyPrf::seed),
        )
    }

    internal fun isEd25519Pkcs8(der: ByteArray): Boolean {
        val limit = minOf(der.size, 32)
        outer@ for (i in 0..limit - ED25519_OID.size) {
            for (j in ED25519_OID.indices) {
                if (der[i + j] != ED25519_OID[j]) continue@outer
            }
            return true
        }
        return false
    }

    internal fun extractEd25519Seed(der: ByteArray): ByteArray {
        require(isEd25519Pkcs8(der)) { "Not an Ed25519 PKCS#8 key" }
        // Fast path for standard RFC 8410 v1 (48 bytes).
        if (der.size == 48 && der.copyOfRange(0, 16).contentEquals(ED25519_PKCS8_PREFIX)) {
            return der.copyOfRange(16, 48)
        }
        // RFC 8410 v1/v2 with optional trailing publicKey attribute:
        // locate outer privateKey OCTET STRING (0x04, len, 0x04, 0x20, <32-byte seed>) after OID.
        val oidPos = (0..minOf(der.size, 32) - ED25519_OID.size).firstOrNull { i ->
            ED25519_OID.indices.all { j -> der[i + j] == ED25519_OID[j] }
        } ?: throw IllegalArgumentException("Missing Ed25519 OID")
        var pos = oidPos + ED25519_OID.size
        require(pos + 4 <= der.size && der[pos] == 0x04.toByte()) { "Invalid Ed25519 PKCS#8 key field" }
        pos += 1
        val outerLen = der[pos].toInt() and 0xff
        pos += 1
        require(outerLen >= 34 && pos + outerLen <= der.size) { "Invalid Ed25519 PKCS#8 key length" }
        require(der[pos] == 0x04.toByte() && der[pos + 1] == 0x20.toByte()) {
            "Invalid Ed25519 seed encoding"
        }
        return der.copyOfRange(pos + 2, pos + 34)
    }

    private fun flag(value: String?): Boolean? = when (value?.lowercase()) {
        null -> null
        "1", "true" -> true
        "0", "false" -> false
        else -> throw IllegalArgumentException("Invalid backup flag")
    }

    private fun normalize(value: String, maximum: Int): String {
        require(base64Url.matches(value))
        val bytes = Base64.decode(value, URL_FLAGS)
        require(bytes.size in 1..maximum)
        return Base64.encodeToString(bytes, URL_FLAGS).also {
            require(it == value.trimEnd('='))
        }
    }

    private fun List<String>.indexOfFirstAfter(index: Int, expected: String): Int =
        (index + 1 until size).firstOrNull { this[it].trim() == expected } ?: -1
}
