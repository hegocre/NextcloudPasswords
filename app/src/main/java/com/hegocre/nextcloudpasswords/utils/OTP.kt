package com.hegocre.nextcloudpasswords.utils

import android.net.Uri
import androidx.core.net.toUri
import com.hegocre.nextcloudpasswords.R
import dev.turingcomplete.kotlinonetimepassword.HmacAlgorithm
import dev.turingcomplete.kotlinonetimepassword.HmacOneTimePasswordConfig
import dev.turingcomplete.kotlinonetimepassword.HmacOneTimePasswordGenerator
import dev.turingcomplete.kotlinonetimepassword.TimeBasedOneTimePasswordConfig
import dev.turingcomplete.kotlinonetimepassword.TimeBasedOneTimePasswordGenerator
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys
import java.util.concurrent.TimeUnit

@JsonIgnoreUnknownKeys
@Serializable
data class OTP(
    val secret: String,
    val type: String = Type.TOTP,
    val algorithm: String = Algorithm.SHA1,
    val digits: Int = 6,
    val counter: Long = 0,
    val period: Int = 30,
    val issuer: String? = null,
    val accountName: String? = null,
) {
    fun getCurrent(): Pair<String?, Long?> {
        val secret = decodeBase32(secret)

        if (type == Type.TOTP) {
            val config = TimeBasedOneTimePasswordConfig(
                timeStep = period.toLong(),
                timeStepUnit = TimeUnit.SECONDS,
                codeDigits = digits,
                hmacAlgorithm = Algorithm.toHmacAlgorithm(algorithm)
            )
            val generator = TimeBasedOneTimePasswordGenerator(
                secret = secret,
                config = config
            )
            val counter = generator.counter()
            val endEpoch = generator.timeslotStart(counter + 1) - 1

            return Pair(generator.generate(), endEpoch)
        }
        else if (type == Type.HOTP) {
            val config = HmacOneTimePasswordConfig(
                codeDigits = digits,
                hmacAlgorithm = Algorithm.toHmacAlgorithm(algorithm)
            )
            val generator = HmacOneTimePasswordGenerator(
                secret = secret,
                config = config
            )
            return Pair(generator.generate(counter), null)
        }

        return Pair(null, null)
    }

    fun getNext(): OTP {
        return this.copy(counter = counter + 1)
    }

    companion object {
        const val CUSTOM_FIELD_LABEL = "client.ios.otp"

        object Type {
            const val HOTP = "hotp"
            const val TOTP = "totp"
        }

        object Algorithm {
            const val SHA1 = "sha1"
            const val SHA256 = "sha256"
            const val SHA512 = "sha512"

            fun toHmacAlgorithm(algorithm: String): HmacAlgorithm = when (algorithm) {
                "sha1" -> HmacAlgorithm.SHA1
                "sha256" -> HmacAlgorithm.SHA256
                "sha512" -> HmacAlgorithm.SHA512
                else -> HmacAlgorithm.SHA1
            }
        }

        fun fromUrl(url: String): OTP {
            val uri = url.toUri()

            if (uri.scheme?.equals("otpauth", ignoreCase = true) != true) {
                throw OtpParseException.InvalidUrl()
            }

            val type = when (uri.host?.lowercase()) {
                "totp" -> Type.TOTP
                "hotp" -> Type.HOTP
                else -> throw OtpParseException.InvalidType()
            }

            val label = uri.encodedPath?.removePrefix("/") ?: ""
            val labelParts = label.split(":", limit = 2).map { Uri.decode(it).trim() }
            val labelIssuer = labelParts.getOrNull(1)?.let { labelParts[0] }
            val accountName = (labelParts.getOrNull(1) ?: labelParts[0]).let { it.ifBlank { null } }

            val secret = uri.getQueryParameter("secret")
                ?: throw OtpParseException.MissingSecret()

            if (!secret.isValidSecret()) {
                throw OtpParseException.InvalidSecret()
            }

            val issuer = uri.getQueryParameter("issuer") ?: labelIssuer

            val algorithm = when(uri.getQueryParameter("algorithm")?.lowercase()) {
                "sha1" -> Algorithm.SHA1
                "sha256" -> Algorithm.SHA256
                "sha512" -> Algorithm.SHA512
                null -> Algorithm.SHA1
                else -> throw OtpParseException.InvalidAlgorithm()
            }

            val digits = (uri.getQueryParameter("digits") ?: "6").toIntOrNull()
                ?.takeIf { it in 6..9 } ?: throw OtpParseException.InvalidDigits()

            val counter = uri.getQueryParameter("counter")?.toLongOrNull()
                ?.takeUnless { it < 0 }

            if (type == Type.HOTP && counter == null) {
                throw OtpParseException.MissingCounter()
            }

            val period = (uri.getQueryParameter("period") ?: "30").toIntOrNull()
                ?.takeIf { it > 0 } ?: throw OtpParseException.InvalidPeriod()

            return OTP(
                secret = secret,
                type = type,
                algorithm = algorithm,
                digits = digits,
                counter = counter ?: 0L,
                period = period,
                issuer = issuer,
                accountName = accountName
            )
        }

    }
}

sealed class OtpParseException(val stringResId: Int) : IllegalArgumentException() {
    class InvalidUrl(resId: Int = R.string.error_invalid_otp_url) : OtpParseException(resId)
    class InvalidType(resId: Int = R.string.error_invalid_otp_type) : OtpParseException(resId)
    class MissingSecret(resId: Int = R.string.error_missing_secret) : OtpParseException(resId)
    class InvalidSecret(resId: Int = R.string.error_invalid_secret) : OtpParseException(resId)
    class InvalidAlgorithm(resId: Int = R.string.error_invalid_algorithm) : OtpParseException(resId)
    class MissingCounter(resId: Int = R.string.error_missing_counter) : OtpParseException(resId)
    class InvalidDigits(resId: Int = R.string.error_invalid_digits) : OtpParseException(resId)
    class InvalidPeriod(resId: Int = R.string.error_invalid_period) : OtpParseException(resId)
}

fun String.formatOtp(chunkSize: Int? = null): String {
    val digitsOnly = this.filter { it.isDigit() }
    val n = digitsOnly.length
    val size = chunkSize ?: when {
        n % 4 == 0 && n % 3 != 0 -> 4
        n % 3 == 0 -> 3
        else -> 3
    }

    return digitsOnly.chunked(size).joinToString(" ")
}

fun String.isValidSecret(): Boolean {
    val normalized = this
        .trim()
        .replace("-", "")
        .replace(" ", "")
        .uppercase()

    if (normalized.isEmpty()) {
        return false
    }

    val base32Pattern = Regex("^[A-Z2-7]+=*$")
    if (!base32Pattern.matches(normalized)) {
        return false
    }

    val padded = padBase32(normalized)

    val decoded = try {
        decodeBase32(padded)
    } catch (_: IllegalArgumentException) {
        return false
    }

    if (decoded.isEmpty()) {
        return false
    }
    if (decoded.size < MIN_SECRET_BYTES) {
        return false
    }

    return true
}

private const val MIN_SECRET_BYTES = 10

private fun decodeBase32(input: String): ByteArray {
    if (input.isEmpty()) return ByteArray(0)

    val out = ByteArray((input.length / 8) * 5 + ((input.length % 8) * 5) / 8)
    var outPos = 0
    var buffer = 0
    var bitsLeft = 0

    for (ch in input) {
        if (ch == '=') break // Lenient decoding treats the first padding byte as EOF

        val value = when (ch) {
            in 'A'..'Z' -> ch - 'A'
            in 'a'..'z' -> ch - 'a'
            in '2'..'7' -> ch - '2' + 26
            else -> continue // Ignore whitespace, invalid ASCII, and non-ASCII characters
        }

        buffer = (buffer shl 5) or value
        bitsLeft += 5
        if (bitsLeft >= 8) {
            bitsLeft -= 8
            out[outPos++] = ((buffer shr bitsLeft) and 0xFF).toByte()
            buffer = buffer and ((1 shl bitsLeft) - 1)
        }
    }

    return if (outPos == out.size) out else out.copyOf(outPos)
}

private fun padBase32(input: String): String {
    val stripped = input.trimEnd('=')
    val remainder = stripped.length % 8
    if (remainder == 0) return stripped
    val padLength = 8 - remainder
    return stripped + "=".repeat(padLength)
}