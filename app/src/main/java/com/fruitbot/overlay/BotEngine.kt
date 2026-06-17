package com.fruitbot.overlay

import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

object BotEngine {

    private const val TAG = "BotEngine"
    private const val SCAN_MS  = 100L
    private const val SWIPE_LEN = 220f
    private const val SWIPE_MS  = 55L

    private val FRUIT_NINJA_PKGS = setOf(
        "com.halfbrick.fruitninja",
        "com.halfbrick.fruitninjafree",
        "com.halfbrick.fruitninja2",
        "com.halfbrick.fruitninja_google"
    )

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var job: Job? = null

    @Volatile var isRunning = false
        private set

    fun start() {
        if (job?.isActive == true) return
        isRunning = true
        Log.d(TAG, "Bot started")
        job = scope.launch {
            while (isActive && isRunning) {
                try { tick() }
                catch (e: CancellationException) { break }
                catch (e: Exception) { Log.w(TAG, "tick: ${e.message}") }
                delay(SCAN_MS)
            }
        }
    }

    fun stop() {
        isRunning = false
        job?.cancel()
        job = null
        Log.d(TAG, "Bot stopped")
    }

    private fun tick() {
        // Only slice when Fruit Ninja is in the foreground
        if (BotAccessibilityService.foregroundPackage !in FRUIT_NINJA_PKGS) return

        val bmp = BotService.latestBitmap ?: return
        val frame = try { bmp.copy(bmp.config ?: Bitmap.Config.ARGB_8888, false) }
                    catch (e: Exception) { return }
        try {
            for (t in FruitDetector.detect(frame)) sliceAt(t.x, t.y)
        } finally {
            frame.recycle()
        }
    }

    private fun sliceAt(cx: Float, cy: Float) {
        val angles = floatArrayOf(45f, 135f, 60f, 120f, 30f, 150f)
        val deg = angles[Random.nextInt(angles.size)] + Random.nextFloat() * 20f - 10f
        val rad = Math.toRadians(deg.toDouble()).toFloat()
        val half = SWIPE_LEN / 2f
        BotAccessibilityService.swipe(
            cx - half * cos(rad), cy - half * sin(rad),
            cx + half * cos(rad), cy + half * sin(rad),
            SWIPE_MS
        )
    }
}
