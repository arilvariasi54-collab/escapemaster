package com.escapemaster.autoclicker

import com.escapemaster.autoclicker.core.Scheduler

/** Hitung mundur berbasis jam monotonic. Hanya satu timer yang bisa berjalan. */
class TimerManager(private val scheduler: Scheduler, val durationSeconds: Int = 50) {
    private var cancelPending: (() -> Unit)? = null
    private var endAt = 0L
    private var generation = 0

    var isRunning = false
        private set

    fun start(onTick: (Int) -> Unit, onFinish: () -> Unit): Boolean {
        if (isRunning) return false
        isRunning = true
        endAt = scheduler.now() + durationSeconds * 1000L
        tick(++generation, onTick, onFinish)
        return true
    }

    fun cancel() {
        generation++
        cancelPending?.invoke()
        cancelPending = null
        isRunning = false
    }

    private fun tick(mine: Int, onTick: (Int) -> Unit, onFinish: () -> Unit) {
        if (mine != generation) return
        val left = (endAt - scheduler.now()).coerceAtLeast(0)
        val seconds = ((left + 999) / 1000).toInt()
        onTick(seconds)
        if (mine != generation) return
        if (seconds == 0) {
            isRunning = false
            cancelPending = null
            onFinish()
            return
        }
        cancelPending = scheduler.schedule(left - (seconds - 1) * 1000L) { tick(mine, onTick, onFinish) }
    }
}
