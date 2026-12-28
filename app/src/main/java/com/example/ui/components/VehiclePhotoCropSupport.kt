package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.theme.AppIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val CROP_WORK_SIZE_PX = 224
private const val FINAL_ICON_SIZE_PX = 160
private const val MAX_CUSTOM_ICON_DATA_URI_LENGTH = 150_000

internal object CustomVehicleIconCache {
    val bitmaps = LruCache<String, Bitmap>(24)

    fun trimMemory() {
        bitmaps.evictAll()
    }
}

fun isCustomPhotoDataUri(value: String?): Boolean =
    !value.isNullOrBlank() && value.trim().startsWith("data:image/", ignoreCase = true)

fun decodeCustomIconBitmap(dataUri: String?): Bitmap? {
    val clean = dataUri?.trim().orEmpty()
    if (!isCustomPhotoDataUri(clean)) return null
    CustomVehicleIconCache.bitmaps.get(clean)?.let { cached ->
        if (!cached.isRecycled) return cached
    }
    return runCatching {
        val marker = "base64,"
        val idx = clean.indexOf(marker, ignoreCase = true)
        if (idx < 0) return@runCatching null
        val bytes = Base64.decode(clean.substring(idx + marker.length), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { bmp ->
            CustomVehicleIconCache.bitmaps.put(clean, bmp)
        }
    }.getOrNull()
}

fun encodeVehicleCustomIconDataUri(bitmap: Bitmap): String {
    var working = if (bitmap.width == FINAL_ICON_SIZE_PX && bitmap.height == FINAL_ICON_SIZE_PX) {
        bitmap
    } else {
        Bitmap.createScaledBitmap(bitmap, FINAL_ICON_SIZE_PX, FINAL_ICON_SIZE_PX, true)
    }
    val baos = ByteArrayOutputStream()
    working.compress(Bitmap.CompressFormat.PNG, 96, baos)
    var b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    if ("data:image/png;base64,$b64".length > MAX_CUSTOM_ICON_DATA_URI_LENGTH) {
        val compact = Bitmap.createScaledBitmap(working, 128, 128, true)
        val compactOut = ByteArrayOutputStream()
        compact.compress(Bitmap.CompressFormat.PNG, 92, compactOut)
        if (compact !== working && compact !== bitmap) compact.recycle()
        b64 = Base64.encodeToString(compactOut.toByteArray(), Base64.NO_WRAP)
    }
    if (working !== bitmap) {
        runCatching { working.recycle() }
    }
    return "data:image/png;base64,$b64"
}

/**
 * Crops [source] around the user's pan/zoom/rotation selection and optionally strips the connected
 * outer background so ONLY the vehicle remains on a clean transparent 160x160 PNG canvas.
 */
fun cropAndRemoveBackground(
    source: Bitmap,
    panXFrac: Float = 0f,
    panYFrac: Float = 0f,
    zoom: Float = 1f,
    rotationDeg: Float = 0f,
    removeBackground: Boolean = true,
    sensitivity: Float = 0.55f
): Bitmap {
    val work = Bitmap.createBitmap(CROP_WORK_SIZE_PX, CROP_WORK_SIZE_PX, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(work)
    val srcW = source.width.coerceAtLeast(1).toFloat()
    val srcH = source.height.coerceAtLeast(1).toFloat()
    val normRot = ((rotationDeg % 360f) + 360f) % 360f
    val swapAxes = normRot == 90f || normRot == 270f
    val effW = if (swapAxes) srcH else srcW
    val effH = if (swapAxes) srcW else srcH
    val baseFitScale = min(CROP_WORK_SIZE_PX / effW, CROP_WORK_SIZE_PX / effH)
    val effectiveScale = baseFitScale * zoom.coerceIn(0.75f, 4f)

    val matrix = Matrix().apply {
        postTranslate(-srcW / 2f, -srcH / 2f)
        postRotate(normRot)
        postScale(effectiveScale, effectiveScale)
        postTranslate(
            CROP_WORK_SIZE_PX / 2f + panXFrac.coerceIn(-0.9f, 0.9f) * CROP_WORK_SIZE_PX,
            CROP_WORK_SIZE_PX / 2f + panYFrac.coerceIn(-0.9f, 0.9f) * CROP_WORK_SIZE_PX
        )
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(source, matrix, paint)

    val total = CROP_WORK_SIZE_PX * CROP_WORK_SIZE_PX
    val pixels = IntArray(total)
    work.getPixels(pixels, 0, CROP_WORK_SIZE_PX, 0, 0, CROP_WORK_SIZE_PX, CROP_WORK_SIZE_PX)
    work.recycle()

    val w = CROP_WORK_SIZE_PX
    val h = CROP_WORK_SIZE_PX

    if (removeBackground && (!sourceAlreadyHasTransparentBorder(source) || sensitivity >= 0.8f)) {
        stripConnectedPhotoBackground(pixels, w, h, sensitivity.coerceIn(0f, 1f))
    }

    // Find tight bounding box of remaining non-transparent pixels
    var minX = w
    var minY = h
    var maxX = -1
    var maxY = -1
    for (y in 0 until h) {
        val rowOff = y * w
        for (x in 0 until w) {
            val a = AndroidColor.alpha(pixels[rowOff + x])
            if (a > 12) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
    }

    val processed = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    if (maxX < minX || maxY < minY) {
        return Bitmap.createScaledBitmap(processed, FINAL_ICON_SIZE_PX, FINAL_ICON_SIZE_PX, true).also {
            if (it !== processed) processed.recycle()
        }
    }

    val cropW = (maxX - minX + 1).coerceAtLeast(1)
    val cropH = (maxY - minY + 1).coerceAtLeast(1)
    val trimmed = Bitmap.createBitmap(processed, minX, minY, cropW, cropH)
    if (trimmed !== processed) processed.recycle()

    val out = Bitmap.createBitmap(FINAL_ICON_SIZE_PX, FINAL_ICON_SIZE_PX, Bitmap.Config.ARGB_8888)
    val outCanvas = Canvas(out)
    val fit = min((FINAL_ICON_SIZE_PX - 16f) / cropW.toFloat(), (FINAL_ICON_SIZE_PX - 16f) / cropH.toFloat())
    val drawW = (cropW * fit).roundToInt().coerceAtLeast(1)
    val drawH = (cropH * fit).roundToInt().coerceAtLeast(1)
    val left = (FINAL_ICON_SIZE_PX - drawW) / 2f
    val top = (FINAL_ICON_SIZE_PX - drawH) / 2f
    val outMatrix = Matrix().apply {
        postScale(drawW.toFloat() / cropW.toFloat(), drawH.toFloat() / cropH.toFloat())
        postTranslate(left, top)
    }
    outCanvas.drawBitmap(trimmed, outMatrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    trimmed.recycle()
    return out
}

private fun sourceAlreadyHasTransparentBorder(source: Bitmap): Boolean {
    if (!source.hasAlpha()) return false
    val sw = source.width
    val sh = source.height
    if (sw < 4 || sh < 4) return false
    val stepX = max(1, sw / 32)
    val stepY = max(1, sh / 32)
    var total = 0
    var transparent = 0
    for (x in 0 until sw step stepX) {
        total += 2
        if (AndroidColor.alpha(source.getPixel(x, 0)) < 32) transparent++
        if (AndroidColor.alpha(source.getPixel(x, sh - 1)) < 32) transparent++
    }
    for (y in 0 until sh step stepY) {
        total += 2
        if (AndroidColor.alpha(source.getPixel(0, y)) < 32) transparent++
        if (AndroidColor.alpha(source.getPixel(sw - 1, y)) < 32) transparent++
    }
    return total > 0 && transparent.toFloat() / total.toFloat() >= 0.35f
}

private fun stripConnectedPhotoBackground(
    pixels: IntArray,
    w: Int,
    h: Int,
    sensitivity: Float
) {
    val total = w * h

    // 1) Collect dominant background palette clusters from BOTH the outer 5px frame AND
    //    opaque image-perimeter pixels touching transparent letterbox/rotation margins.
    data class ColorCluster(var rSum: Long, var gSum: Long, var bSum: Long, var count: Int) {
        fun r(): Int = (rSum / count).toInt()
        fun g(): Int = (gSum / count).toInt()
        fun b(): Int = (bSum / count).toInt()
    }
    val clusters = mutableListOf<ColorCluster>()
    fun addSamplePixel(c: Int) {
        val r = AndroidColor.red(c)
        val g = AndroidColor.green(c)
        val b = AndroidColor.blue(c)
        var matched: ColorCluster? = null
        for (cl in clusters) {
            val dr = r - cl.r()
            val dg = g - cl.g()
            val db = b - cl.b()
            if (dr * dr + dg * dg + db * db <= 34 * 34) {
                matched = cl
                break
            }
        }
        if (matched != null) {
            matched.rSum += r
            matched.gSum += g
            matched.bSum += b
            matched.count++
        } else if (clusters.size < 8) {
            clusters.add(ColorCluster(r.toLong(), g.toLong(), b.toLong(), 1))
        }
    }

    for (y in 0 until h) {
        val row = y * w
        for (x in 0 until w) {
            val c = pixels[row + x]
            if (AndroidColor.alpha(c) < 24) continue
            val isOuterRing = x < 5 || x >= w - 5 || y < 5 || y >= h - 5
            val touchesTransparentMargin = !isOuterRing && (
                AndroidColor.alpha(pixels[row + x - 1]) < 24 ||
                    AndroidColor.alpha(pixels[row + x + 1]) < 24 ||
                    AndroidColor.alpha(pixels[row - w + x]) < 24 ||
                    AndroidColor.alpha(pixels[row + w + x]) < 24
                )
            if (isOuterRing || touchesTransparentMargin) {
                addSamplePixel(c)
            }
        }
    }
    val palette = clusters.filter { it.count >= 3 }.ifEmpty { clusters }
    if (palette.isEmpty()) return

    // 2) Compute local color gradient magnitude (barrier at strong vehicle contours)
    val grad = IntArray(total)
    for (y in 1 until h - 1) {
        val row = y * w
        for (x in 1 until w - 1) {
            val left = pixels[row + x - 1]
            val right = pixels[row + x + 1]
            val up = pixels[row - w + x]
            val down = pixels[row + w + x]
            val gx = abs(AndroidColor.red(right) - AndroidColor.red(left)) +
                abs(AndroidColor.green(right) - AndroidColor.green(left)) +
                abs(AndroidColor.blue(right) - AndroidColor.blue(left))
            val gy = abs(AndroidColor.red(down) - AndroidColor.red(up)) +
                abs(AndroidColor.green(down) - AndroidColor.green(up)) +
                abs(AndroidColor.blue(down) - AndroidColor.blue(up))
            grad[row + x] = (gx + gy) / 6
        }
    }

    val colorThreshold = (28f + sensitivity * 72f) // ~67 at default 0.55
    val colorThreshSq = (colorThreshold * colorThreshold).toInt()
    val localStepThreshold = (18f + sensitivity * 32f).toInt()
    val edgeBarrier = (22f + sensitivity * 44f).toInt()

    fun matchesPalette(pixel: Int, extraMarginSq: Int = 0): Boolean {
        if (AndroidColor.alpha(pixel) < 28) return true
        val r = AndroidColor.red(pixel)
        val g = AndroidColor.green(pixel)
        val b = AndroidColor.blue(pixel)
        val limit = colorThreshSq + extraMarginSq
        for (cl in palette) {
            val dr = r - cl.r()
            val dg = g - cl.g()
            val db = b - cl.b()
            // Perceptual RGB squared distance divided roughly equally
            val distSq = ((dr * dr) * 2 + (dg * dg) * 3 + (db * db) * 2) / 7
            if (distSq <= limit) return true
        }
        return false
    }

    // 3) Edge-connected BFS flood fill starting from all 4 borders
    val isBg = BooleanArray(total)
    val queue = IntArray(total)
    var head = 0
    var tail = 0

    fun enqueueIfBorderBg(idx: Int) {
        if (isBg[idx]) return
        val px = pixels[idx]
        if (AndroidColor.alpha(px) < 28 || matchesPalette(px, extraMarginSq = 256)) {
            isBg[idx] = true
            queue[tail++] = idx
        }
    }

    for (x in 0 until w) {
        enqueueIfBorderBg(x)
        enqueueIfBorderBg((h - 1) * w + x)
    }
    for (y in 0 until h) {
        enqueueIfBorderBg(y * w)
        enqueueIfBorderBg(y * w + (w - 1))
    }

    val dx = intArrayOf(1, -1, 0, 0)
    val dy = intArrayOf(0, 0, 1, -1)

    while (head < tail) {
        val cur = queue[head++]
        val cx = cur % w
        val cy = cur / w
        val curPx = pixels[cur]
        val curR = AndroidColor.red(curPx)
        val curG = AndroidColor.green(curPx)
        val curB = AndroidColor.blue(curPx)

        for (dir in 0..3) {
            val nx = cx + dx[dir]
            val ny = cy + dy[dir]
            if (nx < 0 || nx >= w || ny < 0 || ny >= h) continue
            val nIdx = ny * w + nx
            if (isBg[nIdx]) continue

            val nPx = pixels[nIdx]
            if (AndroidColor.alpha(nPx) < 24) {
                isBg[nIdx] = true
                queue[tail++] = nIdx
                continue
            }

            // Do not cross strong object boundary edges into interior
            if (grad[nIdx] > edgeBarrier && !matchesPalette(nPx)) {
                continue
            }

            val nr = AndroidColor.red(nPx)
            val ng = AndroidColor.green(nPx)
            val nb = AndroidColor.blue(nPx)
            val stepDiff = max(abs(nr - curR), max(abs(ng - curG), abs(nb - curB)))

            val paletteOk = matchesPalette(nPx)
            val smoothGradientOk = stepDiff <= localStepThreshold &&
                grad[nIdx] <= edgeBarrier &&
                matchesPalette(nPx, extraMarginSq = (colorThreshSq * 0.45f).toInt())

            if (paletteOk || smoothGradientOk) {
                isBg[nIdx] = true
                queue[tail++] = nIdx
            }
        }
    }

    // 4) Remove tiny detached foreground islands (< 36 px) so floating specks vanish
    val visited = BooleanArray(total)
    val compQueue = IntArray(total)
    val fgComponents = mutableListOf<IntArray>()
    var maxCompSize = 0
    for (i in 0 until total) {
        if (isBg[i] || visited[i]) continue
        var cHead = 0
        var cTail = 0
        visited[i] = true
        compQueue[cTail++] = i
        while (cHead < cTail) {
            val p = compQueue[cHead++]
            val px = p % w
            val py = p / w
            for (dir in 0..3) {
                val nx = px + dx[dir]
                val ny = py + dy[dir]
                if (nx < 0 || nx >= w || ny < 0 || ny >= h) continue
                val nIdx = ny * w + nx
                if (!isBg[nIdx] && !visited[nIdx]) {
                    visited[nIdx] = true
                    compQueue[cTail++] = nIdx
                }
            }
        }
        val comp = compQueue.copyOf(cTail)
        fgComponents.add(comp)
        if (comp.size > maxCompSize) maxCompSize = comp.size
    }

    // Keep main vehicle body and reasonably sized parts (>= 3% of main component or >= 36 px)
    val minKeep = max(36, (maxCompSize * 0.025f).toInt())
    if (maxCompSize > 60) {
        for (comp in fgComponents) {
            if (comp.size < minKeep) {
                for (idx in comp) isBg[idx] = true
            }
        }
    }

    // 5) Apply transparency + soft edge feathering to remove halo fringes
    for (y in 0 until h) {
        val row = y * w
        for (x in 0 until w) {
            val idx = row + x
            if (isBg[idx]) {
                pixels[idx] = 0
                continue
            }
            var touchesBg = false
            for (dir in 0..3) {
                val nx = x + dx[dir]
                val ny = y + dy[dir]
                if (nx in 0 until w && ny in 0 until h && isBg[ny * w + nx]) {
                    touchesBg = true
                    break
                }
            }
            if (touchesBg) {
                val orig = pixels[idx]
                val oldAlpha = AndroidColor.alpha(orig)
                val newAlpha = if (matchesPalette(orig, extraMarginSq = (colorThreshSq * 0.35f).toInt())) {
                    (oldAlpha * 0.45f).toInt()
                } else {
                    (oldAlpha * 0.85f).toInt()
                }
                pixels[idx] = AndroidColor.argb(
                    newAlpha.coerceIn(0, 255),
                    AndroidColor.red(orig),
                    AndroidColor.green(orig),
                    AndroidColor.blue(orig)
                )
            }
        }
    }
}

@Composable
fun VehiclePhotoCropDialog(
    sourceBitmap: Bitmap,
    isBangla: Boolean,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var panXFrac by remember(sourceBitmap) { mutableFloatStateOf(0f) }
    var panYFrac by remember(sourceBitmap) { mutableFloatStateOf(0f) }
    var zoom by remember(sourceBitmap) { mutableFloatStateOf(1.1f) }
    var rotationDeg by remember(sourceBitmap) { mutableFloatStateOf(0f) }
    var removeBg by remember(sourceBitmap) { mutableStateOf(true) }
    var sensitivity by remember(sourceBitmap) { mutableFloatStateOf(0.55f) }
    var previewBitmap by remember(sourceBitmap) { mutableStateOf<Bitmap?>(null) }
    var isProcessing by remember(sourceBitmap) { mutableStateOf(true) }
    var isApplying by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(sourceBitmap, panXFrac, panYFrac, zoom, rotationDeg, removeBg, sensitivity) {
        isProcessing = true
        delay(55L)
        val rendered = withContext(Dispatchers.Default) {
            cropAndRemoveBackground(
                source = sourceBitmap,
                panXFrac = panXFrac,
                panYFrac = panYFrac,
                zoom = zoom,
                rotationDeg = rotationDeg,
                removeBackground = removeBg,
                sensitivity = sensitivity
            )
        }
        previewBitmap = rendered
        isProcessing = false
    }

    Dialog(
        onDismissRequest = { if (!isApplying) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isBangla) "গাড়ির ছবি ক্রপ ও ব্যাগরাউন্ড রিমুভ" else "Crop Vehicle & Remove Background",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isBangla) {
                                "শুধু গাড়িটি মাঝখানে আনুন—ব্যাগরাউন্ড বাদ দিয়ে ম্যাপে সেভ হবে"
                            } else {
                                "Center your vehicle — background is removed automatically"
                            },
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    IconButton(onClick = { if (!isApplying) onDismiss() }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = if (isBangla) "বন্ধ করুন" else "Close",
                            tint = Color(0xFF64748B)
                        )
                    }
                }

                // Interactive transparent checkerboard preview & pan/zoom crop stage
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(236.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.5.dp, Color(0xFFCBD5E1), RoundedCornerShape(18.dp))
                        .pointerInput(sourceBitmap) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                val nextZoom = (zoom * gestureZoom).coerceIn(0.8f, 3.6f)
                                zoom = nextZoom
                                panXFrac = (panXFrac + pan.x / 224f).coerceIn(-0.6f, 0.6f)
                                panYFrac = (panYFrac + pan.y / 224f).coerceIn(-0.6f, 0.6f)
                            }
                        }
                        .testTag("vehicle_crop_preview_box")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cellPx = 14.dp.toPx()
                        val cols = (size.width / cellPx).toInt() + 1
                        val rows = (size.height / cellPx).toInt() + 1
                        for (r in 0 until rows) {
                            for (c in 0 until cols) {
                                val light = (r + c) % 2 == 0
                                drawRect(
                                    color = if (light) Color(0xFFF8FAFC) else Color(0xFFE2E8F0),
                                    topLeft = Offset(c * cellPx, r * cellPx),
                                    size = Size(cellPx, cellPx)
                                )
                            }
                        }
                    }

                    previewBitmap?.let { bmp ->
                        if (!bmp.isRecycled) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = if (isBangla) "ক্রপ করা গাড়ির প্রিভিউ" else "Cropped vehicle preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp)
                            )
                        }
                    }

                    if (isProcessing) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Color(0xFFDC2626),
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(16.dp)
                            )
                        }
                    }
                }

                // Rotate & Reset controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { rotationDeg = (rotationDeg + 90f) % 360f },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("crop_rotate_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.RotateRight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (isBangla) "ঘোরান 90°" else "Rotate 90°", fontSize = 12.5.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            panXFrac = 0f
                            panYFrac = 0f
                            zoom = 1.1f
                            rotationDeg = 0f
                            removeBg = true
                            sensitivity = 0.55f
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("crop_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (isBangla) "রিসেট" else "Reset", fontSize = 12.5.sp)
                    }
                }

                // Zoom Slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isBangla) "জুম / সাইজ" else "Zoom / Crop",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF334155)
                        )
                        Text(
                            text = "${(zoom * 100).roundToInt()}%",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    Slider(
                        value = zoom,
                        onValueChange = { zoom = it },
                        valueRange = 0.8f..3.2f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFFDC2626),
                            activeTrackColor = Color(0xFFDC2626)
                        ),
                        modifier = Modifier.height(32.dp)
                    )
                }

                // Background removal switch + sensitivity slider
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8FAFC),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = AppIcons.AutoFixHigh,
                                    contentDescription = null,
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isBangla) "ব্যাগরাউন্ড রিমুভ (শুধু গাড়ি)" else "Remove Background",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF0F172A)
                                )
                            }
                            Switch(
                                checked = removeBg,
                                onCheckedChange = { removeBg = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A)),
                                modifier = Modifier.testTag("crop_remove_bg_switch")
                            )
                        }

                        if (removeBg) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isBangla) "ব্যাগরাউন্ড রিমুভ মাত্রা" else "Cutout strength",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = "${(sensitivity * 100).roundToInt()}%",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF16A34A),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Slider(
                                value = sensitivity,
                                onValueChange = { sensitivity = it },
                                valueRange = 0.15f..0.95f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF16A34A),
                                    activeTrackColor = Color(0xFF16A34A)
                                ),
                                modifier = Modifier.height(30.dp)
                            )
                        }
                    }
                }

                // Bottom Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (!isApplying) onDismiss() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isBangla) "বাতিল" else "Cancel", color = Color(0xFF0F172A))
                    }
                    Button(
                        enabled = !isApplying,
                        onClick = {
                            isApplying = true
                            scope.launch {
                                val dataUri = withContext(Dispatchers.Default) {
                                    val finalBmp = cropAndRemoveBackground(
                                        source = sourceBitmap,
                                        panXFrac = panXFrac,
                                        panYFrac = panYFrac,
                                        zoom = zoom,
                                        rotationDeg = rotationDeg,
                                        removeBackground = removeBg,
                                        sensitivity = sensitivity
                                    )
                                    encodeVehicleCustomIconDataUri(finalBmp).also {
                                        runCatching { finalBmp.recycle() }
                                    }
                                }
                                isApplying = false
                                onApply(dataUri)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("crop_apply_button")
                    ) {
                        if (isApplying) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(
                                text = if (isBangla) "গাড়ি যুক্ত করুন" else "Apply Vehicle",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
