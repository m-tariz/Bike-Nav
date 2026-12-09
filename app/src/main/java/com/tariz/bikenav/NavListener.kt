package com.tariz.bikenav

import android.app.Notification
import android.graphics.*
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import java.io.ByteArrayOutputStream

// Turns the Google Maps navigation notification into a 240x320 picture
class NavListener : NotificationListenerService() {
    companion object {
        @Volatile var frame: ByteArray? = null
    }
    private var navKey: String? = null

    override fun onListenerConnected() {
        activeNotifications?.forEach { onNotificationPosted(it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.google.android.apps.maps" || !sbn.isOngoing) return
        val n = sbn.notification
        if (n.category != Notification.CATEGORY_NAVIGATION && n.getLargeIcon() == null) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE) ?: return
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT) ?: ""
        val eta = n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT) ?: ""
        navKey = sbn.key

        val bmp = Bitmap.createBitmap(240, 320, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.BLACK)
        n.getLargeIcon()?.loadDrawable(this)?.mutate()?.apply {
            setTint(Color.WHITE)
            setBounds(60, 10, 180, 130)
            draw(c)
        }
        draw(c, title, 140, 34f, Color.WHITE, 2)
        draw(c, text, 224, 22f, Color.CYAN, 2)
        draw(c, eta, 288, 18f, Color.LTGRAY, 1)
        frame = jpeg(bmp)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.key != navKey) return
        val bmp = Bitmap.createBitmap(240, 320, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.BLACK)
        draw(c, "Navigation ended", 140, 22f, Color.WHITE, 2)
        frame = jpeg(bmp)
    }

    private fun draw(c: Canvas, s: CharSequence, y: Int, size: Float, colour: Int, lines: Int) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            color = colour
            isFakeBoldText = true
        }
        val layout = StaticLayout.Builder.obtain(s, 0, s.length, paint, 232)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(lines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        c.save()
        c.translate(4f, y.toFloat())
        layout.draw(c)
        c.restore()
    }

    private fun jpeg(bmp: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        bmp.recycle()
        return out.toByteArray()
    }
}
