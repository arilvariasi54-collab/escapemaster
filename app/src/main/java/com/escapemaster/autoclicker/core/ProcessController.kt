package com.escapemaster.autoclicker.core

import com.escapemaster.autoclicker.TimerManager

enum class Phase { IDLE, COUNTDOWN, CAPTURING, TAPPING_NUMBER, WAITING, TAPPING_MARK, DONE, STOPPED, FAILED }

sealed class ScanResult {
    data class Success(val numbers: List<DetectedNumber>) : ScanResult()
    data class Failure(val reason: String) : ScanResult()
}

interface Scanner {
    /** Ambil screenshot BARU lalu jalankan OCR. */
    fun scanFresh(onResult: (ScanResult) -> Unit)
    fun cancel()
}

interface Tapper {
    /** Singkirkan overlay yang menghalangi titik-titik klik, lalu panggil onReady. */
    fun prepare(points: List<ScreenPoint>, onReady: () -> Unit)
    fun tap(point: ScreenPoint, onDone: (Boolean) -> Unit)
    fun cancel()
}

interface Environment {
    fun markedPoint(): ScreenPoint?
    /** Alasan tidak boleh mengeklik saat ini, atau null jika aman. */
    fun blockReason(): String?
}

interface Listener {
    fun onPhase(phase: Phase, message: String)
    fun onTick(seconds: Int)
    fun onSmallest(number: DetectedNumber)
}

/**
 * Alur: timer -> screenshot terbaru -> klik angka terkecil -> 350 ms -> klik tanda -> selesai.
 * Tidak pernah mengulang sendiri. Semua callback harus datang dari satu thread.
 */
class ProcessController(
    private val timer: TimerManager,
    private val scheduler: Scheduler,
    private val scanner: Scanner,
    private val tapper: Tapper,
    private val env: Environment,
    private val listener: Listener,
) {
    var phase = Phase.IDLE
        private set

    val isRunning: Boolean get() = phase in ACTIVE

    private var session = 0
    private var cancelDelay: (() -> Unit)? = null

    fun start(): Boolean {
        if (isRunning) return false
        if (env.markedPoint() == null) {
            move(Phase.FAILED, "Lokasi belum ditandai")
            return false
        }
        val mine = ++session
        move(Phase.COUNTDOWN, "Timer berjalan")
        timer.start(listener::onTick) { if (mine == session) capture(mine) }
        return true
    }

    fun stop(reason: String = "Dihentikan") {
        if (!isRunning) return
        session++
        release()
        move(Phase.STOPPED, reason)
    }

    private fun capture(mine: Int) {
        move(Phase.CAPTURING, "Mengambil screenshot terbaru")
        cancelDelay = scheduler.schedule(SCAN_TIMEOUT_MS) {
            if (mine == session) fail("OCR tidak merespons")
        }
        scanner.scanFresh { result ->
            if (mine != session || phase != Phase.CAPTURING) return@scanFresh
            cancelDelay?.invoke()
            when (result) {
                is ScanResult.Failure -> fail(result.reason)
                is ScanResult.Success -> {
                    val target = NumberSelector.smallest(result.numbers)
                    if (target == null) fail("Tidak ada angka terdeteksi") else clickBoth(mine, target)
                }
            }
        }
    }

    private fun clickBoth(mine: Int, target: DetectedNumber) {
        val mark = env.markedPoint() ?: return fail("Lokasi belum ditandai")
        listener.onSmallest(target)
        env.blockReason()?.let { return fail(it) }
        move(Phase.TAPPING_NUMBER, "Mengeklik angka ${target.text}")
        tapper.prepare(listOf(target.center, mark)) {
            if (mine != session) return@prepare
            tapper.tap(target.center) { first ->
                if (mine != session) return@tap
                if (!first) return@tap fail("Klik angka gagal")
                move(Phase.WAITING, "Menunggu 350 ms")
                cancelDelay = scheduler.schedule(CLICK_GAP_MS) {
                    if (mine == session) clickMark(mine, mark)
                }
            }
        }
    }

    private fun clickMark(mine: Int, mark: ScreenPoint) {
        env.blockReason()?.let { return fail(it) }
        move(Phase.TAPPING_MARK, "Mengeklik lokasi tanda")
        tapper.tap(mark) { ok ->
            if (mine != session) return@tap
            if (!ok) return@tap fail("Klik lokasi tanda gagal")
            session++
            release()
            move(Phase.DONE, "Selesai")
        }
    }

    private fun fail(reason: String) {
        session++
        release()
        move(Phase.FAILED, reason)
    }

    private fun release() {
        timer.cancel()
        cancelDelay?.invoke()
        cancelDelay = null
        scanner.cancel()
        tapper.cancel()
    }

    private fun move(next: Phase, message: String) {
        phase = next
        listener.onPhase(next, message)
    }

    companion object {
        const val CLICK_GAP_MS = 350L
        const val SCAN_TIMEOUT_MS = 8000L
        private val ACTIVE = setOf(Phase.COUNTDOWN, Phase.CAPTURING, Phase.TAPPING_NUMBER, Phase.WAITING, Phase.TAPPING_MARK)
    }
}
