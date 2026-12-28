package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class NotificationHistoryStore(context: Context) {

    private val appContext = context.applicationContext

    private val prefs: android.content.SharedPreferences? by lazy {
        runCatching {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()
    }

    private fun readAtomicFile(fileName: String): String? = runCatching {
        val f = File(appContext.filesDir, fileName)
        if (!f.exists() || !f.isFile) null else f.readText(Charsets.UTF_8)
    }.getOrNull()

    private fun writeAtomicFile(fileName: String, content: String) {
        runCatching {
            val f = File(appContext.filesDir, fileName)
            f.parentFile?.let { if (!it.exists()) it.mkdirs() }
            val tmp = File(f.parentFile, "$fileName.tmp")
            tmp.writeText(content, Charsets.UTF_8)
            if (!tmp.renameTo(f)) {
                f.writeText(content, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun deleteAtomicFile(fileName: String) {
        runCatching {
            val f = File(appContext.filesDir, fileName)
            if (f.exists()) f.delete()
            val tmp = File(f.parentFile, "$fileName.tmp")
            if (tmp.exists()) tmp.delete()
        }
    }

    private val lock = Any()
    private val items = mutableListOf<NotificationHistoryItem>()
    private val dedupTimestamps = mutableMapOf<String, Long>()

    private val _historyFlow = MutableStateFlow<List<NotificationHistoryItem>>(emptyList())
    val historyFlow: StateFlow<List<NotificationHistoryItem>> = _historyFlow.asStateFlow()

    init {
        synchronized(lock) {
            runCatching { loadFromDiskLocked() }
            _historyFlow.value = items.toList()
        }
    }

    /**
     * Checks whether an event with [dedupKey] has already been processed within [windowMillis].
     * Returns true if the alert is fresh and records [dedupKey] atomically to stop duplicates
     * even across background restarts or overlapping poll + FCM messages.
     */
    fun shouldAcceptAndMark(
        dedupKey: String,
        nowMillis: Long = System.currentTimeMillis(),
        windowMillis: Long = DEFAULT_DEDUP_WINDOW_MILLIS
    ): Boolean {
        if (dedupKey.isBlank()) return true
        synchronized(lock) {
            pruneOldDedupKeysLocked(nowMillis)
            val prev = dedupTimestamps[dedupKey]
            if (prev != null && (nowMillis - prev) < windowMillis) {
                return false
            }
            dedupTimestamps[dedupKey] = nowMillis
            saveDedupKeysLocked()
            return true
        }
    }

    fun recordAlert(item: NotificationHistoryItem): NotificationHistoryItem {
        synchronized(lock) {
            items.removeAll { it.id == item.id }
            items.add(0, item)
            while (items.size > MAX_HISTORY_ITEMS) {
                items.removeAt(items.lastIndex)
            }
            saveItemsLocked()
            _historyFlow.value = items.toList()
            return item
        }
    }

    fun updateDeliveryStatus(
        id: String,
        pushDelivered: Boolean,
        voiceDelivered: Boolean,
        needsRetry: Boolean,
        incrementRetry: Boolean = false,
        lastError: String? = null
    ): NotificationHistoryItem? {
        synchronized(lock) {
            val idx = items.indexOfFirst { it.id == id }
            if (idx < 0) return null
            val current = items[idx]
            val updated = current.copy(
                pushDelivered = current.pushDelivered || pushDelivered,
                voiceDelivered = current.voiceDelivered || voiceDelivered,
                needsRetry = needsRetry,
                retryCount = if (incrementRetry) (current.retryCount + 1).coerceAtMost(MAX_RETRY_COUNT) else current.retryCount,
                lastError = lastError
            )
            items[idx] = updated
            saveItemsLocked()
            _historyFlow.value = items.toList()
            return updated
        }
    }

    fun pendingRetryItems(nowMillis: Long = System.currentTimeMillis()): List<NotificationHistoryItem> {
        synchronized(lock) {
            return items.filter { item ->
                item.needsRetry &&
                    item.retryCount < MAX_RETRY_COUNT &&
                    (nowMillis - item.timestampMillis) <= RETRY_MAX_AGE_MILLIS
            }
        }
    }

    fun deleteItem(id: String) {
        synchronized(lock) {
            items.removeAll { it.id == id }
            saveItemsLocked()
            _historyFlow.value = items.toList()
        }
    }

    fun clearAll() {
        synchronized(lock) {
            items.clear()
            dedupTimestamps.clear()
            deleteAtomicFile(FILE_ITEMS_JSON)
            deleteAtomicFile(FILE_DEDUP_JSON)
            runCatching {
                prefs?.edit()?.remove(KEY_ITEMS_JSON)?.remove(KEY_DEDUP_JSON)?.apply()
            }
            _historyFlow.value = emptyList()
        }
    }

    private fun pruneOldDedupKeysLocked(nowMillis: Long) {
        val iterator = dedupTimestamps.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if ((nowMillis - entry.value) > DEDUP_RETENTION_MILLIS) {
                iterator.remove()
            }
        }
        while (dedupTimestamps.size > MAX_DEDUP_KEYS) {
            val oldestKey = dedupTimestamps.minByOrNull { it.value }?.key ?: break
            dedupTimestamps.remove(oldestKey)
        }
    }

    private fun loadFromDiskLocked() {
        val p = prefs
        val rawItems = readAtomicFile(FILE_ITEMS_JSON)
            ?: p?.let { sharedPrefs ->
                runCatching { sharedPrefs.getString(KEY_ITEMS_JSON, null) }
                    .onFailure { runCatching { sharedPrefs.edit().remove(KEY_ITEMS_JSON).apply() } }
                    .getOrNull()
            }
        if (!rawItems.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(rawItems)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    items.add(
                        NotificationHistoryItem(
                            id = o.optString("id"),
                            dedupKey = o.optString("dk"),
                            vehicleId = o.optLong("vid", 0L),
                            vehicleName = o.optString("vn", "Vehicle"),
                            plateNumber = o.optString("pl", ""),
                            eventType = AlertEventType.fromCode(o.optString("et")),
                            title = o.optString("ti", "VIP GPS"),
                            message = o.optString("ms", ""),
                            spokenText = o.optString("sp", ""),
                            speedKmh = o.optInt("spd", 0),
                            address = o.optString("ad", ""),
                            directionLabel = o.optString("dir", ""),
                            engineLabel = o.optString("eng", ""),
                            motionLabel = o.optString("mot", ""),
                            timestampMillis = o.optLong("ts", 0L),
                            formattedDateTime = o.optString("fdt", ""),
                            source = o.optString("src", "local_monitor"),
                            pushDelivered = o.optBoolean("pd", false),
                            voiceDelivered = o.optBoolean("vd", false),
                            needsRetry = o.optBoolean("nr", false),
                            retryCount = o.optInt("rc", 0),
                            lastError = o.optString("err").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }.onFailure {
                items.clear()
                deleteAtomicFile(FILE_ITEMS_JSON)
                runCatching { p?.edit()?.remove(KEY_ITEMS_JSON)?.apply() }
            }
        }
        val rawDedup = readAtomicFile(FILE_DEDUP_JSON)
            ?: p?.let { sharedPrefs ->
                runCatching { sharedPrefs.getString(KEY_DEDUP_JSON, null) }
                    .onFailure { runCatching { sharedPrefs.edit().remove(KEY_DEDUP_JSON).apply() } }
                    .getOrNull()
            }
        if (!rawDedup.isNullOrBlank()) {
            runCatching {
                val obj = JSONObject(rawDedup)
                val now = System.currentTimeMillis()
                obj.keys().forEach { key ->
                    val ts = obj.optLong(key, 0L)
                    if (ts > 0L && (now - ts) <= DEDUP_RETENTION_MILLIS) {
                        dedupTimestamps[key] = ts
                    }
                }
            }.onFailure {
                dedupTimestamps.clear()
                deleteAtomicFile(FILE_DEDUP_JSON)
                runCatching { p?.edit()?.remove(KEY_DEDUP_JSON)?.apply() }
            }
        }
    }

    private fun saveItemsLocked() {
        runCatching {
            val arr = JSONArray()
            items.take(MAX_HISTORY_ITEMS).forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("dk", item.dedupKey)
                        put("vid", item.vehicleId)
                        put("vn", item.vehicleName)
                        put("pl", item.plateNumber)
                        put("et", item.eventType.code)
                        put("ti", item.title)
                        put("ms", item.message)
                        put("sp", item.spokenText)
                        put("spd", item.speedKmh)
                        put("ad", item.address)
                        put("dir", item.directionLabel)
                        put("eng", item.engineLabel)
                        put("mot", item.motionLabel)
                        put("ts", item.timestampMillis)
                        put("fdt", item.formattedDateTime)
                        put("src", item.source)
                        put("pd", item.pushDelivered)
                        put("vd", item.voiceDelivered)
                        put("nr", item.needsRetry)
                        put("rc", item.retryCount)
                        item.lastError?.let { put("err", it) }
                    }
                )
            }
            writeAtomicFile(FILE_ITEMS_JSON, arr.toString())
            if (prefs?.contains(KEY_ITEMS_JSON) == true) {
                runCatching { prefs?.edit()?.remove(KEY_ITEMS_JSON)?.apply() }
            }
        }
    }

    private fun saveDedupKeysLocked() {
        runCatching {
            val obj = JSONObject()
            dedupTimestamps.forEach { (k, v) -> obj.put(k, v) }
            writeAtomicFile(FILE_DEDUP_JSON, obj.toString())
            if (prefs?.contains(KEY_DEDUP_JSON) == true) {
                runCatching { prefs?.edit()?.remove(KEY_DEDUP_JSON)?.apply() }
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "vipgps_notification_history"
        private const val FILE_ITEMS_JSON = "vipgps_notif_items.json"
        private const val FILE_DEDUP_JSON = "vipgps_notif_dedup.json"
        private const val KEY_ITEMS_JSON = "items_json"
        private const val KEY_DEDUP_JSON = "dedup_json"
        private const val MAX_HISTORY_ITEMS = 200
        private const val MAX_DEDUP_KEYS = 400
        const val MAX_RETRY_COUNT = 5
        const val DEFAULT_DEDUP_WINDOW_MILLIS = 90_000L
        const val DEDUP_RETENTION_MILLIS = 24L * 60L * 60L * 1000L
        const val RETRY_MAX_AGE_MILLIS = 6L * 60L * 60L * 1000L
    }
}
