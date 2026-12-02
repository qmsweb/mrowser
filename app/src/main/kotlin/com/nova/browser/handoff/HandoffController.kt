package com.nova.browser.handoff

import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.nova.browser.R
import com.nova.browser.player.PlayerActivity
import com.nova.browser.stream.PlaybackRequest
import com.nova.browser.stream.StreamSniffer

/** Turns a chip activation, or a Play on a downloaded video, into a launched PlayerActivity. */
class HandoffController(
    private val context: Context,
    private val sniffer: StreamSniffer
) {
    fun play() {
        val request = sniffer.bestRequest()
        if (request == null) {
            Toast.makeText(context, R.string.no_stream_detected, Toast.LENGTH_SHORT).show()
            return
        }
        play(request, sniffer.alternatives(request.url))
    }

    fun play(request: PlaybackRequest) = play(request, emptyList())

    private fun play(request: PlaybackRequest, alternatives: List<PlaybackRequest>) {
        val intent = Intent(context, PlayerActivity::class.java)
            .putExtra(PlayerActivity.EXTRA_REQUEST, request.toJson())
        if (alternatives.isNotEmpty()) {
            intent.putExtra(
                PlayerActivity.EXTRA_ALTERNATIVES,
                alternatives.map { it.toJson() }.toTypedArray()
            )
        }
        context.startActivity(intent)
    }
}
