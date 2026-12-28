package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class FleetStartupCache(context: Context) {

    private val appContext = context.applicationContext
    private val fileIoLock = Any()

    private val prefs: android.content.SharedPreferences? by lazy {
        runCatching {
            appContext.getSharedPreferences("vipgps_fast_cache", Context.MODE_PRIVATE)
        }.getOrNull()
    }

    private fun cacheFile(name: String): File? = runCatching {
        File(appContext.filesDir, name)
    }.getOrNull()

    private fun readAtomicText(name: String): String? {
        val file = cacheFile(name) ?: return null
        synchronized(fileIoLock) {
            return runCatching {
                if (!file.exists() || !file.isFile) null else file.readText(Charsets.UTF_8)
            }.getOrNull()
        }
    }

    private fun writeAtomicText(name: String, content: String) {
        val file = cacheFile(name) ?: return
        synchronized(fileIoLock) {
            runCatching {
                val parent = file.parentFile
                if (parent != null && !parent.exists()) parent.mkdirs()
                val tmp = File(file.parentFile, "$name.tmp")
                tmp.writeText(content, Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    file.writeText(content, Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }

    private fun deleteCacheFile(name: String) {
        val file = cacheFile(name) ?: return
        synchronized(fileIoLock) {
            runCatching {
                if (file.exists()) file.delete()
                val tmp = File(file.parentFile, "$name.tmp")
                if (tmp.exists()) tmp.delete()
            }
        }
    }

    @Volatile
    private var lastSyncedPrefsHash: Int = 0

    @Volatile
    private var lastVehiclesSaveMillis = 0L

    @Volatile
    private var lastAddressesSaveMillis = 0L

    private fun safeString(key: String, default: String? = null): String? {
        val p = prefs ?: return default
        return runCatching { p.getString(key, default) }.onFailure {
            runCatching { p.edit().remove(key).apply() }
        }.getOrDefault(default)
    }

    private fun safeBoolean(key: String, default: Boolean): Boolean {
        val p = prefs ?: return default
        return runCatching { p.getBoolean(key, default) }.onFailure {
            runCatching { p.edit().remove(key).apply() }
        }.getOrDefault(default)
    }

    private fun safeFloat(key: String, default: Float): Float {
        val p = prefs ?: return default
        return runCatching { p.getFloat(key, default) }.onFailure {
            runCatching { p.edit().remove(key).apply() }
        }.getOrDefault(default)
    }

    private fun safeLong(key: String, default: Long): Long {
        val p = prefs ?: return default
        return runCatching { p.getLong(key, default) }.onFailure {
            runCatching { p.edit().remove(key).apply() }
        }.getOrDefault(default)
    }

    fun loadInitialPreferences(): PortalPreferences = runCatching {
        val rawGateway = safeString(KEY_GATEWAY_URL, null)?.takeIf { it.isNotBlank() }
        val wasRemovedGateway = PortalPreferencesRepository.isRemovedServerUrl(rawGateway)
        val gateway = if (rawGateway.isNullOrBlank() || wasRemovedGateway) PRIMARY_PORTAL_URL else rawGateway
        val apiHash = if (wasRemovedGateway) null else safeString(KEY_API_HASH, null)?.takeIf { it.isNotBlank() }
        val savedAccounts = PortalPreferencesRepository.decodeSavedAccountsJson(
            safeString(KEY_SAVED_ACCOUNTS_JSON, null)
        )
        if (wasRemovedGateway) {
            purgeRemovedServerData()
        }
        PortalPreferences(
            gatewayUrl = gateway,
            savedEmail = if (wasRemovedGateway) "" else (safeString(KEY_SAVED_EMAIL, "") ?: ""),
            savedAccounts = savedAccounts,
            rememberMe = safeBoolean(KEY_REMEMBER_ME, true),
            userApiHash = apiHash,
            activePortalUrl = gateway,
            themeMode = safeString(KEY_THEME_MODE, "Light") ?: "Light",
            appLanguage = safeString(KEY_APP_LANGUAGE, "English") ?: "English",
            distanceUnit = safeString(KEY_DISTANCE_UNIT, "Metric") ?: "Metric",
            billingCurrency = safeString(KEY_BILLING_CURRENCY, "BDT") ?: "BDT",
            pushAlertsEnabled = safeBoolean(KEY_PUSH_ALERTS, true),
            idleAlertsEnabled = safeBoolean(KEY_IDLE_ALERTS, true),
            overspeedWarningEnabled = safeBoolean(KEY_OVERSPEED_WARNING, true),
            voiceAlertsEnabled = safeBoolean(KEY_VOICE_ALERTS, true),
            voiceVolume = safeFloat(KEY_VOICE_VOLUME, 1.0f).let {
                if (it.isFinite()) it.coerceIn(0.0f, 1.0f) else 1.0f
            },
            voiceLanguage = safeString(KEY_VOICE_LANGUAGE, "Auto") ?: "Auto",
            fcmToken = safeString(KEY_FCM_TOKEN, null)?.takeIf { it.isNotBlank() },
            use24HourFormat = safeBoolean(KEY_USE_24H_FORMAT, false),
            appLockEnabled = safeBoolean(KEY_APP_LOCK, false),
            supportContactNumber = safeString(KEY_SUPPORT_CONTACT_NUMBER, DEFAULT_SUPPORT_CONTACT_LOCAL)
                ?.takeIf { it.isNotBlank() } ?: DEFAULT_SUPPORT_CONTACT_LOCAL,
            adminPinSalt = safeString(KEY_ADMIN_PIN_SALT, "") ?: "",
            adminPinHash = safeString(KEY_ADMIN_PIN_HASH, "") ?: "",
            adminHeadlineText = safeString(KEY_ADMIN_HEADLINE_TEXT, "") ?: "",
            adminHeadlineEnabled = safeBoolean(KEY_ADMIN_HEADLINE_ENABLED, false),
            customSliderImages = PortalPreferencesRepository.decodeCustomSliderImagesJson(
                safeString(KEY_CUSTOM_SLIDER_IMAGES_JSON, null)
            )
        )
    }.getOrDefault(PortalPreferences())

    fun syncPreferencesSnapshot(portalPrefs: PortalPreferences) {
        val sig = snapshotSignature(portalPrefs)
        if (sig == lastSyncedPrefsHash) return
        lastSyncedPrefsHash = sig
        val p = prefs ?: return
        runCatching {
            p.edit()
                .putString(KEY_GATEWAY_URL, portalPrefs.gatewayUrl)
                .putString(KEY_SAVED_EMAIL, portalPrefs.savedEmail)
                .putString(
                    KEY_SAVED_ACCOUNTS_JSON,
                    PortalPreferencesRepository.encodeSavedAccountsJson(portalPrefs.savedAccounts)
                )
                .putBoolean(KEY_REMEMBER_ME, portalPrefs.rememberMe)
                .putString(KEY_API_HASH, portalPrefs.userApiHash)
                .putString(KEY_THEME_MODE, portalPrefs.themeMode)
                .putString(KEY_APP_LANGUAGE, portalPrefs.appLanguage)
                .putString(KEY_DISTANCE_UNIT, portalPrefs.distanceUnit)
                .putString(KEY_BILLING_CURRENCY, portalPrefs.billingCurrency)
                .putBoolean(KEY_PUSH_ALERTS, portalPrefs.pushAlertsEnabled)
                .putBoolean(KEY_IDLE_ALERTS, portalPrefs.idleAlertsEnabled)
                .putBoolean(KEY_OVERSPEED_WARNING, portalPrefs.overspeedWarningEnabled)
                .putBoolean(KEY_VOICE_ALERTS, portalPrefs.voiceAlertsEnabled)
                .putFloat(KEY_VOICE_VOLUME, portalPrefs.voiceVolume.coerceIn(0.0f, 1.0f))
                .putString(KEY_VOICE_LANGUAGE, portalPrefs.voiceLanguage)
                .putString(KEY_FCM_TOKEN, portalPrefs.fcmToken)
                .putBoolean(KEY_USE_24H_FORMAT, portalPrefs.use24HourFormat)
                .putBoolean(KEY_APP_LOCK, portalPrefs.appLockEnabled)
                .putString(KEY_SUPPORT_CONTACT_NUMBER, portalPrefs.supportContactNumber)
                .putString(KEY_ADMIN_PIN_SALT, portalPrefs.adminPinSalt)
                .putString(KEY_ADMIN_PIN_HASH, portalPrefs.adminPinHash)
                .putString(KEY_ADMIN_HEADLINE_TEXT, portalPrefs.adminHeadlineText)
                .putBoolean(KEY_ADMIN_HEADLINE_ENABLED, portalPrefs.adminHeadlineEnabled)
                .putString(
                    KEY_CUSTOM_SLIDER_IMAGES_JSON,
                    PortalPreferencesRepository.encodeCustomSliderImagesJson(portalPrefs.customSliderImages)
                )
                .apply()
        }
    }

    private fun snapshotSignature(p: PortalPreferences): Int {
        var result = p.gatewayUrl.hashCode()
        result = 31 * result + p.savedEmail.hashCode()
        result = 31 * result + p.savedAccounts.hashCode()
        result = 31 * result + p.rememberMe.hashCode()
        result = 31 * result + (p.userApiHash?.hashCode() ?: 0)
        result = 31 * result + p.themeMode.hashCode()
        result = 31 * result + p.appLanguage.hashCode()
        result = 31 * result + p.distanceUnit.hashCode()
        result = 31 * result + p.billingCurrency.hashCode()
        result = 31 * result + p.pushAlertsEnabled.hashCode()
        result = 31 * result + p.idleAlertsEnabled.hashCode()
        result = 31 * result + p.overspeedWarningEnabled.hashCode()
        result = 31 * result + p.voiceAlertsEnabled.hashCode()
        result = 31 * result + p.voiceVolume.hashCode()
        result = 31 * result + p.voiceLanguage.hashCode()
        result = 31 * result + (p.fcmToken?.hashCode() ?: 0)
        result = 31 * result + p.use24HourFormat.hashCode()
        result = 31 * result + p.appLockEnabled.hashCode()
        result = 31 * result + p.supportContactNumber.hashCode()
        result = 31 * result + p.adminPinSalt.hashCode()
        result = 31 * result + p.adminPinHash.hashCode()
        result = 31 * result + p.adminHeadlineText.hashCode()
        result = 31 * result + p.adminHeadlineEnabled.hashCode()
        result = 31 * result + p.customSliderImages.hashCode()
        return result
    }

    fun getLastCloudSyncSignature(uid: String): String? =
        safeString("cloud_sig_$uid", null)

    fun saveLastCloudSyncSignature(uid: String, signature: String) {
        runCatching { prefs?.edit()?.putString("cloud_sig_$uid", signature)?.apply() }
    }

    fun saveSessionSnapshot(
        gatewayUrl: String,
        email: String,
        rememberMe: Boolean,
        apiHash: String,
        password: String = ""
    ) {
        lastSyncedPrefsHash = 0
        val cleanEmail = email.trim()
        val normalizedGateway = PortalPreferencesRepository.normalizeUrl(gatewayUrl) ?: PRIMARY_PORTAL_URL
        runCatching {
            val editor = prefs?.edit() ?: return@runCatching
            editor
                .putString(KEY_GATEWAY_URL, normalizedGateway)
                .putBoolean(KEY_REMEMBER_ME, rememberMe)
                .putString(KEY_SAVED_EMAIL, if (rememberMe) cleanEmail else "")
                .putString(KEY_API_HASH, if (rememberMe) apiHash else null)
            if (cleanEmail.isNotBlank() && password.isNotBlank()) {
                val existing = PortalPreferencesRepository.decodeSavedAccountsJson(
                    safeString(KEY_SAVED_ACCOUNTS_JSON, null)
                )
                val updated = PortalPreferencesRepository.upsertSavedAccountsList(
                    existing = existing,
                    newAccount = SavedLoginAccount(
                        email = cleanEmail,
                        password = password,
                        gatewayUrl = normalizedGateway,
                        lastUsedMillis = System.currentTimeMillis()
                    )
                )
                editor.putString(
                    KEY_SAVED_ACCOUNTS_JSON,
                    PortalPreferencesRepository.encodeSavedAccountsJson(updated)
                )
            }
            editor.apply()
        }
    }

    fun removeSavedAccount(account: SavedLoginAccount) {
        lastSyncedPrefsHash = 0
        runCatching {
            val existing = PortalPreferencesRepository.decodeSavedAccountsJson(
                safeString(KEY_SAVED_ACCOUNTS_JSON, null)
            )
            val updated = PortalPreferencesRepository.removeSavedAccountFromList(existing, account)
            prefs?.edit()
                ?.putString(
                    KEY_SAVED_ACCOUNTS_JSON,
                    PortalPreferencesRepository.encodeSavedAccountsJson(updated)
                )
                ?.apply()
        }
    }

    fun updateSavedAccountPassword(
        gatewayUrl: String,
        email: String,
        newPassword: String
    ) {
        lastSyncedPrefsHash = 0
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || newPassword.isBlank()) return
        val normalizedGateway = PortalPreferencesRepository.normalizeUrl(gatewayUrl) ?: PRIMARY_PORTAL_URL
        runCatching {
            val existing = PortalPreferencesRepository.decodeSavedAccountsJson(
                safeString(KEY_SAVED_ACCOUNTS_JSON, null)
            )
            val updated = PortalPreferencesRepository.upsertSavedAccountsList(
                existing = existing,
                newAccount = SavedLoginAccount(
                    email = cleanEmail,
                    password = newPassword,
                    gatewayUrl = normalizedGateway,
                    lastUsedMillis = System.currentTimeMillis()
                )
            )
            prefs?.edit()
                ?.putString(
                    KEY_SAVED_ACCOUNTS_JSON,
                    PortalPreferencesRepository.encodeSavedAccountsJson(updated)
                )
                ?.apply()
        }
    }

    fun purgeRemovedServerData() {
        lastSyncedPrefsHash = 0
        runCatching {
            val rawGateway = safeString(KEY_GATEWAY_URL, null)
            val removedGateway = PortalPreferencesRepository.isRemovedServerUrl(rawGateway)
            val removedVehiclesGateway = PortalPreferencesRepository.isRemovedServerUrl(
                safeString(KEY_VEHICLES_GATEWAY, null)
            )
            val removedWeeklyGateway = PortalPreferencesRepository.isRemovedServerUrl(
                safeString(KEY_WEEKLY_GATEWAY, null)
            )
            val fileRaw = readAtomicText(FILE_VEHICLES_CACHE)
            val fileHasRemovedGateway = if (!fileRaw.isNullOrBlank()) {
                runCatching {
                    PortalPreferencesRepository.isRemovedServerUrl(JSONObject(fileRaw).optString("gw"))
                }.getOrDefault(false)
            } else {
                false
            }
            if (removedGateway || removedVehiclesGateway || fileHasRemovedGateway) {
                deleteCacheFile(FILE_VEHICLES_CACHE)
            }
            val editor = prefs?.edit() ?: return@runCatching
            if (removedGateway) {
                editor.putString(KEY_GATEWAY_URL, PRIMARY_PORTAL_URL)
                editor.remove(KEY_API_HASH)
                editor.remove(KEY_SAVED_EMAIL)
                editor.remove(KEY_SEEN_EVENT_IDS)
                editor.remove(KEY_TRANSITION_STATES_JSON)
            }
            if (removedVehiclesGateway || removedGateway) {
                editor.remove(KEY_VEHICLES_GATEWAY)
                editor.remove(KEY_VEHICLES_JSON)
                editor.remove(KEY_VEHICLES_UPDATED_AT)
            }
            if (removedWeeklyGateway || removedGateway) {
                editor.remove(KEY_WEEKLY_GATEWAY)
                editor.remove(KEY_WEEKLY_JSON)
                editor.remove("weekly_gateway")
                editor.remove("weekly_json")
            }
            val accountsRaw = safeString(KEY_SAVED_ACCOUNTS_JSON, null)
            if (!accountsRaw.isNullOrBlank()) {
                val filteredAccounts = PortalPreferencesRepository.decodeSavedAccountsJson(accountsRaw)
                editor.putString(
                    KEY_SAVED_ACCOUNTS_JSON,
                    PortalPreferencesRepository.encodeSavedAccountsJson(filteredAccounts)
                )
            }
            editor.apply()
        }
    }

    fun clearSessionAndFleet() {
        deleteCacheFile(FILE_VEHICLES_CACHE)
        runCatching {
            prefs?.edit()
                ?.remove(KEY_API_HASH)
                ?.remove(KEY_VEHICLES_GATEWAY)
                ?.remove(KEY_VEHICLES_JSON)
                ?.remove(KEY_VEHICLES_UPDATED_AT)
                ?.remove(KEY_WEEKLY_GATEWAY)
                ?.remove(KEY_WEEKLY_JSON)
                ?.remove("weekly_gateway")
                ?.remove("weekly_json")
                ?.remove(KEY_SEEN_EVENT_IDS)
                ?.remove(KEY_TRANSITION_STATES_JSON)
                ?.putBoolean(KEY_BG_MONITOR_PAUSED, false)
                ?.apply()
        }
    }

    fun getFcmToken(): String? = safeString(KEY_FCM_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun saveFcmToken(token: String?) {
        val clean = token?.trim().orEmpty()
        lastSyncedPrefsHash = 0
        runCatching {
            prefs?.edit()?.apply {
                if (clean.isNotBlank()) putString(KEY_FCM_TOKEN, clean) else remove(KEY_FCM_TOKEN)
            }?.apply()
        }
    }

    fun loadSavedGeofenceIds(): Map<Long, Set<Long>> {
        val raw = safeString(KEY_TRANSITION_STATES_JSON, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap<Long, Set<Long>> {
                obj.keys().forEach { k ->
                    val id = k.toLongOrNull() ?: return@forEach
                    val arr = obj.optJSONArray(k) ?: return@forEach
                    val set = mutableSetOf<Long>()
                    for (i in 0 until arr.length()) {
                        val gid = arr.optLong(i, -1L)
                        if (gid > 0L) set.add(gid)
                    }
                    put(id, set)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveGeofenceMembership(map: Map<Long, Set<Long>>) {
        if (map.isEmpty()) return
        runCatching {
            val obj = JSONObject()
            map.forEach { (vehicleId, gids) ->
                val arr = JSONArray()
                gids.forEach { arr.put(it) }
                obj.put(vehicleId.toString(), arr)
            }
            prefs?.edit()?.putString(KEY_TRANSITION_STATES_JSON, obj.toString())?.apply()
        }
    }

    fun loadSeenEventIds(): Set<String> {
        val raw = safeString(KEY_SEEN_EVENT_IDS, null) ?: return emptySet()
        return runCatching {
            val array = JSONArray(raw)
            buildSet(array.length()) {
                for (i in 0 until array.length()) {
                    val id = array.optString(i)
                    if (id.isNotBlank()) add(id)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun saveSeenEventIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        runCatching {
            val array = JSONArray()
            ids.asSequence()
                .filter { it.isNotBlank() }
                .distinct()
                .take(50)
                .forEach { array.put(it) }
            prefs?.edit()
                ?.putString(KEY_SEEN_EVENT_IDS, array.toString())
                ?.apply()
        }
    }

    fun isBackgroundMonitorPaused(): Boolean = safeBoolean(KEY_BG_MONITOR_PAUSED, false)

    fun setBackgroundMonitorPaused(paused: Boolean) {
        runCatching {
            prefs?.edit()
                ?.putBoolean(KEY_BG_MONITOR_PAUSED, paused)
                ?.apply()
        }
    }

    fun setVoiceAlertsEnabled(enabled: Boolean) {
        runCatching {
            prefs?.edit()
                ?.putBoolean(KEY_VOICE_ALERTS, enabled)
                ?.apply()
        }
    }

    fun setPushAlertsEnabled(enabled: Boolean) {
        runCatching {
            prefs?.edit()
                ?.putBoolean(KEY_PUSH_ALERTS, enabled)
                ?.apply()
        }
    }

    fun loadRecentVehiclesForBaseline(
        gatewayUrl: String,
        maxAgeMillis: Long = 6L * 60L * 60L * 1000L
    ): List<FleetVehicle> {
        val fileRaw = readAtomicText(FILE_VEHICLES_CACHE)
        if (!fileRaw.isNullOrBlank()) {
            val wrapped = runCatching { JSONObject(fileRaw) }.getOrNull()
            if (wrapped != null) {
                val gw = wrapped.optString("gw")
                val updatedAt = wrapped.optLong("ts", 0L)
                val arr = wrapped.optJSONArray("v")
                if (gw.equals(gatewayUrl, ignoreCase = true) &&
                    updatedAt > 0L &&
                    (System.currentTimeMillis() - updatedAt) <= maxAgeMillis &&
                    arr != null
                ) {
                    return parseVehiclesJsonArray(arr)
                }
                return emptyList()
            }
        }
        val updatedAt = safeLong(KEY_VEHICLES_UPDATED_AT, 0L)
        if (updatedAt <= 0L || (System.currentTimeMillis() - updatedAt) > maxAgeMillis) {
            return emptyList()
        }
        return loadVehicles(gatewayUrl)
    }

    fun loadVehicles(gatewayUrl: String): List<FleetVehicle> {
        val fileRaw = readAtomicText(FILE_VEHICLES_CACHE)
        if (!fileRaw.isNullOrBlank()) {
            val wrapped = runCatching { JSONObject(fileRaw) }.getOrNull()
            if (wrapped != null) {
                val gw = wrapped.optString("gw")
                if (!gw.equals(gatewayUrl, ignoreCase = true)) return emptyList()
                val arr = wrapped.optJSONArray("v") ?: return emptyList()
                return parseVehiclesJsonArray(arr)
            }
        }
        val savedGateway = safeString(KEY_VEHICLES_GATEWAY, null) ?: return emptyList()
        if (!savedGateway.equals(gatewayUrl, ignoreCase = true)) return emptyList()
        val raw = safeString(KEY_VEHICLES_JSON, null) ?: return emptyList()
        return runCatching {
            parseVehiclesJsonArray(JSONArray(raw))
        }.getOrDefault(emptyList())
    }

    private fun parseVehiclesJsonArray(array: JSONArray): List<FleetVehicle> = runCatching {
        buildList(array.length()) {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val rawStatusName = o.optString("st", VehicleMotionStatus.Stopped.name)
                val parsedStatus = runCatching { VehicleMotionStatus.valueOf(rawStatusName) }
                    .getOrDefault(VehicleMotionStatus.Stopped)
                val parsedIgnition = if (o.has("ig") && !o.isNull("ig")) o.optBoolean("ig") else null
                val parsedOnline = o.optString("on")
                val status = if (
                    parsedStatus == VehicleMotionStatus.Idle &&
                    (parsedIgnition == false || (!parsedOnline.equals("engine", ignoreCase = true) && parsedIgnition != true))
                ) {
                    VehicleMotionStatus.Stopped
                } else {
                    parsedStatus
                }
                add(
                    FleetVehicle(
                        id = o.optLong("id"),
                        name = o.optString("nm"),
                        imei = o.optString("im"),
                        plateNumber = o.optString("pl"),
                        status = status,
                        speedKmh = o.optInt("sp"),
                        latitude = o.optDouble("la"),
                        longitude = o.optDouble("ln"),
                        courseDegrees = o.optDouble("co", 0.0).toFloat(),
                        address = GpswoxApiClient.sanitizeAddressForDisplay(o.optString("ad")).orEmpty(),
                        stopDuration = o.optString("sd", "0S"),
                        ignitionOn = parsedIgnition,
                        todayMileageKm = if (o.has("tm") && !o.isNull("tm")) o.optDouble("tm") else null,
                        totalKm = if (o.has("tk") && !o.isNull("tk")) o.optDouble("tk") else null,
                        expirationDate = o.optString("ex").takeIf { it.isNotBlank() },
                        lastTime = o.optString("lt", "—"),
                        onlineStatus = o.optString("on"),
                        isActive = o.optBoolean("ac", true),
                        isExpired = o.optBoolean("ep", false),
                        groupName = o.optString("gr", "Ungrouped"),
                        iconTypeKey = o.optString("ic", VehicleIconType.Car.key),
                        carBatteryLabel = o.optString("cb"),
                        deviceBatteryPercent = o.optString("db"),
                        engineLocked = if (o.has("lk") && !o.isNull("lk")) o.optBoolean("lk") else null,
                        paymentUrl = o.optString("pu").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun saveVehiclesIfDue(gatewayUrl: String, vehicles: List<FleetVehicle>, force: Boolean = false) {
        if (vehicles.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastVehiclesSaveMillis < 25_000L) return
        lastVehiclesSaveMillis = now

        val array = JSONArray()
        vehicles.forEach { v ->
            array.put(
                JSONObject().apply {
                    put("id", v.id)
                    put("nm", v.name)
                    put("im", v.imei)
                    put("pl", v.plateNumber)
                    put("st", v.status.name)
                    put("sp", v.speedKmh)
                    put("la", v.latitude)
                    put("ln", v.longitude)
                    put("co", v.courseDegrees.toDouble())
                    put("ad", v.address)
                    put("sd", v.stopDuration)
                    v.ignitionOn?.let { put("ig", it) }
                    v.todayMileageKm?.let { put("tm", it) }
                    v.totalKm?.let { put("tk", it) }
                    v.expirationDate?.let { put("ex", it) }
                    put("lt", v.lastTime)
                    put("on", v.onlineStatus)
                    put("ac", v.isActive)
                    put("ep", v.isExpired)
                    put("gr", v.groupName)
                    put("ic", v.iconTypeKey)
                    put("cb", v.carBatteryLabel)
                    put("db", v.deviceBatteryPercent)
                    v.engineLocked?.let { put("lk", it) }
                    v.paymentUrl?.let { put("pu", it) }
                }
            )
        }
        val wrapped = JSONObject().apply {
            put("gw", gatewayUrl)
            put("ts", now)
            put("v", array)
        }
        writeAtomicText(FILE_VEHICLES_CACHE, wrapped.toString())
        if (prefs?.contains(KEY_VEHICLES_JSON) == true) {
            runCatching {
                prefs?.edit()
                    ?.remove(KEY_VEHICLES_GATEWAY)
                    ?.remove(KEY_VEHICLES_JSON)
                    ?.remove(KEY_VEHICLES_UPDATED_AT)
                    ?.apply()
            }
        }
    }

    fun loadPastDaysMileage(gatewayUrl: String): Map<String, Double> {
        val savedGateway = safeString(KEY_WEEKLY_GATEWAY, null) ?: return emptyMap()
        if (!savedGateway.equals(gatewayUrl, ignoreCase = true)) return emptyMap()
        val raw = safeString(KEY_WEEKLY_JSON, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { k ->
                    val valKm = obj.optDouble(k, Double.NaN)
                    if (!valKm.isNaN()) put(k, valKm)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun savePastDaysMileage(gatewayUrl: String, map: Map<String, Double>) {
        if (map.isEmpty()) return
        runCatching {
            val obj = JSONObject()
            // Keep only the most recent 10 date entries
            map.entries.sortedByDescending { it.key }.take(10).forEach { (k, v) ->
                obj.put(k, v)
            }
            prefs?.edit()
                ?.putString(KEY_WEEKLY_GATEWAY, gatewayUrl)
                ?.putString(KEY_WEEKLY_JSON, obj.toString())
                ?.apply()
        }
    }

    fun getFgsCooldownUntilMillis(): Long = safeLong(KEY_FGS_COOLDOWN_UNTIL, 0L)

    fun setFgsCooldownMillis(cooldownDurationMs: Long) {
        val until = System.currentTimeMillis() + cooldownDurationMs.coerceAtLeast(0L)
        runCatching { prefs?.edit()?.putLong(KEY_FGS_COOLDOWN_UNTIL, until)?.apply() }
    }

    fun loadResolvedAddressCache(): Map<String, String> {
        val raw = readAtomicText(FILE_RESOLVED_ADDRESSES)
            ?: safeString(KEY_RESOLVED_ADDRESSES_JSON, null)
            ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key ->
                    val clean = GpswoxApiClient.sanitizeAddressForDisplay(obj.optString(key))
                    if (!clean.isNullOrBlank()) {
                        put(key, clean)
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveResolvedAddressCache(entries: Map<String, String>, force: Boolean = false) {
        if (entries.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastAddressesSaveMillis < 12_000L) return
        lastAddressesSaveMillis = now
        runCatching {
            val obj = JSONObject()
            var count = 0
            for ((k, v) in entries) {
                val clean = GpswoxApiClient.sanitizeAddressForDisplay(v) ?: continue
                obj.put(k, clean)
                count++
                if (count >= 800) break
            }
            if (count > 0) {
                writeAtomicText(FILE_RESOLVED_ADDRESSES, obj.toString())
                if (prefs?.contains(KEY_RESOLVED_ADDRESSES_JSON) == true) {
                    runCatching { prefs?.edit()?.remove(KEY_RESOLVED_ADDRESSES_JSON)?.apply() }
                }
            }
        }
    }

    fun clearFgsCooldown() {
        runCatching {
            if (prefs?.contains(KEY_FGS_COOLDOWN_UNTIL) == true) {
                prefs?.edit()?.remove(KEY_FGS_COOLDOWN_UNTIL)?.apply()
            }
        }
    }

    private companion object {
        const val FILE_VEHICLES_CACHE = "vipgps_vehicles_cache.json"
        const val FILE_RESOLVED_ADDRESSES = "vipgps_resolved_addresses.json"
        const val KEY_GATEWAY_URL = "gateway_url"
        const val KEY_SAVED_EMAIL = "saved_email"
        const val KEY_SAVED_ACCOUNTS_JSON = "saved_accounts_json"
        const val KEY_REMEMBER_ME = "remember_me"
        const val KEY_API_HASH = "user_api_hash"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_APP_LANGUAGE = "app_language"
        const val KEY_DISTANCE_UNIT = "distance_unit"
        const val KEY_BILLING_CURRENCY = "billing_currency"
        const val KEY_PUSH_ALERTS = "push_alerts"
        const val KEY_IDLE_ALERTS = "idle_alerts"
        const val KEY_OVERSPEED_WARNING = "overspeed_warning"
        const val KEY_VOICE_ALERTS = "voice_alerts"
        const val KEY_VOICE_VOLUME = "voice_volume"
        const val KEY_VOICE_LANGUAGE = "voice_language"
        const val KEY_FCM_TOKEN = "fcm_token"
        const val KEY_USE_24H_FORMAT = "use_24h_format"
        const val KEY_APP_LOCK = "app_lock"
        const val KEY_VEHICLES_GATEWAY = "vehicles_gateway"
        const val KEY_VEHICLES_JSON = "vehicles_json"
        const val KEY_VEHICLES_UPDATED_AT = "vehicles_updated_at"
        const val KEY_WEEKLY_GATEWAY = "weekly_gateway_v2"
        const val KEY_WEEKLY_JSON = "weekly_json_v2"
        const val KEY_BG_MONITOR_PAUSED = "bg_monitor_paused"
        const val KEY_SEEN_EVENT_IDS = "seen_event_ids"
        const val KEY_TRANSITION_STATES_JSON = "transition_geofence_states_json"
        const val KEY_FGS_COOLDOWN_UNTIL = "fgs_cooldown_until_ms"
        const val KEY_SUPPORT_CONTACT_NUMBER = "support_contact_number"
        const val KEY_ADMIN_PIN_SALT = "admin_pin_salt"
        const val KEY_ADMIN_PIN_HASH = "admin_pin_hash"
        const val KEY_ADMIN_HEADLINE_TEXT = "admin_headline_text"
        const val KEY_ADMIN_HEADLINE_ENABLED = "admin_headline_enabled"
        const val KEY_CUSTOM_SLIDER_IMAGES_JSON = "custom_slider_images_json"
        const val KEY_RESOLVED_ADDRESSES_JSON = "resolved_addresses_v1_json"
    }
}
