package com.fruitbot.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

class BotService : Service() {

    companion object {
        const val KEY_CODE = "code"
        const val KEY_DATA  = "data"
        private const val CHANNEL = "FruitBotChannel"
        private const val TAG = "BotService"

        @Volatile var latestBitmap: Bitmap? = null
        @Volatile var isCapturing = false
    }

    private var projection: MediaProjection? = null
    private var imageReader: ImageReader? = null
    private var virtualDisplay: android.hardware.display.VirtualDisplay? = null
    private val handler = Handler(Looper.getMainLooper())

    // Overlay views
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var bubbleFrame: FrameLayout? = null
    private var tvIcon: TextView? = null
    private var tvLabel: TextView? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(99, buildNotification())

        val code = intent?.getIntExtra(KEY_CODE, -1) ?: -1
        val data = intent?.getParcelableExtra<Intent>(KEY_DATA)

        if (code == -1 || data == null) { stopSelf(); return START_NOT_STICKY }

        handler.postDelayed({
            setupCapture(code, data)
            setupOverlay()
        }, 300)

        return START_STICKY
    }

    // ─── Screen Capture ────────────────────────────────────────────────────────

    private fun setupCapture(code: Int, data: Intent) {
        try {
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val m = DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getMetrics(m)
            val W = m.widthPixels; val H = m.heightPixels; val DPI = m.densityDpi

            val pm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = pm.getMediaProjection(code, data)

            imageReader = ImageReader.newInstance(W, H, PixelFormat.RGBA_8888, 2).also { reader ->
                reader.setOnImageAvailableListener({ r ->
                    val img = try { r.acquireLatestImage() } catch (e: Exception) { null } ?: return@setOnImageAvailableListener
                    try {
                        val plane = img.planes[0]
                        val buf = plane.buffer
                        val ps = plane.pixelStride; val rs = plane.rowStride
                        val pad = rs - ps * W
                        val raw = Bitmap.createBitmap(W + pad / ps, H, Bitmap.Config.ARGB_8888)
                        raw.copyPixelsFromBuffer(buf)
                        val out = if (pad == 0) raw else { val c = Bitmap.createBitmap(raw, 0, 0, W, H); raw.recycle(); c }
                        val old = latestBitmap; latestBitmap = out; old?.recycle()
                        isCapturing = true
                    } catch (e: Exception) { Log.e(TAG, "Frame: ${e.message}") }
                    finally { img.close() }
                }, handler)
            }

            projection!!.createVirtualDisplay("FruitBot", W, H, DPI,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader!!.surface, null, handler)

            Log.d(TAG, "Capture ready ${W}x${H}")
        } catch (e: Exception) { Log.e(TAG, "Capture failed: ${e.message}"); stopSelf() }
    }

    // ─── Floating Overlay ──────────────────────────────────────────────────────

    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun setupOverlay() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val inflater = LayoutInflater.from(this)
        overlayView = inflater.inflate(R.layout.overlay_bubble, null)

        bubbleFrame = overlayView!!.findViewById(R.id.bubbleFrame)
        tvIcon      = overlayView!!.findViewById(R.id.tvIcon)
        tvLabel     = overlayView!!.findViewById(R.id.tvLabel)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 50; y = 300
        }

        // Drag + tap logic
        var startX = 0f; var startY = 0f
        var initWinX = 0; var initWinY = 0
        var moved = false

        overlayView!!.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX; startY = event.rawY
                    initWinX = params.x; initWinY = params.y
                    moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - startX).toInt()
                    val dy = (event.rawY - startY).toInt()
                    if (Math.abs(dx) > 8 || Math.abs(dy) > 8) moved = true
                    if (moved) {
                        params.x = initWinX + dx
                        params.y = initWinY + dy
                        windowManager?.updateViewLayout(overlayView, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleBot()
                    true
                }
                else -> false
            }
        }

        windowManager!!.addView(overlayView, params)
    }

    private fun toggleBot() {
        if (BotEngine.isRunning) {
            BotEngine.stop()
            handler.post {
                bubbleFrame?.setBackgroundResource(R.drawable.bubble_idle)
                tvIcon?.text = "▶"
                tvLabel?.text = "TAP TO START"
            }
        } else {
            BotEngine.start()
            handler.post {
                bubbleFrame?.setBackgroundResource(R.drawable.bubble_running)
                tvIcon?.text = "⏹"
                tvLabel?.text = "RUNNING"
            }
        }
    }

    // ─── Lifecycle ─────────────────────────────────────────────────────────────

    override fun onDestroy() {
        super.onDestroy()
        BotEngine.stop()
        overlayView?.let { windowManager?.removeView(it) }
        isCapturing = false
        virtualDisplay?.release()
        imageReader?.close()
        projection?.stop(); projection = null
        latestBitmap?.recycle(); latestBitmap = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification() = Notification.Builder(this, CHANNEL)
        .setContentTitle("Fruit Bot")
        .setContentText("Overlay active — tap the bubble to start/stop")
        .setSmallIcon(android.R.drawable.ic_menu_camera)
        .build()

    private fun createChannel() {
        val ch = NotificationChannel(CHANNEL, "Fruit Bot", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }
}
