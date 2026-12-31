package com.escapemaster.autoclicker.core

import java.math.BigDecimal

/** Titik dalam piksel layar fisik. */
data class ScreenPoint(val x: Int, val y: Int)

/** Persegi dalam piksel layar fisik. */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val center: ScreenPoint get() = ScreenPoint((left + right) / 2, (top + bottom) / 2)
    fun contains(p: ScreenPoint): Boolean = p.x in left until right && p.y in top until bottom
}

/** Satu kata/elemen teks mentah dari OCR. */
data class TextElement(val text: String, val box: Box)

data class DetectedNumber(val value: BigDecimal, val text: String, val box: Box) {
    val center: ScreenPoint get() = box.center
}
