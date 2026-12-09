package com.tariz.bikenav

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private lateinit var ip: EditText
    private lateinit var status: TextView
    private lateinit var mirror: Card
    private lateinit var turns: Card
    private lateinit var access: Card
    private lateinit var stop: Card
    private var mode = ""

    private val ink = Color.parseColor("#1B2140")
    private val grey = Color.parseColor("#8A90A6")
    private val blue1 = Color.parseColor("#3EC7F5")
    private val blue2 = Color.parseColor("#4B5CF0")

    private class Card(val view: LinearLayout, val icon: ImageView, val title: TextView, val sub: TextView)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun solid(c: Int, r: Int, stroke: Int = 0) = GradientDrawable().apply {
        setColor(c)
        cornerRadius = dp(r).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun gradient(c1: Int, c2: Int, r: Int) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply {
            cornerRadius = dp(r).toFloat()
        }

    private fun tv(s: String, sp: Float, colour: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = sp
        setTextColor(colour)
        typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        if (bold) paint.isFakeBoldText = true
    }

    private fun card(icon: Int, title: String, sub: String, action: () -> Unit): Card {
        val img = ImageView(this).apply { setImageResource(icon) }
        val t = tv(title, 15f, ink, true)
        val s = tv(sub, 11f, grey)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            elevation = dp(4).toFloat()
            isClickable = true
            addView(img, LinearLayout.LayoutParams(dp(44), dp(44)))
            addView(t, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(12) })
            addView(s, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(2) })
            setOnClickListener { v ->
                v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).withEndAction {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    action()
                }.start()
            }
        }
        return Card(box, img, t, s).also { paint(it, false) }
    }

    private fun paint(c: Card, active: Boolean) {
        c.view.background = if (active) gradient(blue1, blue2, 24) else solid(Color.WHITE, 24)
        if (Build.VERSION.SDK_INT >= 28) {
            c.view.outlineSpotShadowColor = if (active) blue2 else Color.parseColor("#8A90A6")
        }
        c.title.setTextColor(if (active) Color.WHITE else ink)
        c.sub.setTextColor(if (active) Color.parseColor("#CCFFFFFF") else grey)
        c.icon.setColorFilter(if (active) Color.WHITE else ink, PorterDuff.Mode.SRC_IN)
    }

    private fun row(a: Card, b: Card) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(a.view, LinearLayout.LayoutParams(0, dp(150), 1f).apply { setMargins(0, 0, dp(7), 0) })
        addView(b.view, LinearLayout.LayoutParams(0, dp(150), 1f).apply { setMargins(dp(7), 0, 0, 0) })
    }

    private fun blob(size: Int, c1: Int, c2: Int) = View(this).apply {
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2))
            .apply { shape = GradientDrawable.OVAL }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getPreferences(MODE_PRIVATE)

        window.setBackgroundDrawable(GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#EAEEFB"), Color.parseColor("#F8F9FE"))))
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        ip = EditText(this).apply {
            hint = "IP shown on the bike screen"
            setText(prefs.getString("ip", ""))
            setTextColor(ink)
            setHintTextColor(grey)
            textSize = 15f
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            keyListener = DigitsKeyListener.getInstance("0123456789.")
            background = null
            setPadding(dp(12), dp(14), dp(12), dp(14))
        }
        val wifi = ImageView(this).apply {
            setImageResource(R.drawable.ic_wifi)
            setColorFilter(blue2, PorterDuff.Mode.SRC_IN)
        }
        val ipBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = solid(Color.WHITE, 18)
            elevation = dp(2).toFloat()
            setPadding(dp(16), 0, dp(8), 0)
            addView(wifi, LinearLayout.LayoutParams(dp(22), dp(22)))
            addView(ip, LinearLayout.LayoutParams(0, -2, 1f))
        }

        mirror = card(R.drawable.ic_map, "Full map", "Screen mirror") { startMirror() }
        turns = card(R.drawable.ic_turn, "Turn-by-turn", "Arrows, screen off") { startTurns() }
        access = card(R.drawable.ic_wifi, "Access", "") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        stop = card(R.drawable.ic_stop, "Stop", "End casting") { stopAll() }

        status = tv("Ready to ride", 12f, grey).apply { gravity = Gravity.CENTER }
        val dot = View(this).apply { background = gradient(blue1, blue2, 3) }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(tv("Dashboard", 13f, grey), LinearLayout.LayoutParams(0, -2, 1f))
            addView(tv("MapNav", 13f, blue2, true))
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = solid(Color.argb(200, 255, 255, 255), 32, Color.WHITE)
            setPadding(dp(22), dp(22), dp(22), dp(18))
            addView(header)
            addView(tv("HELLO,", 28f, ink, true), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(22) })
            addView(tv("TARIZ", 28f, ink, true))
            addView(tv("Karizma XMR 210  ·  by Tariz", 12f, grey),
                LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
            addView(ipBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) })
            addView(row(mirror, turns), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
            addView(row(access, stop), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
            addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
            addView(dot, LinearLayout.LayoutParams(dp(110), dp(4)).apply {
                topMargin = dp(14); gravity = Gravity.CENTER_HORIZONTAL
            })
        }

        val maxW = minOf(resources.displayMetrics.widthPixels - dp(32), dp(560))
        val column = LinearLayout(this).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
            addView(panel, LinearLayout.LayoutParams(maxW, -2))
        }

        val root = FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(blob(0, Color.parseColor("#7FD8FF"), Color.parseColor("#4B5CF0")),
                FrameLayout.LayoutParams(dp(260), dp(260), Gravity.TOP or Gravity.END)
                    .apply { setMargins(0, dp(-90), dp(-80), 0) })
            addView(blob(0, Color.parseColor("#C9B8FF"), Color.parseColor("#8FD3FF")),
                FrameLayout.LayoutParams(dp(220), dp(220), Gravity.BOTTOM or Gravity.START)
                    .apply { setMargins(dp(-90), 0, 0, dp(-70)) })
            addView(ScrollView(context).apply { addView(column) })
        }
        setContentView(root)

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val ok = hasAccess()
        access.sub.text = if (ok) "Allowed" else "Tap to allow"
        paint(mirror, mode == "mirror")
        paint(turns, mode == "turns")
        paint(access, ok)
    }

    private fun hasAccess() = Settings.Secure
        .getString(contentResolver, "enabled_notification_listeners")
        ?.contains(packageName) == true

    private fun address(): String? {
        val a = ip.text.toString().trim()
        if (a.isEmpty()) {
            status.text = "Enter the IP shown on the bike screen"
            return null
        }
        getPreferences(MODE_PRIVATE).edit().putString("ip", a).apply()
        return a
    }

    private fun startMirror() {
        if (address() == null) return
        val mpm = getSystemService(MediaProjectionManager::class.java)
        startActivityForResult(mpm.createScreenCaptureIntent(), 1)
    }

    private fun startTurns() {
        val a = address() ?: return
        if (!hasAccess()) {
            status.text = "Allow notification access first"
            return
        }
        stopService(Intent(this, CastService::class.java))
        startForegroundService(Intent(this, NavService::class.java).putExtra("ip", a))
        mode = "turns"
        status.text = "Turn-by-turn on. Start navigation in Maps."
        refresh()
    }

    private fun stopAll() {
        stopService(Intent(this, CastService::class.java))
        stopService(Intent(this, NavService::class.java))
        mode = ""
        status.text = "Stopped"
        refresh()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != 1 || resultCode != RESULT_OK || data == null) return
        stopService(Intent(this, NavService::class.java))
        startForegroundService(Intent(this, CastService::class.java)
            .putExtra("code", resultCode)
            .putExtra("data", data)
            .putExtra("ip", ip.text.toString().trim()))
        mode = "mirror"
        status.text = "Full map on. Open Maps."
        refresh()
    }
}
