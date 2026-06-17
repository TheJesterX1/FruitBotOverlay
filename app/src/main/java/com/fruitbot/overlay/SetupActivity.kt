package com.fruitbot.overlay

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class SetupActivity : AppCompatActivity() {

    private lateinit var badge1: TextView
    private lateinit var badge2: TextView
    private lateinit var badge3: TextView
    private lateinit var btnAccess: Button
    private lateinit var btnOverlay: Button
    private lateinit var btnCapture: Button
    private lateinit var btnLaunch: Button

    private var projMgr: MediaProjectionManager? = null
    private var captureGranted = false

    companion object { private const val REQ_CAPTURE = 3001 }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)

        badge1    = findViewById(R.id.badge1)
        badge2    = findViewById(R.id.badge2)
        badge3    = findViewById(R.id.badge3)
        btnAccess  = findViewById(R.id.btnAccess)
        btnOverlay = findViewById(R.id.btnOverlay)
        btnCapture = findViewById(R.id.btnCapture)
        btnLaunch  = findViewById(R.id.btnLaunch)

        projMgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        btnAccess.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Find 'Fruit Ninja Bot' and enable it", Toast.LENGTH_LONG).show()
        }

        btnOverlay.setOnClickListener {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName"))
            startActivity(intent)
        }

        btnCapture.setOnClickListener {
            if (!accessibilityOk()) {
                Toast.makeText(this, "Complete Step 1 first!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!overlayOk()) {
                Toast.makeText(this, "Complete Step 2 first!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            @Suppress("DEPRECATION")
            startActivityForResult(projMgr!!.createScreenCaptureIntent(), REQ_CAPTURE)
        }

        btnLaunch.setOnClickListener {
            // Start the service which creates overlay + capture
            // (capture data was already stored, re-request not needed)
            Toast.makeText(this, "Overlay launched! Look for the 🍉 bubble.", Toast.LENGTH_LONG).show()
            // Move app to background so overlay is visible
            moveTaskToBack(true)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUI()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CAPTURE && resultCode == Activity.RESULT_OK && data != null) {
            captureGranted = true
            // Launch the BotService with projection token
            startForegroundService(Intent(this, BotService::class.java).apply {
                putExtra(BotService.KEY_CODE, resultCode)
                putExtra(BotService.KEY_DATA, data)
            })
            refreshUI()
            Toast.makeText(this, "✅ All set! Press LAUNCH OVERLAY.", Toast.LENGTH_SHORT).show()
        } else if (requestCode == REQ_CAPTURE) {
            Toast.makeText(this, "Screen capture denied — try again.", Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshUI() {
        val s1 = accessibilityOk()
        val s2 = overlayOk()
        val s3 = captureGranted
        val ready = s1 && s2 && s3

        fun setBadge(tv: TextView, done: Boolean) {
            if (done) { tv.text = "✓ DONE"; tv.setTextColor(Color.parseColor("#00E676")) }
            else       { tv.text = "PENDING"; tv.setTextColor(Color.parseColor("#FF9800")) }
        }

        setBadge(badge1, s1)
        setBadge(badge2, s2)
        setBadge(badge3, s3)

        btnLaunch.isEnabled = ready
        btnLaunch.alpha = if (ready) 1f else 0.4f
    }

    private fun accessibilityOk(): Boolean {
        val svc = "${packageName}/${BotAccessibilityService::class.java.canonicalName}"
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return enabled.contains(svc)
    }

    private fun overlayOk() = Settings.canDrawOverlays(this)
}
