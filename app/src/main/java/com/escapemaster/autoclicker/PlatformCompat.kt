package com.escapemaster.autoclicker

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import com.escapemaster.autoclicker.core.ScreenPoint

/** Ukuran layar penuh dalam piksel fisik (sama dengan koordinat screenshot dan gesture). */
fun screenSize(context: Context): ScreenPoint {
    val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
    return ScreenPoint(bounds.width(), bounds.height())
}

/** Parameter overlay milik AccessibilityService (tidak butuh izin SYSTEM_ALERT_WINDOW). */
fun overlayParams(width: Int, height: Int): WindowManager.LayoutParams =
    WindowManager.LayoutParams(
        width, height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
    }
