package com.example.data

import android.content.Context
import android.os.SystemClock
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class CrashLogEntry(
    val timestampMillis: Long,
    val isFatal: Boolean,
    val source: String,
    val message: String,
    val stackTrace: String,
    val screenContext: String,
    val memorySummary: String
)

data class PerformanceSnapshot(
    val coldStartDurationMs: Long = 0L,
    val initialFleetLoadMs: Long = 0L,
    val avgApiLatencyMs: Long = 0L,
    val lastApiLatencyMs: Long = 0L,
    val totalApiCalls: Long = 0L,
    val coalescedCallsSaved: Long = 0L,
    val cacheHits: Long = 0L,
    val failedApiCalls: Long = 0L,
    val consecutiveFailures: Int = 0,
    val backoffDelayMs: Long = 0L,
    val isWeakNetwork: Boolean = false,
    val trackedVehicleCount: Int = 0,
    val movingVehicleCount: Int = 0,
    val heapUsedMb: Long = 0L,
    val heapMaxMb: Long = 0L,
    val slowFrameCount: Long = 0L,
    val activeScreen: String = "Home",
    val recentCrashCount: Int = 0
)

object AppTelemetryMonitor {

    private const val PREFS_NAME = "vipgps_telemetry_crash_logs"
    private const val KEY_CRASH_LOGS = "crash_logs_json"
    private const val KEY_LAST_VERSION_CODE = "last_seen_version_code"
    private const val MAX_CRASH_ENTRIES = 15
    private const val MAX_STACKTRACE_CHARS = 1800

    private val initialized = AtomicBoolean(false)
    private val crashHandlerInstalled = AtomicBoolean(false)
    private val firstFrameMarked = AtomicBoolean(false)
    private val initialFleetMarked = AtomicBoolean(false)

    @Volatile
    private var appContextRef: Context? = null

    private fun safeElapsedRealtime(): Long = runCatching {
        SystemClock.elapsedRealtime()
    }.getOrElse {
        System.nanoTime() / 1_000_000L
    }

    @Volatile
    private var processStartElapsedMs: Long = safeElapsedRealtime()

    @Volatile
    private var activeScreenName: String = "Home"

    private val apiDurationSumMs = AtomicLong(0L)
    private val apiCompletedCount = AtomicLong(0L)
    private val totalApiCallsCount = AtomicLong(0L)
    private val coalescedCount = AtomicLong(0L)
    private val cacheHitsCount = AtomicLong(0L)
    private val failedApiCallsCount = AtomicLong(0L)
    private val slowFramesCount = AtomicLong(0L)

    @Volatile
    private var lastNonFatalMs: Long = 0L

    @Volatile
    private var lastHeapSampleElapsedMs: Long = 0L

    @Volatile
    private var cachedHeapMb: Pair<Long, Long> = 0L to 0L

    private val telemetryIoExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "vipgps-telemetry-io").apply { isDaemon = true }
    }

    private val _snapshot = MutableStateFlow(PerformanceSnapshot())
    val snapshot: StateFlow<PerformanceSnapshot> = _snapshot.asStateFlow()

    private val _crashLogs = MutableStateFlow<List<CrashLogEntry>>(emptyList())
    val crashLogs: StateFlow<List<CrashLogEntry>> = _crashLogs.asStateFlow()

    private val logDateFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    }

    fun onApplicationCreated(context: Context) {
        val appCtx = runCatching { context.applicationContext ?: context }.getOrDefault(context)
        appContextRef = appCtx
        if (initialized.compareAndSet(false, true)) {
            processStartElapsedMs = safeElapsedRealtime()
            runCatching { resetCrashLogsOnAppUpgrade(appCtx) }
            runCatching { installCrashHandler(appCtx) }
            runCatching { refreshHeapAndCrashCount(appCtx) }
        }
    }

    private fun resetCrashLogsOnAppUpgrade(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previousVersion = runCatching { prefs.getInt(KEY_LAST_VERSION_CODE, 0) }.getOrDefault(0)
        if (previousVersion in 1 until BuildConfig.VERSION_CODE) {
            prefs.edit()
                .remove(KEY_CRASH_LOGS)
                .putInt(KEY_LAST_VERSION_CODE, BuildConfig.VERSION_CODE)
                .apply()
            _crashLogs.value = emptyList()
            _snapshot.update { it.copy(recentCrashCount = 0) }
        } else if (previousVersion != BuildConfig.VERSION_CODE) {
            prefs.edit()
                .putInt(KEY_LAST_VERSION_CODE, BuildConfig.VERSION_CODE)
                .apply()
        }
    }

    fun installCrashHandler(context: Context) {
        if (!crashHandlerInstalled.compareAndSet(false, true)) return
        val appCtx = context.applicationContext
        appContextRef = appCtx
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                persistCrashLog(
                    context = appCtx,
                    entry = CrashLogEntry(
                        timestampMillis = System.currentTimeMillis(),
                        isFatal = true,
                        source = "Thread:${thread.name}",
                        message = throwable.message ?: throwable.javaClass.simpleName,
                        stackTrace = formatStackTrace(throwable),
                        screenContext = activeScreenName,
                        memorySummary = readHeapSummaryString()
                    ),
                    synchronous = true
                )
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun markFirstFrameRendered() {
        if (!firstFrameMarked.compareAndSet(false, true)) return
        val elapsed = (safeElapsedRealtime() - processStartElapsedMs).coerceAtLeast(1L)
        val (usedMb, maxMb) = readHeapMb()
        _snapshot.update { curr ->
            curr.copy(
                coldStartDurationMs = elapsed,
                heapUsedMb = usedMb,
                heapMaxMb = maxMb
            )
        }
    }

    fun markInitialFleetLoaded() {
        if (!initialFleetMarked.compareAndSet(false, true)) return
        val elapsed = (safeElapsedRealtime() - processStartElapsedMs).coerceAtLeast(1L)
        _snapshot.update { curr ->
            curr.copy(initialFleetLoadMs = elapsed)
        }
    }

    fun updateActiveScreen(screen: String) {
        activeScreenName = screen
        _snapshot.update { curr ->
            if (curr.activeScreen == screen) curr else curr.copy(activeScreen = screen)
        }
    }

    fun recordApiMetric(
        durationMs: Long,
        success: Boolean,
        fromCache: Boolean = false
    ) {
        val total = totalApiCallsCount.incrementAndGet()
        val hits = if (fromCache) cacheHitsCount.incrementAndGet() else cacheHitsCount.get()
        val fails = if (!success) failedApiCallsCount.incrementAndGet() else failedApiCallsCount.get()
        val completed = apiCompletedCount.incrementAndGet()
        val sum = apiDurationSumMs.addAndGet(durationMs.coerceAtLeast(0L))
        val avg = if (completed > 0L) sum / completed else 0L
        val (usedMb, maxMb) = readHeapMbThrottled()
        _snapshot.update { curr ->
            curr.copy(
                avgApiLatencyMs = avg,
                lastApiLatencyMs = durationMs.coerceAtLeast(0L),
                totalApiCalls = total,
                cacheHits = hits,
                failedApiCalls = fails,
                heapUsedMb = usedMb,
                heapMaxMb = maxMb
            )
        }
    }

    fun recordCoalescedCall() {
        val saved = coalescedCount.incrementAndGet()
        if (saved == 1L || saved % 4L == 0L) {
            _snapshot.update { curr ->
                curr.copy(coalescedCallsSaved = saved)
            }
        }
    }

    fun recordSlowFrame() {
        val slow = slowFramesCount.incrementAndGet()
        if (slow == 1L || slow % 5L == 0L) {
            _snapshot.update { curr ->
                curr.copy(slowFrameCount = slow)
            }
        }
    }

    fun updateFleetState(
        trackedCount: Int,
        movingCount: Int,
        consecutiveFailures: Int,
        backoffDelayMs: Long
    ) {
        val (usedMb, maxMb) = readHeapMbThrottled()
        _snapshot.update { curr ->
            if (curr.trackedVehicleCount == trackedCount &&
                curr.movingVehicleCount == movingCount &&
                curr.consecutiveFailures == consecutiveFailures &&
                curr.backoffDelayMs == backoffDelayMs &&
                curr.heapUsedMb == usedMb
            ) {
                curr
            } else {
                curr.copy(
                    trackedVehicleCount = trackedCount,
                    movingVehicleCount = movingCount,
                    consecutiveFailures = consecutiveFailures,
                    backoffDelayMs = backoffDelayMs,
                    isWeakNetwork = consecutiveFailures >= 2 || curr.lastApiLatencyMs >= 4_500L,
                    heapUsedMb = usedMb,
                    heapMaxMb = maxMb
                )
            }
        }
    }

    fun refreshSnapshot() {
        val ctx = appContextRef ?: return
        refreshHeapAndCrashCount(ctx)
    }

    fun recordNonFatalError(
        source: String,
        throwable: Throwable? = null,
        detail: String? = null
    ) {
        val ctx = appContextRef ?: return
        val now = System.currentTimeMillis()
        // Avoid spamming crash log storage during sustained offline windows
        if (now - lastNonFatalMs < 8_000L) return
        lastNonFatalMs = now

        val msg = detail ?: throwable?.message ?: throwable?.javaClass?.simpleName ?: "Unknown error"
        val trace = throwable?.let(::formatStackTrace) ?: ""
        val memSummary = readHeapSummaryString()
        val entry = CrashLogEntry(
            timestampMillis = now,
            isFatal = false,
            source = source.take(80),
            message = msg.take(240),
            stackTrace = trace,
            screenContext = activeScreenName,
            memorySummary = memSummary
        )
        telemetryIoExecutor.execute {
            persistCrashLog(
                context = ctx,
                entry = entry,
                synchronous = true
            )
        }
    }

    fun coroutineExceptionHandler(source: String): CoroutineExceptionHandler =
        CoroutineExceptionHandler { _, throwable ->
            if (throwable is CancellationException) return@CoroutineExceptionHandler
            runCatching { recordNonFatalError(source, throwable) }
        }

    fun clearCrashLogs(context: Context? = appContextRef) {
        val ctx = context?.applicationContext ?: return
        runCatching {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_CRASH_LOGS)
                .apply()
        }
        _crashLogs.value = emptyList()
        _snapshot.update { it.copy(recentCrashCount = 0) }
    }

    fun loadCrashLogs(context: Context? = appContextRef): List<CrashLogEntry> {
        val ctx = context?.applicationContext ?: return emptyList()
        val prefs = runCatching {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull() ?: return emptyList()
        val raw = runCatching {
            prefs.getString(KEY_CRASH_LOGS, null)
        }.onFailure {
            runCatching { prefs.edit().remove(KEY_CRASH_LOGS).apply() }
        }.getOrNull() ?: return emptyList()
        return parseCrashLogsJson(raw).also { parsed ->
            _crashLogs.value = parsed
            _snapshot.update { it.copy(recentCrashCount = parsed.size) }
        }
    }

    fun buildDiagnosticsReportText(context: Context? = appContextRef): String {
        val snap = _snapshot.value
        val logs = if (_crashLogs.value.isEmpty() && context != null) {
            loadCrashLogs(context)
        } else {
            _crashLogs.value
        }
        val fmt = logDateFmt.get() ?: SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return buildString {
            appendLine("=== VIP GPS Performance & Diagnostics ===")
            appendLine("Cold Start: ${snap.coldStartDurationMs} ms")
            appendLine("Initial Fleet Ready: ${snap.initialFleetLoadMs} ms")
            appendLine("Heap RAM: ${snap.heapUsedMb} MB / ${snap.heapMaxMb} MB")
            appendLine("Tracked Vehicles: ${snap.trackedVehicleCount} (Moving: ${snap.movingVehicleCount})")
            appendLine("API Calls: ${snap.totalApiCalls} | Avg: ${snap.avgApiLatencyMs} ms | Last: ${snap.lastApiLatencyMs} ms")
            appendLine("Cache Hits: ${snap.cacheHits} | Dedup Saved: ${snap.coalescedCallsSaved} | Failures: ${snap.failedApiCalls}")
            appendLine("Network Mode: ${if (snap.isWeakNetwork) "Weak / Backoff (${snap.backoffDelayMs} ms)" else "Normal"}")
            appendLine("Slow Frames: ${snap.slowFrameCount}")
            appendLine("Crash & Error Logs (${logs.size}):")
            logs.take(10).forEach { entry ->
                val kind = if (entry.isFatal) "CRASH" else "WARN"
                val ts = fmt.format(Date(entry.timestampMillis))
                appendLine("[$kind] $ts (${entry.source} @ ${entry.screenContext}) - ${entry.message} [${entry.memorySummary}]")
                if (entry.stackTrace.isNotBlank()) {
                    appendLine(entry.stackTrace.lines().take(5).joinToString("\n"))
                }
            }
        }
    }

    private fun refreshHeapAndCrashCount(context: Context) {
        val logs = runCatching { loadCrashLogs(context) }.getOrDefault(emptyList())
        val (usedMb, maxMb) = readHeapMb()
        _snapshot.update { curr ->
            curr.copy(
                heapUsedMb = usedMb,
                heapMaxMb = maxMb,
                recentCrashCount = logs.size
            )
        }
    }

    private fun persistCrashLog(
        context: Context,
        entry: CrashLogEntry,
        synchronous: Boolean
    ) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val existing = runCatching {
                prefs.getString(KEY_CRASH_LOGS, null)?.let(::parseCrashLogsJson)
            }.getOrNull().orEmpty()
            val updated = (listOf(entry) + existing).take(MAX_CRASH_ENTRIES)
            val serialized = serializeCrashLogsJson(updated)
            val editor = prefs.edit().putString(KEY_CRASH_LOGS, serialized)
            if (synchronous) {
                editor.commit()
            } else {
                editor.apply()
            }
            _crashLogs.value = updated
            _snapshot.update { it.copy(recentCrashCount = updated.size) }
        }
    }

    internal fun serializeCrashLogsJson(entries: List<CrashLogEntry>): String {
        val limited = entries.take(MAX_CRASH_ENTRIES)
        val sb = StringBuilder(limited.size * 256 + 16)
        sb.append('[')
        limited.forEachIndexed { idx, e ->
            if (idx > 0) sb.append(',')
            sb.append('{')
            sb.append("\"ts\":").append(e.timestampMillis).append(',')
            sb.append("\"fatal\":").append(e.isFatal).append(',')
            sb.append("\"src\":").append(escapeJsonString(e.source)).append(',')
            sb.append("\"msg\":").append(escapeJsonString(e.message)).append(',')
            sb.append("\"st\":").append(escapeJsonString(e.stackTrace)).append(',')
            sb.append("\"scr\":").append(escapeJsonString(e.screenContext)).append(',')
            sb.append("\"mem\":").append(escapeJsonString(e.memorySummary))
            sb.append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    private fun escapeJsonString(value: String): String {
        val sb = StringBuilder(value.length + 8)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch < ' ') {
                    sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    internal fun parseCrashLogsJson(raw: String): List<CrashLogEntry> = runCatching {
        val arr = JSONArray(raw)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    CrashLogEntry(
                        timestampMillis = o.optLong("ts"),
                        isFatal = o.optBoolean("fatal", false),
                        source = o.optString("src"),
                        message = o.optString("msg"),
                        stackTrace = o.optString("st"),
                        screenContext = o.optString("scr"),
                        memorySummary = o.optString("mem")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun formatStackTrace(t: Throwable): String {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        val text = sw.toString()
        return if (text.length > MAX_STACKTRACE_CHARS) text.take(MAX_STACKTRACE_CHARS) else text
    }

    private fun readHeapMbThrottled(): Pair<Long, Long> {
        val now = safeElapsedRealtime()
        val cached = cachedHeapMb
        if (cached.second > 0L && (now - lastHeapSampleElapsedMs) < 2_000L) {
            return cached
        }
        return readHeapMb().also {
            cachedHeapMb = it
            lastHeapSampleElapsedMs = now
        }
    }

    private fun readHeapMb(): Pair<Long, Long> {
        val rt = Runtime.getRuntime()
        val used = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L) / (1024L * 1024L)
        val max = rt.maxMemory().coerceAtLeast(1L) / (1024L * 1024L)
        return used to max
    }

    private fun readHeapSummaryString(): String {
        val (used, max) = readHeapMb()
        return "${used}MB/${max}MB"
    }
}

object PerformanceUtils {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /**
     * Zero-allocation equirectangular / Haversine fast distance calculation in meters.
     * Avoids allocating FloatArray(1) inside Android's Location.distanceBetween on tight fleet loops.
     */
    fun fastDistanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        if (!lat1.isFinite() || !lng1.isFinite() || !lat2.isFinite() || !lng2.isFinite()) return 0f
        if (lat1 == lat2 && lng1 == lng2) return 0f
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lng2 - lng1)
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val sinLat = sin(dLat * 0.5)
        val sinLon = sin(dLon * 0.5)
        val a = sinLat * sinLat + cos(phi1) * cos(phi2) * sinLon * sinLon
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return (EARTH_RADIUS_METERS * c).toFloat()
    }

    /**
     * Adaptive exponential polling interval under weak/failing network conditions.
     * Avoids hammering sockets when internet is down or timing out.
     */
    fun computeAdaptivePollDelayMs(
        baseDelayMs: Long,
        consecutiveFailures: Int,
        maxBackoffMs: Long = 16_000L
    ): Long {
        if (consecutiveFailures <= 0) return baseDelayMs
        val shift = (consecutiveFailures - 1).coerceIn(0, 4)
        val multiplier = 1L shl shift
        val backedOff = 2_000L * multiplier
        return maxOf(baseDelayMs, backedOff).coerceAtMost(maxBackoffMs)
    }

    /**
     * Evicts oldest keys if a ConcurrentHashMap exceeds [maxEntries].
     */
    fun <K, V> enforceMapCapacity(map: MutableMap<K, V>, maxEntries: Int) {
        if (map.size <= maxEntries) return
        val toRemove = (map.size - maxEntries) + (maxEntries / 10).coerceAtLeast(1)
        val iter = map.keys.iterator()
        var removed = 0
        while (iter.hasNext() && removed < toRemove) {
            iter.next()
            iter.remove()
            removed++
        }
    }

    fun computeVehicleDiffSignature(
        vehicles: List<FleetVehicle>,
        focusedVehicleId: Long?,
        trails: Map<Long, List<Pair<Double, Double>>>
    ): Long {
        var hash = 17L
        hash = 31L * hash + (focusedVehicleId ?: -1L)
        hash = 31L * hash + vehicles.size
        for (v in vehicles) {
            if (v.latitude == 0.0 && v.longitude == 0.0) continue
            hash = 31L * hash + v.id
            hash = 31L * hash + (v.latitude * 1_000_000.0).roundToInt()
            hash = 31L * hash + (v.longitude * 1_000_000.0).roundToInt()
            hash = 31L * hash + v.speedKmh
            hash = 31L * hash + v.courseDegrees.toInt()
            hash = 31L * hash + v.status.ordinal
            hash = 31L * hash + v.iconTypeKey.hashCode()
            hash = 31L * hash + (v.customIconDataUri?.hashCode() ?: 0)
            hash = 31L * hash + (if (v.isOffline) 1 else 0) + (if (v.isExpired) 2 else 0) + (if (v.isInactive) 4 else 0)
            hash = 31L * hash + (v.todayMileageKm?.let { (it * 100).roundToInt() } ?: -1)
            hash = 31L * hash + v.address.hashCode()
            val t = trails[v.id]
            hash = 31L * hash + (t?.size ?: 0)
        }
        return hash
    }
}
