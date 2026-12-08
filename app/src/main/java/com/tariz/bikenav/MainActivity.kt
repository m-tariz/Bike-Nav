package com.tariz.bikenav

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout

class MainActivity : Activity() {
    private lateinit var ip: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getPreferences(MODE_PRIVATE)
        ip = EditText(this).apply {
            hint = "IP shown on the bike screen"
            setText(prefs.getString("ip", ""))
        }
        val start = Button(this).apply {
            text = "Start"
            setOnClickListener {
                prefs.edit().putString("ip", ip.text.toString().trim()).apply()
                val mpm = getSystemService(MediaProjectionManager::class.java)
                startActivityForResult(mpm.createScreenCaptureIntent(), 1)
            }
        }
        val stop = Button(this).apply {
            text = "Stop"
            setOnClickListener { stopService(Intent(this@MainActivity, CastService::class.java)) }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setPadding(48, 48, 48, 48)
            addView(ip); addView(start); addView(stop)
        })
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != 1 || resultCode != RESULT_OK || data == null) return
        startForegroundService(Intent(this, CastService::class.java)
            .putExtra("code", resultCode)
            .putExtra("data", data)
            .putExtra("ip", ip.text.toString().trim()))
    }
}
