package com.framegen.mobile.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = intent.intentExtra(EXTRA_DATA)
                if (data != null && resultCode == Activity.RESULT_OK) startCapture(resultCode, data)
                else stopSelf(startId)
            }
            ACTION_STOP -> {
                stopCapture()
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        stopCaptureResources()
        createChannel()
        val notification = notification("Preparing screen capture")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)

            val sourceW = metrics.widthPixels.coerceAtLeast(2)
            val sourceH = metrics.heightPixels.coerceAtLeast(2)
            val scale = minOf(1280f / sourceW, 720f / sourceH, 1f)
            width = ((sourceW * scale).toInt().coerceAtLeast(2) / 2) * 2
            height = ((sourceH * scale).toInt().coerceAtLeast(2) / 2) * 2

            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val newProjection = manager.getMediaProjection(resultCode, data)
            projection = newProjection
            newProjection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    // The projection is already stopped by the system; clear it first
                    // so cleanup does not attempt to stop it again from this callback.
                    projection = null
                    stopCaptureResources()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }, handler)

            val newReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
            reader = newReader
            newReader.setOnImageAvailableListener({ imageReader ->
                val image = imageReader.acquireLatestImage() ?: return@setOnImageAvailableListener
                processImage(image)
            }, handler)

            running.set(true)
            startedAtMs = SystemClock.elapsedRealtime()
            frameCount = 0L
            lastTimestampNs = 0L
            engine.reset()

            virtualDisplay = newProjection.createVirtualDisplay(
                "FrameGenCapture",
                width,
                height,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                newReader.surface,
                null,
                handler
            ) ?: error("Android did not create the capture display")

            updateNotification("Capturing ${width}×${height}")
        } catch (t: Throwable) {
            stopCaptureResources()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun processImage(image: Image) {
        try {
            if (!running.get()) return
            val now = image.timestamp
            val deltaMs = if (lastTimestampNs > 0L) {
                (now - lastTimestampNs).coerceAtLeast(0L) / 1_000_000.0
            } else 0.0
            lastTimestampNs = now
            frameCount++
            engine.onCapturedFrame(image, now)
            val elapsed = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(1L)
            val avgFps = frameCount * 1000.0 / elapsed
            if (frameCount % 5L == 0L) {
                onStats?.invoke(
                    CaptureStats(
                        avgFps,
                        frameCount,
                        deltaMs,
                        width,
                        height,
                        "Screen capture active · interpolation not implemented"
                    )
                )
            }
        } finally {
            image.close()
        }
    }

    private fun stopCaptureResources() {
        running.set(false)
        val oldDisplay = virtualDisplay
        virtualDisplay = null
        try { oldDisplay?.release() } catch (_: Exception) {}

        val oldReader = reader
        reader = null
        try { oldReader?.setOnImageAvailableListener(null, null) } catch (_: Exception) {}
        try { oldReader?.close() } catch (_: Exception) {}

        val oldProjection = projection
        projection = null
        try { oldProjection?.stop() } catch (_: Exception) {}

        lastTimestampNs = 0L
        engine.reset()
    }

    private fun stopCapture() {
        stopCaptureResources()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FrameGen capture",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("FrameGen Mobile")
            .setContentText(message)
            .setOngoing(true)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, notification(message))
    }

    private fun Intent.intentExtra(key: String): Intent? {
        return if (Build.VERSION.SDK_INT >= 33) {
            getParcelableExtra(key, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(key) as? Intent
        }
    }

    override fun onDestroy() {
        stopCaptureResources()
        super.onDestroy()
    }

    data class CaptureStats(
        val fps: Double,
        val frames: Long,
        val lastFrameMs: Double,
        val width: Int,
        val height: Int,
        val note: String
    )
}
