package com.escapemaster.autoclicker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import com.escapemaster.autoclicker.core.Environment
import com.escapemaster.autoclicker.core.Listener
import com.escapemaster.autoclicker.core.NumberSelector
import com.escapemaster.autoclicker.core.Phase
import com.escapemaster.autoclicker.core.ProcessController
import com.escapemaster.autoclicker.core.ScanResult
import com.escapemaster.autoclicker.core.Scanner
import com.escapemaster.autoclicker.core.Scheduler
import com.escapemaster.autoclicker.core.ScreenPoint
import com.escapemaster.autoclicker.core.Tapper
import com.escapemaster.autoclicker.core.DetectedNumber

/** Menyatukan screenshot, OCR, timer, overlay, dan gesture klik. */
class AutoClickAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var coordinates: CoordinateManager
    private lateinit var ocr: OCRManager
    private lateinit var overlay: OverlayController
    private lateinit var controller: ProcessController

    private var monitorBusy = false
    private var scanIntervalMs = MIN_SCAN_INTERVAL_MS

    private val scheduler = object : Scheduler {
        override fun now() = SystemClock.elapsedRealtime()
        override fun schedule(delayMs: Long, task: () -> Unit): () -> Unit {
            val runnable = Runnable { task() }
            handler.postDelayed(runnable, delayMs)
            return { handler.removeCallbacks(runnable) }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        coordinates = CoordinateManager(this)
        ocr = OCRManager()
        overlay = OverlayController(this, ::startProcess, ::stopProcess, ::toggleMarking)
        controller = ProcessController(TimerManager(scheduler), scheduler, scanner, tapper, environment, listener)
        instance = this
        handler.post(monitor)
        AppState.message = "Siap"
        AppState.changed()
    }

    // ---- Perintah dari UI ----

    fun showPanel() = overlay.showPanel()

    /** @return true jika timer mulai berjalan. */
    fun startProcess(): Boolean {
        if (controller.isRunning) return false
        if (overlay.marking) {
            toast("Simpan lokasi terlebih dahulu")
            return false
        }
        AppState.smallest = "—"
        AppState.ocrStatus = "Menunggu pindaian"
        val started = controller.start()
        if (started) {
            overlay.showPanel()
            handler.post(monitor)
        }
        return started
    }

    fun stopProcess() {
        controller.stop()
    }

    /** Pertama ditekan: tampilkan tanda silang. Ditekan lagi: simpan posisinya. */
    fun toggleMarking() {
        if (controller.isRunning) {
            toast("Tekan STOP sebelum mengubah lokasi")
            return
        }
        if (overlay.marking) {
            val point = overlay.crosshairCenter()
            val screen = screenSize(this)
            coordinates.save(point, screen.x, screen.y)
            overlay.hideCrosshair()
            AppState.message = "Lokasi tersimpan (${point.x}, ${point.y})"
        } else {
            overlay.showCrosshair(coordinates.point())
            AppState.message = "Geser tanda silang, lalu SIMPAN"
        }
        AppState.changed()
    }

    // ---- Pemantauan OCR terus-menerus selama panel tampil atau timer berjalan ----

    private fun shouldMonitor(): Boolean {
        if (overlay.marking || !getSystemService(PowerManager::class.java).isInteractive) return false
        // Saat timer hampir nol, beri jalan untuk screenshot final.
        return if (controller.isRunning) controller.phase == Phase.COUNTDOWN && AppState.secondsLeft > 1
        else overlay.panelVisible
    }

    private val monitor = object : Runnable {
        override fun run() {
            handler.removeCallbacks(this)
            if (monitorBusy) return // callback pindaian akan menjadwalkan lagi
            if (!shouldMonitor() || AppState.activityVisible) {
                handler.postDelayed(this, IDLE_CHECK_MS)
                return
            }
            monitorBusy = true
            val startedAt = SystemClock.elapsedRealtime()
            captureAndRead(retries = 0) { result ->
                monitorBusy = false
                if (shouldMonitor()) showScan(result)
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                handler.postDelayed(this, (scanIntervalMs - elapsed).coerceAtLeast(0L))
            }
        }
    }

    private fun showScan(result: ScanResult) {
        when (result) {
            // Gagal sesaat tidak menghapus hasil terakhir.
            is ScanResult.Failure -> AppState.ocrStatus = result.reason
            is ScanResult.Success -> {
                AppState.ocrStatus = "${result.numbers.size} angka terdeteksi"
                AppState.smallest = NumberSelector.smallest(result.numbers)?.text ?: "—"
            }
        }
        AppState.changed()
    }

    private fun captureAndRead(retries: Int, onResult: (ScanResult) -> Unit) {
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                val buffer = screenshot.hardwareBuffer
                val hardware = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                val bitmap = hardware?.copy(Bitmap.Config.ARGB_8888, false)
                hardware?.recycle()
                buffer.close()
                if (bitmap == null) return onResult(ScanResult.Failure("Screenshot tidak terbaca"))
                val excluded = overlay.occupiedAreas()
                val top = statusBarHeight()
                ocr.recognize(
                    bitmap,
                    onSuccess = { onResult(ScanResult.Success(NumberSelector.extract(it, excluded, top))) },
                    onFailure = { onResult(ScanResult.Failure(it)) },
                )
            }

            override fun onFailure(errorCode: Int) {
                // Perangkat membatasi frekuensi screenshot: perlambat pemantauan.
                if (errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && retries == 0) {
                    scanIntervalMs = (scanIntervalMs + 150L).coerceAtMost(MAX_SCAN_INTERVAL_MS)
                }
                if (errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && retries > 0) {
                    handler.postDelayed({
                        if (controller.phase == Phase.CAPTURING) captureAndRead(retries - 1, onResult)
                    }, RETRY_DELAY_MS)
                } else {
                    onResult(ScanResult.Failure("Screenshot gagal (kode $errorCode)"))
                }
            }
        })
    }

    private val scanner = object : Scanner {
        private var pending: Runnable? = null

        override fun scanFresh(onResult: (ScanResult) -> Unit) {
            handler.removeCallbacks(monitor)
            overlay.suspendPanel()
            // Beri waktu layar digambar ulang tanpa panel.
            val task = Runnable {
                captureAndRead(retries = 4) { result ->
                    if (controller.phase == Phase.CAPTURING) showScan(result)
                    onResult(result)
                }
            }
            pending = task
            handler.postDelayed(task, OVERLAY_SETTLE_MS)
        }

        override fun cancel() {
            pending?.let(handler::removeCallbacks)
            pending = null
        }
    }

    private val tapper = object : Tapper {
        private var pending: Runnable? = null

        override fun prepare(points: List<ScreenPoint>, onReady: () -> Unit) {
            overlay.hideCrosshair()
            overlay.restorePanel(avoid = points)
            val task = Runnable(onReady)
            pending = task
            handler.postDelayed(task, OVERLAY_SETTLE_MS)
        }

        override fun tap(point: ScreenPoint, onDone: (Boolean) -> Unit) {
            val screen = screenSize(this@AutoClickAccessibilityService)
            if (point.x !in 0 until screen.x || point.y !in 0 until screen.y) return onDone(false)
            val path = Path().apply { moveTo(point.x.toFloat(), point.y.toFloat()) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, TAP_DURATION_MS))
                .build()
            val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) = onDone(true)
                override fun onCancelled(gestureDescription: GestureDescription?) = onDone(false)
            }, handler)
            if (!accepted) onDone(false)
        }

        override fun cancel() {
            pending?.let(handler::removeCallbacks)
            pending = null
        }
    }

    private val environment = object : Environment {
        override fun markedPoint(): ScreenPoint? = coordinates.point()

        override fun blockReason(): String? {
            val screen = screenSize(this@AutoClickAccessibilityService)
            return when {
                !getSystemService(PowerManager::class.java).isInteractive -> "Layar mati"
                getSystemService(KeyguardManager::class.java).isKeyguardLocked -> "Layar terkunci"
                AppState.activityVisible -> "Layar target tidak terbuka"
                !coordinates.matchesScreen(screen.x, screen.y) -> "Orientasi layar berubah, tandai ulang"
                else -> null
            }
        }
    }

    private val listener = object : Listener {
        override fun onPhase(phase: Phase, message: String) {
            AppState.phase = phase
            AppState.message = message
            if (phase == Phase.DONE || phase == Phase.FAILED || phase == Phase.STOPPED) {
                AppState.secondsLeft = 50
                overlay.restorePanel()
                handler.post(monitor)
                if (phase != Phase.STOPPED) toast(message)
            }
            AppState.changed()
        }

        override fun onTick(seconds: Int) {
            AppState.secondsLeft = seconds
            AppState.changed()
        }

        override fun onSmallest(number: DetectedNumber) {
            AppState.smallest = number.text
            AppState.changed()
        }
    }

    // ---- Siklus hidup ----

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 0
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Proses tetap berjalan (game bisa berpindah ke landscape). Orientasi diperiksa sebelum klik.
        if (instance === this) overlay.keepOnScreen()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        if (instance === this) controller.stop("Layanan diinterupsi")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        shutdown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    private fun shutdown() {
        if (instance !== this) return
        controller.stop("Layanan dimatikan")
        handler.removeCallbacksAndMessages(null)
        overlay.destroy()
        ocr.close()
        instance = null
        AppState.message = "Accessibility Service nonaktif"
        AppState.changed()
    }

    companion object {
        var instance: AutoClickAccessibilityService? = null
            private set

        private const val MIN_SCAN_INTERVAL_MS = 350L
        private const val MAX_SCAN_INTERVAL_MS = 1100L
        private const val IDLE_CHECK_MS = 300L
        private const val RETRY_DELAY_MS = 400L
        private const val OVERLAY_SETTLE_MS = 150L
        private const val TAP_DURATION_MS = 50L
    }
}
