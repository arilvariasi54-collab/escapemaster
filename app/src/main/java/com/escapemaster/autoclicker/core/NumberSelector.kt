package com.escapemaster.autoclicker.core

object NumberSelector {
    /**
     * @param excluded area yang diabaikan (panel dan tanda silang milik aplikasi).
     * @param ignoreTop tinggi status bar; jam dan persen baterai tidak ikut dibaca.
     */
    fun extract(elements: List<TextElement>, excluded: List<Box> = emptyList(), ignoreTop: Int = 0): List<DetectedNumber> =
        elements.mapNotNull { e ->
            val center = e.box.center
            if (center.y < ignoreTop || excluded.any { it.contains(center) }) return@mapNotNull null
            NumberParser.parse(e.text)?.let { DetectedNumber(it, e.text, e.box) }
        }

    /** Nilai terkecil; jika sama, pilih yang paling atas lalu paling kiri. */
    fun smallest(numbers: List<DetectedNumber>): DetectedNumber? =
        numbers.minWithOrNull(
            Comparator<DetectedNumber> { a, b -> a.value.compareTo(b.value) }
                .thenBy { it.center.y }
                .thenBy { it.center.x }
        )
}
