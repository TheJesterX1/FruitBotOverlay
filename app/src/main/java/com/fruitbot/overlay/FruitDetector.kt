package com.fruitbot.overlay

import android.graphics.Bitmap
import android.graphics.Color

object FruitDetector {

    private const val STEP = 10
    private const val MIN_HITS = 5
    private const val MERGE_DIST = 90f
    private const val MERGE_DIST_SQ = MERGE_DIST * MERGE_DIST

    data class Target(val x: Float, val y: Float)

    fun detect(bmp: Bitmap): List<Target> {
        val W = bmp.width
        val H = bmp.height
        val yStart = (H * 0.12).toInt()
        val yEnd   = (H * 0.92).toInt()

        val hsv = FloatArray(3)
        val hitsX = ArrayList<Float>(512)
        val hitsY = ArrayList<Float>(512)

        for (y in yStart until yEnd step STEP) {
            for (x in 0 until W step STEP) {
                val px = bmp.getPixel(x, y)
                Color.colorToHSV(px, hsv)
                if (isFruit(px, hsv)) {
                    hitsX.add(x.toFloat())
                    hitsY.add(y.toFloat())
                }
            }
        }

        if (hitsX.isEmpty()) return emptyList()
        return cluster(hitsX, hitsY)
    }

    private fun isFruit(px: Int, hsv: FloatArray): Boolean {
        val sat = hsv[1]; val value = hsv[2]; val hue = hsv[0]
        if (sat < 0.35f || value < 0.28f || value > 0.97f) return false
        val r = Color.red(px); val g = Color.green(px); val b = Color.blue(px)
        val lum = (r * 299 + g * 587 + b * 114) / 1000
        if (lum < 35 || lum > 235) return false
        return hue <= 22f || hue >= 320f
            || hue in 22f..165f
            || hue in 260f..320f
    }

    private fun cluster(xs: ArrayList<Float>, ys: ArrayList<Float>): List<Target> {
        val n = xs.size
        val assigned = BooleanArray(n)
        val result = mutableListOf<Target>()

        for (i in 0 until n) {
            if (assigned[i]) continue
            assigned[i] = true
            val cxList = mutableListOf(xs[i])
            val cyList = mutableListOf(ys[i])

            for (j in i + 1 until n) {
                if (assigned[j]) continue
                val dx = xs[i] - xs[j]; val dy = ys[i] - ys[j]
                if (dx * dx + dy * dy <= MERGE_DIST_SQ) {
                    cxList.add(xs[j]); cyList.add(ys[j]); assigned[j] = true
                }
            }

            if (cxList.size >= MIN_HITS) {
                result.add(Target(cxList.average().toFloat(), cyList.average().toFloat()))
            }
        }
        return result
    }
}
