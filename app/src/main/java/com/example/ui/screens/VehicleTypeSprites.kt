package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.data.VehicleIconType
import com.example.ui.components.decodeCustomIconBitmap
import com.example.ui.components.isCustomPhotoDataUri
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class VehicleGridTile(
    val row: Int,
    val col: Int,
    val presetKey: String,
    val displayLabel: String,
    val iconType: VehicleIconType,
    @DrawableRes val drawableRes: Int,
    val isRedRow: Boolean = true,
    val rotate180ForMap: Boolean = false
)

object VehiclePresetSpriteCatalog {
    const val PRESET_PREFIX = "veh:"
    const val LEGACY_PRESET_PREFIX = "preset:"

    /**
     * Exact 15 realistic 3D-rendered vehicle options matching the 3x5 Settings grid:
     * Car, SUV, Pickup / Microbus, Bike, Scooty / Cycle, CNG / Auto, Bus / Truck, Tanker, Ambulance / Police, Tractor, Boat.
     */
    val presetTiles: List<VehicleGridTile> = listOf(
        // Row 0
        VehicleGridTile(0, 0, "veh:car", "Car", VehicleIconType.Car, R.drawable.ic_veh_car),
        VehicleGridTile(0, 1, "veh:suv", "SUV", VehicleIconType.SUV, R.drawable.ic_veh_suv),
        VehicleGridTile(0, 2, "veh:pickup", "Pickup", VehicleIconType.Pickup, R.drawable.ic_veh_pickup),
        // Row 1
        VehicleGridTile(1, 0, "veh:microbus", "Microbus", VehicleIconType.Microbus, R.drawable.ic_veh_microbus),
        VehicleGridTile(1, 1, "veh:bike", "Bike", VehicleIconType.Motorcycle, R.drawable.ic_veh_bike),
        VehicleGridTile(1, 2, "veh:scooty", "Scooty", VehicleIconType.Scooter, R.drawable.ic_veh_scooty),
        // Row 2
        VehicleGridTile(2, 0, "veh:cycle", "Cycle", VehicleIconType.Cycle, R.drawable.ic_veh_cycle),
        VehicleGridTile(2, 1, "veh:cng_auto", "CNG / Auto", VehicleIconType.CNG, R.drawable.ic_veh_cng_auto),
        VehicleGridTile(2, 2, "veh:bus", "Bus", VehicleIconType.Bus, R.drawable.ic_veh_bus),
        // Row 3
        VehicleGridTile(3, 0, "veh:truck", "Truck", VehicleIconType.Truck, R.drawable.ic_veh_truck),
        VehicleGridTile(3, 1, "veh:tanker", "Tanker", VehicleIconType.Tanker, R.drawable.ic_veh_tanker),
        VehicleGridTile(3, 2, "veh:ambulance", "Ambulance", VehicleIconType.Ambulance, R.drawable.ic_veh_ambulance),
        // Row 4
        VehicleGridTile(4, 0, "veh:police", "Police", VehicleIconType.Police, R.drawable.ic_veh_police),
        VehicleGridTile(4, 1, "veh:tractor", "Tractor", VehicleIconType.Tractor, R.drawable.ic_veh_tractor),
        VehicleGridTile(4, 2, "veh:boat", "Boat", VehicleIconType.Boat, R.drawable.ic_veh_boat)
    )

    private val byKeyMap: Map<String, VehicleGridTile> = presetTiles.associateBy { it.presetKey }
    private val byPosMap: Map<Pair<Int, Int>, VehicleGridTile> = presetTiles.associateBy { it.row to it.col }

    private val legacyAliasMap: Map<String, String> = mapOf(
        "preset:r0_c0" to "veh:bike",
        "preset:r0_c1" to "veh:car",
        "preset:r0_c2" to "veh:truck",
        "preset:r0_c3" to "veh:ambulance",
        "preset:r0_c4" to "veh:bus",
        "preset:r0_c5" to "veh:cng_auto",
        "preset:r1_c0" to "veh:cng_auto",
        "preset:r1_c1" to "veh:cycle",
        "preset:r1_c2" to "veh:scooty",
        "preset:r1_c3" to "veh:tractor",
        "preset:r1_c4" to "veh:suv",
        "preset:r1_c5" to "veh:cng_auto",
        "preset:r2_c0" to "veh:police",
        "preset:r2_c1" to "veh:pickup",
        "preset:r2_c2" to "veh:microbus",
        "preset:r2_c3" to "veh:truck",
        "preset:r2_c4" to "veh:boat",
        "preset:r2_c5" to "veh:tanker",
        "preset:r3_c0" to "veh:bike",
        "preset:r3_c1" to "veh:car",
        "preset:r3_c2" to "veh:truck",
        "preset:r3_c3" to "veh:bus",
        "preset:r3_c4" to "veh:car",
        "preset:r3_c5" to "veh:bus",
        "preset:r4_c0" to "veh:cng_auto",
        "preset:r4_c1" to "veh:cycle",
        "preset:r4_c2" to "veh:scooty",
        "preset:r4_c3" to "veh:tractor",
        "preset:r4_c4" to "veh:suv",
        "preset:r4_c5" to "veh:bike",
        "preset:r5_c1" to "veh:pickup",
        "preset:r5_c2" to "veh:microbus",
        "preset:r5_c3" to "veh:truck",
        "preset:r5_c4" to "veh:boat",
        "preset:r5_c5" to "veh:tanker"
    )

    fun tileAt(row: Int, col: Int): VehicleGridTile? = byPosMap[row to col]

    fun byPresetKey(key: String?): VehicleGridTile? {
        val clean = key?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        byKeyMap[clean]?.let { return it }
        legacyAliasMap[clean]?.let { mapped -> return byKeyMap[mapped] }
        return null
    }

    fun isPresetKey(value: String?): Boolean {
        val clean = value?.trim()?.lowercase().orEmpty()
        return clean.startsWith(PRESET_PREFIX) || clean.startsWith(LEGACY_PRESET_PREFIX)
    }

    fun defaultTileFor(iconType: VehicleIconType, @Suppress("UNUSED_PARAMETER") preferGreen: Boolean = false): VehicleGridTile {
        val fallbackTile = presetTiles.first()
        val key = when (iconType) {
            VehicleIconType.Car -> "veh:car"
            VehicleIconType.SUV -> "veh:suv"
            VehicleIconType.Pickup -> "veh:pickup"
            VehicleIconType.Microbus -> "veh:microbus"
            VehicleIconType.Motorcycle, VehicleIconType.SportsBike -> "veh:bike"
            VehicleIconType.Scooter -> "veh:scooty"
            VehicleIconType.Cycle, VehicleIconType.Rickshaw -> "veh:cycle"
            VehicleIconType.CNG, VehicleIconType.EasyBike, VehicleIconType.Leguna -> "veh:cng_auto"
            VehicleIconType.Bus -> "veh:bus"
            VehicleIconType.Truck, VehicleIconType.CoveredVan -> "veh:truck"
            VehicleIconType.Tanker -> "veh:tanker"
            VehicleIconType.Ambulance -> "veh:ambulance"
            VehicleIconType.Police, VehicleIconType.Person -> "veh:police"
            VehicleIconType.Tractor -> "veh:tractor"
            VehicleIconType.Boat -> "veh:boat"
        }
        return byKeyMap[key] ?: fallbackTile
    }

    fun redCounterpartFor(tile: VehicleGridTile): VehicleGridTile = tile
}

object VehicleSpriteRenderer {

    @Volatile
    private var appContext: Context? = null

    private val dataUriCache = LruCache<String, String>(96)
    private val previewBitmapCache = LruCache<String, Bitmap>(36)
    private val rawTileBitmapCache = LruCache<String, Bitmap>(20)

    private inline fun <T : Any> cachedOrCompute(cache: LruCache<String, T>, key: String, compute: () -> T): T {
        synchronized(cache) {
            cache.get(key)?.let { return it }
        }
        val computed = compute()
        synchronized(cache) {
            cache.get(key)?.let { return it }
            cache.put(key, computed)
        }
        return computed
    }

    private inline fun cachedBitmapOrCompute(
        cache: LruCache<String, Bitmap>,
        key: String,
        compute: () -> Bitmap?
    ): Bitmap? {
        synchronized(cache) {
            cache.get(key)?.let { if (!it.isRecycled) return it else cache.remove(key) }
        }
        val computed = compute() ?: return null
        synchronized(cache) {
            cache.get(key)?.let { if (!it.isRecycled) return it }
            cache.put(key, computed)
        }
        return computed
    }

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    fun trimMemory(severe: Boolean = false) {
        synchronized(previewBitmapCache) { previewBitmapCache.evictAll() }
        synchronized(rawTileBitmapCache) { rawTileBitmapCache.evictAll() }
        synchronized(dataUriCache) {
            if (severe) {
                dataUriCache.evictAll()
            } else {
                dataUriCache.trimToSize(16)
            }
        }
    }

    /**
     * Prewarms common top-down sprites off the UI thread so first Vehicles/Map visit is instant.
     */
    fun prewarmCommonSprites() {
        if (appContext == null) return
        val statuses = arrayOf("moving", "stopped")
        val commonPresets = arrayOf("veh:car", "veh:suv", "veh:pickup")
        for (preset in commonPresets) {
            val typeKey = preset.removePrefix("veh:")
            for (st in statuses) {
                runCatching { getCompactMapSpriteUri(typeKey, st, preset) }
            }
        }
    }

    internal fun paletteForStatus(statusKey: String): Triple<Int, Int, Int> = when (statusKey) {
        "moving" -> Triple(
            Color.parseColor("#16A34A"),
            Color.parseColor("#0A5828"),
            Color.parseColor("#86EFAC")
        )
        "idle" -> Triple(
            Color.parseColor("#F59E0B"),
            Color.parseColor("#9A5000"),
            Color.parseColor("#FDE68A")
        )
        "inactive" -> Triple(
            Color.parseColor("#727F8F"),
            Color.parseColor("#3E4A59"),
            Color.parseColor("#CBD5E1")
        )
        "offline" -> Triple(
            Color.parseColor("#838F9E"),
            Color.parseColor("#475569"),
            Color.parseColor("#E2E8F0")
        )
        "expired" -> Triple(
            Color.parseColor("#8B5CF6"),
            Color.parseColor("#5B21B6"),
            Color.parseColor("#DDD6FE")
        )
        else -> Triple(
            Color.parseColor("#E11D2E"),
            Color.parseColor("#880E18"),
            Color.parseColor("#FDA4AF")
        )
    }

    fun getPresetTileBitmap(tile: VehicleGridTile, forMap: Boolean = false): Bitmap? {
        val ctx = appContext ?: return null
        val targetSize = if (forMap) 224 else 192
        val cacheKey = "${tile.presetKey}|sz=$targetSize|map=$forMap"
        return cachedBitmapOrCompute(rawTileBitmapCache, cacheKey) {
            val decoded = runCatching {
                val opts = BitmapFactory.Options().apply {
                    inScaled = false
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeResource(ctx.resources, tile.drawableRes, opts)
            }.getOrNull() ?: return@cachedBitmapOrCompute null

            val sized = if (decoded.width != targetSize || decoded.height != targetSize) {
                Bitmap.createScaledBitmap(decoded, targetSize, targetSize, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
            if (forMap && tile.rotate180ForMap) {
                val m = Matrix().apply { postRotate(180f, sized.width / 2f, sized.height / 2f) }
                Bitmap.createBitmap(sized, 0, 0, sized.width, sized.height, m, true).also {
                    if (it !== sized) sized.recycle()
                }
            } else {
                sized
            }
        }
    }

    fun getPreviewBitmap(iconType: VehicleIconType): Bitmap =
        getStatusPreviewBitmap(iconType, "moving")

    fun getStatusPreviewBitmap(
        iconType: VehicleIconType,
        statusKey: String,
        customIconDataUri: String? = null
    ): Bitmap {
        if (isCustomPhotoDataUri(customIconDataUri)) {
            decodeCustomIconBitmap(customIconDataUri)?.let { raw ->
                if (statusKey == "moving") return raw
                val customKey = "v6_custom_prev|${customIconDataUri.hashCode()}|$statusKey"
                return cachedBitmapOrCompute(previewBitmapCache, customKey) {
                    tintCustomPhotoForStatus(raw, statusKey)
                } ?: raw
            }
        }
        val explicitTile = VehiclePresetSpriteCatalog.byPresetKey(customIconDataUri)
        if (explicitTile != null) {
            val presetCacheKey = "v6_prev|${explicitTile.presetKey}|$statusKey|${appContext != null}"
            cachedBitmapOrCompute(previewBitmapCache, presetCacheKey) {
                getPresetTileBitmap(explicitTile, forMap = false)?.let { base ->
                    when (statusKey) {
                        "stopped" -> base
                        "moving", "idle", "offline", "inactive", "expired" -> tintSpriteBitmap(base, statusKey, preserveHue = false)
                        else -> base
                    }
                }
            }?.let { return it }
        }

        val cacheKey = "v6|${iconType.key}|$statusKey|${appContext != null}"
        return cachedBitmapOrCompute(previewBitmapCache, cacheKey) {
            renderFromResourceOrProcedural(
                iconType = iconType,
                statusKey = statusKey,
                forMap = false
            )
        } ?: renderFromResourceOrProcedural(
            iconType = iconType,
            statusKey = statusKey,
            forMap = false
        )
    }

    fun resolveMapSpriteKey(
        iconTypeKey: String,
        statusKey: String,
        customIconDataUri: String? = null
    ): String {
        if (isCustomPhotoDataUri(customIconDataUri)) {
            val clean = customIconDataUri?.trim().orEmpty()
            if (clean.isNotEmpty()) {
                return "cm8_${clean.hashCode()}_${clean.length}_$statusKey"
            }
        }
        val explicitTile = VehiclePresetSpriteCatalog.byPresetKey(customIconDataUri)
        if (explicitTile != null) {
            return "pr8_${explicitTile.presetKey}_${statusKey}_${appContext != null}"
        }
        val type = VehicleIconType.fromKey(iconTypeKey)
        return "tp8_${type.key}_${statusKey}_${appContext != null}"
    }

    fun resolveChaseSpriteKey(
        iconTypeKey: String,
        statusKey: String,
        customIconDataUri: String? = null
    ): String {
        if (isCustomPhotoDataUri(customIconDataUri)) {
            return resolveMapSpriteKey(iconTypeKey, statusKey, customIconDataUri)
        }
        val explicitTile = VehiclePresetSpriteCatalog.byPresetKey(customIconDataUri)
        val effectiveType = explicitTile?.iconType ?: VehicleIconType.fromKey(iconTypeKey)
        return "ch7_${effectiveType.key}_$statusKey"
    }

    private fun topDownDrawableResFor(tile: VehicleGridTile, statusKey: String): Int = when (tile.presetKey) {
        "veh:car" -> when (statusKey) {
            "idle" -> R.drawable.img_car_idle
            "stopped", "inactive", "offline", "expired" -> R.drawable.img_car_stopped
            else -> R.drawable.img_car_moving
        }
        "veh:suv" -> R.drawable.img_td_suv
        "veh:pickup" -> R.drawable.img_td_pickup
        "veh:microbus" -> R.drawable.img_td_microbus
        "veh:bike" -> R.drawable.img_td_bike
        "veh:scooty" -> R.drawable.img_td_scooty
        "veh:cycle" -> R.drawable.img_td_cycle
        "veh:cng_auto" -> R.drawable.img_td_cng_auto
        "veh:bus" -> R.drawable.img_td_bus
        "veh:truck" -> R.drawable.img_td_truck
        "veh:tanker" -> R.drawable.img_td_tanker
        "veh:ambulance" -> R.drawable.img_td_ambulance
        "veh:police" -> R.drawable.img_td_police
        "veh:tractor" -> R.drawable.img_td_tractor
        "veh:boat" -> R.drawable.img_td_boat
        else -> R.drawable.img_td_suv
    }

    private fun cleanTopDownCutoutBitmap(
        decoded: Bitmap,
        targetSize: Int = 256,
        hasWhiteVehicleBody: Boolean = false
    ): Bitmap {
        val w = decoded.width
        val h = decoded.height
        val pixels = IntArray(w * h)
        decoded.getPixels(pixels, 0, w, 0, 0, w, h)

        val corners = intArrayOf(
            pixels[(2.coerceAtMost(h - 1)) * w + (2.coerceAtMost(w - 1))],
            pixels[(2.coerceAtMost(h - 1)) * w + (w - 3).coerceAtLeast(0)],
            pixels[(h - 3).coerceAtLeast(0) * w + (2.coerceAtMost(w - 1))],
            pixels[(h - 3).coerceAtLeast(0) * w + (w - 3).coerceAtLeast(0)]
        )
        var opaqueCorners = 0
        var sumR = 0
        var sumG = 0
        var sumB = 0
        for (c in corners) {
            if (Color.alpha(c) >= 180) {
                opaqueCorners++
                sumR += Color.red(c)
                sumG += Color.green(c)
                sumB += Color.blue(c)
            }
        }
        val hasStudioBgCorners = opaqueCorners > 0
        val bgR = if (opaqueCorners > 0) sumR / opaqueCorners else 255
        val bgG = if (opaqueCorners > 0) sumG / opaqueCorners else 255
        val bgB = if (opaqueCorners > 0) sumB / opaqueCorners else 255

        val visited = BooleanArray(w * h)
        val cleared = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun isExteriorStudioOrHalo(idx: Int): Boolean {
            val c = pixels[idx]
            val a = Color.alpha(c)
            if (a < 32) return true
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val chroma = maxC - minC
            // Semi-transparent white anti-alias fringe or soft floor drop-shadow
            if (a < 245 && chroma <= 44 && minC >= 96) return true
            if (hasStudioBgCorners) {
                // Clear full studio floor + ambient contact shadow + subtle car-color bounce shadow
                if (chroma <= 38 && minC >= 96) return true
                if (chroma <= 54 && minC >= 165) return true
                return false
            }
            if (!hasWhiteVehicleBody && ((chroma <= 28 && minC >= 176) || (chroma <= 44 && minC >= 205))) {
                return true
            }
            return false
        }

        fun enqueueIfBackdrop(idx: Int) {
            if (visited[idx]) return
            visited[idx] = true
            if (isExteriorStudioOrHalo(idx)) {
                cleared[idx] = true
                pixels[idx] = 0
                queue[tail++] = idx
            }
        }

        for (x in 0 until w) {
            enqueueIfBackdrop(x)
            enqueueIfBackdrop((h - 1) * w + x)
        }
        for (y in 1 until h - 1) {
            enqueueIfBackdrop(y * w)
            enqueueIfBackdrop(y * w + (w - 1))
        }
        // Also seed enclosed transparent pockets (e.g. inside motorcycle handlebars or cycle frame)
        for (y in 1 until h - 1) {
            val rowOff = y * w
            for (x in 1 until w - 1) {
                val idx = rowOff + x
                if (!visited[idx] && Color.alpha(pixels[idx]) < 20) {
                    enqueueIfBackdrop(idx)
                }
            }
        }

        while (head < tail) {
            val idx = queue[head++]
            val x = idx % w
            val y = idx / w
            if (x > 0) enqueueIfBackdrop(idx - 1)
            if (x + 1 < w) enqueueIfBackdrop(idx + 1)
            if (y > 0) enqueueIfBackdrop(idx - w)
            if (y + 1 < h) enqueueIfBackdrop(idx + w)
        }

        // Ring 1 & Ring 2 de-halo & white-matte decontamination around the cut boundary
        val ring1Cleared = BooleanArray(w * h)
        for (y in 1 until h - 1) {
            val rowOff = y * w
            for (x in 1 until w - 1) {
                val idx = rowOff + x
                if (cleared[idx]) continue
                val touchesCleared = cleared[idx - 1] || cleared[idx + 1] ||
                    cleared[idx - w] || cleared[idx + w] ||
                    cleared[idx - w - 1] || cleared[idx - w + 1] ||
                    cleared[idx + w - 1] || cleared[idx + w + 1]
                if (!touchesCleared) continue
                val c = pixels[idx]
                val a = Color.alpha(c)
                if (a <= 20) {
                    pixels[idx] = 0
                    ring1Cleared[idx] = true
                    continue
                }
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val chroma = maxC - minC
                if (!hasWhiteVehicleBody) {
                    val isPaleEdge = (chroma <= 34 && minC >= 122) ||
                        (a < 238 && chroma <= 44 && minC >= 104)
                    if (isPaleEdge) {
                        pixels[idx] = 0
                        ring1Cleared[idx] = true
                    } else if (a < 250) {
                        // Un-premultiply white studio matte contamination on semi-transparent paint edge
                        val f = (a / 255f).coerceIn(0.25f, 1f)
                        val nr = ((r - (1f - f) * 242f) / f).roundToInt().coerceIn(0, 255)
                        val ng = ((g - (1f - f) * 242f) / f).roundToInt().coerceIn(0, 255)
                        val nb = ((b - (1f - f) * 242f) / f).roundToInt().coerceIn(0, 255)
                        val tightenedA = (a * 0.72f).roundToInt().coerceIn(0, 255)
                        pixels[idx] = Color.argb(tightenedA, nr, ng, nb)
                    }
                } else if (a < 185 && chroma <= 34 && minC >= 150) {
                    pixels[idx] = 0
                    ring1Cleared[idx] = true
                }
            }
        }

        if (!hasWhiteVehicleBody) {
            for (y in 1 until h - 1) {
                val rowOff = y * w
                for (x in 1 until w - 1) {
                    val idx = rowOff + x
                    if (cleared[idx] || ring1Cleared[idx]) continue
                    val touchesRing = ring1Cleared[idx - 1] || ring1Cleared[idx + 1] ||
                        ring1Cleared[idx - w] || ring1Cleared[idx + w]
                    if (!touchesRing) continue
                    val c = pixels[idx]
                    val a = Color.alpha(c)
                    val r = Color.red(c)
                    val g = Color.green(c)
                    val b = Color.blue(c)
                    val maxC = max(r, max(g, b))
                    val minC = min(r, min(g, b))
                    val chroma = maxC - minC
                    if ((chroma <= 34 && minC >= 140) || (a < 220 && chroma <= 40 && minC >= 120)) {
                        pixels[idx] = 0
                    } else if (chroma <= 42 && minC >= 175) {
                        pixels[idx] = Color.argb((a * 0.35f).roundToInt(), (r * 0.58f).roundToInt(), (g * 0.58f).roundToInt(), (b * 0.58f).roundToInt())
                    }
                }
            }
        }

        // Remove isolated 1-2px edge burrs/speckles left detached after matte flood-fill & de-halo
        val beforeSpeckle = pixels.copyOf()
        for (y in 1 until h - 1) {
            val rowOff = y * w
            for (x in 1 until w - 1) {
                val idx = rowOff + x
                if (Color.alpha(beforeSpeckle[idx]) < 24) continue
                var opaqueNeighbors = 0
                if (Color.alpha(beforeSpeckle[idx - 1]) >= 28) opaqueNeighbors++
                if (Color.alpha(beforeSpeckle[idx + 1]) >= 28) opaqueNeighbors++
                if (Color.alpha(beforeSpeckle[idx - w]) >= 28) opaqueNeighbors++
                if (Color.alpha(beforeSpeckle[idx + w]) >= 28) opaqueNeighbors++
                if (Color.alpha(beforeSpeckle[idx - w - 1]) >= 28) opaqueNeighbors++
                if (Color.alpha(beforeSpeckle[idx - w + 1]) >= 28) opaqueNeighbors++
                if (Color.alpha(beforeSpeckle[idx + w - 1]) >= 28) opaqueNeighbors++
                if (Color.alpha(beforeSpeckle[idx + w + 1]) >= 28) opaqueNeighbors++
                if (opaqueNeighbors <= 2) {
                    pixels[idx] = 0
                }
            }
        }

        val cutout = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        cutout.setPixels(pixels, 0, w, 0, 0, w, h)
        val centered = trimAndCenterSpriteBitmap(cutout, targetSize = targetSize)
        if (centered !== cutout) cutout.recycle()
        return centered
    }

    private fun decodeTransparentTopDownCarBitmap(statusKey: String, targetSize: Int = 256): Bitmap? {
        val ctx = appContext ?: return null
        val resId = when (statusKey) {
            "idle" -> R.drawable.img_car_idle
            "stopped", "inactive", "offline", "expired" -> R.drawable.img_car_stopped
            else -> R.drawable.img_car_moving
        }
        val decoded = runCatching {
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeResource(ctx.resources, resId, opts)
        }.getOrNull() ?: return null
        val cleaned = cleanTopDownCutoutBitmap(decoded, targetSize = targetSize, hasWhiteVehicleBody = false)
        decoded.recycle()
        return cleaned
    }

    private fun encodeCompactWebpDataUri(source: Bitmap, maxDim: Int = 256): String {
        val sized = if (source.width > maxDim || source.height > maxDim) {
            val scale = min(maxDim.toFloat() / source.width, maxDim.toFloat() / source.height)
            val tw = (source.width * scale).roundToInt().coerceAtLeast(1)
            val th = (source.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, tw, th, true)
        } else {
            source
        }
        val baos = ByteArrayOutputStream()
        @Suppress("DEPRECATION")
        val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        sized.compress(fmt, 88, baos)
        if (sized !== source) {
            sized.recycle()
        }
        val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        return "data:image/webp;base64,$encoded"
    }

    private fun trimAndCenterSpriteBitmap(source: Bitmap, targetSize: Int): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                if (Color.alpha(pixels[rowOffset + x]) > 14) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) {
            return if (w == targetSize && h == targetSize) {
                source.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                Bitmap.createScaledBitmap(source, targetSize, targetSize, true)
            }
        }
        val cropW = maxX - minX + 1
        val cropH = maxY - minY + 1
        val innerMax = targetSize * 0.90f
        val scale = min(innerMax / cropW.toFloat(), innerMax / cropH.toFloat())
        val drawW = (cropW * scale).coerceAtLeast(1f)
        val drawH = (cropH * scale).coerceAtLeast(1f)
        val dstLeft = (targetSize - drawW) * 0.5f
        val dstTop = (targetSize - drawH) * 0.5f

        val outW = drawW.roundToInt().coerceIn(1, targetSize)
        val outH = drawH.roundToInt().coerceIn(1, targetSize)
        val offsetX = ((targetSize - outW) * 0.5f).roundToInt()
        val offsetY = ((targetSize - outH) * 0.5f).roundToInt()
        val outPixels = IntArray(targetSize * targetSize)

        for (dy in 0 until outH) {
            val fy = if (outH <= 1) 0f else (dy.toFloat() / (outH - 1)) * (cropH - 1)
            val y0 = (minY + fy.toInt()).coerceIn(minY, maxY)
            val y1 = (y0 + 1).coerceIn(minY, maxY)
            val wy = fy - fy.toInt()
            val wyInv = 1f - wy
            val destY = offsetY + dy
            if (destY < 0 || destY >= targetSize) continue
            val rowDest = destY * targetSize
            val row0 = y0 * w
            val row1 = y1 * w
            for (dx in 0 until outW) {
                val fx = if (outW <= 1) 0f else (dx.toFloat() / (outW - 1)) * (cropW - 1)
                val x0 = (minX + fx.toInt()).coerceIn(minX, maxX)
                val x1 = (x0 + 1).coerceIn(minX, maxX)
                val wx = fx - fx.toInt()
                val wxInv = 1f - wx
                val destX = offsetX + dx
                if (destX < 0 || destX >= targetSize) continue

                val c00 = pixels[row0 + x0]
                val c10 = pixels[row0 + x1]
                val c01 = pixels[row1 + x0]
                val c11 = pixels[row1 + x1]
                val w00 = wxInv * wyInv
                val w10 = wx * wyInv
                val w01 = wxInv * wy
                val w11 = wx * wy

                val a00 = Color.alpha(c00)
                val a10 = Color.alpha(c10)
                val a01 = Color.alpha(c01)
                val a11 = Color.alpha(c11)
                val aSum = a00 * w00 + a10 * w10 + a01 * w01 + a11 * w11
                if (aSum < 1f) continue

                // Premultiplied alpha interpolation avoids dark/white fringe bleeding at transparent edges
                val rPremul = Color.red(c00) * (a00 * w00) + Color.red(c10) * (a10 * w10) +
                    Color.red(c01) * (a01 * w01) + Color.red(c11) * (a11 * w11)
                val gPremul = Color.green(c00) * (a00 * w00) + Color.green(c10) * (a10 * w10) +
                    Color.green(c01) * (a01 * w01) + Color.green(c11) * (a11 * w11)
                val bPremul = Color.blue(c00) * (a00 * w00) + Color.blue(c10) * (a10 * w10) +
                    Color.blue(c01) * (a01 * w01) + Color.blue(c11) * (a11 * w11)

                val outA = aSum.roundToInt().coerceIn(0, 255)
                val outR = (rPremul / aSum).roundToInt().coerceIn(0, 255)
                val outG = (gPremul / aSum).roundToInt().coerceIn(0, 255)
                val outB = (bPremul / aSum).roundToInt().coerceIn(0, 255)
                outPixels[rowDest + destX] = Color.argb(outA, outR, outG, outB)
            }
        }

        val out = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        out.setPixels(outPixels, 0, targetSize, 0, 0, targetSize, targetSize)
        return out
    }

    private fun renderRealisticPresetMapBitmap(
        tile: VehicleGridTile,
        statusKey: String,
        sizePx: Int = 256
    ): Bitmap? {
        val ctx = appContext ?: return null
        val cacheKey = "real_td_v4|${tile.presetKey}|$statusKey|$sizePx"
        return cachedBitmapOrCompute(rawTileBitmapCache, cacheKey) {
            if (tile.presetKey == "veh:car") {
                val carBmp = decodeTransparentTopDownCarBitmap(statusKey = statusKey, targetSize = sizePx)
                    ?: return@cachedBitmapOrCompute null
                return@cachedBitmapOrCompute when (statusKey) {
                    "inactive", "offline", "expired" ->
                        tintSpriteBitmap(carBmp, statusKey, preserveHue = false).also {
                            if (it !== carBmp) carBmp.recycle()
                        }
                    else -> carBmp
                }
            }
            val tdRes = topDownDrawableResFor(tile, statusKey)
            val decoded = runCatching {
                val opts = BitmapFactory.Options().apply {
                    inScaled = false
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeResource(ctx.resources, tdRes, opts)
            }.getOrNull() ?: return@cachedBitmapOrCompute null
            val hasWhiteBody = tile.presetKey in setOf(
                "veh:ambulance", "veh:truck", "veh:tanker", "veh:boat"
            )
            val cleaned = cleanTopDownCutoutBitmap(
                decoded = decoded,
                targetSize = sizePx,
                hasWhiteVehicleBody = hasWhiteBody
            )
            if (cleaned !== decoded) decoded.recycle()
            when (statusKey) {
                "stopped" -> cleaned
                "moving", "idle", "offline", "inactive", "expired" ->
                    tintSpriteBitmap(cleaned, statusKey, preserveHue = false).also {
                        if (it !== cleaned) cleaned.recycle()
                    }
                else -> cleaned
            }
        }
    }

    private fun renderMapTopDownBitmap(
        iconType: VehicleIconType,
        statusKey: String,
        sizePx: Int = 256,
        customIconDataUri: String? = null
    ): Bitmap {
        val tile = VehiclePresetSpriteCatalog.byPresetKey(customIconDataUri)
            ?: VehiclePresetSpriteCatalog.defaultTileFor(iconType)
        renderRealisticPresetMapBitmap(tile, statusKey, sizePx = sizePx)?.let { return it }

        val (primary, dark, highlight) = paletteForStatus(statusKey)
        return renderTopDownVehicleBitmap(
            iconType = tile.iconType,
            primaryColor = primary,
            darkShade = dark,
            highlightColor = highlight,
            sizePx = sizePx
        )
    }

    fun getCompactMapSpriteUri(
        iconTypeKey: String,
        statusKey: String,
        customIconDataUri: String? = null
    ): String {
        if (isCustomPhotoDataUri(customIconDataUri)) {
            val clean = customIconDataUri?.trim().orEmpty()
            if (clean.isNotEmpty()) {
                val customKey = "w11_custom|${clean.hashCode()}|${clean.length}|$statusKey"
                return cachedOrCompute(dataUriCache, customKey) {
                    val raw = decodeCustomIconBitmap(clean) ?: return@cachedOrCompute clean
                    val target = if (statusKey == "moving") raw else tintCustomPhotoForStatus(raw, statusKey)
                    encodeCompactWebpDataUri(target, maxDim = 256)
                }
            }
        }
        val explicitTile = VehiclePresetSpriteCatalog.byPresetKey(customIconDataUri)
        if (explicitTile != null) {
            val explicitCacheKey = "w11_preset|${explicitTile.presetKey}|$statusKey|${appContext != null}"
            return cachedOrCompute(dataUriCache, explicitCacheKey) {
                val bmp = renderMapTopDownBitmap(
                    iconType = explicitTile.iconType,
                    statusKey = statusKey,
                    sizePx = 256,
                    customIconDataUri = explicitTile.presetKey
                )
                encodeCompactWebpDataUri(bmp, maxDim = 256)
            }
        }

        val type = VehicleIconType.fromKey(iconTypeKey)
        val cacheKey = "w11|${type.key}|$statusKey|${appContext != null}"
        return cachedOrCompute(dataUriCache, cacheKey) {
            val bmp = renderMapTopDownBitmap(
                iconType = type,
                statusKey = statusKey,
                sizePx = 256
            )
            encodeCompactWebpDataUri(bmp, maxDim = 256)
        }
    }

    fun getCompactChaseSpriteUri(
        iconTypeKey: String,
        statusKey: String,
        customIconDataUri: String? = null
    ): String {
        return getCompactMapSpriteUri(iconTypeKey, statusKey, customIconDataUri)
    }

    fun getMapSpriteUri(
        iconTypeKey: String,
        statusKey: String,
        customIconDataUri: String? = null
    ): String {
        if (isCustomPhotoDataUri(customIconDataUri)) {
            val clean = customIconDataUri?.trim().orEmpty()
            if (clean.isNotEmpty()) {
                if (statusKey == "moving") {
                    return clean
                }
                val customKey = "v11_custom_map|${clean.hashCode()}|$statusKey"
                return cachedOrCompute(dataUriCache, customKey) {
                    val raw = decodeCustomIconBitmap(clean) ?: return@cachedOrCompute clean
                    val tinted = tintCustomPhotoForStatus(raw, statusKey)
                    val baos = ByteArrayOutputStream()
                    tinted.compress(Bitmap.CompressFormat.PNG, 96, baos)
                    val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    "data:image/png;base64,$encoded"
                }
            }
        }
        val explicitTile = VehiclePresetSpriteCatalog.byPresetKey(customIconDataUri)
        if (explicitTile != null) {
            val explicitCacheKey = "v11_preset|${explicitTile.presetKey}|$statusKey|${appContext != null}"
            return cachedOrCompute(dataUriCache, explicitCacheKey) {
                val bmp = renderMapTopDownBitmap(
                    iconType = explicitTile.iconType,
                    statusKey = statusKey,
                    sizePx = 256,
                    customIconDataUri = explicitTile.presetKey
                )
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 96, baos)
                val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                "data:image/png;base64,$encoded"
            }
        }

        val type = VehicleIconType.fromKey(iconTypeKey)
        val cacheKey = "v11|${type.key}|$statusKey|${appContext != null}"
        return cachedOrCompute(dataUriCache, cacheKey) {
            val bmp = renderMapTopDownBitmap(
                iconType = type,
                statusKey = statusKey,
                sizePx = 256
            )
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 96, baos)
            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            "data:image/png;base64,$encoded"
        }
    }

    private fun renderFromResourceOrProcedural(
        iconType: VehicleIconType,
        statusKey: String,
        forMap: Boolean
    ): Bitmap {
        if (forMap) {
            return renderMapTopDownBitmap(iconType = iconType, statusKey = statusKey, sizePx = 256)
        }
        val tile = VehiclePresetSpriteCatalog.defaultTileFor(iconType)
        val base = getPresetTileBitmap(tile, forMap = false)
        if (base != null) {
            return when (statusKey) {
                "stopped" -> base
                "moving", "idle", "offline", "inactive", "expired" -> tintSpriteBitmap(base, statusKey, preserveHue = false)
                else -> base
            }
        }
        val (primary, dark, highlight) = paletteForStatus(statusKey)
        return renderTopDownVehicleBitmap(
            iconType = iconType,
            primaryColor = primary,
            darkShade = dark,
            highlightColor = highlight,
            sizePx = 256
        )
    }

    private fun tintSpriteBitmap(
        source: Bitmap,
        statusKey: String,
        preserveHue: Boolean
    ): Bitmap {
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (preserveHue) {
            Canvas(out).drawBitmap(source, 0f, 0f, null)
            return out
        }
        if (statusKey == "inactive" || statusKey == "offline") {
            val sat = if (statusKey == "inactive") 0.14f else 0.22f
            val cm = ColorMatrix().apply { setSaturation(sat) }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(cm)
                alpha = if (statusKey == "inactive") 205 else 225
            }
            Canvas(out).drawBitmap(source, 0f, 0f, paint)
            return out
        }

        // Shift glossy red chassis paint to Full-HD Moving Emerald Green, Idle Amber, or Expired Violet
        // while keeping rubber tires, tinted windows, headlights, chrome rims, and white panels 100% realistic
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val hsv = FloatArray(3)
        val targetHue = when (statusKey) {
            "moving" -> 136f
            "idle" -> 36f
            "expired" -> 270f
            else -> 0f
        }
        val satBoost = when (statusKey) {
            "moving" -> 1.08f
            "idle" -> 0.96f
            "expired" -> 0.84f
            else -> 1f
        }
        val valBoost = when (statusKey) {
            "moving" -> 1.14f
            "idle" -> 1.22f
            "expired" -> 1.06f
            else -> 1f
        }
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = Color.alpha(c)
            if (a < 8) continue
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val chroma = maxC - minC
            // Match painted crimson/red car panels cleanly
            if (chroma > 22 && r > g + 12 && r > b + 14) {
                Color.RGBToHSV(r, g, b, hsv)
                hsv[0] = targetHue
                hsv[1] = (hsv[1] * satBoost).coerceIn(0f, 1f)
                hsv[2] = (hsv[2] * valBoost).coerceIn(0f, 1f)
                pixels[i] = Color.HSVToColor(a, hsv)
            }
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun tintCustomPhotoForStatus(
        source: Bitmap,
        statusKey: String
    ): Bitmap {
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (statusKey == "offline" || statusKey == "inactive") {
            val sat = if (statusKey == "inactive") 0.14f else 0.22f
            val cm = ColorMatrix().apply { setSaturation(sat) }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(cm)
                alpha = if (statusKey == "inactive") 205 else 225
            }
            Canvas(out).drawBitmap(source, 0f, 0f, paint)
            return out
        }

        val (tr, tg, tb) = when (statusKey) {
            "stopped" -> Triple(228f, 30f, 42f)
            "idle" -> Triple(245f, 165f, 16f)
            "expired" -> Triple(139f, 92f, 246f)
            else -> Triple(228f, 30f, 42f)
        }
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val blend = 0.78f
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = Color.alpha(c)
            if (a < 8) continue
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val gray = 0.299f * r + 0.587f * g + 0.114f * b
            val lum = gray / 255f
            val toneScale = 0.25f + 0.85f * lum
            val nr = (gray * (1f - blend) + (tr * toneScale) * blend).roundToInt().coerceIn(0, 255)
            val ng = (gray * (1f - blend) + (tg * toneScale) * blend).roundToInt().coerceIn(0, 255)
            val nb = (gray * (1f - blend) + (tb * toneScale) * blend).roundToInt().coerceIn(0, 255)
            pixels[i] = Color.argb(a, nr, ng, nb)
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun renderTopDownVehicleBitmap(
        iconType: VehicleIconType,
        primaryColor: Int,
        darkShade: Int,
        highlightColor: Int,
        sizePx: Int
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val w = sizePx.toFloat()
        val cx = w / 2f
        val s = w / 100f

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(72, 10, 18, 30)
            style = Paint.Style.FILL
        }
        val softShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(34, 10, 18, 30)
            style = Paint.Style.FILL
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx - 22f * s, 10f * s,
                cx + 22f * s, 90f * s,
                intArrayOf(highlightColor, primaryColor, darkShade),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val roofPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx, 25f * s,
                cx, 75f * s,
                intArrayOf(highlightColor, primaryColor),
                null,
                Shader.TileMode.CLAMP
            )
        }
        val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkShade
            style = Paint.Style.FILL
        }
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = highlightColor
            style = Paint.Style.FILL
        }
        val creasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.25f * s
            strokeCap = Paint.Cap.ROUND
        }
        val darkLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 10, 18, 28)
            style = Paint.Style.STROKE
            strokeWidth = 1.3f * s
            strokeCap = Paint.Cap.ROUND
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.0f * s
        }
        val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx - 14f * s, 20f * s,
                cx + 14f * s, 80f * s,
                intArrayOf(
                    Color.parseColor("#27394F"),
                    Color.parseColor("#0F172A"),
                    Color.parseColor("#1E293B")
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val glassGlarePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(68, 255, 255, 255)
            style = Paint.Style.FILL
        }
        val wheelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            style = Paint.Style.FILL
        }
        val wheelRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            style = Paint.Style.FILL
        }
        val headlightGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 254, 249, 195)
            style = Paint.Style.FILL
        }
        val headlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FEF9C3")
            style = Paint.Style.FILL
        }
        val taillightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF2D3A")
            style = Paint.Style.FILL
        }
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val redAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DC2626")
            style = Paint.Style.FILL
        }

        fun drawDropShadow(halfW: Float, topY: Float, botY: Float, rx: Float) {
            canvas.drawRoundRect(
                RectF(cx - (halfW + 1.8f) * s, (topY + 2.8f) * s, cx + (halfW + 1.8f) * s, (botY + 3.6f) * s),
                rx * s, rx * s, softShadowPaint
            )
            canvas.drawRoundRect(
                RectF(cx - (halfW + 0.5f) * s, (topY + 1.8f) * s, cx + (halfW + 0.5f) * s, (botY + 2.2f) * s),
                rx * s, rx * s, shadowPaint
            )
        }

        fun drawWheels(halfW: Float, frontY: Float, rearY: Float, wheelW: Float = 4.6f, wheelH: Float = 13.5f) {
            listOf(-halfW - 1.5f, halfW - wheelW + 1.5f).forEachIndexed { idx, dx ->
                val left = cx + dx * s
                val right = cx + (dx + wheelW) * s
                canvas.drawRoundRect(
                    RectF(left, frontY * s, right, (frontY + wheelH) * s),
                    2f * s, 2f * s, wheelPaint
                )
                canvas.drawRoundRect(
                    RectF(left, rearY * s, right, (rearY + wheelH) * s),
                    2f * s, 2f * s, wheelPaint
                )
                val rimX = if (idx == 0) left + 0.7f * s else right - 1.5f * s
                canvas.drawRect(rimX, (frontY + 3f) * s, rimX + 0.8f * s, (frontY + wheelH - 3f) * s, wheelRimPaint)
                canvas.drawRect(rimX, (rearY + 3f) * s, rimX + 0.8f * s, (rearY + wheelH - 3f) * s, wheelRimPaint)
            }
        }

        fun drawSideMirrors(halfW: Float, y: Float) {
            val leftMirror = Path().apply {
                moveTo((cx - halfW * s), y * s)
                lineTo((cx - (halfW + 4.4f) * s), (y + 1.8f) * s)
                lineTo((cx - (halfW + 4.2f) * s), (y + 5.2f) * s)
                lineTo((cx - halfW * s), (y + 4.2f) * s)
                close()
            }
            val rightMirror = Path().apply {
                moveTo((cx + halfW * s), y * s)
                lineTo((cx + (halfW + 4.4f) * s), (y + 1.8f) * s)
                lineTo((cx + (halfW + 4.2f) * s), (y + 5.2f) * s)
                lineTo((cx + halfW * s), (y + 4.2f) * s)
                close()
            }
            canvas.drawPath(leftMirror, bodyPaint)
            canvas.drawPath(leftMirror, darkLinePaint)
            canvas.drawPath(rightMirror, bodyPaint)
            canvas.drawPath(rightMirror, darkLinePaint)
        }

        fun drawLedHeadlights(halfW: Float, y: Float) {
            val lx = cx - (halfW - 4.6f) * s
            val rx = cx + (halfW - 4.6f) * s
            canvas.drawOval(RectF(lx - 3.6f * s, (y - 3.2f) * s, lx + 3.6f * s, (y + 2.4f) * s), headlightGlowPaint)
            canvas.drawOval(RectF(rx - 3.6f * s, (y - 3.2f) * s, rx + 3.6f * s, (y + 2.4f) * s), headlightGlowPaint)
            canvas.drawOval(RectF(lx - 2.3f * s, (y - 1.5f) * s, lx + 2.3f * s, (y + 1.5f) * s), headlightPaint)
            canvas.drawOval(RectF(rx - 2.3f * s, (y - 1.5f) * s, rx + 2.3f * s, (y + 1.5f) * s), headlightPaint)
        }

        fun drawTailLights(halfW: Float, y: Float) {
            val lx = cx - (halfW - 4.8f) * s
            val rx = cx + (halfW - 4.8f) * s
            canvas.drawRoundRect(
                RectF(lx - 3.4f * s, (y - 1.5f) * s, lx + 3.4f * s, (y + 1.4f) * s),
                1.2f * s, 1.2f * s, taillightPaint
            )
            canvas.drawRoundRect(
                RectF(rx - 3.4f * s, (y - 1.5f) * s, rx + 3.4f * s, (y + 1.4f) * s),
                1.2f * s, 1.2f * s, taillightPaint
            )
        }

        fun drawWindshieldGlare(x1: Float, y1: Float, x2: Float, y2: Float) {
            val glare = Path().apply {
                moveTo(x1, y1)
                lineTo(x1 + 5.5f * s, y1)
                lineTo(x2, y2)
                lineTo(x2 - 4.5f * s, y2)
                close()
            }
            canvas.drawPath(glare, glassGlarePaint)
        }

        when (iconType) {
            VehicleIconType.Car, VehicleIconType.SUV, VehicleIconType.Police -> {
                val isSuv = iconType == VehicleIconType.SUV
                val isPolice = iconType == VehicleIconType.Police
                val halfW = if (isSuv) 21.5f else 19.5f
                val topY = 7.5f
                val botY = 92.5f
                drawDropShadow(halfW, topY, botY, 10.5f)
                drawWheels(halfW, 17f, 69f)
                drawSideMirrors(halfW, 33f)

                val bodyRect = RectF(cx - halfW * s, topY * s, cx + halfW * s, botY * s)
                canvas.drawRoundRect(bodyRect, 10.5f * s, 10.5f * s, bodyPaint)
                canvas.drawRoundRect(bodyRect, 10.5f * s, 10.5f * s, strokePaint)

                canvas.drawLine(cx - 10f * s, 13f * s, cx - 12f * s, 28f * s, creasePaint)
                canvas.drawLine(cx + 10f * s, 13f * s, cx + 12f * s, 28f * s, creasePaint)

                val wsTop = 29f
                val wsBot = 43.5f
                val ws = Path().apply {
                    moveTo((cx - (halfW - 3.5f) * s), wsTop * s)
                    quadTo(cx, (wsTop - 2.4f) * s, (cx + (halfW - 3.5f) * s), wsTop * s)
                    lineTo((cx + (halfW - 5.5f) * s), wsBot * s)
                    lineTo((cx - (halfW - 5.5f) * s), wsBot * s)
                    close()
                }
                canvas.drawPath(ws, glassPaint)
                drawWindshieldGlare(cx - (halfW - 7f) * s, (wsTop + 0.6f) * s, cx - 2f * s, (wsBot - 0.6f) * s)

                val sideWinBot = if (isSuv) 78f else 72f
                canvas.drawRoundRect(
                    RectF(cx - (halfW - 2.3f) * s, 44f * s, cx - (halfW - 4.8f) * s, sideWinBot * s),
                    1.5f * s, 1.5f * s, glassPaint
                )
                canvas.drawRoundRect(
                    RectF(cx + (halfW - 4.8f) * s, 44f * s, cx + (halfW - 2.3f) * s, sideWinBot * s),
                    1.5f * s, 1.5f * s, glassPaint
                )

                val roofBot = if (isSuv) 74f else 67f
                val roofRect = RectF(cx - (halfW - 6.2f) * s, 45f * s, cx + (halfW - 6.2f) * s, roofBot * s)
                canvas.drawRoundRect(roofRect, 4.5f * s, 4.5f * s, if (isPolice) whitePaint else roofPaint)
                canvas.drawRoundRect(roofRect, 4.5f * s, 4.5f * s, creasePaint)
                if (isPolice) {
                    canvas.drawRoundRect(RectF(cx - 10.5f * s, 51f * s, cx - 1f * s, 56f * s), 1.8f * s, 1.8f * s, redAccentPaint)
                    canvas.drawRoundRect(
                        RectF(cx + 1f * s, 51f * s, cx + 10.5f * s, 56f * s),
                        1.8f * s, 1.8f * s,
                        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2563EB") }
                    )
                } else {
                    canvas.drawRoundRect(
                        RectF(cx - (halfW - 8.5f) * s, 48.5f * s, cx + (halfW - 8.5f) * s, 58f * s),
                        2.5f * s, 2.5f * s, glassPaint
                    )
                }
                if (isSuv) {
                    canvas.drawLine(cx - (halfW - 5.8f) * s, 46f * s, cx - (halfW - 5.8f) * s, 74f * s, darkLinePaint)
                    canvas.drawLine(cx + (halfW - 5.8f) * s, 46f * s, cx + (halfW - 5.8f) * s, 74f * s, darkLinePaint)
                }

                val rwTop = if (isSuv) 75.5f else 69f
                val rwBot = if (isSuv) 84.5f else 81f
                val rw = Path().apply {
                    moveTo((cx - (halfW - 5.8f) * s), rwTop * s)
                    lineTo((cx + (halfW - 5.8f) * s), rwTop * s)
                    lineTo((cx + (halfW - 4.2f) * s), rwBot * s)
                    quadTo(cx, (rwBot + 1.5f) * s, (cx - (halfW - 4.2f) * s), rwBot * s)
                    close()
                }
                canvas.drawPath(rw, glassPaint)

                drawLedHeadlights(halfW, 11.5f)
                drawTailLights(halfW, 89.2f)
            }

            VehicleIconType.Microbus, VehicleIconType.Bus -> {
                val isBus = iconType == VehicleIconType.Bus
                val halfW = if (isBus) 20.5f else 19f
                val topY = if (isBus) 4.5f else 7f
                val botY = if (isBus) 95.5f else 93f
                drawDropShadow(halfW, topY, botY, 7.8f)
                drawWheels(halfW, 16f, 70f)
                drawSideMirrors(halfW, topY + 6f)

                val bodyRect = RectF(cx - halfW * s, topY * s, cx + halfW * s, botY * s)
                canvas.drawRoundRect(bodyRect, 7.8f * s, 7.8f * s, bodyPaint)
                canvas.drawRoundRect(bodyRect, 7.8f * s, 7.8f * s, strokePaint)

                val wsRect = RectF(cx - (halfW - 3.2f) * s, (topY + 4.5f) * s, cx + (halfW - 3.2f) * s, (topY + 14.5f) * s)
                canvas.drawRoundRect(wsRect, 3.2f * s, 3.2f * s, glassPaint)
                drawWindshieldGlare(cx - (halfW - 6f) * s, (topY + 5f) * s, cx - 2f * s, (topY + 14f) * s)

                val roofBox = RectF(cx - (halfW - 5.8f) * s, (topY + 19f) * s, cx + (halfW - 5.8f) * s, (botY - 10f) * s)
                canvas.drawRoundRect(roofBox, 4.5f * s, 4.5f * s, roofPaint)
                canvas.drawRoundRect(roofBox, 4.5f * s, 4.5f * s, creasePaint)
                canvas.drawRoundRect(RectF(cx - 8.5f * s, 33f * s, cx + 8.5f * s, 46f * s), 2.5f * s, 2.5f * s, shadePaint)
                canvas.drawRoundRect(RectF(cx - 6.5f * s, 35.5f * s, cx + 6.5f * s, 43.5f * s), 1.5f * s, 1.5f * s, highlightPaint)
                if (isBus) {
                    canvas.drawRoundRect(RectF(cx - 8.5f * s, 56f * s, cx + 8.5f * s, 69f * s), 2.5f * s, 2.5f * s, shadePaint)
                    canvas.drawRoundRect(RectF(cx - 6.5f * s, 58.5f * s, cx + 6.5f * s, 66.5f * s), 1.5f * s, 1.5f * s, highlightPaint)
                }
                drawLedHeadlights(halfW, topY + 2.8f)
                drawTailLights(halfW, botY - 2.6f)
            }

            VehicleIconType.Pickup -> {
                val halfW = 19.5f
                drawDropShadow(halfW, 8f, 92f, 8.5f)
                drawWheels(halfW, 17f, 69f)
                drawSideMirrors(halfW, 29f)

                val bodyRect = RectF(cx - halfW * s, 8f * s, cx + halfW * s, 92f * s)
                canvas.drawRoundRect(bodyRect, 8.5f * s, 8.5f * s, bodyPaint)
                canvas.drawRoundRect(bodyRect, 8.5f * s, 8.5f * s, strokePaint)
                canvas.drawLine(cx - 9f * s, 13f * s, cx - 11f * s, 25f * s, creasePaint)
                canvas.drawLine(cx + 9f * s, 13f * s, cx + 11f * s, 25f * s, creasePaint)

                canvas.drawRoundRect(RectF(cx - 14.5f * s, 26f * s, cx + 14.5f * s, 38f * s), 3.2f * s, 3.2f * s, glassPaint)
                drawWindshieldGlare(cx - 11f * s, 26.5f * s, cx - 2f * s, 37.5f * s)
                canvas.drawRoundRect(RectF(cx - 12.5f * s, 40f * s, cx + 12.5f * s, 55f * s), 3.5f * s, 3.5f * s, roofPaint)
                val bed = RectF(cx - 14.8f * s, 58.5f * s, cx + 14.8f * s, 86.5f * s)
                canvas.drawRoundRect(bed, 3f * s, 3f * s, shadePaint)
                for (rx in listOf(-8f, 0f, 8f)) {
                    canvas.drawLine(cx + rx * s, 61f * s, cx + rx * s, 84f * s, darkLinePaint)
                }
                drawLedHeadlights(halfW, 11.8f)
                drawTailLights(halfW, 89.2f)
            }

            VehicleIconType.Truck, VehicleIconType.CoveredVan -> {
                val halfW = 20.5f
                drawDropShadow(halfW, 6.5f, 93.5f, 6f)
                drawWheels(halfW, 14f, 70f)
                drawSideMirrors(18.5f, 15f)

                val cabRect = RectF(cx - 18f * s, 6.5f * s, cx + 18f * s, 31.5f * s)
                canvas.drawRoundRect(cabRect, 6.5f * s, 6.5f * s, bodyPaint)
                canvas.drawRoundRect(cabRect, 6.5f * s, 6.5f * s, strokePaint)
                canvas.drawRoundRect(RectF(cx - 13.5f * s, 11f * s, cx + 13.5f * s, 19.5f * s), 2.5f * s, 2.5f * s, glassPaint)
                drawWindshieldGlare(cx - 10f * s, 11.5f * s, cx - 2f * s, 19f * s)

                val cargoRect = RectF(cx - halfW * s, 33.5f * s, cx + halfW * s, 93.5f * s)
                canvas.drawRoundRect(
                    cargoRect,
                    5f * s, 5f * s,
                    if (iconType == VehicleIconType.CoveredVan) bodyPaint else shadePaint
                )
                canvas.drawRoundRect(cargoRect, 5f * s, 5f * s, strokePaint)
                if (iconType == VehicleIconType.CoveredVan) {
                    for (rib in listOf(44f, 56f, 68f, 80f)) {
                        canvas.drawLine(cx - 16f * s, rib * s, cx + 16f * s, rib * s, creasePaint)
                        canvas.drawLine(cx - 16f * s, (rib + 1.5f) * s, cx + 16f * s, (rib + 1.5f) * s, darkLinePaint)
                    }
                } else {
                    canvas.drawRoundRect(RectF(cx - 14.5f * s, 39f * s, cx + 14.5f * s, 88f * s), 2.5f * s, 2.5f * s, roofPaint)
                }
                drawLedHeadlights(18f, 9.8f)
                drawTailLights(halfW, 91f)
            }

            VehicleIconType.Tanker -> {
                val halfW = 19.5f
                drawDropShadow(halfW, 6.5f, 93.5f, 10f)
                drawWheels(halfW, 15f, 71f)
                drawSideMirrors(17.5f, 14f)

                val cabRect = RectF(cx - 17f * s, 6.5f * s, cx + 17f * s, 29.5f * s)
                canvas.drawRoundRect(cabRect, 6f * s, 6f * s, bodyPaint)
                canvas.drawRoundRect(cabRect, 6f * s, 6f * s, strokePaint)
                canvas.drawRoundRect(RectF(cx - 12.5f * s, 10.5f * s, cx + 12.5f * s, 18f * s), 2.2f * s, 2.2f * s, glassPaint)

                val tankRect = RectF(cx - halfW * s, 31.5f * s, cx + halfW * s, 93.5f * s)
                canvas.drawRoundRect(tankRect, 17f * s, 17f * s, bodyPaint)
                canvas.drawRoundRect(tankRect, 17f * s, 17f * s, strokePaint)
                canvas.drawRoundRect(RectF(cx - 3.2f * s, 35f * s, cx + 3.2f * s, 90f * s), 3f * s, 3f * s, highlightPaint)
                canvas.drawCircle(cx, 50f * s, 4.8f * s, shadePaint)
                canvas.drawCircle(cx, 50f * s, 2.6f * s, highlightPaint)
                canvas.drawCircle(cx, 73f * s, 4.8f * s, shadePaint)
                canvas.drawCircle(cx, 73f * s, 2.6f * s, highlightPaint)
                drawLedHeadlights(17f, 9.5f)
                drawTailLights(16f, 91f)
            }

            VehicleIconType.Ambulance -> {
                val halfW = 20f
                drawDropShadow(halfW, 7.5f, 92.5f, 8.5f)
                drawWheels(halfW, 16.5f, 69.5f)
                drawSideMirrors(halfW, 24f)

                val bodyRect = RectF(cx - halfW * s, 7.5f * s, cx + halfW * s, 92.5f * s)
                canvas.drawRoundRect(bodyRect, 8.5f * s, 8.5f * s, bodyPaint)
                canvas.drawRoundRect(bodyRect, 8.5f * s, 8.5f * s, strokePaint)
                canvas.drawRoundRect(RectF(cx - 14.5f * s, 17.5f * s, cx + 14.5f * s, 28f * s), 3f * s, 3f * s, glassPaint)
                drawWindshieldGlare(cx - 11f * s, 18f * s, cx - 2f * s, 27.5f * s)

                canvas.drawRoundRect(RectF(cx - 12f * s, 31f * s, cx - 1f * s, 36f * s), 2f * s, 2f * s, redAccentPaint)
                canvas.drawRoundRect(
                    RectF(cx + 1f * s, 31f * s, cx + 12f * s, 36f * s),
                    2f * s, 2f * s,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2563EB") }
                )

                canvas.drawRoundRect(RectF(cx - 14.5f * s, 40f * s, cx + 14.5f * s, 81f * s), 4.5f * s, 4.5f * s, whitePaint)
                canvas.drawRect(cx - 3.2f * s, 49.5f * s, cx + 3.2f * s, 71.5f * s, redAccentPaint)
                canvas.drawRect(cx - 10.5f * s, 57.3f * s, cx + 10.5f * s, 63.7f * s, redAccentPaint)
                drawLedHeadlights(halfW, 11.2f)
                drawTailLights(halfW, 89.5f)
            }

            VehicleIconType.CNG, VehicleIconType.EasyBike, VehicleIconType.Leguna -> {
                val halfW = if (iconType == VehicleIconType.Leguna) 18f else 16.5f
                canvas.drawRoundRect(RectF(cx - 3.6f * s, 7f * s, cx + 3.6f * s, 22f * s), 2f * s, 2f * s, wheelPaint)
                drawWheels(halfW, 65f, 65f)
                val bodyPath = Path().apply {
                    moveTo(cx, 12f * s)
                    quadTo(cx + halfW * s, 19f * s, cx + halfW * s, 44f * s)
                    lineTo(cx + halfW * s, 87f * s)
                    quadTo(cx, 92f * s, cx - halfW * s, 87f * s)
                    lineTo(cx - halfW * s, 44f * s)
                    quadTo(cx - halfW * s, 19f * s, cx, 12f * s)
                    close()
                }
                canvas.drawPath(bodyPath, bodyPaint)
                canvas.drawPath(bodyPath, strokePaint)
                canvas.drawRoundRect(RectF(cx - 11.5f * s, 27f * s, cx + 11.5f * s, 36.5f * s), 3.5f * s, 3.5f * s, glassPaint)
                drawWindshieldGlare(cx - 8f * s, 27.5f * s, cx - 2f * s, 36f * s)
                val canopy = RectF(cx - 12.5f * s, 40f * s, cx + 12.5f * s, 79f * s)
                canvas.drawRoundRect(canopy, 5.5f * s, 5.5f * s, shadePaint)
                canvas.drawLine(cx - 10f * s, 52f * s, cx + 10f * s, 52f * s, creasePaint)
                canvas.drawLine(cx - 10f * s, 66f * s, cx + 10f * s, 66f * s, creasePaint)
                if (iconType == VehicleIconType.EasyBike) {
                    canvas.drawRoundRect(RectF(cx - 8f * s, 46f * s, cx + 8f * s, 72f * s), 3f * s, 3f * s, highlightPaint)
                }
                canvas.drawCircle(cx, 18f * s, 2.8f * s, headlightGlowPaint)
                canvas.drawCircle(cx, 18f * s, 1.8f * s, headlightPaint)
                drawTailLights(halfW - 2f, 84.5f)
            }

            VehicleIconType.Rickshaw -> {
                canvas.drawRoundRect(RectF(cx - 2.8f * s, 9f * s, cx + 2.8f * s, 29f * s), 1.5f * s, 1.5f * s, wheelPaint)
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1E293B")
                    strokeWidth = 3f * s
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(cx - 15.5f * s, 22f * s, cx + 15.5f * s, 22f * s, barPaint)
                drawWheels(18.5f, 64f, 64f, wheelW = 4.2f, wheelH = 22f)
                canvas.drawCircle(cx, 35f * s, 7.2f * s, shadePaint)
                canvas.drawCircle(cx, 35f * s, 3.2f * s, highlightPaint)
                val hoodRect = RectF(cx - 16.5f * s, 47f * s, cx + 16.5f * s, 85f * s)
                canvas.drawRoundRect(hoodRect, 8.5f * s, 8.5f * s, bodyPaint)
                canvas.drawRoundRect(hoodRect, 8.5f * s, 8.5f * s, strokePaint)
                canvas.drawRoundRect(RectF(cx - 12f * s, 53f * s, cx + 12f * s, 69f * s), 4.5f * s, 4.5f * s, roofPaint)
                canvas.drawLine(cx - 12f * s, 74f * s, cx + 12f * s, 74f * s, creasePaint)
            }

            VehicleIconType.Tractor -> {
                drawWheels(13.5f, 15f, 15f, wheelW = 4.5f, wheelH = 13f)
                drawWheels(23.5f, 55f, 55f, wheelW = 8.5f, wheelH = 25f)
                val hood = RectF(cx - 9.5f * s, 13f * s, cx + 9.5f * s, 54f * s)
                canvas.drawRoundRect(hood, 4.5f * s, 4.5f * s, bodyPaint)
                canvas.drawRoundRect(hood, 4.5f * s, 4.5f * s, strokePaint)
                for (g in listOf(22f, 28f, 34f)) {
                    canvas.drawLine(cx - 5f * s, g * s, cx + 5f * s, g * s, creasePaint)
                }
                val cab = RectF(cx - 15.5f * s, 54f * s, cx + 15.5f * s, 85f * s)
                canvas.drawRoundRect(cab, 5.5f * s, 5.5f * s, shadePaint)
                canvas.drawRoundRect(cab, 5.5f * s, 5.5f * s, strokePaint)
                canvas.drawRoundRect(RectF(cx - 10f * s, 60f * s, cx + 10f * s, 78f * s), 4f * s, 4f * s, glassPaint)
                drawLedHeadlights(9.5f, 16.5f)
            }

            VehicleIconType.Motorcycle, VehicleIconType.SportsBike, VehicleIconType.Scooter, VehicleIconType.Cycle -> {
                val isCycle = iconType == VehicleIconType.Cycle
                val wheelW = if (isCycle) 2.6f else 3.8f
                canvas.drawRoundRect(RectF(cx - wheelW * s, 7f * s, cx + wheelW * s, 26f * s), 2f * s, 2f * s, wheelPaint)
                canvas.drawRoundRect(RectF(cx - (wheelW + 0.5f) * s, 72f * s, cx + (wheelW + 0.5f) * s, 92f * s), 2f * s, 2f * s, wheelPaint)
                val barW = if (iconType == VehicleIconType.Scooter || isCycle) 16.5f else 19f
                canvas.drawRoundRect(RectF(cx - barW * s, 22.5f * s, cx + barW * s, 27.5f * s), 2.5f * s, 2.5f * s, wheelPaint)
                if (!isCycle) {
                    canvas.drawCircle(cx, 16f * s, 3.8f * s, headlightGlowPaint)
                    canvas.drawCircle(cx, 16f * s, 2.3f * s, headlightPaint)
                }

                val bodyW = when (iconType) {
                    VehicleIconType.SportsBike -> 11.8f
                    VehicleIconType.Scooter -> 12f
                    VehicleIconType.Cycle -> 5.2f
                    else -> 9.2f
                }
                val bikeBody = RectF(cx - bodyW * s, 18f * s, cx + bodyW * s, 81f * s)
                canvas.drawRoundRect(bikeBody, 7.5f * s, 7.5f * s, bodyPaint)
                canvas.drawRoundRect(bikeBody, 7.5f * s, 7.5f * s, strokePaint)
                if (!isCycle) {
                    canvas.drawRoundRect(RectF(cx - 6.8f * s, 27f * s, cx + 6.8f * s, 43f * s), 4.2f * s, 4.2f * s, roofPaint)
                }
                canvas.drawRoundRect(RectF(cx - (if (isCycle) 4.2f else 5.8f) * s, 47f * s, cx + (if (isCycle) 4.2f else 5.8f) * s, 75f * s), 4f * s, 4f * s, glassPaint)
                canvas.drawRoundRect(RectF(cx - 3.5f * s, 77f * s, cx + 3.5f * s, 80f * s), 1.5f * s, 1.5f * s, taillightPaint)
            }

            VehicleIconType.Boat -> {
                val hullPath = Path().apply {
                    moveTo(cx, 6f * s)
                    quadTo(cx + 22f * s, 28f * s, cx + 17.5f * s, 89f * s)
                    lineTo(cx - 17.5f * s, 89f * s)
                    quadTo(cx - 22f * s, 28f * s, cx, 6f * s)
                    close()
                }
                canvas.drawPath(hullPath, bodyPaint)
                canvas.drawPath(hullPath, strokePaint)
                canvas.drawRoundRect(RectF(cx - 10.5f * s, 31f * s, cx + 10.5f * s, 74f * s), 6f * s, 6f * s, roofPaint)
                canvas.drawRoundRect(RectF(cx - 8.5f * s, 37f * s, cx + 8.5f * s, 49f * s), 3f * s, 3f * s, glassPaint)
                canvas.drawRoundRect(RectF(cx - 9f * s, 87f * s, cx - 3f * s, 94f * s), 1.5f * s, 1.5f * s, wheelPaint)
                canvas.drawRoundRect(RectF(cx + 3f * s, 87f * s, cx + 9f * s, 94f * s), 1.5f * s, 1.5f * s, wheelPaint)
            }

            VehicleIconType.Person -> {
                val arrow = Path().apply {
                    moveTo(cx, 12f * s)
                    lineTo(cx + 10f * s, 28f * s)
                    lineTo(cx - 10f * s, 28f * s)
                    close()
                }
                canvas.drawPath(arrow, shadePaint)
                canvas.drawOval(RectF(cx - 22f * s, 36f * s, cx + 22f * s, 67f * s), bodyPaint)
                canvas.drawOval(RectF(cx - 22f * s, 36f * s, cx + 22f * s, 67f * s), strokePaint)
                canvas.drawCircle(cx, 51f * s, 10f * s, glassPaint)
                canvas.drawCircle(cx, 51f * s, 6.8f * s, highlightPaint)
            }
        }
        return bmp
    }

    /**
     * Renders an elevated 3D rear-chase navigation sprite (~38deg chase camera behind the vehicle)
     * matching the perspective and road presence of modern 3D turn-by-turn live tracking.
     */
    internal fun renderRearChaseVehicleBitmap(
        iconType: VehicleIconType,
        primaryColor: Int,
        darkShade: Int,
        highlightColor: Int,
        isBrakingOrRunning: Boolean = true,
        sizePx: Int = 180
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val w = sizePx.toFloat()
        val cx = w / 2f
        val s = w / 100f

        val softShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(66, 8, 15, 28)
            style = Paint.Style.FILL
        }
        val groundShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(128, 6, 11, 20)
            style = Paint.Style.FILL
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx - 26f * s, 14f * s,
                cx + 26f * s, 86f * s,
                intArrayOf(highlightColor, primaryColor, darkShade),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val rearHatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx, 44f * s,
                cx, 82f * s,
                intArrayOf(primaryColor, darkShade),
                null,
                Shader.TileMode.CLAMP
            )
        }
        val roofPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx, 12f * s,
                cx, 46f * s,
                intArrayOf(highlightColor, primaryColor),
                null,
                Shader.TileMode.CLAMP
            )
        }
        val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkShade
            style = Paint.Style.FILL
        }
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = highlightColor
            style = Paint.Style.FILL
        }
        val bumperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx, 72f * s,
                cx, 88f * s,
                intArrayOf(Color.parseColor("#334155"), Color.parseColor("#0F172A")),
                null,
                Shader.TileMode.CLAMP
            )
        }
        val tirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#090D16")
            style = Paint.Style.FILL
        }
        val tireRimHintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            style = Paint.Style.FILL
        }
        val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx - 18f * s, 32f * s,
                cx + 18f * s, 60f * s,
                intArrayOf(
                    Color.parseColor("#2B4159"),
                    Color.parseColor("#0B1220"),
                    Color.parseColor("#1E293B")
                ),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val glassGlarePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(74, 255, 255, 255)
            style = Paint.Style.FILL
        }
        val crispStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * s
            strokeJoin = Paint.Join.ROUND
        }
        val seamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(115, 10, 18, 30)
            style = Paint.Style.STROKE
            strokeWidth = 1.25f * s
            strokeCap = Paint.Cap.ROUND
        }
        val lightSeamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * s
            strokeCap = Paint.Cap.ROUND
        }
        val chromePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.FILL
        }
        val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val tailGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (isBrakingOrRunning) 150 else 80, 255, 42, 54)
            style = Paint.Style.FILL
        }
        val tailCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isBrakingOrRunning) Color.parseColor("#FF2438") else Color.parseColor("#B91C1C")
            style = Paint.Style.FILL
        }
        val tailLedAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FCA5A5")
            style = Paint.Style.FILL
        }
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val blueLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2563EB")
            style = Paint.Style.FILL
        }
        val amberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            style = Paint.Style.FILL
        }

        fun drawChaseShadow(halfW: Float, bottomY: Float = 89f) {
            canvas.drawOval(
                RectF(cx - (halfW + 6.5f) * s, (bottomY - 12f) * s, cx + (halfW + 6.5f) * s, (bottomY + 6.5f) * s),
                softShadowPaint
            )
            canvas.drawOval(
                RectF(cx - (halfW + 2.5f) * s, (bottomY - 8.5f) * s, cx + (halfW + 2.5f) * s, (bottomY + 3.2f) * s),
                groundShadowPaint
            )
        }

        fun drawRearTires(halfW: Float, topY: Float, botY: Float, tireW: Float = 7.2f) {
            val leftRect = RectF(cx - halfW * s, topY * s, cx - (halfW - tireW) * s, botY * s)
            val rightRect = RectF(cx + (halfW - tireW) * s, topY * s, cx + halfW * s, botY * s)
            canvas.drawRoundRect(leftRect, 2.8f * s, 2.8f * s, tirePaint)
            canvas.drawRoundRect(rightRect, 2.8f * s, 2.8f * s, tirePaint)
            canvas.drawRect(
                leftRect.centerX() - 0.9f * s, (topY + 2f) * s,
                leftRect.centerX() + 0.9f * s, (botY - 2f) * s,
                tireRimHintPaint
            )
            canvas.drawRect(
                rightRect.centerX() - 0.9f * s, (topY + 2f) * s,
                rightRect.centerX() + 0.9f * s, (botY - 2f) * s,
                tireRimHintPaint
            )
        }

        fun drawChaseMirrors(halfW: Float, y: Float) {
            val lMirror = Path().apply {
                moveTo(cx - halfW * s, y * s)
                lineTo(cx - (halfW + 5.8f) * s, (y - 1.2f) * s)
                lineTo(cx - (halfW + 5.4f) * s, (y + 3.2f) * s)
                lineTo(cx - (halfW - 0.5f) * s, (y + 3.8f) * s)
                close()
            }
            val rMirror = Path().apply {
                moveTo(cx + halfW * s, y * s)
                lineTo(cx + (halfW + 5.8f) * s, (y - 1.2f) * s)
                lineTo(cx + (halfW + 5.4f) * s, (y + 3.2f) * s)
                lineTo(cx + (halfW - 0.5f) * s, (y + 3.8f) * s)
                close()
            }
            canvas.drawPath(lMirror, bodyPaint)
            canvas.drawPath(lMirror, seamPaint)
            canvas.drawPath(rMirror, bodyPaint)
            canvas.drawPath(rMirror, seamPaint)
        }

        fun drawChaseTailLights(halfW: Float, yTop: Float, yBot: Float, clusterW: Float = 9.5f) {
            val inset = 2.6f
            val lx1 = cx - (halfW - inset) * s
            val lx2 = cx - (halfW - inset - clusterW) * s
            val rx1 = cx + (halfW - inset - clusterW) * s
            val rx2 = cx + (halfW - inset) * s

            canvas.drawRoundRect(
                RectF(lx1 - 2.2f * s, (yTop - 1.8f) * s, lx2 + 2.2f * s, (yBot + 1.8f) * s),
                3.5f * s, 3.5f * s, tailGlowPaint
            )
            canvas.drawRoundRect(
                RectF(rx1 - 2.2f * s, (yTop - 1.8f) * s, rx2 + 2.2f * s, (yBot + 1.8f) * s),
                3.5f * s, 3.5f * s, tailGlowPaint
            )
            val lCluster = RectF(lx1, yTop * s, lx2, yBot * s)
            val rCluster = RectF(rx1, yTop * s, rx2, yBot * s)
            canvas.drawRoundRect(lCluster, 2.4f * s, 2.4f * s, tailCorePaint)
            canvas.drawRoundRect(rCluster, 2.4f * s, 2.4f * s, tailCorePaint)
            canvas.drawRoundRect(
                RectF(lx1 + 1.5f * s, (yTop + 1.2f) * s, lx2 - 2.2f * s, (yTop + 2.6f) * s),
                1f * s, 1f * s, tailLedAccentPaint
            )
            canvas.drawRoundRect(
                RectF(rx1 + 2.2f * s, (yTop + 1.2f) * s, rx2 - 1.5f * s, (yTop + 2.6f) * s),
                1f * s, 1f * s, tailLedAccentPaint
            )
        }

        fun drawGlareStrip(x1: Float, y1: Float, x2: Float, y2: Float) {
            val glare = Path().apply {
                moveTo(x1, y1)
                lineTo(x1 + 6.5f * s, y1)
                lineTo(x2, y2)
                lineTo(x2 - 5.2f * s, y2)
                close()
            }
            canvas.drawPath(glare, glassGlarePaint)
        }

        when (iconType) {
            VehicleIconType.Car, VehicleIconType.SUV, VehicleIconType.Police -> {
                val isSuv = iconType == VehicleIconType.SUV
                val isPolice = iconType == VehicleIconType.Police
                val shoulderW = if (isSuv) 27.5f else 26.5f
                val rearW = if (isSuv) 28.5f else 27.5f
                val roofTopY = if (isSuv) 16f else 18f
                val roofTopW = if (isSuv) 18.5f else 17.5f
                val roofRearY = if (isSuv) 43.5f else 42f
                val roofRearW = if (isSuv) 21.5f else 20.5f

                drawChaseShadow(rearW, 88f)
                drawRearTires(rearW, 72f, 89f, tireW = 7.4f)
                drawChaseMirrors(shoulderW - 2.2f, 34.5f)

                // Hood/front peek beyond roof edge for 3D depth
                val hoodPeek = Path().apply {
                    moveTo(cx - (roofTopW - 1.8f) * s, (roofTopY - 3.2f) * s)
                    quadTo(cx, (roofTopY - 5.2f) * s, cx + (roofTopW - 1.8f) * s, (roofTopY - 3.2f) * s)
                    lineTo(cx + roofTopW * s, roofTopY * s)
                    lineTo(cx - roofTopW * s, roofTopY * s)
                    close()
                }
                canvas.drawPath(hoodPeek, bodyPaint)

                // Sculpted body shell (upper fenders -> wide rear shoulders -> bumper)
                val shell = Path().apply {
                    moveTo(cx - roofTopW * s, roofTopY * s)
                    lineTo(cx + roofTopW * s, roofTopY * s)
                    lineTo(cx + shoulderW * s, 46f * s)
                    lineTo(cx + rearW * s, 74f * s)
                    quadTo(cx, 81.5f * s, cx - rearW * s, 74f * s)
                    lineTo(cx - shoulderW * s, 46f * s)
                    close()
                }
                canvas.drawPath(shell, bodyPaint)
                canvas.drawPath(shell, crispStrokePaint)

                // Panoramic roof surface
                val roofPath = Path().apply {
                    moveTo(cx - (roofTopW - 1.5f) * s, (roofTopY + 1.2f) * s)
                    lineTo(cx + (roofTopW - 1.5f) * s, (roofTopY + 1.2f) * s)
                    lineTo(cx + roofRearW * s, roofRearY * s)
                    quadTo(cx, (roofRearY + 1.6f) * s, cx - roofRearW * s, roofRearY * s)
                    close()
                }
                canvas.drawPath(roofPath, if (isPolice) whitePaint else roofPaint)
                canvas.drawPath(roofPath, lightSeamPaint)

                if (isSuv) {
                    // Longitudinal silver/dark roof rails + shark-fin antenna
                    canvas.drawLine(cx - (roofTopW - 2.2f) * s, (roofTopY + 3f) * s, cx - (roofRearW - 2f) * s, (roofRearY - 1.5f) * s, seamPaint)
                    canvas.drawLine(cx + (roofTopW - 2.2f) * s, (roofTopY + 3f) * s, cx + (roofRearW - 2f) * s, (roofRearY - 1.5f) * s, seamPaint)
                    canvas.drawRoundRect(RectF(cx - 12f * s, 21f * s, cx + 12f * s, 34.5f * s), 2.5f * s, 2.5f * s, glassPaint)
                } else if (isPolice) {
                    // Emergency rooftop lightbar
                    canvas.drawRoundRect(RectF(cx - 13f * s, 27f * s, cx - 0.5f * s, 33f * s), 2f * s, 2f * s, tailCorePaint)
                    canvas.drawRoundRect(RectF(cx + 0.5f * s, 27f * s, cx + 13f * s, 33f * s), 2f * s, 2f * s, blueLightPaint)
                } else {
                    canvas.drawRoundRect(RectF(cx - 11.5f * s, 21.5f * s, cx + 11.5f * s, 33f * s), 2.5f * s, 2.5f * s, glassPaint)
                }
                // Shark-fin antenna at rear of roof
                val fin = Path().apply {
                    moveTo(cx, (roofRearY - 5.5f) * s)
                    lineTo(cx + 1.8f * s, (roofRearY - 1.2f) * s)
                    lineTo(cx - 1.8f * s, (roofRearY - 1.2f) * s)
                    close()
                }
                canvas.drawPath(fin, tirePaint)

                // Angled rear windshield
                val glassTopY = roofRearY + 1.2f
                val glassBotY = if (isSuv) 58.2f else 57f
                val rearGlass = Path().apply {
                    moveTo(cx - (roofRearW - 2.2f) * s, glassTopY * s)
                    lineTo(cx + (roofRearW - 2.2f) * s, glassTopY * s)
                    lineTo(cx + (shoulderW - 4.2f) * s, glassBotY * s)
                    quadTo(cx, (glassBotY + 1.8f) * s, cx - (shoulderW - 4.2f) * s, glassBotY * s)
                    close()
                }
                canvas.drawPath(rearGlass, glassPaint)
                drawGlareStrip(cx - 13f * s, (glassTopY + 0.6f) * s, cx - 2f * s, (glassBotY - 0.5f) * s)

                // High-mount 3rd brake LED bar right below rear spoiler
                canvas.drawRoundRect(
                    RectF(cx - 7.5f * s, (glassTopY + 0.5f) * s, cx + 7.5f * s, (glassTopY + 2.3f) * s),
                    1f * s, 1f * s, tailCorePaint
                )
                // Rear wiper arm
                canvas.drawLine(cx - 0.5f * s, glassBotY * s, cx + 8.5f * s, (glassBotY - 3.8f) * s, chromePaint)

                // Sculpted rear hatch panel
                val hatchRect = RectF(cx - (rearW - 3.8f) * s, (glassBotY + 1.8f) * s, cx + (rearW - 3.8f) * s, 74.5f * s)
                canvas.drawRoundRect(hatchRect, 4.5f * s, 4.5f * s, rearHatchPaint)
                canvas.drawLine(cx - 13f * s, 62.5f * s, cx + 13f * s, 62.5f * s, lightSeamPaint)

                // License plate pocket + white plate
                canvas.drawRoundRect(RectF(cx - 8.8f * s, 65.5f * s, cx + 8.8f * s, 71.8f * s), 1.6f * s, 1.6f * s, seamPaint)
                canvas.drawRoundRect(RectF(cx - 7.8f * s, 66.2f * s, cx + 7.8f * s, 71.1f * s), 1.2f * s, 1.2f * s, platePaint)
                canvas.drawCircle(cx, 63.6f * s, 1.3f * s, chromePaint)

                // Lower rugged dark bumper + silver skid plate + dual chrome exhaust tips
                val bumper = Path().apply {
                    moveTo(cx - (rearW - 1.2f) * s, 73.5f * s)
                    quadTo(cx, 76.8f * s, cx + (rearW - 1.2f) * s, 73.5f * s)
                    lineTo(cx + (rearW - 2.6f) * s, 81.8f * s)
                    quadTo(cx, 84.5f * s, cx - (rearW - 2.6f) * s, 81.8f * s)
                    close()
                }
                canvas.drawPath(bumper, bumperPaint)
                canvas.drawRoundRect(RectF(cx - 12f * s, 78.2f * s, cx + 12f * s, 81.5f * s), 1.5f * s, 1.5f * s, chromePaint)
                canvas.drawCircle(cx - 18f * s, 80.2f * s, 2.1f * s, chromePaint)
                canvas.drawCircle(cx - 18f * s, 80.2f * s, 1.2f * s, tirePaint)
                canvas.drawCircle(cx + 18f * s, 80.2f * s, 2.1f * s, chromePaint)
                canvas.drawCircle(cx + 18f * s, 80.2f * s, 1.2f * s, tirePaint)

                // Sharp LED tail light clusters
                drawChaseTailLights(rearW, 59.8f, 66.2f, clusterW = 10.2f)
            }

            VehicleIconType.Pickup -> {
                val halfW = 28f
                drawChaseShadow(halfW, 89f)
                drawRearTires(halfW, 71f, 89f, tireW = 7.8f)
                drawChaseMirrors(24.5f, 31f)

                // Forward cab + bed rim
                val cabRoof = Path().apply {
                    moveTo(cx - 19f * s, 15f * s)
                    lineTo(cx + 19f * s, 15f * s)
                    lineTo(cx + 22f * s, 35f * s)
                    lineTo(cx - 22f * s, 35f * s)
                    close()
                }
                canvas.drawPath(cabRoof, roofPaint)
                canvas.drawPath(cabRoof, crispStrokePaint)
                canvas.drawRoundRect(RectF(cx - 17f * s, 35.5f * s, cx + 17f * s, 44.5f * s), 2f * s, 2f * s, glassPaint)
                drawGlareStrip(cx - 11f * s, 36f * s, cx - 3f * s, 44f * s)

                // Bed interior peeking from elevated angle
                val bedBody = Path().apply {
                    moveTo(cx - 23.5f * s, 37f * s)
                    lineTo(cx + 23.5f * s, 37f * s)
                    lineTo(cx + halfW * s, 77f * s)
                    lineTo(cx - halfW * s, 77f * s)
                    close()
                }
                canvas.drawPath(bedBody, bodyPaint)
                canvas.drawPath(bedBody, crispStrokePaint)
                val bedFloor = Path().apply {
                    moveTo(cx - 19.5f * s, 45f * s)
                    lineTo(cx + 19.5f * s, 45f * s)
                    lineTo(cx + 22.5f * s, 58f * s)
                    lineTo(cx - 22.5f * s, 58f * s)
                    close()
                }
                canvas.drawPath(bedFloor, bumperPaint)

                // Tailgate
                val gate = RectF(cx - 25.5f * s, 58.5f * s, cx + 25.5f * s, 76f * s)
                canvas.drawRoundRect(gate, 3f * s, 3f * s, rearHatchPaint)
                canvas.drawRoundRect(RectF(cx - 4.5f * s, 60.5f * s, cx + 4.5f * s, 63f * s), 1f * s, 1f * s, chromePaint)
                canvas.drawRoundRect(RectF(cx - 7.5f * s, 66.5f * s, cx + 7.5f * s, 72f * s), 1.2f * s, 1.2f * s, platePaint)

                // Steel step bumper
                canvas.drawRoundRect(RectF(cx - (halfW - 1f) * s, 75.5f * s, cx + (halfW - 1f) * s, 83f * s), 2.5f * s, 2.5f * s, bumperPaint)
                drawChaseTailLights(halfW, 59.5f, 70f, clusterW = 5.6f)
            }

            VehicleIconType.Microbus, VehicleIconType.Bus -> {
                val isBus = iconType == VehicleIconType.Bus
                val topW = if (isBus) 24.5f else 22.5f
                val rearW = if (isBus) 27.5f else 26.5f
                drawChaseShadow(rearW, 89f)
                drawRearTires(rearW, 74f, 89f, tireW = 7f)
                drawChaseMirrors(topW + 1f, 22f)

                // Tall elevated roof + flat vertical rear wall
                val body = Path().apply {
                    moveTo(cx - topW * s, 12f * s)
                    lineTo(cx + topW * s, 12f * s)
                    lineTo(cx + rearW * s, 40f * s)
                    lineTo(cx + rearW * s, 81f * s)
                    quadTo(cx, 84f * s, cx - rearW * s, 81f * s)
                    lineTo(cx - rearW * s, 40f * s)
                    close()
                }
                canvas.drawPath(body, bodyPaint)
                canvas.drawPath(body, crispStrokePaint)

                // Long top roof cap with AC units
                val roof = Path().apply {
                    moveTo(cx - (topW - 1f) * s, 13.5f * s)
                    lineTo(cx + (topW - 1f) * s, 13.5f * s)
                    lineTo(cx + (rearW - 1.8f) * s, 36.5f * s)
                    lineTo(cx - (rearW - 1.8f) * s, 36.5f * s)
                    close()
                }
                canvas.drawPath(roof, roofPaint)
                canvas.drawRoundRect(RectF(cx - 10f * s, 18f * s, cx + 10f * s, 27f * s), 2.5f * s, 2.5f * s, shadePaint)
                canvas.drawRoundRect(RectF(cx - 7.5f * s, 19.8f * s, cx + 7.5f * s, 25.2f * s), 1.5f * s, 1.5f * s, highlightPaint)
                if (isBus) {
                    canvas.drawRoundRect(RectF(cx - 10f * s, 28.5f * s, cx + 10f * s, 34.5f * s), 2f * s, 2f * s, shadePaint)
                }

                // Tall rear glass
                canvas.drawRoundRect(RectF(cx - (rearW - 4.5f) * s, 39.5f * s, cx + (rearW - 4.5f) * s, 58f * s), 3f * s, 3f * s, glassPaint)
                drawGlareStrip(cx - 14f * s, 40f * s, cx - 3f * s, 57.5f * s)
                canvas.drawRoundRect(RectF(cx - 6f * s, 37.2f * s, cx + 6f * s, 39f * s), 1f * s, 1f * s, tailCorePaint)

                // License plate + bumper
                canvas.drawRoundRect(RectF(cx - 8f * s, 64f * s, cx + 8f * s, 70f * s), 1.2f * s, 1.2f * s, platePaint)
                canvas.drawRoundRect(RectF(cx - (rearW - 1.5f) * s, 75f * s, cx + (rearW - 1.5f) * s, 82.5f * s), 2.5f * s, 2.5f * s, bumperPaint)
                drawChaseTailLights(rearW, 60.5f, 71f, clusterW = 6.2f)
            }

            VehicleIconType.Truck, VehicleIconType.CoveredVan -> {
                val isVan = iconType == VehicleIconType.CoveredVan
                val topW = 26f
                val rearW = 28.5f
                drawChaseShadow(rearW, 89.5f)
                drawRearTires(rearW, 73f, 90f, tireW = 8.4f)
                drawChaseMirrors(topW - 1f, 20f)

                val cargo = Path().apply {
                    moveTo(cx - topW * s, 12f * s)
                    lineTo(cx + topW * s, 12f * s)
                    lineTo(cx + rearW * s, 31f * s)
                    lineTo(cx + rearW * s, 78.5f * s)
                    lineTo(cx - rearW * s, 78.5f * s)
                    lineTo(cx - rearW * s, 31f * s)
                    close()
                }
                canvas.drawPath(cargo, if (isVan) bodyPaint else rearHatchPaint)
                canvas.drawPath(cargo, crispStrokePaint)

                // Roof bevel seen from chase angle
                val boxTop = Path().apply {
                    moveTo(cx - (topW - 1f) * s, 13.5f * s)
                    lineTo(cx + (topW - 1f) * s, 13.5f * s)
                    lineTo(cx + (rearW - 1.5f) * s, 30.5f * s)
                    lineTo(cx - (rearW - 1.5f) * s, 30.5f * s)
                    close()
                }
                canvas.drawPath(boxTop, roofPaint)

                // Double rear cargo doors + center seam + twin vertical lock bars
                val doorFrame = RectF(cx - (rearW - 3.2f) * s, 33f * s, cx + (rearW - 3.2f) * s, 74.5f * s)
                canvas.drawRoundRect(doorFrame, 2f * s, 2f * s, if (isVan) rearHatchPaint else shadePaint)
                canvas.drawLine(cx, 33f * s, cx, 74.5f * s, seamPaint)
                canvas.drawLine(cx - 7f * s, 34f * s, cx - 7f * s, 73.5f * s, chromePaint)
                canvas.drawLine(cx + 7f * s, 34f * s, cx + 7f * s, 73.5f * s, chromePaint)

                // Lower steel safety bar & tail lamps
                canvas.drawRoundRect(RectF(cx - (rearW - 1f) * s, 76f * s, cx + (rearW - 1f) * s, 83f * s), 2f * s, 2f * s, bumperPaint)
                drawChaseTailLights(rearW, 76.5f, 81.5f, clusterW = 7.5f)
            }

            VehicleIconType.Tanker -> {
                val rearW = 28f
                drawChaseShadow(rearW, 89.5f)
                drawRearTires(rearW, 72f, 90f, tireW = 8.4f)
                drawChaseMirrors(23f, 22f)

                // Top cylinder barrel spine
                canvas.drawRoundRect(RectF(cx - 23.5f * s, 14f * s, cx + 23.5f * s, 54f * s), 18f * s, 18f * s, roofPaint)
                canvas.drawRoundRect(RectF(cx - 6f * s, 15.5f * s, cx + 6f * s, 40f * s), 3f * s, 3f * s, highlightPaint)

                // Domed oval tank rear bulkhead
                val tankEnd = RectF(cx - 26.5f * s, 31f * s, cx + 26.5f * s, 76f * s)
                canvas.drawOval(tankEnd, bodyPaint)
                canvas.drawOval(tankEnd, crispStrokePaint)
                canvas.drawOval(RectF(cx - 19f * s, 39f * s, cx + 19f * s, 68f * s), lightSeamPaint)

                // Rear ladder + valve box + bumper
                canvas.drawLine(cx - 4.2f * s, 32f * s, cx - 4.2f * s, 74f * s, chromePaint)
                canvas.drawLine(cx + 4.2f * s, 32f * s, cx + 4.2f * s, 74f * s, chromePaint)
                for (rungY in listOf(40f, 48f, 56f, 64f)) {
                    canvas.drawLine(cx - 4.2f * s, rungY * s, cx + 4.2f * s, rungY * s, chromePaint)
                }
                canvas.drawRoundRect(RectF(cx - (rearW - 1.5f) * s, 75.5f * s, cx + (rearW - 1.5f) * s, 83f * s), 2f * s, 2f * s, bumperPaint)
                drawChaseTailLights(rearW, 76.2f, 81.2f, clusterW = 7f)
            }

            VehicleIconType.Ambulance -> {
                val topW = 23.5f
                val rearW = 27.5f
                drawChaseShadow(rearW, 89f)
                drawRearTires(rearW, 73f, 89f, tireW = 7.4f)
                drawChaseMirrors(topW + 1f, 24f)

                val body = Path().apply {
                    moveTo(cx - topW * s, 13f * s)
                    lineTo(cx + topW * s, 13f * s)
                    lineTo(cx + rearW * s, 38f * s)
                    lineTo(cx + rearW * s, 81f * s)
                    lineTo(cx - rearW * s, 81f * s)
                    lineTo(cx - rearW * s, 38f * s)
                    close()
                }
                canvas.drawPath(body, bodyPaint)
                canvas.drawPath(body, crispStrokePaint)

                // White medical rear box & roof emergency lightbar
                canvas.drawRoundRect(RectF(cx - 14f * s, 22f * s, cx - 1f * s, 27.5f * s), 2f * s, 2f * s, tailCorePaint)
                canvas.drawRoundRect(RectF(cx + 1f * s, 22f * s, cx + 14f * s, 27.5f * s), 2f * s, 2f * s, blueLightPaint)

                canvas.drawRoundRect(RectF(cx - 21f * s, 39f * s, cx - 2.5f * s, 54f * s), 2.5f * s, 2.5f * s, glassPaint)
                canvas.drawRoundRect(RectF(cx + 2.5f * s, 39f * s, cx + 21f * s, 54f * s), 2.5f * s, 2.5f * s, glassPaint)
                canvas.drawRoundRect(RectF(cx - 18f * s, 56.5f * s, cx + 18f * s, 74f * s), 3f * s, 3f * s, whitePaint)
                // Red cross emblem
                canvas.drawRect(cx - 2.4f * s, 59.5f * s, cx + 2.4f * s, 71f * s, tailCorePaint)
                canvas.drawRect(cx - 6f * s, 63f * s, cx + 6f * s, 67.5f * s, tailCorePaint)

                canvas.drawRoundRect(RectF(cx - (rearW - 1.5f) * s, 75.5f * s, cx + (rearW - 1.5f) * s, 82.5f * s), 2f * s, 2f * s, bumperPaint)
                drawChaseTailLights(rearW, 60f, 70f, clusterW = 5.5f)
            }

            VehicleIconType.CNG, VehicleIconType.EasyBike, VehicleIconType.Leguna -> {
                val halfW = if (iconType == VehicleIconType.Leguna) 25.5f else 23.5f
                drawChaseShadow(halfW, 89f)
                drawRearTires(halfW, 71f, 89f, tireW = 6.2f)
                drawChaseMirrors(halfW - 4f, 31f)

                // Arched canvas canopy seen from elevated rear
                val hoodArch = Path().apply {
                    moveTo(cx - (halfW - 5.5f) * s, 22f * s)
                    quadTo(cx, 12.5f * s, cx + (halfW - 5.5f) * s, 22f * s)
                    lineTo(cx + halfW * s, 54f * s)
                    lineTo(cx - halfW * s, 54f * s)
                    close()
                }
                canvas.drawPath(hoodArch, bodyPaint)
                canvas.drawPath(hoodArch, crispStrokePaint)
                canvas.drawLine(cx - 15f * s, 27f * s, cx + 15f * s, 27f * s, lightSeamPaint)
                canvas.drawLine(cx - 17f * s, 35f * s, cx + 17f * s, 35f * s, lightSeamPaint)

                // Rear vinyl window cutout
                canvas.drawRoundRect(RectF(cx - 14.5f * s, 40f * s, cx + 14.5f * s, 52.5f * s), 3f * s, 3f * s, glassPaint)
                drawGlareStrip(cx - 10f * s, 40.5f * s, cx - 2f * s, 52f * s)

                // Rounded rear apron + license plate + tail lights
                val apron = Path().apply {
                    moveTo(cx - halfW * s, 54f * s)
                    lineTo(cx + halfW * s, 54f * s)
                    lineTo(cx + (halfW - 2f) * s, 79f * s)
                    quadTo(cx, 83.5f * s, cx - (halfW - 2f) * s, 79f * s)
                    close()
                }
                canvas.drawPath(apron, rearHatchPaint)
                canvas.drawPath(apron, crispStrokePaint)
                canvas.drawRoundRect(RectF(cx - 7.5f * s, 63.5f * s, cx + 7.5f * s, 70f * s), 1.4f * s, 1.4f * s, platePaint)
                canvas.drawRoundRect(RectF(cx - (halfW - 4f) * s, 76f * s, cx + (halfW - 4f) * s, 82f * s), 2f * s, 2f * s, bumperPaint)
                drawChaseTailLights(halfW - 1f, 59f, 66.5f, clusterW = 5.8f)
            }

            VehicleIconType.Motorcycle, VehicleIconType.SportsBike, VehicleIconType.Scooter, VehicleIconType.Cycle -> {
                val isCycle = iconType == VehicleIconType.Cycle
                val isScooter = iconType == VehicleIconType.Scooter
                val isSport = iconType == VehicleIconType.SportsBike
                drawChaseShadow(16f, 90f)

                // Wide rear tire grounded at bottom center
                val tireW = when {
                    isCycle -> 3.6f
                    isSport -> 7.6f
                    isScooter -> 6.4f
                    else -> 6.2f
                }
                canvas.drawRoundRect(RectF(cx - tireW * s, 61f * s, cx + tireW * s, 90f * s), 3.2f * s, 3.2f * s, tirePaint)

                // Handlebar grips & mirrors wide near shoulders
                val barW = if (isCycle || isScooter) 21f else 23f
                canvas.drawLine(cx - barW * s, 31f * s, cx + barW * s, 31f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1E293B")
                    strokeWidth = 3.2f * s
                    strokeCap = Paint.Cap.ROUND
                })
                canvas.drawCircle(cx - (barW - 1f) * s, 22f * s, 2.8f * s, tirePaint)
                canvas.drawCircle(cx + (barW - 1f) * s, 22f * s, 2.8f * s, tirePaint)

                // Rear cowl / fuel tank / saddle tapering forward & up
                val bodyW = when {
                    isCycle -> 6.5f
                    isScooter -> 15.5f
                    isSport -> 14.5f
                    else -> 12.5f
                }
                val bodyPath = Path().apply {
                    moveTo(cx - (bodyW * 0.65f) * s, 27f * s)
                    lineTo(cx + (bodyW * 0.65f) * s, 27f * s)
                    lineTo(cx + bodyW * s, 58f * s)
                    lineTo(cx + (bodyW * 0.6f) * s, 72f * s)
                    lineTo(cx - (bodyW * 0.6f) * s, 72f * s)
                    lineTo(cx - bodyW * s, 58f * s)
                    close()
                }
                canvas.drawPath(bodyPath, bodyPaint)
                canvas.drawPath(bodyPath, crispStrokePaint)

                // Saddle seat
                canvas.drawRoundRect(
                    RectF(cx - (bodyW * 0.52f) * s, 37f * s, cx + (bodyW * 0.52f) * s, 59f * s),
                    3.5f * s, 3.5f * s, glassPaint
                )

                // Exhaust muffler on right side (moto/scooter)
                if (!isCycle) {
                    canvas.drawRoundRect(RectF(cx + (tireW + 1.2f) * s, 68f * s, cx + (tireW + 5.2f) * s, 83f * s), 2f * s, 2f * s, chromePaint)
                }

                // Glowing tail lamp + license bracket
                canvas.drawRoundRect(RectF(cx - 5.5f * s, 58.5f * s, cx + 5.5f * s, 64f * s), 2f * s, 2f * s, tailGlowPaint)
                canvas.drawRoundRect(RectF(cx - 4.2f * s, 59.5f * s, cx + 4.2f * s, 63f * s), 1.5f * s, 1.5f * s, tailCorePaint)
                canvas.drawRoundRect(RectF(cx - 4.6f * s, 65.5f * s, cx + 4.6f * s, 71f * s), 1f * s, 1f * s, platePaint)
            }

            VehicleIconType.Rickshaw -> {
                drawChaseShadow(24f, 89f)
                drawRearTires(24.5f, 64f, 89f, tireW = 4.2f)
                val hood = Path().apply {
                    moveTo(cx - 19f * s, 26f * s)
                    quadTo(cx, 13f * s, cx + 19f * s, 26f * s)
                    lineTo(cx + 21f * s, 68f * s)
                    lineTo(cx - 21f * s, 68f * s)
                    close()
                }
                canvas.drawPath(hood, bodyPaint)
                canvas.drawPath(hood, crispStrokePaint)
                canvas.drawRoundRect(RectF(cx - 17f * s, 66f * s, cx + 17f * s, 78f * s), 3f * s, 3f * s, rearHatchPaint)
                canvas.drawRoundRect(RectF(cx - 10f * s, 71f * s, cx + 10f * s, 75f * s), 1.5f * s, 1.5f * s, tailCorePaint)
            }

            VehicleIconType.Tractor -> {
                drawChaseShadow(29f, 90f)
                // Huge tall wide lugged rear tractor tires
                drawRearTires(31f, 52f, 90f, tireW = 10.5f)
                val cab = Path().apply {
                    moveTo(cx - 18f * s, 16f * s)
                    lineTo(cx + 18f * s, 16f * s)
                    lineTo(cx + 20f * s, 56f * s)
                    lineTo(cx - 20f * s, 56f * s)
                    close()
                }
                canvas.drawPath(cab, bodyPaint)
                canvas.drawPath(cab, crispStrokePaint)
                canvas.drawRoundRect(RectF(cx - 14f * s, 33f * s, cx + 14f * s, 50f * s), 2.5f * s, 2.5f * s, glassPaint)
                canvas.drawRoundRect(RectF(cx - 13f * s, 57f * s, cx + 13f * s, 76f * s), 3f * s, 3f * s, shadePaint)
                canvas.drawRoundRect(RectF(cx - 4f * s, 74f * s, cx + 4f * s, 83f * s), 1.5f * s, 1.5f * s, bumperPaint)
                drawChaseTailLights(20f, 57f, 62f, clusterW = 5f)
            }

            VehicleIconType.Boat -> {
                drawChaseShadow(25f, 89f)
                val hull = Path().apply {
                    moveTo(cx - 12f * s, 13f * s)
                    lineTo(cx + 12f * s, 13f * s)
                    lineTo(cx + 25f * s, 68f * s)
                    lineTo(cx + 20f * s, 83f * s)
                    lineTo(cx - 20f * s, 83f * s)
                    lineTo(cx - 25f * s, 68f * s)
                    close()
                }
                canvas.drawPath(hull, bodyPaint)
                canvas.drawPath(hull, crispStrokePaint)
                canvas.drawRoundRect(RectF(cx - 12f * s, 32f * s, cx + 12f * s, 55f * s), 4f * s, 4f * s, glassPaint)
                canvas.drawRoundRect(RectF(cx - 11f * s, 76f * s, cx - 3.5f * s, 89f * s), 2f * s, 2f * s, tirePaint)
                canvas.drawRoundRect(RectF(cx + 3.5f * s, 76f * s, cx + 11f * s, 89f * s), 2f * s, 2f * s, tirePaint)
            }

            VehicleIconType.Person -> {
                drawChaseShadow(18f, 84f)
                val puck = Path().apply {
                    moveTo(cx, 18f * s)
                    lineTo(cx + 20f * s, 72f * s)
                    quadTo(cx, 62f * s, cx - 20f * s, 72f * s)
                    close()
                }
                canvas.drawPath(puck, bodyPaint)
                canvas.drawPath(puck, crispStrokePaint)
                canvas.drawCircle(cx, 48f * s, 7.5f * s, amberPaint)
            }
        }
        return bmp
    }
}

@Composable
fun VehicleTypeTopDownIcon(
    iconType: VehicleIconType,
    modifier: Modifier = Modifier,
    statusKey: String = "moving",
    customIconDataUri: String? = null
) {
    val context = LocalContext.current
    VehicleSpriteRenderer.init(context)
    val imageBitmap = remember(iconType.key, statusKey, customIconDataUri) {
        VehicleSpriteRenderer.getStatusPreviewBitmap(
            iconType = iconType,
            statusKey = statusKey,
            customIconDataUri = customIconDataUri
        ).asImageBitmap()
    }
    Image(
        bitmap = imageBitmap,
        contentDescription = iconType.label,
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}
