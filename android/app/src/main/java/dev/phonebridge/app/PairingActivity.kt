package dev.phonebridge.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import dev.phonebridge.core.pairing.PairingInvite
import dev.phonebridge.ui.PairingController

/**
 * One-step Connect a bot screen: QR plus Copy invite. Short code and invite file live under
 * More options. If PhoneBridge is stopped, this screen starts it instead of closing.
 */
class PairingActivity : Activity() {

    private var controller: PairingController? = null
    private var current: PairingController.View? = null
    private var waitAttempts = 0

    private lateinit var qr: ImageView
    private lateinit var code: TextView
    private lateinit var countdown: TextView
    private lateinit var copyInvite: Button
    private lateinit var exportFile: Button
    private lateinit var morePanel: LinearLayout

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            render(controller?.tick())
            handler.postDelayed(this, 1_000L)
        }
    }
    private val waitForBridge = object : Runnable {
        override fun run() {
            if (bindController()) {
                beginOffer()
            } else if (waitAttempts++ < 25) {
                handler.postDelayed(this, 200L)
            } else {
                Toast.makeText(this@PairingActivity, R.string.pairing_not_running, Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pairing)

        qr = findViewById(R.id.pairing_qr)
        code = findViewById(R.id.pairing_code)
        countdown = findViewById(R.id.pairing_countdown)
        copyInvite = findViewById(R.id.pairing_copy_invite)
        exportFile = findViewById(R.id.pairing_export_file)
        morePanel = findViewById(R.id.pairing_more_panel)

        copyInvite.setOnClickListener { copyInvite() }
        exportFile.setOnClickListener { sharePairingFile() }
        findViewById<Button>(R.id.pairing_more).setOnClickListener {
            morePanel.visibility = if (morePanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        findViewById<Button>(R.id.pairing_regenerate).setOnClickListener {
            current = runCatching { controller?.regenerate() }.getOrNull()
            if (current == null) {
                Toast.makeText(this, R.string.pairing_not_running, Toast.LENGTH_LONG).show()
            } else {
                render(current)
            }
        }

        if (!BridgeHub.isRunning) {
            BridgeService.start(this)
            Toast.makeText(this, R.string.pairing_starting, Toast.LENGTH_SHORT).show()
        }
        handler.post(waitForBridge)
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(waitForBridge)
        super.onDestroy()
    }

    private fun bindController(): Boolean {
        val pairing = BridgeHub.controller()?.pairingController ?: return false
        controller = pairing
        return true
    }

    private fun beginOffer() {
        val pairing = controller ?: return
        current = pairing.current() ?: runCatching { pairing.generate() }.getOrNull()
        if (current == null) {
            Toast.makeText(this, R.string.pairing_not_running, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        render(current)
        handler.postDelayed(ticker, 1_000L)
    }

    private fun render(view: PairingController.View?) {
        if (view == null) return
        current = view
        code.text = view.offer.code

        if (view.expired) {
            qr.alpha = 0.15f
            countdown.setText(R.string.pairing_expired)
            copyInvite.isEnabled = false
            exportFile.isEnabled = false
        } else {
            qr.alpha = 1f
            qr.setImageBitmap(QrCodes.bitmap(view.qrPayload, 720))
            val minutes = view.secondsRemaining / 60
            val seconds = view.secondsRemaining % 60
            countdown.text = getString(R.string.pairing_countdown_format, minutes, seconds)
            copyInvite.isEnabled = true
            exportFile.isEnabled = true
        }
    }

    private fun copyInvite() {
        val view = current ?: return
        val invite = PairingInvite.message(view.link)
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("PhoneBridge invite", invite))
        Toast.makeText(this, R.string.pairing_invite_copied, Toast.LENGTH_LONG).show()
    }

    private fun sharePairingFile() {
        val view = current ?: return
        if (view.expired) return
        try {
            val directory = PairingFileProvider.directory(this)
            val file = java.io.File(directory, getString(R.string.pairing_export_name, view.offer.code))
            file.writeText(view.fileContents)
            val uri = PairingFileProvider.uriFor(file.name)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_SUBJECT, getString(R.string.pairing_share_title))
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("invite file", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, getString(R.string.pairing_export_file)))
        } catch (e: Exception) {
            Toast.makeText(this, e.message ?: "Could not prepare the file", Toast.LENGTH_LONG).show()
        }
    }
}
