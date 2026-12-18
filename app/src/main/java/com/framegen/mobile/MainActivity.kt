package com.framegen.mobile

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.view.ViewGroup
import android.util.TypedValue
import com.framegen.mobile.capture.CaptureService

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var fps: TextView
    private lateinit var detail: TextView

    companion object { private const val REQUEST_CAPTURE = 1001 }

    @Deprecated("Use system screen-capture consent flow")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CAPTURE) {
            if (resultCode == RESULT_OK && data != null) {
                val service = Intent(this, CaptureService::class.java).apply {
                    action = CaptureService.ACTION_START
                    putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(CaptureService.EXTRA_DATA, data)
                }
                startForegroundService(service)
                status.text = "CAPTURE ACTIVE"
                detail.text = "Android screen capture is running. Switch to BGMI to test capture."
            } else {
                status.text = "CAPTURE NOT STARTED"
                detail.text = "Screen-capture permission was cancelled."
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        CaptureService.onStats = { stats ->
            runOnUiThread {
                fps.text = String.format("%.1f", stats.fps)
                detail.text = "Captured frames: ${stats.frames}\nLast frame: ${stats.lastFrameMs} ms\nCapture size: ${stats.width} × ${stats.height}\n${stats.note}"
            }
        }
    }

    private fun buildUi() {
        val bg = Color.rgb(10, 14, 22)
        val panel = Color.rgb(24, 32, 46)
        val white = Color.rgb(238, 243, 250)
        val muted = Color.rgb(153, 168, 190)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(30), dp(22), dp(22))
            setBackgroundColor(bg)
        }
        fun text(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
            TextView(this).apply {
                text = value
                setTextColor(color)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
                if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, dp(5), 0, dp(5))
            }
        root.addView(text("FRAMEGEN", 13f, muted, true))
        root.addView(text("Mobile", 30f, white, true))
        root.addView(text("POCO X6 Pro · 720p capture prototype", 13f, muted))
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            setBackgroundColor(panel)
        }
        card.addView(text("CAPTURE FPS", 12f, muted, true))
        fps = text("--", 48f, Color.rgb(112, 190, 255), true)
        card.addView(fps)
        status = text("READY", 13f, Color.rgb(117, 220, 164), true)
        card.addView(status)
        detail = text("Capture is inactive.\nStart capture and approve Android's system prompt.", 13f, muted)
        card.addView(detail)
        root.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(24) })
        val start = Button(this).apply {
            text = "START SCREEN CAPTURE"
            setOnClickListener { requestCapture() }
        }
        root.addView(start, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(22) })
        val stop = Button(this).apply {
            text = "STOP CAPTURE"
            setOnClickListener {
                startService(Intent(this@MainActivity, CaptureService::class.java).setAction(CaptureService.ACTION_STOP))
                status.text = "STOPPED"
                fps.text = "--"
            }
        }
        root.addView(stop, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(10) })
        root.addView(text("ENGINE STATUS", 12f, muted, true).apply { setPadding(0, dp(26), 0, dp(5)) })
        root.addView(text("Capture + frame timing: implemented\nOptical-flow interpolation: next milestone\n120Hz in-game presentation: not implemented\nNo root · No game-file modification", 13f, white))
        root.addView(text("Note: Android captures the displayed screen through a user-approved MediaProjection session. Capture FPS is not the same as BGMI's internal render FPS.", 11f, muted).apply { setPadding(0, dp(20), 0, 0) })
        setContentView(root)
    }

    private fun requestCapture() {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
