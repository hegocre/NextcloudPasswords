package com.hegocre.nextcloudpasswords.utils.crypto

import com.hegocre.nextcloudpasswords.utils.crypto.Base32.Companion.decodeBase32
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class Base32Test {

    private fun assertAllVectors(vectors: List<Pair<String, String>>) {
        val failures = mutableListOf<String>()
        for ((input, expected) in vectors) {
            try {
                assertArrayEquals(
                    "Failed for input='${printable(input)}'",
                    expected.toByteArray(Charsets.US_ASCII),
                    decodeBase32(input),
                )
            } catch (t: Throwable) {
                failures.add(
                    "input='${printable(input)}' -> ${t::class.simpleName}: ${t.message}",
                )
            }
        }
        if (failures.isNotEmpty()) {
            throw AssertionError(
                "${failures.size} vector(s) failed:\n" + failures.joinToString("\n") { "  - $it" },
            )
        }
    }

    private fun printable(s: String): String =
        s.replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
            .replace("\u0000", "\\u0000")
            .replace("\u00A0", "\\u00A0")

    // --- RFC 4648 Section 10 test vectors ---

    @Test
    fun decodesPaddedRfc4648Vectors() {
        assertAllVectors(
            listOf(
                "" to "",
                "MY======" to "f",
                "MZXQ====" to "fo",
                "MZXW6===" to "foo",
                "MZXW6YQ=" to "foob",
                "MZXW6YTB" to "fooba",
                "MZXW6YTBOI======" to "foobar",
            ),
        )
    }

    @Test
    fun decodesUnpaddedRfc4648Vectors() {
        assertAllVectors(
            listOf(
                "MY" to "f",
                "MZXQ" to "fo",
                "MZXW6" to "foo",
                "MZXW6YQ" to "foob",
                "MZXW6YTB" to "fooba",
                "MZXW6YTBOI" to "foobar",
            ),
        )
    }

    // --- Alphabet coverage, case insensitivity, and binary bytes ---

    @Test
    fun decodesFullAlphabetUpperAndLowerCase() {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val failures = mutableListOf<String>()
        for ((index, upper) in alphabet.withIndex()) {
            val expected = byteArrayOf((index shl 3).toByte())
            val candidates = if (upper in 'A'..'Z') listOf(upper, upper + 32) else listOf(upper)
            for (ch in candidates) {
                val input = "${ch}A"
                try {
                    assertArrayEquals("Failed for '$input'", expected, decodeBase32(input))
                } catch (t: Throwable) {
                    failures.add("input='$input' -> ${t::class.simpleName}: ${t.message}")
                }
            }
        }
        if (failures.isNotEmpty()) {
            throw AssertionError(
                "${failures.size} alphabet case(s) failed:\n" + failures.joinToString("\n") { "  - $it" },
            )
        }
    }

    @Test
    fun decodesLowercaseAndMixedCase() {
        assertAllVectors(
            listOf(
                "mzxw6ytboi======" to "foobar",
                "mZxW6yTb" to "fooba",
            ),
        )
    }

    @Test
    fun decodesBinaryHighBitBytesWithoutSignCorruption() {
        assertArrayEquals(byteArrayOf(0x00), decodeBase32("AA======"))
        assertArrayEquals(byteArrayOf(0xFF.toByte()), decodeBase32("74======"))
        assertArrayEquals(
            byteArrayOf(0x00, 0xFF.toByte(), 0x80.toByte(), 0x7F, 0x01),
            decodeBase32("AD7YA7YB"),
        )
    }

    // --- Lenient padding handling (first '=' treated as EOF) ---

    @Test
    fun treatsPaddingOnlyAndLeadingPaddingAsEmpty() {
        assertAllVectors(
            listOf(
                "=" to "",
                "====" to "",
                "========" to "",
                "================" to "",
                "=MZXW6YT" to "",
            ),
        )
    }

    @Test
    fun stopsDecodingAtFirstEmbeddedPaddingCharacter() {
        assertAllVectors(
            listOf(
                "M=Y=====" to "",
                "MY=X" to "f",
                "MZXW=YTB" to "fo",
                "MZXW6Y=Q" to "foo",
                "MZXW6YTB=MZXW6YTB" to "fooba",
                "MZXW=!!!" to "fo",
                "MZXW6YTB=!!!" to "fooba",
            ),
        )
    }

    @Test
    fun acceptsShortAndExcessiveTrailingPadding() {
        assertAllVectors(
            listOf(
                "MY=" to "f",
                "MY=====" to "f",
                "MY=======" to "f",
                "MZXQ==" to "fo",
                "MZXW6==" to "foo",
                "MZXW6YQ==" to "foob",
                "MZXW6YTB=" to "fooba",
                "MZXW6YTB========" to "fooba",
            ),
        )
    }

    // --- Trailing lengths (1, 3, 6 mod 8) and non-zero trailing pad bits ---

    @Test
    fun decodesImpossibleTrailingLengthsByDroppingLeftoverBits() {
        assertAllVectors(
            listOf(
                "M" to "",
                "M=======" to "",
                "MZX" to "f",
                "MZX=====" to "f",
                "MZXW6Y" to "foo",
                "MZXW6Y==" to "foo",
                "MZXW6YTBM" to "fooba",
                "MZXW6YTBM=======" to "fooba",
                "MZXW6YTBMZX" to "foobaf",
                "MZXW6YTBMZX=====" to "foobaf",
                "MZXW6YTBMZXW6Y" to "foobafoo",
                "MZXW6YTBMZXW6Y==" to "foobafoo",
            ),
        )
    }

    @Test
    fun discardsNonZeroTrailingPadBits() {
        assertAllVectors(
            listOf(
                // body.length % 8 == 2 (2 trailing bits; valid Y = 11000)
                "MZ======" to "f",
                "M2======" to "f",
                "M3======" to "f",
                "MZ" to "f",
                "MZXW6YTBOJ======" to "foobar",
                "MZXW6YTBOJ" to "foobar",
                // body.length % 8 == 4 (4 trailing bits; valid Q = 10000)
                "MZXR====" to "fo",
                "MZXY====" to "fo",
                "MZX7====" to "fo",
                "MZXR" to "fo",
                // body.length % 8 == 5 (1 trailing bit; valid 6 = 11110)
                "MZXW7===" to "foo",
                "MZXW7" to "foo",
                // body.length % 8 == 7 (3 trailing bits; valid Q = 10000)
                "MZXW6YR=" to "foob",
                "MZXW6YU=" to "foob",
                "MZXW6YX=" to "foob",
                "MZXW6YR" to "foob",
            ),
        )
    }

    // --- Whitespace, invalid ASCII, and Unicode / non-ASCII ignored ---

    @Test
    fun ignoresAsciiWhitespaceAndInvalidAsciiCharacters() {
        assertAllVectors(
            listOf(
                "   \t\r\n  " to "",
                "00000000" to "",
                "11111111" to "",
                "88888888" to "",
                "99999999" to "",
                "!@#$%^&*()-_+" to "",
                "@[`{\u0000" to "",
                "  MZXW6YTB\t\r\n" to "fooba",
                "MZXW 6YT B" to "fooba",
                "MZXW\n6Y\r\tTB" to "fooba",
                "MZXW-6YTB" to "fooba",
                "0M1Z8X9W!6@Y[T`B{\u0000" to "fooba",
                "M   Z   X   W   6   Y   T   B" to "fooba",
            ),
        )
    }

    @Test
    fun ignoresUnicodeCharactersWithoutCaseFolding() {
        assertAllVectors(
            listOf(
                // German sharp s ('ß') would fold to "SS" under String.uppercase()
                "ß" to "",
                "ß======" to "",
                "MYß" to "f",
                // Long s ('ſ') would fold to 'S' under String.uppercase()
                "\u017F" to "",
                "M\u017F======" to "",
                "MY\u017F\u017F" to "f",
                // Kelvin sign ('K') would fold to 'k' under lowercasing
                "\u212A\u212A======" to "",
                "MY\u212A\u212A" to "f",
                // Dotted capital I ('İ')
                "\u0130\u0130" to "",
                "MZXW6\u0130YTB" to "fooba",
                // Non-breaking space (U+00A0), leading and internal
                "\u00A0" to "",
                "\u00A0MZXW6YTB" to "fooba",
                "MZXW\u00A06YTB" to "fooba",
                // Cyrillic capital A homoglyph (U+0410) and fullwidth ASCII lookalikes
                "\u0410\u0410" to "",
                "ＡＡ" to "",
                "ＭＺＸＷ６ＹＴＢ" to "",
                // UTF-16 surrogate pair (😀)
                "\uD83D\uDE00" to "",
                "MZXW6\uD83D\uDE00YTB" to "fooba",
            ),
        )
    }

    // --- Multi-block inputs ---

    @Test
    fun decodesMultiBlockInputs() {
        assertAllVectors(
            listOf(
                "MZXW6YTBMZXW6YTBOI======" to "foobafoobar",
                "MZXW6YTB".repeat(100) to "fooba".repeat(100),
            ),
        )
    }
}