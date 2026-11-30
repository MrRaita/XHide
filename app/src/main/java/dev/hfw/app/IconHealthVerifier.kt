package dev.hfw.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Process
import android.util.DisplayMetrics
import dev.hfw.R
import dev.hfw.data.IconVerifyStatus
import kotlin.math.abs

/**
 * Manager-side visual checks:
 *  - Stage 2 end-to-end probe check (does a fresh [android.content.res.Resources] resolve `hfw_probe` to red?).
 *  - Per-app lazy icon check (does a fresh [android.content.res.Resources] for [pkg] match the expected 32x32 summary?).
 */
object IconHealthVerifier {
    fun checkProbeResource(ctx: Context): Boolean = runCatching {
        val pm = ctx.packageManager
        val ai = pm.getApplicationInfo(ctx.packageName, 0)
        val res = pm.getResourcesForApplication(ai)
        val d = res.getDrawable(R.drawable.hfw_probe, null) ?: return@runCatching false
        val bmp = drawableToBitmap(d, 8) ?: return@runCatching false
        val px = bmp.getPixel(4, 4)
        bmp.recycle()
        Color.red(px) > 200 && Color.green(px) < 50 && Color.blue(px) < 50
    }.getOrDefault(false)

    fun appLastUpdateTime(ctx: Context, pkg: String): Long =
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0).lastUpdateTime }.getOrDefault(0L)

    fun verifyAppIcon(ctx: Context, pkg: String, userId: Int, expectedPng: ByteArray?): IconVerifyStatus {
        val ownUser = Process.myUid() / 100_000
        if (userId != ownUser) return IconVerifyStatus.SKIPPED
        if (expectedPng == null || expectedPng.isEmpty()) return IconVerifyStatus.SKIPPED
        return runCatching {
            val pm = ctx.packageManager
            val ai = pm.getApplicationInfo(pkg, 0)
            if (ai.icon == 0) return@runCatching IconVerifyStatus.SKIPPED
            val res = pm.getResourcesForApplication(ai)
            val drawable = runCatching {
                res.getDrawableForDensity(ai.icon, DisplayMetrics.DENSITY_DEFAULT, null)
            }.getOrNull() ?: res.getDrawable(ai.icon, null) ?: return@runCatching IconVerifyStatus.SKIPPED

            val actual = drawableToBitmap(drawable, 32) ?: return@runCatching IconVerifyStatus.SKIPPED
            val decoded = BitmapFactory.decodeByteArray(expectedPng, 0, expectedPng.size)
                ?: run { actual.recycle(); return@runCatching IconVerifyStatus.SKIPPED }
            val expected = if (decoded.width == 32 && decoded.height == 32) decoded else {
                Bitmap.createScaledBitmap(decoded, 32, 32, true).also { decoded.recycle() }
            }
            val match = perceptualMatch(actual, expected)
            actual.recycle()
            expected.recycle()
            if (match) IconVerifyStatus.VERIFIED else IconVerifyStatus.MISMATCH
        }.getOrDefault(IconVerifyStatus.SKIPPED)
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap? {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bmp
    }

    /** Compares 4x4 block average RGB on 32x32 bitmaps with generous tolerance for adaptive masks and scaling. */
    private fun perceptualMatch(a: Bitmap, b: Bitmap): Boolean {
        var totalDiff = 0.0
        var blocks = 0
        for (by in 0 until 4) {
            for (bx in 0 until 4) {
                val (ar, ag, ab) = blockAvgRgb(a, bx * 8, by * 8)
                val (br, bg, bb) = blockAvgRgb(b, bx * 8, by * 8)
                totalDiff += (abs(ar - br) + abs(ag - bg) + abs(ab - bb)) / 3.0
                blocks++
            }
        }
        return (totalDiff / blocks) <= 55.0
    }

    private fun blockAvgRgb(bmp: Bitmap, x0: Int, y0: Int): Triple<Double, Double, Double> {
        var r = 0.0
        var g = 0.0
        var b = 0.0
        var n = 0
        for (y in y0 until y0 + 8) {
            for (x in x0 until x0 + 8) {
                val px = bmp.getPixel(x, y)
                val alpha = Color.alpha(px) / 255.0
                if (alpha > 0.05) {
                    r += Color.red(px) * alpha
                    g += Color.green(px) * alpha
                    b += Color.blue(px) * alpha
                    n++
                }
            }
        }
        return if (n == 0) Triple(0.0, 0.0, 0.0) else Triple(r / n, g / n, b / n)
    }
}
