package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.annotation.DrawableRes
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class CarSpriteSet(
    val movingUri: String,
    val idleUri: String,
    val stoppedUri: String,
    val inactiveUri: String = stoppedUri,
    val offlineUri: String = stoppedUri,
    val expiredUri: String = stoppedUri
)

private enum class SpriteColorTint {
    None,
    InactiveSteel,
    OfflineSlate,
    ExpiredPurple
}

object CarMapSpriteCache {
    @Volatile
    private var cached: CarSpriteSet? = null

    suspend fun getOrCreate(context: Context): CarSpriteSet = withContext(Dispatchers.Default) {
        cached?.let { return@withContext it }
        val inactiveGrayUri = encodeTransparentSprite(context, R.drawable.img_car_stopped, SpriteColorTint.InactiveSteel)
        val offlineSlateUri = encodeTransparentSprite(context, R.drawable.img_car_stopped, SpriteColorTint.OfflineSlate)
        val expiredPurpleUri = encodeTransparentSprite(context, R.drawable.img_car_stopped, SpriteColorTint.ExpiredPurple)
        val built = CarSpriteSet(
            movingUri = encodeTransparentSprite(context, R.drawable.img_car_moving),
            idleUri = encodeTransparentSprite(context, R.drawable.img_car_idle),
            stoppedUri = encodeTransparentSprite(context, R.drawable.img_car_stopped),
            inactiveUri = inactiveGrayUri,
            offlineUri = offlineSlateUri,
            expiredUri = expiredPurpleUri
        )
        cached = built
        built
    }

    fun trimMemory() {
        cached = null
    }

    private fun encodeTransparentSprite(
        context: Context,
        @DrawableRes resId: Int,
        tintMode: SpriteColorTint = SpriteColorTint.None
    ): String {
        val targetSize = 128
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, resId, bounds)
        var sampleSize = 1
        while ((bounds.outWidth / (sampleSize * 2)) >= targetSize &&
            (bounds.outHeight / (sampleSize * 2)) >= targetSize
        ) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeResource(context.resources, resId, options) ?: return ""
        val scaled = if (decoded.width == targetSize && decoded.height == targetSize) {
            decoded
        } else {
            Bitmap.createScaledBitmap(decoded, targetSize, targetSize, true).also {
                if (it !== decoded) decoded.recycle()
            }
        }

        val width = scaled.width
        val height = scaled.height
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        scaled.recycle()

        // Sample average backdrop color from the 4 corners
        val corners = listOf(
            pixels[0],
            pixels[width - 1],
            pixels[(height - 1) * width],
            pixels[height * width - 1]
        )
        val bgR = corners.sumOf { (it shr 16) and 0xFF } / 4
        val bgG = corners.sumOf { (it shr 8) and 0xFF } / 4
        val bgB = corners.sumOf { it and 0xFF } / 4

        val visited = BooleanArray(width * height)
        val isBg = BooleanArray(width * height)
        val queue = IntArray(width * height)
        var head = 0
        var tail = 0

        fun isBackdropCandidate(pixel: Int): Boolean {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val chroma = maxC - minC
            val dist = abs(r - bgR) + abs(g - bgG) + abs(b - bgB)
            return dist < 105 && chroma < 38 && maxC > 165
        }

        fun tryEnqueue(idx: Int) {
            if (!visited[idx] && isBackdropCandidate(pixels[idx])) {
                visited[idx] = true
                isBg[idx] = true
                queue[tail++] = idx
            }
        }

        // Seed flood fill from all four outer borders so interior highlights on the car body are untouched
        for (x in 0 until width) {
            tryEnqueue(x)
            tryEnqueue((height - 1) * width + x)
        }
        for (y in 0 until height) {
            tryEnqueue(y * width)
            tryEnqueue(y * width + (width - 1))
        }

        while (head < tail) {
            val idx = queue[head++]
            val x = idx % width
            val y = idx / width
            if (x > 0) tryEnqueue(idx - 1)
            if (x + 1 < width) tryEnqueue(idx + 1)
            if (y > 0) tryEnqueue(idx - width)
            if (y + 1 < height) tryEnqueue(idx + width)
        }

        // Apply transparency and 1px soft edge feathering
        val outPixels = pixels.copyOf()
        for (i in outPixels.indices) {
            if (isBg[i]) {
                outPixels[i] = 0x00000000
            } else {
                val x = i % width
                val y = i / width
                val touchesBg = (x > 0 && isBg[i - 1]) ||
                    (x + 1 < width && isBg[i + 1]) ||
                    (y > 0 && isBg[i - width]) ||
                    (y + 1 < height && isBg[i + width])
                if (touchesBg && isBackdropCandidate(outPixels[i])) {
                    outPixels[i] = (outPixels[i] and 0x00FFFFFF) or (0x70 shl 24)
                }
                outPixels[i] = when (tintMode) {
                    SpriteColorTint.None -> outPixels[i]
                    SpriteColorTint.InactiveSteel -> applySteelGrayFilter(outPixels[i])
                    SpriteColorTint.OfflineSlate -> applyOfflineSlateFilter(outPixels[i])
                    SpriteColorTint.ExpiredPurple -> applyExpiredPurpleFilter(outPixels[i])
                }
            }
        }

        val cleanBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        cleanBitmap.setPixels(outPixels, 0, width, 0, 0, width, height)
        val baos = ByteArrayOutputStream()
        cleanBitmap.compress(Bitmap.CompressFormat.PNG, 92, baos)
        cleanBitmap.recycle()

        val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        return "data:image/png;base64,$encoded"
    }

    internal fun applySteelGrayFilter(px: Int): Int {
        val a = (px ushr 24) and 0xFF
        val r = (px shr 16) and 0xFF
        val g = (px shr 8) and 0xFF
        val b = px and 0xFF
        val lum = 0.213f * r + 0.715f * g + 0.072f * b
        val sr = (lum * 0.92f + 8f).toInt().coerceIn(0, 255)
        val sg = (lum * 0.98f + 14f).toInt().coerceIn(0, 255)
        val sb = (lum * 1.06f + 22f).toInt().coerceIn(0, 255)
        return (a shl 24) or (sr shl 16) or (sg shl 8) or sb
    }

    internal fun applyOfflineSlateFilter(px: Int): Int {
        val a = (px ushr 24) and 0xFF
        val r = (px shr 16) and 0xFF
        val g = (px shr 8) and 0xFF
        val b = px and 0xFF
        val lum = 0.213f * r + 0.715f * g + 0.072f * b
        val sr = (lum * 0.96f + 12f).toInt().coerceIn(0, 255)
        val sg = (lum * 0.98f + 14f).toInt().coerceIn(0, 255)
        val sb = (lum * 1.01f + 17f).toInt().coerceIn(0, 255)
        return (a shl 24) or (sr shl 16) or (sg shl 8) or sb
    }

    internal fun applyExpiredPurpleFilter(px: Int): Int {
        val a = (px ushr 24) and 0xFF
        val r = (px shr 16) and 0xFF
        val g = (px shr 8) and 0xFF
        val b = px and 0xFF
        val lum = 0.213f * r + 0.715f * g + 0.072f * b
        val pr = (lum * 0.88f + 44f).toInt().coerceIn(0, 255)
        val pg = (lum * 0.56f + 18f).toInt().coerceIn(0, 255)
        val pb = (lum * 1.06f + 62f).toInt().coerceIn(0, 255)
        return (a shl 24) or (pr shl 16) or (pg shl 8) or pb
    }
}
