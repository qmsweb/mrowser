package com.nova.browser

import android.app.Application
import android.os.Process
import android.util.Log
import com.nova.browser.crash.CrashReport
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Writes every fatal exception to `filesDir/last-crash.txt` before the process dies, so a crash
 * on the TV leaves something to read in NOVA itself instead of only a relaunch at home.
 *
 * The previous handler is still called: the crash is recorded, never swallowed, so Android can
 * restart the app the way it always did.
 */
class NovaApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { writeCrash(thread, error) }
                .onFailure { failure -> Log.e(TAG, "could not write ${CrashReport.FILE_NAME}", failure) }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                Process.killProcess(Process.myPid())
            }
        }
    }

    private fun writeCrash(thread: Thread, error: Throwable) {
        // UTC, so the file reads the same whatever timezone the box is set to.
        val timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val report = CrashReport.format(timestamp, thread.name, error)
        File(filesDir, CrashReport.FILE_NAME).writeText(report)
    }

    private companion object {
        const val TAG = "NovaApp"
    }
}
