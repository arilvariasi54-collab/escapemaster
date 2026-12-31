package com.escapemaster.autoclicker

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var coordinates: CoordinateManager

    private val render: () -> Unit = {
        val active = AutoClickAccessibilityService.instance != null
        text(R.id.serviceStatus).setText(if (active) R.string.service_on else R.string.service_off)
        text(R.id.serviceStatus).setTextColor(getColor(if (active) R.color.success else R.color.danger))
        text(R.id.ocrStatus).text = AppState.ocrStatus
        text(R.id.smallestNumber).text = AppState.smallest
        text(R.id.timer).text = AppState.secondsLeft.toString()
        text(R.id.processStatus).text = AppState.message
        val point = coordinates.point()
        text(R.id.locationStatus).text =
            if (point == null) getString(R.string.location_missing)
            else getString(R.string.location_saved, point.x, point.y)
        text(R.id.locationStatus).setTextColor(getColor(if (point == null) R.color.danger else R.color.success))
        findViewById<Button>(R.id.markButton).setText(
            if (point == null) R.string.mark_location else R.string.change_location
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        coordinates = CoordinateManager(this)

        findViewById<Button>(R.id.enableButton).setOnClickListener { explainAccessibility() }
        findViewById<Button>(R.id.startButton).setOnClickListener {
            withService { if (it.startProcess()) moveTaskToBack(true) }
        }
        findViewById<Button>(R.id.stopButton).setOnClickListener { withService { it.stopProcess() } }
        findViewById<Button>(R.id.panelButton).setOnClickListener {
            withService { it.showPanel(); moveTaskToBack(true) }
        }
        findViewById<Button>(R.id.markButton).setOnClickListener {
            withService { it.toggleMarking(); moveTaskToBack(true) }
        }
    }

    override fun onResume() {
        super.onResume()
        AppState.activityVisible = true
        AppState.observe(render)
    }

    override fun onPause() {
        AppState.activityVisible = false
        AppState.remove(render)
        super.onPause()
    }

    private fun withService(action: (AutoClickAccessibilityService) -> Unit) {
        val service = AutoClickAccessibilityService.instance
        if (service == null) {
            Toast.makeText(this, R.string.service_off, Toast.LENGTH_SHORT).show()
            explainAccessibility()
        } else {
            action(service)
        }
    }

    /** Penjelasan sebelum pengguna mengaktifkan sendiri layanannya di Pengaturan. */
    private fun explainAccessibility() {
        AlertDialog.Builder(this)
            .setTitle(R.string.disclosure_title)
            .setMessage(R.string.disclosure_message)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun text(id: Int): TextView = findViewById(id)
}
