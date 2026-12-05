package com.nova.browser.remote

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import com.nova.browser.R

/**
 * The TV-side pairing dialog: a QR the phone scans and a live line that confirms a link arrived.
 * The server belongs to [RemoteLinkHost] and is already running, so the dialog only paints the
 * address the host reports — reopening it later shows the same live page, even after a link has
 * been played.
 */
object RemoteLinkDialog {

    fun show(activity: Activity): Dialog {
        val dialog = Dialog(activity, R.style.Theme_Mrowser)
        val view = LayoutInflater.from(activity).inflate(R.layout.remote_dialog, null)
        dialog.setContentView(view)
        val qrFrame = view.findViewById<View>(R.id.remoteQrFrame)
        val qr = view.findViewById<ImageView>(R.id.remoteQr)
        val scanHint = view.findViewById<View>(R.id.remoteScanHint)
        val addressValue = view.findViewById<TextView>(R.id.remoteAddressValue)
        val status = view.findViewById<TextView>(R.id.remoteStatus)
        val close = view.findViewById<Button>(R.id.remoteCloseButton)

        val metrics = activity.resources.displayMetrics
        val margin = (40 * metrics.density).toInt()
        val width = (metrics.widthPixels - margin * 2).coerceIn(1, metrics.widthPixels)
        val qrPx = metrics.widthPixels.coerceIn(320, 600)

        close.setOnClickListener { dialog.dismiss() }
        dialog.setOnShowListener { close.requestFocus() }

        // The address is re-read here, not captured at launch: after a Wi-Fi change the QR shows
        // the address the phone can actually reach now.
        val address = RemoteLinkHost.address()
        if (address == null) {
            showNoNetwork(activity, qrFrame, scanHint, addressValue, status)
        } else {
            addressValue.text = address
            qr.setImageBitmap(QrCode.bitmap(address, qrPx))
        }

        // Only this line is tied to the dialog; the link itself is handled by the Activity through
        // RemoteLinkHost whether or not the dialog is open.
        RemoteLinkHost.onArrival { url ->
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed || !dialog.isShowing) return@runOnUiThread
                status.visibility = View.VISIBLE
                status.text = activity.getString(R.string.remote_received) + "\n" + url
            }
        }
        dialog.setOnDismissListener { RemoteLinkHost.onArrival(null) }

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.65f)
            setGravity(Gravity.CENTER)
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
        return dialog
    }

    private fun showNoNetwork(
        activity: Activity,
        qrFrame: View,
        scanHint: View,
        addressValue: TextView,
        status: View
    ) {
        qrFrame.visibility = View.GONE
        scanHint.visibility = View.GONE
        status.visibility = View.GONE
        addressValue.text = activity.getString(R.string.remote_no_network)
    }
}
