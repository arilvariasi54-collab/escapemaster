package com.escapemaster.autoclicker

import com.escapemaster.autoclicker.core.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

/** Waktu palsu: maju hanya saat advance() dipanggil. */
private class FakeScheduler : Scheduler {
    private class Task(val at: Long, val run: () -> Unit)
    private val tasks = mutableListOf<Task>()
    var time = 0L
    override fun now() = time
    override fun schedule(delayMs: Long, task: () -> Unit): () -> Unit {
        val t = Task(time + delayMs, task)
        tasks.add(t)
        return { tasks.remove(t) }
    }
    fun advance(ms: Long) {
        val end = time + ms
        while (true) {
            val next = tasks.filter { it.at <= end }.minByOrNull { it.at } ?: break
            tasks.remove(next)
            time = next.at
            next.run()
        }
        time = end
    }
}

private class Rig : Scanner, Tapper, Environment, Listener {
    val clock = FakeScheduler()
    val taps = mutableListOf<Pair<Long, ScreenPoint>>()
    var mark: ScreenPoint? = ScreenPoint(900, 1800)
    var block: String? = null
    var scan: ScanResult? = ScanResult.Success(listOf(number("42", 100), number("3", 500)))
    var tapResults = ArrayDeque<Boolean>()
    var scans = 0
    val ticks = mutableListOf<Int>()
    val timer = TimerManager(clock)
    val controller = ProcessController(timer, clock, this, this, this, this)

    private fun number(v: String, x: Int) = DetectedNumber(BigDecimal(v), v, Box(x, 100, x + 20, 140))

    override fun scanFresh(onResult: (ScanResult) -> Unit) { scans++; scan?.let(onResult) }
    override fun prepare(points: List<ScreenPoint>, onReady: () -> Unit) = onReady()
    override fun tap(point: ScreenPoint, onDone: (Boolean) -> Unit) {
        taps.add(clock.time to point)
        onDone(tapResults.removeFirstOrNull() ?: true)
    }
    override fun cancel() {}
    override fun markedPoint() = mark
    override fun blockReason() = block
    override fun onPhase(phase: Phase, message: String) {}
    override fun onTick(seconds: Int) { ticks.add(seconds) }
    override fun onSmallest(number: DetectedNumber) {}
}

class ProcessControllerTest {
    @Test fun fullFlowClicksNumberThenMarkExactlyOnce() {
        val r = Rig()
        assertTrue(r.controller.start())
        r.clock.advance(49_999)
        assertEquals(0, r.scans)
        assertTrue(r.taps.isEmpty())
        r.clock.advance(1)
        r.clock.advance(120_000)
        assertEquals(listOf(50_000L to ScreenPoint(510, 120), 50_350L to ScreenPoint(900, 1800)), r.taps)
        assertEquals((50 downTo 0).toList(), r.ticks)
        assertEquals(Phase.DONE, r.controller.phase)
        assertEquals(1, r.scans)
    }

    @Test fun secondStartIsRejected() {
        val r = Rig()
        r.controller.start()
        r.clock.advance(10_000)
        assertFalse(r.controller.start())
        r.clock.advance(40_350)
        assertEquals(Phase.DONE, r.controller.phase)
        assertEquals(2, r.taps.size)
    }

    @Test fun noMarkMeansNoStart() {
        val r = Rig().apply { mark = null }
        assertFalse(r.controller.start())
        r.clock.advance(60_000)
        assertTrue(r.taps.isEmpty())
    }

    @Test fun ocrFailureEmptyOrSilentMeansNoClick() {
        listOf(ScanResult.Failure("x"), ScanResult.Success(emptyList()), null).forEach { result ->
            val r = Rig().apply { scan = result }
            r.controller.start()
            r.clock.advance(60_000)
            assertEquals(Phase.FAILED, r.controller.phase)
            assertTrue(r.taps.isEmpty())
        }
    }

    @Test fun blockedScreenMeansNoClick() {
        val r = Rig().apply { block = "layar aplikasi sendiri" }
        r.controller.start()
        r.clock.advance(60_000)
        assertTrue(r.taps.isEmpty())
    }

    @Test fun stopCancelsCountdownAndRestartUsesFreshTimer() {
        val r = Rig()
        r.controller.start()
        r.clock.advance(20_000)
        r.controller.stop()
        r.clock.advance(100_000)
        assertTrue(r.taps.isEmpty())
        assertTrue(r.controller.start())
        r.clock.advance(50_350)
        assertEquals(2, r.taps.size)
    }

    @Test fun stopBetweenClicksCancelsSecondClick() {
        val r = Rig()
        r.controller.start()
        r.clock.advance(50_100)
        r.controller.stop()
        r.clock.advance(10_000)
        assertEquals(1, r.taps.size)
        assertEquals(Phase.STOPPED, r.controller.phase)
    }

    @Test fun failedFirstClickSkipsSecond() {
        val r = Rig().apply { tapResults.add(false) }
        r.controller.start()
        r.clock.advance(60_000)
        assertEquals(1, r.taps.size)
        assertEquals(Phase.FAILED, r.controller.phase)
    }
}
