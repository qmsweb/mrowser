package com.ipvio.stream

import android.os.Process
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.CoroutineContext

/**
 * T-093: dispatcher for work the viewer does not wait for (silent playlist refresh at start, TV guide, genre detection,
 * search index, movie source index, archive list). Same threads as [Dispatchers.IO], but while one piece of such work runs
 * its thread has a lower priority ([BgWorkLogic.NICE]), so the main thread (keys, scrolling, screen changes) and the
 * player get the CPU first. Before, these jobs ran at the same priority as the screens and could make them stutter.
 *
 * The priority is set and restored around every dispatched block on the same thread, so a coroutine that suspends and
 * continues on another thread never leaves a thread at the low priority. A nice value below 10 keeps the thread out of
 * Android's background CPU group, so the work still finishes quickly when the device is idle.
 */
object BgWork {
    val io: CoroutineDispatcher = LowPriorityDispatcher(Dispatchers.IO)

    /**
     * T-093: for the app's long-lived background scopes (guide, archive, genre detection, downloads, Trakt, Stalker). An
     * error that escapes such a job (also running out of memory while parsing a very large file) is written to
     * Settings > Diagnostics instead of ending the whole app. Before, any uncaught error there closed the app.
     */
    val guard = CoroutineExceptionHandler { _, e ->
        runCatching { Diag.report("Background job stopped: " + e.javaClass.simpleName) }
    }
}

private class LowPriorityDispatcher(private val base: CoroutineDispatcher) : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        base.dispatch(context, Runnable {
            // Any failure of the priority calls only skips the lowering; the work itself always runs
            val old = try { Process.getThreadPriority(Process.myTid()) } catch (e: Throwable) { Int.MIN_VALUE }
            val lowered = old != Int.MIN_VALUE && old < BgWorkLogic.NICE &&
                try { Process.setThreadPriority(BgWorkLogic.NICE); true } catch (e: Throwable) { false }
            try {
                block.run()
            } finally {
                if (lowered) try { Process.setThreadPriority(old) } catch (e: Throwable) { }
            }
        })
    }

    override fun toString(): String = "BgWork.io"
}
