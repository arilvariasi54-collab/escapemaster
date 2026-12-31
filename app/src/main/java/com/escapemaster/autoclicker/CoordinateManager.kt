package com.escapemaster.autoclicker

import android.content.Context
import com.escapemaster.autoclicker.core.ScreenPoint

/** Menyimpan lokasi tanda beserta ukuran layar saat ditandai (tetap ada setelah aplikasi ditutup). */
class CoordinateManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("coordinate", Context.MODE_PRIVATE)

    fun save(point: ScreenPoint, screenWidth: Int, screenHeight: Int) {
        prefs.edit()
            .putInt("x", point.x).putInt("y", point.y)
            .putInt("w", screenWidth).putInt("h", screenHeight)
            .apply()
    }

    fun point(): ScreenPoint? =
        if (prefs.contains("x")) ScreenPoint(prefs.getInt("x", 0), prefs.getInt("y", 0)) else null

    /** False jika rotasi/resolusi berubah sehingga koordinat tidak lagi tepat. */
    fun matchesScreen(width: Int, height: Int): Boolean =
        prefs.getInt("w", -1) == width && prefs.getInt("h", -1) == height
}
