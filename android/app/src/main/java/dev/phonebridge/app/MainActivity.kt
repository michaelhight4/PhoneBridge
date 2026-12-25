package dev.phonebridge.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import dev.phonebridge.core.model.PermissionLevel
import dev.phonebridge.ui.displayLabel

/**
 * Home screen: one status banner, Connect a bot, Stop all bots, the connected bots, and Settings.
 * PhoneBridge starts itself so pairing is never blocked on a hidden Start button.
 */
class MainActivity : Activity() {

    private lateinit var statusBanner: TextView
    private lateinit var setupCard: View
    private lateinit var botList: LinearLayout
    private lateinit var botEmpty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusBanner = findViewById(R.id.status_banner)
        setupCard = findViewById(R.id.setup_card)
        botList = findViewById(R.id.bot_list)
        botEmpty = findViewById(R.id.bot_empty)

        findViewById<Button>(R.id.connect_bot).setOnClickListener {
            startBridgeIfNeeded()
            startActivity(Intent(this, PairingActivity::class.java))
        }
        findViewById<Button>(R.id.stop_all_bots).setOnClickListener { stopAllBots() }
        findViewById<Button>(R.id.open_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<Button>(R.id.finish_setup).setOnClickListener {
            startActivity(Intent(this, OnboardingActivity::class.java))
        }
        if (CrashReporter.takeUnseen(this)) startActivity(Intent(this, CrashActivity::class.java))
        startBridgeIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        startBridgeIfNeeded()
        refresh()
    }

    private fun startBridgeIfNeeded() {
        if (!BridgeHub.isRunning) BridgeService.start(this)
    }

    private fun stopAllBots() {
        BridgeHub.controller()?.kickEveryone()
        refresh()
    }

    private fun refresh() {
        val running = BridgeHub.isRunning
        val accessibility = AccessibilityBridge.isConnected
        val pending = BridgeHub.controller()?.approvalController?.views().orEmpty()
        val controllerName = BridgeHub.controller()?.bridgeState?.controllerName()
        when {
            pending.isNotEmpty() -> paintBanner(getString(R.string.status_waiting), 0xFFFFF3CD.toInt(), 0xFF6B4F00.toInt())
            !controllerName.isNullOrBlank() -> paintBanner(
                getString(R.string.status_controlling, controllerName),
                0xFFD6EAFF.toInt(),
                0xFF0B3D91.toInt(),
            )
            !accessibility -> paintBanner(getString(R.string.status_setup), 0xFFFFF3CD.toInt(), 0xFF6B4F00.toInt())
            running -> paintBanner(getString(R.string.status_ready), 0xFFD9F2E3.toInt(), 0xFF1B5E20.toInt())
            else -> paintBanner(getString(R.string.status_off), 0xFFEEEEEE.toInt(), 0xFF333333.toInt())
        }

        val setupMissing = !accessibility || !notificationsReady()
        setupCard.visibility = if (setupMissing) View.VISIBLE else View.GONE
        renderBots()
    }

    private fun paintBanner(text: String, background: Int, foreground: Int) {
        statusBanner.text = text
        statusBanner.setBackgroundColor(background)
        statusBanner.setTextColor(foreground)
    }

    private fun renderBots() {
        botList.removeAllViews()
        val rows = BridgeHub.botList(this).rows()
        botEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        for (row in rows) {
            val line = TextView(this).apply {
                val state = when {
                    row.inControl -> getString(R.string.bots_state_in_control)
                    row.connected -> getString(R.string.bots_state_connected)
                    !row.enabled -> getString(R.string.bots_state_switched_off)
                    else -> getString(R.string.bots_state_offline)
                }
                text = "${row.name}  ·  ${row.level.plain()}  ·  $state"
                textSize = 15f
                setPadding(0, 10, 0, 10)
            }
            val disconnect = Button(this).apply {
                text = getString(R.string.action_disconnect)
                setOnClickListener {
                    BridgeHub.botList(this@MainActivity).setEnabled(row.botId, false)
                    refresh()
                }
            }
            botList.addView(line)
            botList.addView(disconnect)
        }
    }

    private fun notificationsReady(): Boolean {
        val manager = getSystemService(android.app.NotificationManager::class.java)
        return manager?.areNotificationsEnabled() ?: true
    }

    private fun PermissionLevel.plain(): String = displayLabel()
}
