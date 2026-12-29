package com.hegocre.nextcloudpasswords.data.otp

import com.hegocre.nextcloudpasswords.data.otp.OTP.Companion.isValidSecret
import com.hegocre.nextcloudpasswords.data.password.CustomField

/** Read-only support for migrated KeePassXC otp URIs and KeePass TimeOtp fields. */
internal object KeePassOtp {
    private val labels = setOf("otp", "totp", "totp seed", "totp settings", "timeotp-secret-base32",
        "timeotp-period", "timeotp-length", "timeotp-algorithm")

    fun isOtpLabel(label: String) = label.trim().lowercase() in labels

    fun parse(notes: String, fields: List<CustomField>): OTP? = runCatching {
        val entries = mutableMapOf<String, String>()
        fun add(label: String, text: String) {
            if (!isOtpLabel(label)) return
            require(entries.put(label.trim().lowercase(), text.trim()) == null)
        }
        fields.forEach { add(it.label, it.value) }
        notes.lineSequence().forEach { line ->
            val text = line.trim()
            when {
                text.startsWith("otpauth://", true) -> add("otp", text)
                ':' in text -> add(text.substringBefore(':'), text.substringAfter(':'))
            }
        }
        val name = entries.keys.singleOrNull { it in setOf("otp", "totp", "totp seed", "timeotp-secret-base32") }
            ?: return null
        val value = entries.getValue(name)
        if (value.startsWith("otpauth://", true)) {
            // HOTP requires persistent counter updates, which would modify the original note.
            return OTP.fromUrl(value).takeIf { it.type == OTP.Companion.Type.TOTP && it.period in 1..86400 }
        }
        require(value.isValidSecret())
        val settings = entries["totp settings"]?.split(';')
        if (settings != null) require(settings.size == 2)
        val period = (entries["timeotp-period"] ?: settings?.first() ?: "30").toInt()
        val digits = (entries["timeotp-length"] ?: settings?.last() ?: "6").toInt()
        val algorithm = (entries["timeotp-algorithm"] ?: "sha1").lowercase()
            .replace("-", "").removePrefix("hmac")
        require(period in 1..86400 && digits in 6..9 && algorithm in setOf("sha1", "sha256", "sha512"))
        OTP(secret = value, period = period, digits = digits, algorithm = algorithm)
    }.getOrNull()

    fun displayNotes(notes: String): String {
        var inKey = false
        return notes.lineSequence().filterNot { line ->
            val text = line.trim()
            if (text.startsWith("KPEX_PASSKEY_PRIVATE_KEY_PEM:")) inKey = true
            val hide = inKey || text.startsWith("KPEX_PASSKEY_PRF:") ||
                text.contains("otpauth://", true) || (':' in text && isOtpLabel(text.substringBefore(':')))
            if (text.contains("-----END PRIVATE KEY-----")) inKey = false
            hide
        }.joinToString("\n").trim()
    }
}
