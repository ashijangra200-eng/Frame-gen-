package com.framegen.mobile.capture

import android.app.*
import android.app.Activity
import android.content.pm.ServiceInfo
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.util.DisplayMetrics
import android.view.WindowManager
import com.framegen.mobile.engine.InterpolationEngine
import java.util.concurrent.atomic.AtomicBoolean

class CaptureService : Service() {
    companion object {
        const val ACTION_START = "com.framegen.mobile.START_CAPTURE"
        const val ACTION_STOP = "com.framegen.mobile.STOP_CAPTURE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "result_data"
        private const val CHANNEL_ID = "framegen_capture"
        private const val NOTIFICATION_ID = 42
        @Volatile var onStats: ((CaptureStats) -> Unit)? = null
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private val running = AtomicBoolean(false)
    private var lastTimestampNs = 0L
    private var frameCount = 0L
    private var startedAtMs = 0L
    private val handler = Handler(Looper.getMainLooper())
    private var width = 1280
    private var height = 720
    private val engine = InterpolationEngine()

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = intent.intentExtra(EXTRA_DATA)
                if (data != null && resultCode == Activity.RESULT_OK) startCapture(resultCode, data)
            }
            ACTION_STOP -> stopCapture()
        }
        return START_NOT_STICKY
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        if (running.get()) stopCapture()
        createChannel()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification("Preparing 720p capture"), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification("Preparing 720p capture"))
        }
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        val sourceW = metrics.widthPixels
        val sourceH = metrics.heightPixels
        val scale = minOf(1280f / sourceW, 720f / sourceH, 1f)
        width = (sourceW * scale).toInt().coerceAtLeast(2) / 2 * 2
        height = (sourceH * scale).toInt().coerceAtLeast(2) / 2 * 2

        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, data)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopCapture() }
        }, handler)
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        reader?.setOnImageAvailableListener({ imageReader ->
            val image = imageReader.acquireLatestImage() ?: return@setOnImageAvailableListener
            processImage(image)
        }, handler)
        virtualDisplay = projection?.createVirtualDisplay(
            "FrameGenCapture", width, height, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader?.surface, null, handler
        )
        running.set(true)
        startedAtMs = SystemClock.elapsedRealtime()
        frameCount = 0
        updateNotification("Capturing ${width}×${height}")
    }

    private fun processImage(image: Image) {
        try {
            val now = image.timestamp
            val deltaMs = if (lastTimestampNs > 0) (now - lastTimestampNs) / 1_000_000.0 else 0.0
            lastTimestampNs = now
            frameCount++
            engine.onCapturedFrame(image, now)
            val elapsed = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(1)
            val avgFps = frameCount * 1000.0 / elapsed
            if (frameCount % 5L == 0L) {
                onStats?.invoke(CaptureStats(avgFps, frameCount, deltaMs, width, height, "Capture pipeline active · interpolation engine scaffold"))
            }
        } finally {
            image.close()
        }
    }

    private fun stopCapture() {
        running.set(false)
        try { virtualDisplay?.release() } catch (_: Exception) {}
        virtualDisplay = null
        try { reader?.close() } catch (_: Exception) {}
        reader = null
        try { projection?.stop() } catch (_: Exception) {}
        projection = null
        lastTimestampNs = 0L
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "FrameGen capture", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setContentTitle("FrameGen Mobile").setContentText(message).setOngoing(true).setSmallIcon(android.R.drawable.ic_menu_view).build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(message))
    }

    private fun Intent.intentExtra(key: String): Intent? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(key, Intent::class.java)
        else {
            @Suppress("DEPRECATION")
            getParcelableExtra(key) as? Intent
        }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }
}

data class CaptureStats(
    val fps: Double,
    val frames: Long,
    val lastFrameMs: Double,
    val width: Int,
    val height: Int,
    val note: String
)
