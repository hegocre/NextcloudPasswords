package com.hegocre.nextcloudpasswords.data.password

import java.security.SecureRandom

internal object LocalPasswordGenerator {
    private val random = SecureRandom()
    private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#\$%&*+-=?_.,:;()[]"

    fun length(strength: Int): Int = when (strength) {
        RequestedPassword.STRENGTH_LOW -> 12
        RequestedPassword.STRENGTH_STANDARD -> 16
        RequestedPassword.STRENGTH_MEDIUM -> 20
        RequestedPassword.STRENGTH_HIGH -> 24
        RequestedPassword.STRENGTH_ULTRA -> 32
        else -> throw IllegalArgumentException("Invalid password strength")
    }

    fun generate(strength: Int, digits: Boolean, symbols: Boolean): String {
        val groups = buildList {
            add(LOWER)
            add(UPPER)
            if (digits) add(DIGITS)
            if (symbols) add(SYMBOLS)
        }
        val alphabet = groups.joinToString("")
        // Rejection sampling retains a uniform distribution over valid passwords.
        val chars = CharArray(length(strength))
        do {
            for (i in chars.indices) chars[i] = alphabet[random.nextInt(alphabet.length)]
        } while (groups.any { group -> chars.none { it in group } })
        return chars.concatToString().also { chars.fill('\u0000') }
    }
}
