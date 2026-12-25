package dev.phonebridge.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button

/** Secondary screen for setup, bots, activity, advanced connection and diagnostics. */
class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<Button>(R.id.settings_setup).setOnClickListener {
            startActivity(Intent(this, OnboardingActivity::class.java))
        }
        findViewById<Button>(R.id.settings_bots).setOnClickListener {
            startActivity(Intent(this, BotListActivity::class.java))
        }
        findViewById<Button>(R.id.settings_log).setOnClickListener {
            startActivity(Intent(this, ActivityLogActivity::class.java))
        }
        findViewById<Button>(R.id.settings_connection).setOnClickListener {
            startActivity(Intent(this, RelayActivity::class.java))
        }
        findViewById<Button>(R.id.settings_shizuku).setOnClickListener {
            startActivity(Intent(this, ShizukuPermissionActivity::class.java))
        }
        findViewById<Button>(R.id.settings_diagnostics).setOnClickListener {
            startActivity(Intent(this, DiagnosticsActivity::class.java))
        }
        findViewById<Button>(R.id.settings_crash).setOnClickListener {
            startActivity(Intent(this, CrashActivity::class.java))
        }
        findViewById<Button>(R.id.settings_stop_phonebridge).setOnClickListener {
            BridgeService.stop(this)
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        findViewById<Button>(R.id.settings_crash).visibility =
            if (CrashReporter.lastCrash(this) != null) View.VISIBLE else View.GONE
    }
}
