package com.tariz.bikenav

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.*
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread

class CastService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    @Volatile private var running = false
    private var worker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) { stopSelf(); return START_NOT_STICKY }
        if (running) return START_NOT_STICKY

        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("cast", "Casting", NotificationManager.IMPORTANCE_LOW))
        val note = Notification.Builder(this, "cast")
            .setContentTitle("BikeNav is casting")
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, note)
        }

        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>("data")!!
        val p = getSystemService(MediaProjectionManager::class.java)
            .getMediaProjection(intent.getIntExtra("code", 0), data)!!
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, Handler(Looper.getMainLooper()))
        projection = p

        val m = resources.displayMetrics
        val w = m.widthPixels / 2
        val h = m.heightPixels / 2
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        reader = r
        display = p.createVirtualDisplay("bikenav", w, h, m.densityDpi / 2,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null)

        running = true
        val ip = intent.getStringExtra("ip").orEmpty()
        worker = thread { stream(ip, r) }
        return START_NOT_STICKY
    }

    private fun stream(ip: String, r: ImageReader) {
        var last: ByteArray? = null
        while (running) {
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, 5000), 3000)
                    s.tcpNoDelay = true
                    s.sendBufferSize = 16 * 1024
                    val out = DataOutputStream(s.getOutputStream())
                    var send = true
                    var idle = 0
                    while (running) {
                        val fresh = grab(r)
                        if (fresh != null) { last = fresh; send = true }
                        // resend every 2s so the ESP32 does not time out on a still map
                        if (++idle >= 16) send = true
                        val f = last
                        if (send && f != null) {
                            out.writeInt(f.size)
                            out.write(f)
                            out.flush()
                            send = false
                            idle = 0
                        }
                        Thread.sleep(125)
                    }
                }
            } catch (e: InterruptedException) {
                return
            } catch (e: Exception) {
                try { Thread.sleep(1000) } catch (i: InterruptedException) { return }
            }
        }
    }

    // Latest screen frame, fitted into a 240x320 JPEG
    private fun grab(r: ImageReader): ByteArray? {
        val image = r.acquireLatestImage() ?: return null
        val full = image.use {
            val plane = it.planes[0]
            val bmp = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, it.height,
                Bitmap.Config.ARGB_8888)
            bmp.copyPixelsFromBuffer(plane.buffer)
            bmp
        }
        val w = r.width
        val h = r.height
        // fit the whole screen inside 240x320, black bars fill the rest
        val scale = minOf(240f / w, 320f / h)
        val dw = (w * scale).toInt()
        val dh = (h * scale).toInt()
        val dst = Rect((240 - dw) / 2, (320 - dh) / 2, (240 + dw) / 2, (320 + dh) / 2)
        val small = Bitmap.createBitmap(240, 320, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(small)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(full, Rect(0, 0, w, h), dst, Paint(Paint.FILTER_BITMAP_FLAG))
        var quality = 70
        val bytes = ByteArrayOutputStream()
        do {
            bytes.reset()
            small.compress(Bitmap.CompressFormat.JPEG, quality, bytes)
            quality -= 15
        } while (bytes.size() > 40000 && quality > 10)
        full.recycle()
        small.recycle()
        return bytes.toByteArray()
    }

    override fun onDestroy() {
        running = false
        worker?.interrupt()
        worker?.join(500)
        display?.release()
        projection?.stop()
        reader?.close()
        super.onDestroy()
    }
}
