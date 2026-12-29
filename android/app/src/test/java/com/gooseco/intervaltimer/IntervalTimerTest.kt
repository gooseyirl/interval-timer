package com.gooseco.intervaltimer

import com.gooseco.intervaltimer.IntervalTimer.Event
import com.gooseco.intervaltimer.IntervalTimer.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntervalTimerTest {

    /** Runs the timer from 0 to [until] in [step] ms ticks, collecting events with their times. */
    private fun run(timer: IntervalTimer, until: Long, step: Long = 50): List<Pair<Long, Event>> {
        val events = mutableListOf<Pair<Long, Event>>()
        timer.start(0)
        var now = 0L
        while (now <= until) {
            timer.update(now)?.let { events += now to it }
            now += step
        }
        return events
    }

    @Test
    fun countdownThenEverySetThenFinished() {
        val timer = IntervalTimer(intervalMs = 10_000, sets = 3)
        val events = run(timer, until = 40_000)
        assertEquals(
            listOf(
                0L to Event.Count(3),
                1000L to Event.Count(2),
                2000L to Event.Count(1),
                3000L to Event.Go,
                13_000L to Event.SetEnded(1),
                23_000L to Event.SetEnded(2),
                33_000L to Event.Finished,
            ),
            events,
        )
        assertTrue(timer.isDone)
        assertEquals(Phase.DONE, timer.phase(50_000))
    }

    @Test
    fun oneSetHasNoSetEndedOnlyFinished() {
        val events = run(IntervalTimer(5_000, 1), until = 10_000).map { it.second }
        assertEquals(listOf(Event.Count(3), Event.Count(2), Event.Count(1), Event.Go, Event.Finished), events)
    }

    @Test
    fun displayValues() {
        val timer = IntervalTimer(30_000, 4)
        timer.start(1_000_000)
        assertEquals(Phase.COUNTDOWN, timer.phase(1_000_000))
        assertEquals(3, timer.countdownNumber(1_000_000))
        assertEquals(1, timer.countdownNumber(1_002_999))
        assertEquals(30_000, timer.remainingInSet(1_002_000))
        assertEquals(Phase.RUNNING, timer.phase(1_003_000))
        assertEquals(1, timer.currentSet(1_003_000))
        assertEquals(30_000, timer.remainingInSet(1_003_000))
        assertEquals(20_000, timer.remainingInSet(1_013_000))
        assertEquals(2, timer.currentSet(1_033_000))
        assertEquals(4, timer.currentSet(1_122_999))
        assertEquals(4, timer.currentSet(1_200_000))
        assertEquals(0, timer.remainingInSet(1_200_000))
    }

    @Test
    fun pauseStopsTheClock() {
        val timer = IntervalTimer(10_000, 2)
        timer.start(0)
        timer.update(0)
        timer.update(5_000)
        timer.pause(5_000) // 2 s into set 1
        assertTrue(timer.isPaused)
        assertNull(timer.update(60_000))
        assertEquals(8_000, timer.remainingInSet(60_000))
        timer.resume(60_000)
        assertFalse(timer.isPaused)
        assertEquals(8_000, timer.remainingInSet(60_000))
        assertEquals(Event.SetEnded(1), timer.update(68_000))
        assertEquals(Event.Finished, timer.update(78_000))
    }

    @Test
    fun lateUpdateFiresOneEventNotABurst() {
        val timer = IntervalTimer(1_000, 5)
        timer.start(0)
        timer.update(0)
        // Skips straight past Count(2), Count(1), Go and two set ends.
        assertEquals(Event.SetEnded(2), timer.update(5_500))
        assertNull(timer.update(5_600))
        // Skips past the end.
        assertEquals(Event.Finished, timer.update(100_000))
        assertNull(timer.update(100_100))
    }

    @Test
    fun snapshotRestoresMidRun() {
        val timer = IntervalTimer(10_000, 3)
        timer.start(0)
        timer.update(0)
        timer.update(7_000)
        val snap = timer.snapshot(7_000)

        val again = IntervalTimer(10_000, 3)
        again.restore(snap, now = 500_000) // a new process, a new clock base
        assertEquals(6_000, again.remainingInSet(500_000))
        assertNull(again.update(500_000))
        assertEquals(Event.SetEnded(1), again.update(506_000))
    }

    @Test
    fun restartAfterFinishing() {
        val timer = IntervalTimer(2_000, 1)
        run(timer, until = 10_000)
        assertTrue(timer.isDone)
        timer.start(20_000)
        assertFalse(timer.isDone)
        assertEquals(Event.Count(3), timer.update(20_000))
    }
}

class RestTest {

    @Test
    fun tenOnFiveOff() {
        val timer = IntervalTimer(intervalMs = 10_000, sets = 3, restMs = 5_000)
        assertEquals(3_000L + 3 * 10_000 + 2 * 5_000, timer.totalMs)
        val events = mutableListOf<Pair<Long, Event>>()
        timer.start(0)
        var now = 0L
        while (now <= 60_000) {
            timer.update(now)?.let { events += now to it }
            now += 50
        }
        assertEquals(
            listOf(
                0L to Event.Count(3),
                1000L to Event.Count(2),
                2000L to Event.Count(1),
                3000L to Event.Go,
                13_000L to Event.SetEnded(1),
                18_000L to Event.RestEnded(1),
                28_000L to Event.SetEnded(2),
                33_000L to Event.RestEnded(2),
                43_000L to Event.Finished, // no rest after the last set
            ),
            events,
        )
    }

    @Test
    fun displayDuringRest() {
        val timer = IntervalTimer(10_000, 3, restMs = 5_000)
        timer.start(0)
        assertEquals(Phase.RUNNING, timer.phase(12_000))
        assertEquals(1_000, timer.remainingInSet(12_000))
        assertEquals(Phase.REST, timer.phase(13_000))
        assertEquals(1, timer.currentSet(13_000))
        assertEquals(5_000, timer.remainingInSet(13_000))
        assertEquals(2_000, timer.remainingInSet(16_000))
        assertEquals(Phase.RUNNING, timer.phase(18_000))
        assertEquals(2, timer.currentSet(18_000))
        assertEquals(10_000, timer.remainingInSet(18_000))
        assertEquals(3, timer.currentSet(40_000))
        assertEquals(Phase.RUNNING, timer.phase(42_999))
        assertEquals(Phase.DONE, timer.phase(43_000))
    }

    @Test
    fun noRestNeverShowsRest() {
        val timer = IntervalTimer(10_000, 3)
        timer.start(0)
        var now = 0L
        while (now < timer.totalMs) {
            assertTrue(timer.phase(now) != Phase.REST)
            now += 250
        }
    }

    @Test
    fun pauseDuringRest() {
        val timer = IntervalTimer(10_000, 2, restMs = 5_000)
        timer.start(0)
        timer.update(0); timer.update(14_000)
        timer.pause(14_000)
        assertNull(timer.update(100_000))
        assertEquals(4_000, timer.remainingInSet(100_000))
        timer.resume(100_000)
        assertEquals(Event.RestEnded(1), timer.update(104_000))
        assertEquals(Event.Finished, timer.update(114_000))
    }
}

class StepTimeTest {
    @Test
    fun stepsGetBiggerForLongerTimes() {
        assertEquals(10, stepTime(5, up = true))
        assertEquals(60, stepTime(55, up = true))
        assertEquals(75, stepTime(60, up = true))
        assertEquals(330, stepTime(300, up = true))
        assertEquals(55, stepTime(60, up = false))
        assertEquals(60, stepTime(75, up = false))
        assertEquals(285, stepTime(300, up = false))
        assertEquals(300, stepTime(330, up = false))
        assertEquals(0, stepTime(5, up = false))
        assertEquals(0, stepTime(0, up = false))
        assertEquals(5, stepTime(0, up = true))
    }

    @Test
    fun offGridValuesSnap() {
        assertEquals(75, stepTime(62, up = true))
        assertEquals(60, stepTime(62, up = false))
        assertEquals(35, stepTime(33, up = true))
        assertEquals(30, stepTime(33, up = false))
    }

    @Test
    fun upThenDownComesBack() {
        var s = 5
        val seen = mutableListOf(s)
        while (s < 3600) { s = stepTime(s, up = true); seen += s }
        while (s > 5) { s = stepTime(s, up = false); assertEquals(seen[seen.size - 2], s); seen.removeAt(seen.size - 1) }
    }
}

class ClockTest {
    @Test
    fun formatsAndRoundsUp() {
        assertEquals("1:30", clock(90_000))
        assertEquals("0:01", clock(1))
        assertEquals("0:00", clock(0))
        assertEquals("0:30", clock(29_001))
        assertEquals("59:59", clock(3_599_000))
    }
}
