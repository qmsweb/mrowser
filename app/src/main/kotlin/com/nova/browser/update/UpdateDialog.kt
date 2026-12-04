package com.nova.browser.update

import android.app.Activity
import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.nova.browser.R
import com.nova.browser.download.ApkInstaller
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * "Update available": version, release notes, size, and a Download that puts the APK in public
 * `Downloads/`, where mrowser's Downloads page (or a file manager) installs it.
 *
 * Progress is polled rather than watched through `ACTION_DOWNLOAD_COMPLETE`, which on targetSdk
 * 34 would need `RECEIVER_EXPORTED` and lifecycle registration for one line of text. The poll is
 * scoped to the dialog; backing out leaves `DownloadManager` running with its own notification.
 */
object UpdateDialog {

    private const val NOTES_LIMIT = 2000
    private const val POLL_MS = 1000L

    /** Long enough for "opening the installer" to be read, short enough not to feel stuck. */
    private const val INSTALL_DELAY_MS = 700L

    fun show(
        activity: Activity,
        release: Release,
        ensureStoragePermission: ((granted: Boolean) -> Unit) -> Unit,
        onObtainium: () -> Unit,
        /** After the APK is enqueued, so the Downloads chip and page pick it up at once. */
        onEnqueued: () -> Unit = {}
    ) {
        val builder = AlertDialog.Builder(activity)
        // The dialog theme's context, so the notes read like any dialog message.
        val ctx = builder.context
        val body = TextView(ctx).apply {
            // Release notes are network-supplied text: plain into a TextView, never the WebView.
            text = activity.getString(
                R.string.update_body,
                release.notes.take(NOTES_LIMIT).trim(),
                ByteSize.format(release.apkSizeBytes)
            )
        }
        val pad = (16 * activity.resources.displayMetrics.density).toInt()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            // A ScrollView, not TextView.setMovementMethod(ScrollingMovementMethod()) — that
            // call makes the TextView itself focusable/clickable, which on a D-pad lets long
            // notes join the focus order ahead of the Download button.
            addView(ScrollView(ctx).apply { addView(body) })
        }

        val dialog = builder
            .setTitle(activity.getString(R.string.update_title, release.version))
            .setView(container)
            // Listener set in onShow instead of here, so tapping Download does not dismiss the
            // dialog — it turns into the progress line.
            .setPositiveButton(R.string.update_download, null)
            .setNeutralButton(R.string.update_obtainium) { _, _ -> onObtainium() }
            .setNegativeButton(R.string.close, null)
            .create()

        val handler = Handler(Looper.getMainLooper())
        // Verification reads and hashes the file: never on the UI thread, one at a time.
        val verifyIo: ExecutorService = Executors.newSingleThreadExecutor()
        var poll: Runnable? = null
        // ensureStoragePermission resolves asynchronously on API 23-28 (the system prompt), so
        // the dialog can be dismissed before its callback runs. Latch that so the callback does
        // not enqueue a download or start a poll chain nothing is left to cancel.
        var dismissed = false
        dialog.setOnDismissListener {
            dismissed = true
            poll?.let(handler::removeCallbacks)
            verifyIo.shutdownNow()
        }

        dialog.setOnShowListener {
            val download = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            // The notes ScrollView is focusable, so without this it takes first focus and D-pad
            // DOWN scrolls the notes instead of ever reaching the buttons — on a remote the
            // primary action became unreachable except by pressing RIGHT. Start on Download;
            // UP still reaches the notes for anyone who wants to read them.
            download.requestFocus()
            download.setOnClickListener {
                ensureStoragePermission { granted ->
                    if (dismissed) return@ensureStoragePermission
                    val id = if (granted) ApkDownloader.enqueue(activity, release) else null
                    if (id == null) {
                        body.text = activity.getString(R.string.update_manual, release.htmlUrl)
                        // No second ask: leaving Download enabled would let another tap re-enter
                        // ensureStoragePermission, and on API 23-28 a second system prompt carries
                        // a "never ask again" checkbox.
                        download.isEnabled = false
                        return@ensureStoragePermission
                    }
                    download.isEnabled = false
                    onEnqueued()
                    val tick = object : Runnable {
                        override fun run() {
                            when (val p = ApkDownloader.progress(activity, id)) {
                                is Progress.Running -> {
                                    val soFar = ByteSize.format(p.bytesSoFar)
                                    body.text = when {
                                        // bytesSoFar is still 0 on the first tick or two.
                                        soFar.isBlank() ->
                                            activity.getString(R.string.update_downloading_starting)
                                        // totalBytes is -1 until DownloadManager learns it.
                                        p.totalBytes <= 0 -> activity.getString(
                                            R.string.update_downloading_unknown, soFar
                                        )
                                        else -> activity.getString(
                                            R.string.update_downloading,
                                            soFar,
                                            ByteSize.format(p.totalBytes)
                                        )
                                    }
                                    handler.postDelayed(this, POLL_MS)
                                }
                                Progress.Done -> {
                                    // The download is only half the job: the file has to be the
                                    // one GitHub published and be signed by this app's key.
                                    body.text = activity.getString(R.string.update_verifying)
                                    verifyIo.execute {
                                        val verdict =
                                            UpdateVerifier.verify(activity, id, release.apkSha256)
                                        handler.post {
                                            if (dismissed) return@post
                                            if (verdict == UpdateVerifier.Verdict.Ok) {
                                                // A verified update installs itself: the system
                                                // installer opens over the app, so nobody has to
                                                // find the file on the Downloads page first. The
                                                // installer still asks the user to confirm.
                                                body.text = activity.getString(R.string.update_installing)
                                                handler.postDelayed({
                                                    if (dismissed) return@postDelayed
                                                    dialog.dismiss()
                                                    ApkInstaller.install(activity, id) { message ->
                                                        Toast.makeText(
                                                            activity, message, Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                }, INSTALL_DELAY_MS)
                                            } else {
                                                body.text = activity.getString(R.string.update_verify_failed)
                                            }
                                        }
                                    }
                                }
                                Progress.Failed -> {
                                    body.text = activity.getString(R.string.update_failed)
                                    download.isEnabled = true
                                }
                            }
                        }
                    }
                    poll = tick
                    handler.post(tick)
                }
            }
        }
        dialog.show()
    }
}
