package com.escapemaster.autoclicker.core

import java.math.BigDecimal

/**
 * Mengubah teks OCR menjadi angka. Teks yang meragukan diabaikan
 * (jam "12:30", tanggal "1/2", campuran huruf seperti "A5").
 *
 * Akhiran: k/rb = ribu, jt/m = juta, b = miliar ("1,5k" = 1500).
 * Tanpa akhiran: "1.000" dan "1,000" = seribu, "1,5" dan "1.5" = satu setengah.
 */
object NumberParser {
    private val SHAPE = Regex("""-?\d+([.,]\d+)*""")
    private val GROUPED = Regex("""[1-9]\d{0,2}([.,]\d{3})+""")
    private val SUFFIXED = Regex("""(.*?)\s?(k|rb|jt|m|b)""", RegexOption.IGNORE_CASE)
    private val MULTIPLIERS = mapOf("k" to 3, "rb" to 3, "jt" to 6, "m" to 6, "b" to 9)

    fun isSuffix(text: String): Boolean = text.trim().lowercase() in MULTIPLIERS

    fun parse(raw: String): BigDecimal? {
        var s = raw.trim().replace('\u2212', '-')
        s = s.trim('(', ')', '[', ']', '{', '}', '"', '\'', '*', '•', '|')
        s = s.removePrefix("+").removePrefix("$").removePrefix("Rp.").removePrefix("Rp")
        s = s.removePrefix("x").removePrefix("X").removeSuffix("x").removeSuffix("X")
        s = s.removeSuffix("%").trimEnd('.', ',', '!', '?', '+')
        if (s.length > 24) return null

        var power = 0
        SUFFIXED.matchEntire(s)?.let { match ->
            var number = match.groupValues[1]
            // ML Kit sering membaca "1" sebagai l, I, atau | pada "1k".
            if (number.any(Char::isDigit) || number in setOf("l", "I", "|")) {
                number = number.replace('l', '1').replace('I', '1').replace('|', '1')
                    .replace('O', '0').replace('o', '0')
            }
            power = MULTIPLIERS.getValue(match.groupValues[2].lowercase())
            s = number
        }
        if (!SHAPE.matches(s)) return null

        val negative = s.startsWith("-")
        val body = s.removePrefix("-")
        val hasDot = '.' in body
        val hasComma = ',' in body

        val normalized = when {
            // Dengan akhiran, satu pemisah selalu berarti desimal: "1,250k" = 1250.
            power > 0 && body.count { it == '.' || it == ',' } == 1 -> body.replace(',', '.')
            hasDot && hasComma -> {
                val decimal = if (body.lastIndexOf('.') > body.lastIndexOf(',')) '.' else ','
                val group = if (decimal == '.') ',' else '.'
                val parts = body.split(decimal)
                if (parts.size != 2 || !GROUPED.matches(parts[0]) || group !in parts[0]) return null
                parts[0].replace(group.toString(), "") + "." + parts[1]
            }
            !hasDot && !hasComma -> body
            GROUPED.matches(body) -> body.replace(".", "").replace(",", "")
            body.count { it == '.' || it == ',' } == 1 -> body.replace(',', '.')
            else -> return null
        }
        val value = BigDecimal(normalized).scaleByPowerOfTen(power)
        return if (negative) value.negate() else value
    }
}
