package com.gooseco.intervaltimer

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.gooseco.intervaltimer.IntervalTimer.Event
import com.gooseco.intervaltimer.IntervalTimer.Phase
import com.gooseco.intervaltimer.databinding.ActivityMainBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Two screens in one activity: setup (interval and sets) and the run
 * (3-2-1, the sets, done). The rules live in [IntervalTimer]; this class
 * only draws and ticks it every [TICK_MS].
 *
 * The screen stays on during a run. If the app leaves the screen (power
 * button, home, a call) the run pauses rather than carrying on silently, and
 * waits for Resume.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var feedback: Feedback
    private val handler = Handler(Looper.getMainLooper())
    private var timer: IntervalTimer? = null
    private var stopDialogShowing = false

    /** A debug demo scene is showing: the run is frozen but drawn as if running. */
    private var frozen = false

    private val prefs by lazy { getSharedPreferences("interval_timer", MODE_PRIVATE) }

    private var minutes = 0
    private var seconds = 30
    private var sets = 10
    /** Rest between sets in seconds, 0 = off. */
    private var restSecs = 0

    private val tick = object : Runnable {
        override fun run() {
            step()
            val t = timer
            if (t != null && !t.isDone && !t.isPaused) handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        // Made now so the beeps are loaded well before the first 3.
        feedback = Feedback(this)

        minutes = prefs.getInt("minutes", 0).coerceIn(0, MAX_MINUTES)
        seconds = prefs.getInt("seconds", 30).coerceIn(0, 59)
        sets = prefs.getInt("sets", 10).coerceIn(1, MAX_SETS)
        restSecs = prefs.getInt("rest", 0).coerceIn(0, MAX_REST_SECS)
        if (minutes == 0 && seconds == 0) seconds = 30

        stepper(binding.minPlus) { changeMinutes(+1) }
        stepper(binding.minMinus) { changeMinutes(-1) }
        stepper(binding.secPlus) { changeSeconds(+SECONDS_STEP) }
        stepper(binding.secMinus) { changeSeconds(-SECONDS_STEP) }
        stepper(binding.setsPlus) { changeSets(+1) }
        stepper(binding.setsMinus) { changeSets(-1) }
        stepper(binding.restPlus) { changeRest(+SECONDS_STEP) }
        stepper(binding.restMinus) { changeRest(-SECONDS_STEP) }

        binding.start.setOnClickListener { startRun() }
        binding.pause.setOnClickListener { onPauseButton() }
        binding.stop.setOnClickListener { onStopButton() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (timer == null) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                } else {
                    onStopButton()
                }
            }
        })

        savedInstanceState?.let { restore(it) }
        if (BuildConfig.DEBUG && savedInstanceState == null) {
            intent.getStringExtra("demo")?.let { Demo.scenes[it] }?.let { openDemo(it) }
        }
        renderSetup()
        render()
    }

    // ----- setup -----

    private fun changeMinutes(by: Int) {
        minutes = (minutes + by).coerceIn(0, MAX_MINUTES)
        if (minutes == 0 && seconds == 0) seconds = SECONDS_STEP
        saveSetup()
    }

    private fun changeSeconds(by: Int) {
        var total = minutes * 60 + seconds + by
        total = total.coerceIn(SECONDS_STEP, MAX_MINUTES * 60 + 59)
        minutes = total / 60
        seconds = total % 60
        saveSetup()
    }

    private fun changeSets(by: Int) {
        sets = (sets + by).coerceIn(1, MAX_SETS)
        saveSetup()
    }

    private fun changeRest(by: Int) {
        restSecs = (restSecs + by).coerceIn(0, MAX_REST_SECS)
        saveSetup()
    }

    private fun saveSetup() {
        prefs.edit().putInt("minutes", minutes).putInt("seconds", seconds).putInt("sets", sets)
            .putInt("rest", restSecs).apply()
        renderSetup()
    }

    private fun renderSetup() {
        binding.minutes.text = "%02d".format(minutes)
        binding.seconds.text = "%02d".format(seconds)
        binding.sets.text = sets.toString()
        binding.rest.text = if (restSecs == 0) getString(R.string.rest_off) else clock(restSecs * 1000L)
        val totalSecs = (minutes * 60 + seconds).toLong() * sets + restSecs.toLong() * (sets - 1)
        binding.total.text = getString(R.string.total, clock(totalSecs * 1000))
        binding.minMinus.isEnabled = minutes > 0
        binding.minPlus.isEnabled = minutes < MAX_MINUTES
        binding.secMinus.isEnabled = minutes * 60 + seconds > SECONDS_STEP
        binding.setsMinus.isEnabled = sets > 1
        binding.setsPlus.isEnabled = sets < MAX_SETS
        binding.restMinus.isEnabled = restSecs > 0
        binding.restPlus.isEnabled = restSecs < MAX_REST_SECS
    }

    /** A +/- button: tap for one step, hold to keep stepping. */
    @SuppressLint("ClickableViewAccessibility")
    private fun stepper(button: MaterialButton, action: () -> Unit) {
        val repeat = object : Runnable {
            override fun run() {
                if (!button.isEnabled) return
                action()
                handler.postDelayed(this, 90)
            }
        }
        button.setOnClickListener { action() }
        button.setOnLongClickListener {
            handler.post(repeat)
            true
        }
        button.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) {
                handler.removeCallbacks(repeat)
            }
            false
        }
    }

    // ----- the run -----

    private fun startRun() {
        frozen = false
        val t = IntervalTimer((minutes * 60 + seconds) * 1000L, sets, restSecs * 1000L)
        t.start(now())
        timer = t
        handler.removeCallbacks(tick)
        handler.post(tick)
        render()
    }

    private fun onPauseButton() {
        frozen = false
        val t = timer ?: return
        when {
            t.isDone -> startRun() // "Go again"
            t.isPaused -> {
                t.resume(now())
                handler.removeCallbacks(tick)
                handler.post(tick)
            }
            else -> {
                t.pause(now())
                handler.removeCallbacks(tick)
            }
        }
        render()
    }

    private fun onStopButton() {
        val t = timer ?: return
        if (t.isDone) {
            endRun()
            return
        }
        if (stopDialogShowing) return
        val wasRunning = !t.isPaused
        if (wasRunning) {
            t.pause(now())
            handler.removeCallbacks(tick)
            render()
        }
        stopDialogShowing = true
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.stop_title)
            .setPositiveButton(R.string.stop_yes) { _, _ -> endRun() }
            .setNegativeButton(R.string.stop_no) { _, _ ->
                if (wasRunning) onPauseButton()
            }
            .setOnDismissListener { stopDialogShowing = false }
            .show()
    }

    private fun endRun() {
        handler.removeCallbacks(tick)
        timer = null
        render()
    }

    private fun step() {
        val t = timer ?: return
        when (t.update(now())) {
            is Event.Count -> feedback.countdown()
            Event.Go -> feedback.go()
            is Event.SetEnded -> feedback.setEnded()
            is Event.RestEnded -> feedback.go()
            Event.Finished -> feedback.finished()
            null -> {}
        }
        render()
    }

    private fun render() {
        val t = timer
        binding.setup.visibility = if (t == null) View.VISIBLE else View.GONE
        binding.running.visibility = if (t == null) View.GONE else View.VISIBLE
        keepScreenOn(t != null && !t.isDone)
        if (t == null) return

        val now = now()
        val phase = if (t.isDone) Phase.DONE else t.phase(now)
        val colour = when (phase) {
            Phase.COUNTDOWN -> R.color.ready
            Phase.RUNNING -> R.color.go
            Phase.REST -> R.color.rest
            Phase.DONE -> R.color.done
        }
        binding.bigTime.setTextColor(ContextCompat.getColor(this, colour))
        when (phase) {
            Phase.COUNTDOWN -> {
                binding.status.setText(R.string.get_ready)
                binding.bigTime.text = t.countdownNumber(now).toString()
            }
            Phase.RUNNING -> {
                binding.status.text = getString(R.string.set_of, t.currentSet(now), t.sets)
                binding.bigTime.text = clock(t.remainingInSet(now))
            }
            Phase.REST -> {
                binding.status.text = getString(R.string.resting, t.currentSet(now) + 1, t.sets)
                binding.bigTime.text = clock(t.remainingInSet(now))
            }
            Phase.DONE -> {
                binding.status.text = if (t.restMs > 0) {
                    getString(R.string.done_summary_rest, t.sets, clock(t.intervalMs), clock(t.restMs))
                } else {
                    getString(R.string.done_summary, t.sets, clock(t.intervalMs))
                }
                binding.bigTime.setText(R.string.done)
            }
        }
        val paused = t.isPaused && !frozen
        binding.paused.visibility = if (paused) View.VISIBLE else View.INVISIBLE
        binding.pause.setText(
            when {
                t.isDone -> R.string.again
                paused -> R.string.resume
                else -> R.string.pause
            }
        )
        binding.stop.setText(if (t.isDone) R.string.back_to_setup else R.string.stop)
    }

    private fun keepScreenOn(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun openDemo(scene: Demo.Scene) {
        minutes = scene.minutes
        seconds = scene.seconds
        sets = scene.sets
        restSecs = scene.restSecs
        val at = scene.elapsedMs ?: return
        val t = IntervalTimer((minutes * 60 + seconds) * 1000L, sets, restSecs * 1000L)
        t.restore(IntervalTimer.Snapshot(at, running = false, lastMs = at, done = at >= t.totalMs), now())
        timer = t
        frozen = !scene.paused
    }

    // ----- lifecycle -----

    override fun onStop() {
        super.onStop()
        // Off screen: pause instead of running on without beeps you can trust.
        val t = timer
        if (t != null && !t.isDone && !t.isPaused) {
            t.pause(now())
            handler.removeCallbacks(tick)
            render()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val t = timer ?: return
        val s = t.snapshot(now())
        outState.putLong("interval", t.intervalMs)
        outState.putInt("sets", t.sets)
        outState.putLong("restMs", t.restMs)
        outState.putLong("elapsed", s.elapsedMs)
        outState.putBoolean("running", s.running)
        outState.putLong("last", s.lastMs)
        outState.putBoolean("done", s.done)
    }

    private fun restore(state: Bundle) {
        val interval = state.getLong("interval", 0)
        val savedSets = state.getInt("sets", 0)
        if (interval < 1000 || savedSets < 1) return
        val t = IntervalTimer(interval, savedSets, state.getLong("restMs", 0).coerceAtLeast(0))
        val snap = IntervalTimer.Snapshot(
            elapsedMs = state.getLong("elapsed"),
            running = false, // always come back paused
            lastMs = state.getLong("last", -1),
            done = state.getBoolean("done"),
        )
        t.restore(snap, now())
        timer = t
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        feedback.release()
        super.onDestroy()
    }

    private fun now() = SystemClock.elapsedRealtime()

    companion object {
        private const val TICK_MS = 50L
        private const val SECONDS_STEP = 5
        private const val MAX_MINUTES = 59
        private const val MAX_SETS = 99
        private const val MAX_REST_SECS = 10 * 60
    }
}
