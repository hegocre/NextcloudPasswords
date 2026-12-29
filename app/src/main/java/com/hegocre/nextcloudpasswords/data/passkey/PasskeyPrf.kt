package com.hegocre.nextcloudpasswords.data.passkey

import android.util.Base64
import org.json.JSONObject
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** WebAuthn §10.1.4. Only evaluate after RP, credential and user verification. */
internal object PasskeyPrf {
    private const val FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    private val urlAlphabet = Regex("[a-zA-Z0-9_-]*={0,2}")

    fun seed(value: String): String {
        val normalized = value.replace('+', '-').replace('/', '_')
        require(normalized.length in 43..44 && decode(normalized).size == 32)
        return normalized.trimEnd('=')
    }

    private fun decode(value: String): ByteArray {
        require(urlAlphabet.matches(value))
        val bytes = Base64.decode(value, FLAGS)
        require(Base64.encodeToString(bytes, FLAGS) == value.trimEnd('='))
        if ('=' in value) require(value.length % 4 == 0)
        return bytes
    }

    fun requested(request: JSONObject?): Boolean =
        request?.optJSONObject("extensions")?.has("prf") == true

    fun results(request: JSONObject?, material: PasskeyMaterial, create: Boolean): JSONObject {
        val output = JSONObject()
        if (!requested(request)) return output
        val prf = request!!.getJSONObject("extensions").getJSONObject("prf")
        val key = material.prfSecret ?: return output
        val result = JSONObject()
        if (create) result.put("enabled", true)
        var values = prf.optJSONObject("eval")
        if (prf.has("evalByCredential")) {
            require(!create)
            val allowed = requireNotNull(request.optJSONArray("allowCredentials"))
            require(allowed.length() > 0)
            val ids = (0 until allowed.length()).map {
                allowed.getJSONObject(it).getString("id").trimEnd('=')
            }.toSet()
            val byId = prf.getJSONObject("evalByCredential")
            for (id in byId.keys()) {
                require(id.isNotEmpty() && id in ids && '=' !in id && urlAlphabet.matches(id))
                val entry = byId.getJSONObject(id)
                if (id == material.credentialId) values = entry
            }
        }
        if (values != null) {
            val secret = decode(key)
            val mac = Mac.getInstance("HmacSHA256")
            try {
                require(secret.size == 32)
                mac.init(SecretKeySpec(secret, "HmacSHA256"))
            } finally {
                secret.fill(0)
            }
            fun evaluate(value: Any): String {
                require(value is String)
                val digest = MessageDigest.getInstance("SHA-256")
                digest.update("WebAuthn PRF\u0000".encodeToByteArray())
                val salt = digest.digest(decode(value))
                return Base64.encodeToString(mac.doFinal(salt), FLAGS)
            }
            val results = JSONObject().put("first", evaluate(values.get("first")))
            if (values.has("second")) results.put("second", evaluate(values.get("second")))
            result.put("results", results)
        }
        // A capability query without evaluation inputs yields no assertion output.
        if (!create && values == null) return output
        return output.put("prf", result)
    }
}
