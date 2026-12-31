package com.escapemaster.autoclicker

import com.escapemaster.autoclicker.core.Phase

/** Status bersama antara Activity dan Service. Hanya diakses dari main thread. */
object AppState {
    var phase = Phase.IDLE
    var message = "Siap"
    var secondsLeft = 50
    var ocrStatus = "Belum memindai"
    var smallest = "—"
    var activityVisible = false

    private val listeners = mutableSetOf<() -> Unit>()

    fun observe(listener: () -> Unit) { listeners.add(listener); listener() }
    fun remove(listener: () -> Unit) { listeners.remove(listener) }
    fun changed() { listeners.toList().forEach { it() } }
}
