package com.hegocre.nextcloudpasswords.utils.crypto

class Base32 {
    companion object {
        fun decodeBase32(input: String): ByteArray {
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

        fun padBase32(input: String): String {
            val stripped = input.trimEnd('=')
            val remainder = stripped.length % 8
            if (remainder == 0) return stripped
            val padLength = 8 - remainder
            return stripped + "=".repeat(padLength)
        }
    }
}