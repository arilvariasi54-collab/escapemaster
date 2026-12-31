package com.escapemaster.autoclicker.core

/** Abstraksi waktu agar timer dan urutan klik bisa diuji tanpa perangkat. */
interface Scheduler {
    fun now(): Long
    /** @return fungsi untuk membatalkan tugas. */
    fun schedule(delayMs: Long, task: () -> Unit): () -> Unit
}
