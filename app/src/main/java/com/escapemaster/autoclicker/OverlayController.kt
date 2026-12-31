package com.escapemaster.autoclicker

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import com.escapemaster.autoclicker.core.Box
import com.escapemaster.autoclicker.core.ScreenPoint

/** Panel melayang (START/STOP/TANDAI) dan tanda silang merah yang bisa digeser. */
class OverlayController(
    private val context: Context,
    private val onStart: () -> Unit,
    private val onStop: () -> Unit,
    private val onToggleMark: () -> Unit,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val inflater = LayoutInflater.from(ContextThemeWrapper(context, R.style.Theme_EscapeMaster))

    private val panel: View = inflater.inflate(R.layout.overlay_panel, null)
    private val crosshair: View = inflater.inflate(R.layout.overlay_crosshair, null)
    private val panelParams = overlayParams(dp(208), WindowManager.LayoutParams.WRAP_CONTENT).apply {
        x = dp(12); y = dp(120)
        flags = flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
    }
    private val crossParams = overlayParams(dp(CROSS_DP), dp(CROSS_DP))

    /** Pengguna ingin panel tampil (walau sedang disingkirkan sementara). */
    private var panelWanted = false
    private var panelAttached = false
    var marking = false
        private set

    val panelVisible: Boolean get() = panelAttached

    private val refresh: () -> Unit = {
        panel.findViewById<TextView>(R.id.panelTimer).text = AppState.secondsLeft.toString()
        panel.findViewById<TextView>(R.id.panelSmallest).text = "Terkecil: ${AppState.smallest}\n${AppState.ocrStatus}"
        panel.findViewById<TextView>(R.id.panelMessage).text = AppState.message
    }

    init {
        panel.findViewById<Button>(R.id.panelStart).setOnClickListener { onStart() }
        panel.findViewById<Button>(R.id.panelStop).setOnClickListener { onStop() }
        panel.findViewById<Button>(R.id.panelMark).setOnClickListener { onToggleMark() }
        panel.findViewById<Button>(R.id.panelClose).setOnClickListener { onStop(); hideAll() }
        drag(panel.findViewById(R.id.panelHeader), panel, panelParams)
        drag(crosshair, crosshair, crossParams)
        AppState.observe(refresh)
    }

    fun showPanel() {
        panelWanted = true
        attachPanel()
    }

    fun showCrosshair(saved: ScreenPoint?) {
        val screen = screenSize(context)
        val point = saved ?: ScreenPoint(screen.x / 2, screen.y / 2)
        crossParams.x = point.x - dp(CROSS_DP) / 2
        crossParams.y = point.y - dp(CROSS_DP) / 2
        if (!marking) windows.addView(crosshair, crossParams)
        marking = true
        panel.findViewById<Button>(R.id.panelMark).setText(R.string.save_location)
        showPanel()
    }

    /** Titik tengah tanda silang yang sebenarnya di layar. */
    fun crosshairCenter(): ScreenPoint {
        val location = IntArray(2)
        crosshair.getLocationOnScreen(location)
        return ScreenPoint(location[0] + crosshair.width / 2, location[1] + crosshair.height / 2)
    }

    fun hideCrosshair() {
        if (marking) windows.removeViewImmediate(crosshair)
        marking = false
        panel.findViewById<Button>(R.id.panelMark).setText(R.string.mark_location)
    }

    /** Singkirkan panel sementara agar tidak menutupi angka saat screenshot. */
    fun suspendPanel() = detachPanel()

    /** Tampilkan lagi panel hanya jika tidak menutupi titik yang akan diklik. */
    fun restorePanel(avoid: List<ScreenPoint> = emptyList()) {
        if (!panelWanted) return
        val width = panelParams.width
        val height = panel.height.takeIf { it > 0 } ?: dp(260)
        val bounds = Box(panelParams.x, panelParams.y, panelParams.x + width, panelParams.y + height)
        // Margin untuk status bar/cutout yang bisa menggeser posisi jendela.
        val margin = dp(48)
        val wide = Box(bounds.left - margin, bounds.top - margin, bounds.right + margin, bounds.bottom + margin)
        if (avoid.none { wide.contains(it) }) attachPanel() else detachPanel()
    }

    /** Setelah rotasi, pastikan panel tidak tertinggal di luar layar. */
    fun keepOnScreen() {
        val screen = screenSize(context)
        panelParams.x = panelParams.x.coerceIn(0, maxOf(0, screen.x - panelParams.width))
        panelParams.y = panelParams.y.coerceIn(0, maxOf(0, screen.y - dp(280)))
        if (panelAttached) windows.updateViewLayout(panel, panelParams)
    }

    /** Area overlay yang harus diabaikan OCR. */
    fun occupiedAreas(): List<Box> = listOfNotNull(
        if (panelAttached) boxOf(panel) else null,
        if (marking) boxOf(crosshair) else null,
    )

    fun hideAll() {
        hideCrosshair()
        panelWanted = false
        detachPanel()
    }

    fun destroy() {
        hideAll()
        AppState.remove(refresh)
    }

    private fun attachPanel() {
        if (!panelAttached) windows.addView(panel, panelParams)
        panelAttached = true
        refresh()
    }

    private fun detachPanel() {
        if (panelAttached) windows.removeViewImmediate(panel)
        panelAttached = false
    }

    private fun boxOf(view: View): Box {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return Box(location[0], location[1], location[0] + view.width, location[1] + view.height)
    }

    private fun drag(handle: View, window: View, params: WindowManager.LayoutParams) {
        var startX = 0; var startY = 0
        var downX = 0f; var downY = 0f
        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x; startY = params.y
                    downX = event.rawX; downY = event.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    val screen = screenSize(context)
                    val halfW = window.width / 2
                    val halfH = window.height / 2
                    // Pusat jendela boleh sampai ke tepi layar.
                    params.x = (startX + (event.rawX - downX).toInt()).coerceIn(-halfW, screen.x - halfW - 1)
                    params.y = (startY + (event.rawY - downY).toInt()).coerceIn(-halfH, screen.y - halfH - 1)
                    windows.updateViewLayout(window, params)
                }
            }
            true
        }
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    private companion object {
        const val CROSS_DP = 72
    }
}
