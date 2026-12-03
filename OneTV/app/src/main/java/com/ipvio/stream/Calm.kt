package com.ipvio.stream

import android.os.SystemClock
import kotlinx.coroutines.delay

/**
 * T-096: time of the last remote key, and waiting for a calm moment ([CalmLogic]). [onKey] is called by
 * `MainActivity.dispatchKeyEvent` for every key press. Background work asks [isCalm] or waits with [await], so it does
 * not take the CPU while the viewer moves through the menus.
 */
object Calm {
    @Volatile private var lastKeyMs = 0L

    fun onKey() { lastKeyMs = SystemClock.uptimeMillis() }

    fun isCalm(quietMs: Long): Boolean = CalmLogic.isCalm(SystemClock.uptimeMillis(), lastKeyMs, quietMs)

    /** Waits until no key was pressed for [quietMs], at most [maxMs]. Returns at once when it is calm already. */
    suspend fun await(quietMs: Long = CalmLogic.START_QUIET_MS, maxMs: Long = CalmLogic.START_WAIT_MAX_MS) {
        var waited = 0L
        while (CalmLogic.keepWaiting(SystemClock.uptimeMillis(), lastKeyMs, quietMs, waited, maxMs)) {
            delay(STEP_MS)
            waited += STEP_MS
        }
    }

    private const val STEP_MS = 250L
}
