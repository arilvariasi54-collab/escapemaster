package com.escapemaster.autoclicker.core

import java.math.BigDecimal

/**
 * Mengubah teks OCR menjadi angka. Sengaja ketat: teks yang meragukan diabaikan
 * (jam "12:30", tanggal "1/2", campuran huruf seperti "5G" atau "1K").
 *
 * Pemisah: "1.000" dan "1,000" = seribu, "1,5" dan "1.5" = satu setengah,
 * "1.234,5" dan "1,234.5" = 1234.5.
 */
object NumberParser {
    private val SHAPE = Regex("""-?\d+([.,]\d+)*""")
    private val GROUPED = Regex("""[1-9]\d{0,2}([.,]\d{3})+""")

    fun parse(raw: String): BigDecimal? {
        var s = raw.trim().replace('\u2212', '-')
        s = s.trim('(', ')', '[', ']', '{', '}', '"', '\'', '*', '•', '|')
        s = s.removePrefix("+").removePrefix("$").removePrefix("Rp.").removePrefix("Rp")
        s = s.removePrefix("x").removePrefix("X").removeSuffix("x").removeSuffix("X")
        s = s.removeSuffix("%").trimEnd('.', ',', '!', '?')
        if (s.length > 24 || !SHAPE.matches(s)) return null

        val negative = s.startsWith("-")
        val body = s.removePrefix("-")
        val hasDot = '.' in body
        val hasComma = ',' in body

        val normalized = when {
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
        val value = BigDecimal(normalized)
        return if (negative) value.negate() else value
    }
}
