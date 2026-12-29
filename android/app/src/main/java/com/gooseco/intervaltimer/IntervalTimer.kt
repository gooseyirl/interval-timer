package com.gooseco.intervaltimer

/**
 * The timer's rules, pure Kotlin (no Android) so they're unit-tested.
 *
 * A run is a 3-2-1 countdown, then [sets] intervals of [intervalMs], with an
 * optional rest of [restMs] between them (0 = none, sets run back to back;
 * there's never a rest after the last set). Everything is worked out from the active time since Start (pauses
 * left out), measured on a monotonic clock the caller passes in, so the timer
 * never drifts however late the screen updates come.
 */
class IntervalTimer(
    val intervalMs: Long,
    val sets: Int,
    val restMs: Long = 0,
    val countdownSecs: Int = 3,
) {
    init {
        require(intervalMs >= 1000) { "interval must be at least 1 second" }
        require(sets >= 1) { "need at least one set" }
        require(restMs >= 0) { "rest can't be negative" }
    }

    enum class Phase { COUNTDOWN, RUNNING, REST, DONE }

    /** Something the app should beep and buzz for. */
    sealed interface Event {
        /** Countdown shows [number] (3, 2, 1). */
        data class Count(val number: Int) : Event
        /** The countdown is over and set 1 starts. */
        data object Go : Event
        /** Set [set] has just ended: the rest (or, with no rest, the next set) starts. */
        data class SetEnded(val set: Int) : Event
        /** The rest after set [set] is over and the next set starts. */
        data class RestEnded(val set: Int) : Event
        /** The last set has ended. */
        data object Finished : Event
    }

    private val countdownMs = countdownSecs * 1000L
    /** One set plus the rest after it. */
    private val cycleMs = intervalMs + restMs
    val totalMs = countdownMs + intervalMs * sets + restMs * (sets - 1)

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

    /** Where the run is: phase, 0-based set, and ms into that set's work (or rest). */
    private data class Pos(val phase: Phase, val set: Int, val into: Long)

    private fun pos(t: Long): Pos {
        if (t >= totalMs) return Pos(Phase.DONE, sets - 1, 0)
        if (t < countdownMs) return Pos(Phase.COUNTDOWN, 0, t)
        val r = t - countdownMs
        val set = (r / cycleMs).toInt()
        val inCycle = r % cycleMs
        return if (inCycle < intervalMs) Pos(Phase.RUNNING, set, inCycle)
        else Pos(Phase.REST, set, inCycle - intervalMs)
    }

    fun phase(now: Long): Phase = pos(elapsed(now)).phase

    /** The countdown number showing (3, 2, 1), or 0 once it's over. */
    fun countdownNumber(now: Long): Int {
        val t = elapsed(now)
        return if (t >= countdownMs) 0 else countdownSecs - (t / 1000).toInt()
    }

    /** The set in progress (during a rest, the set just done), 1-based; [sets] once done. */
    fun currentSet(now: Long): Int = pos(elapsed(now)).set + 1

    /** Time left in the current set or rest (the whole interval during the countdown). */
    fun remainingInSet(now: Long): Long {
        val p = pos(elapsed(now))
        return when (p.phase) {
            Phase.COUNTDOWN -> intervalMs
            Phase.RUNNING -> intervalMs - p.into
            Phase.REST -> restMs - p.into
            Phase.DONE -> 0
        }
    }

    /**
     * Moves the timer on to [now] and returns what happened since the last
     * call: at most one countdown, set or rest event, so a late update (the
     * phone was busy) never fires a burst of beeps. [Event.Finished] always wins.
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
        // Later marks overwrite earlier ones, so the newest wins.
        var event: Event? = null
        fun passed(mark: Long) = mark in (before + 1)..t
        for (n in 0 until countdownSecs) {
            if (passed(n * 1000L)) event = Event.Count(countdownSecs - n)
        }
        if (passed(countdownMs)) event = Event.Go
        for (s in 1 until sets) {
            val setStart = countdownMs + (s - 1) * cycleMs
            if (passed(setStart + intervalMs)) event = Event.SetEnded(s)
            if (restMs > 0 && passed(setStart + cycleMs)) event = Event.RestEnded(s)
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

/**
 * The next interval or rest length, in seconds, for one tap of + ([up]) or −:
 * 5 s steps up to a minute, 15 s steps up to 5 minutes, then 30 s steps.
 * A value off the grid snaps onto it. Never below 0.
 */
fun stepTime(secs: Int, up: Boolean): Int {
    val step = if (up) {
        when { secs < 60 -> 5; secs < 300 -> 15; else -> 30 }
    } else {
        when { secs <= 60 -> 5; secs <= 300 -> 15; else -> 30 }
    }
    val next = if (up) (secs / step + 1) * step else ((secs + step - 1) / step - 1) * step
    return next.coerceAtLeast(0)
}
