package com.gooseco.intervaltimer

/**
 * Fixed screens for screenshots, debug builds only: `am start ... --es demo
 * <scene>` (scenes listed as ANDROID_SCENES in .github/app.env). Each scene
 * is a setup plus, for the run screens, how far into the run it is frozen.
 */
object Demo {
    class Scene(
        val minutes: Int,
        val seconds: Int,
        val sets: Int,
        /** Active ms into the run, or null for the setup screen. */
        val elapsedMs: Long?,
        /** Show it paused (true) or as if running (false, frozen). */
        val paused: Boolean = false,
    )

    val scenes = mapOf(
        "setup" to Scene(0, 45, 8, null),
        "countdown" to Scene(0, 45, 8, 1_200),
        // 3 s countdown + 2 sets of 45 s + 18 s of set 3 -> 0:27 left in set 3.
        "running" to Scene(0, 45, 8, 3_000 + 2 * 45_000 + 18_000),
        "paused" to Scene(0, 45, 8, 3_000 + 4 * 45_000 + 10_000, paused = true),
        "done" to Scene(0, 45, 8, 3_000 + 8 * 45_000),
    )
}
