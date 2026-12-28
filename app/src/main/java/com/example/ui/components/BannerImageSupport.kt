package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_BANNER_LONG_EDGE_PX = 960
private const val TARGET_BANNER_BYTES = 115_000
private const val MAX_ALLOWED_IMAGE_DOWNLOAD_BYTES = 2 * 1024 * 1024
private const val MAX_PICKED_RAW_IMAGE_BYTES = 20 * 1024 * 1024

internal object BannerBitmapCache {
    val lru = LruCache<String, ImageBitmap>(12)
    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun trimMemory() {
        lru.evictAll()
    }
}

private fun openUriStreamOnce(context: Context, uri: Uri): InputStream? {
    val resolver = context.contentResolver
    val streamErr = runCatching { resolver.openInputStream(uri) }
    val primary = streamErr.getOrNull()
    if (primary != null) return primary

    val afdStream = runCatching {
        resolver.openAssetFileDescriptor(uri, "r")?.createInputStream()
    }.getOrNull()
    if (afdStream != null) return afdStream

    val pfdStream = runCatching {
        resolver.openFileDescriptor(uri, "r")?.let { pfd ->
            ParcelFileDescriptor.AutoCloseInputStream(pfd)
        }
    }.getOrNull()
    if (pfdStream != null) return pfdStream

    streamErr.exceptionOrNull()?.let { throw it }
    return null
}

internal fun copyUriToTempFile(context: Context, uri: Uri): File {
    val tempFile = File.createTempFile("banner_pick_", ".img", context.cacheDir)
    var copied = false
    try {
        val input = openUriStreamOnce(context, uri)
            ?: error("Unable to open selected image")
        input.use { stream ->
            tempFile.outputStream().use { out ->
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_PICKED_RAW_IMAGE_BYTES) {
                        error("Selected image file exceeds 20 MB limit")
                    }
                    out.write(buf, 0, read)
                }
            }
        }
        copied = true
        return tempFile
    } finally {
        if (!copied) {
            runCatching { tempFile.delete() }
        }
    }
}

internal fun applyExifOrientationIfNeeded(filePath: String, bitmap: Bitmap): Bitmap {
    val orientation = runCatching {
        ExifInterface(filePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        else -> return bitmap
    }
    return runCatching {
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        rotated
    }.getOrDefault(bitmap)
}

suspend fun decodePickedImageBitmap(
    context: Context,
    uri: Uri,
    maxLongEdgePx: Int = 1024
): Result<Bitmap> = withContext(Dispatchers.IO) {
    runCatching {
        val tempFile = copyUriToTempFile(context, uri)
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, boundsOpts)
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            require(rawW > 0 && rawH > 0) { "Selected file is not a readable image" }

            var sampleSize = 1
            while (max(rawW / sampleSize, rawH / sampleSize) > maxLongEdgePx * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts)
                ?: error("Unable to decode selected image")
            var oriented = applyExifOrientationIfNeeded(tempFile.absolutePath, decoded)
            val longest = max(oriented.width, oriented.height)
            if (longest > maxLongEdgePx) {
                val scale = maxLongEdgePx.toFloat() / longest.toFloat()
                val targetW = (oriented.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (oriented.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
                if (scaled !== oriented) {
                    oriented.recycle()
                    oriented = scaled
                }
            }
            if (oriented.config != Bitmap.Config.ARGB_8888) {
                val argb = oriented.copy(Bitmap.Config.ARGB_8888, false)
                if (argb != null && argb !== oriented) {
                    oriented.recycle()
                    argb
                } else {
                    oriented
                }
            } else {
                oriented
            }
        } finally {
            runCatching { tempFile.delete() }
        }
    }
}

suspend fun encodePickedBannerToDataUri(
    context: Context,
    uri: Uri
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        val tempFile = copyUriToTempFile(context, uri)
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, boundsOpts)

            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            require(rawW > 0 && rawH > 0) { "Selected file is not a readable image" }

            var sampleSize = 1
            while (max(rawW / sampleSize, rawH / sampleSize) > MAX_BANNER_LONG_EDGE_PX * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decodedBitmap = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts)
                ?: error("Unable to decode selected image")

            var workingBitmap = applyExifOrientationIfNeeded(tempFile.absolutePath, decodedBitmap)
            try {
                val longest = max(workingBitmap.width, workingBitmap.height)
                if (longest > MAX_BANNER_LONG_EDGE_PX) {
                    val scale = MAX_BANNER_LONG_EDGE_PX.toFloat() / longest.toFloat()
                    val targetW = (workingBitmap.width * scale).roundToInt().coerceAtLeast(1)
                    val targetH = (workingBitmap.height * scale).roundToInt().coerceAtLeast(1)
                    val scaled = Bitmap.createScaledBitmap(workingBitmap, targetW, targetH, true)
                    if (scaled !== workingBitmap) {
                        workingBitmap.recycle()
                        workingBitmap = scaled
                    }
                }

                var compressed = compressWithinBudget(workingBitmap, TARGET_BANNER_BYTES)
                if (compressed.size > TARGET_BANNER_BYTES && max(workingBitmap.width, workingBitmap.height) > 680) {
                    val scale = 680f / max(workingBitmap.width, workingBitmap.height).toFloat()
                    val targetW = (workingBitmap.width * scale).roundToInt().coerceAtLeast(1)
                    val targetH = (workingBitmap.height * scale).roundToInt().coerceAtLeast(1)
                    val smaller = Bitmap.createScaledBitmap(workingBitmap, targetW, targetH, true)
                    if (smaller !== workingBitmap) {
                        workingBitmap.recycle()
                        workingBitmap = smaller
                    }
                    compressed = compressWithinBudget(workingBitmap, TARGET_BANNER_BYTES)
                }

                require(compressed.isNotEmpty() && compressed.size <= 130_000) {
                    "Image is too large even after compression"
                }

                val b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
                val dataUri = "data:image/jpeg;base64,$b64"
                require(dataUri.length <= 180_000) { "Compressed image exceeds cloud limit" }
                dataUri
            } finally {
                runCatching {
                    if (!workingBitmap.isRecycled) workingBitmap.recycle()
                }
            }
        } finally {
            runCatching { tempFile.delete() }
        }
    }
}

private fun compressWithinBudget(bitmap: Bitmap, budgetBytes: Int): ByteArray {
    val qualities = intArrayOf(82, 72, 60, 48, 36)
    var best = ByteArray(0)
    for (q in qualities) {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, q, baos)
        val candidate = baos.toByteArray()
        best = candidate
        if (candidate.size <= budgetBytes) {
            return candidate
        }
    }
    return best
}

@Composable
fun rememberCustomBannerImageBitmap(source: String): ImageBitmap? {
    val clean = source.trim()
    if (clean.isEmpty()) return null
    val cached = remember(clean) { BannerBitmapCache.lru.get(clean) }
    if (cached != null) return cached

    val state by produceState<ImageBitmap?>(initialValue = BannerBitmapCache.lru.get(clean), key1 = clean) {
        val decoded = withContext(Dispatchers.IO) {
            decodeBannerSource(clean)
        }
        if (decoded != null) {
            BannerBitmapCache.lru.put(clean, decoded)
        }
        value = decoded
    }
    return state
}

private fun decodeBoundedBitmap(bytes: ByteArray, maxLongEdgePx: Int = MAX_BANNER_LONG_EDGE_PX): ImageBitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val rawW = bounds.outWidth
    val rawH = bounds.outHeight
    if (rawW <= 0 || rawH <= 0) return null
    var sampleSize = 1
    while (max(rawW / sampleSize, rawH / sampleSize) > maxLongEdgePx * 2) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
}

private fun decodeBannerSource(source: String): ImageBitmap? {
    return runCatching {
        when {
            source.startsWith("data:image/", ignoreCase = true) -> {
                val base64Marker = "base64,"
                val idx = source.indexOf(base64Marker, ignoreCase = true)
                if (idx < 0) return@runCatching null
                val payload = source.substring(idx + base64Marker.length)
                val bytes = Base64.decode(payload, Base64.DEFAULT)
                decodeBoundedBitmap(bytes)
            }
            source.startsWith("https://", ignoreCase = true) -> {
                val req = Request.Builder().url(source).get().build()
                BannerBitmapCache.httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body ?: return@use null
                    val bytes = body.byteStream().use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_ALLOWED_IMAGE_DOWNLOAD_BYTES) {
                                return@use null
                            }
                            out.write(buf, 0, read)
                        }
                        out.toByteArray()
                    } ?: return@use null
                    decodeBoundedBitmap(bytes)
                }
            }
            else -> null
        }
    }.getOrNull()
}
