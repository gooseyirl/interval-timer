package com.gooseco.intervaltimer

/**
 * The timer's rules, pure Kotlin (no Android) so they're unit-tested.
 *
 * A run is a 3-2-1 countdown, then [sets] intervals of [intervalMs] back to
 * back. Everything is worked out from the active time since Start (pauses
 * left out), measured on a monotonic clock the caller passes in, so the timer
 * never drifts however late the screen updates come.
 */
class IntervalTimer(
    val intervalMs: Long,
    val sets: Int,
    val countdownSecs: Int = 3,
) {
    init {
        require(intervalMs >= 1000) { "interval must be at least 1 second" }
        require(sets >= 1) { "need at least one set" }
    }

    enum class Phase { COUNTDOWN, RUNNING, DONE }

    /** Something the app should beep and buzz for. */
    sealed interface Event {
        /** Countdown shows [number] (3, 2, 1). */
        data class Count(val number: Int) : Event
        /** The countdown is over and set 1 starts. */
        data object Go : Event
        /** Set [set] has just ended and the next one starts. */
        data class SetEnded(val set: Int) : Event
        /** The last set has ended. */
        data object Finished : Event
    }

    private val countdownMs = countdownSecs * 1000L
    val totalMs = countdownMs + intervalMs * sets

    /** Active time banked before the current stretch of running. */
    private var bankedMs = 0L
    /** Clock time the current stretch started, or null while paused. */
    private var runningSince: Long? = null
    /** Active time at the last [update], to find which marks were passed. */
    private var lastMs = -1L

    val isPaused get() = runningSince == null && !isDone

    var isDone = false
        private set

    fun start(now: Long) {
        bankedMs = 0
        runningSince = now
        lastMs = -1
        isDone = false
    }

    fun pause(now: Long) {
        val since = runningSince ?: return
        bankedMs += now - since
        runningSince = null
    }

    fun resume(now: Long) {
        if (runningSince == null && !isDone) runningSince = now
    }

    fun elapsed(now: Long): Long =
        (bankedMs + (runningSince?.let { now - it } ?: 0L)).coerceIn(0, totalMs)

    fun phase(now: Long): Phase {
        val t = elapsed(now)
        return when {
            t >= totalMs -> Phase.DONE
            t < countdownMs -> Phase.COUNTDOWN
            else -> Phase.RUNNING
        }
    }

    /** The countdown number showing (3, 2, 1), or 0 once it's over. */
    fun countdownNumber(now: Long): Int {
        val t = elapsed(now)
        return if (t >= countdownMs) 0 else countdownSecs - (t / 1000).toInt()
    }

    /** The set in progress, 1-based ([sets] once done). */
    fun currentSet(now: Long): Int {
        val t = elapsed(now) - countdownMs
        if (t < 0) return 1
        return (t / intervalMs + 1).toInt().coerceAtMost(sets)
    }

    /** Time left in the current set (the whole interval during the countdown). */
    fun remainingInSet(now: Long): Long {
        val t = elapsed(now) - countdownMs
        if (t < 0) return intervalMs
        if (t >= intervalMs * sets) return 0
        return intervalMs - t % intervalMs
    }

    /**
     * Moves the timer on to [now] and returns what happened since the last
     * call: at most one countdown or set event, so a late update (the phone
     * was busy) never fires a burst of beeps. [Event.Finished] always wins.
     */
    fun update(now: Long): Event? {
        if (isDone) return null
        val t = elapsed(now)
        val before = lastMs
        lastMs = t
        if (t >= totalMs) {
            isDone = true
            runningSince = null
            bankedMs = totalMs
            return Event.Finished
        }
        // Marks passed in (before, t]; before = -1 on the first update, so time 0 counts.
        var event: Event? = null
        for (n in 0 until countdownSecs) {
            val mark = n * 1000L
            if (mark in (before + 1)..t) event = Event.Count(countdownSecs - n)
        }
        if (countdownMs in (before + 1)..t) event = Event.Go
        for (s in 1 until sets) {
            val mark = countdownMs + s * intervalMs
            if (mark in (before + 1)..t) event = Event.SetEnded(s)
        }
        return event
    }

    /** For saving across process death: active time so far and whether it was running. */
    fun snapshot(now: Long) = Snapshot(elapsed(now), runningSince != null, lastMs, isDone)

    fun restore(s: Snapshot, now: Long) {
        bankedMs = s.elapsedMs
        runningSince = if (s.running) now else null
        lastMs = s.lastMs
        isDone = s.done
    }

    data class Snapshot(val elapsedMs: Long, val running: Boolean, val lastMs: Long, val done: Boolean)
}

/** 90_000 ms -> "1:30". Rounds up, so a set shows 0:01 until it really ends. */
fun clock(ms: Long): String {
    val secs = (ms.coerceAtLeast(0) + 999) / 1000
    return "%d:%02d".format(secs / 60, secs % 60)
}
