package com.escapemaster.autoclicker.core

object NumberSelector {
    /**
     * @param excluded area yang diabaikan (panel dan tanda silang milik aplikasi).
     * @param ignoreTop tinggi status bar; jam dan persen baterai tidak ikut dibaca.
     */
    fun extract(elements: List<TextElement>, excluded: List<Box> = emptyList(), ignoreTop: Int = 0): List<DetectedNumber> =
        joinSuffixes(elements).mapNotNull { e ->
            val center = e.box.center
            if (center.y < ignoreTop || excluded.any { it.contains(center) }) return@mapNotNull null
            NumberParser.parse(e.text)?.let { DetectedNumber(it, e.text, e.box) }
        }

    /** OCR kadang memisahkan "1,5" dan "k"; gabungkan agar tidak terbaca sebagai 1,5. */
    private fun joinSuffixes(elements: List<TextElement>): List<TextElement> {
        val result = elements.toMutableList()
        for (suffix in elements.filter { NumberParser.isSuffix(it.text) }) {
            val height = suffix.box.bottom - suffix.box.top
            val number = result.filter {
                val gap = suffix.box.left - it.box.right
                NumberParser.parse(it.text) != null && !it.text.last().isLetter() &&
                    gap >= -height / 4 && gap <= height * 3 / 4 &&
                    suffix.box.center.y in it.box.top until it.box.bottom
            }.maxByOrNull { it.box.right } ?: continue
            val box = Box(
                number.box.left, minOf(number.box.top, suffix.box.top),
                suffix.box.right, maxOf(number.box.bottom, suffix.box.bottom),
            )
            result[result.indexOf(number)] = TextElement(number.text + suffix.text.trim(), box)
            result.remove(suffix)
        }
        return result
    }

    /** Nilai terkecil; jika sama, pilih yang paling atas lalu paling kiri. */
    fun smallest(numbers: List<DetectedNumber>): DetectedNumber? =
        numbers.minWithOrNull(
            Comparator<DetectedNumber> { a, b -> a.value.compareTo(b.value) }
                .thenBy { it.center.y }
                .thenBy { it.center.x }
        )
}
