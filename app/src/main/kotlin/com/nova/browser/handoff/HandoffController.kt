package com.nova.browser.handoff

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import com.nova.browser.R
import com.nova.browser.player.PlayerActivity
import com.nova.browser.stream.PlaybackRequest
import com.nova.browser.stream.StreamSniffer

/** Turns a chip activation, a manually picked source, or a Play on a downloaded video into a
 *  launched PlayerActivity. */
class HandoffController(
    private val activity: Activity,
    private val sniffer: StreamSniffer
) {
    fun play() {
        val request = sniffer.bestRequest()
        if (request == null) {
            Toast.makeText(activity, R.string.no_stream_detected, Toast.LENGTH_SHORT).show()
            return
        }
        play(request, sniffer.alternatives(request.url))
    }

    /** A source the user picked by hand: exactly the chip's handoff, with the page's alternatives. */
    fun playSelected(request: PlaybackRequest) = play(request, sniffer.alternatives(request.url))

    fun play(request: PlaybackRequest) = play(request, emptyList())

    private fun play(request: PlaybackRequest, alternatives: List<PlaybackRequest>) {
        val intent = Intent(activity, PlayerActivity::class.java)
            .putExtra(PlayerActivity.EXTRA_REQUEST, request.toJson())
        if (alternatives.isNotEmpty()) {
            intent.putExtra(
                PlayerActivity.EXTRA_ALTERNATIVES,
                alternatives.map { it.toJson() }.toTypedArray()
            )
        }
        // For the "continue in page" result: the player finishes with the extra that tells the
        // browser to keep the page and let its own player carry on.
        activity.startActivityForResult(intent, REQ_PLAYER)
    }

    companion object {
        const val REQ_PLAYER = 103
    }
}
