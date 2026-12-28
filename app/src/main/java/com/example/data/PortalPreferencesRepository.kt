package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.UUID
import kotlin.math.roundToInt

private val Context.portalDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "moveon_portal_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class PortalPreferencesRepository(private val context: Context) {

    private object Keys {
        val GATEWAY_URL = stringPreferencesKey("gateway_url")
        val SAVED_EMAIL = stringPreferencesKey("saved_email")
        val REMEMBER_ME = booleanPreferencesKey("remember_me")
        val USER_API_HASH = stringPreferencesKey("user_api_hash")
        val DESKTOP_MODE = booleanPreferencesKey("desktop_mode")
        val PERSISTENT_COOKIES = booleanPreferencesKey("persistent_cookies")
        val FULLSCREEN_PORTAL = booleanPreferencesKey("fullscreen_portal")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val ACTIVE_PORTAL_URL = stringPreferencesKey("active_portal_url")
        val BOOKMARKS_JSON = stringPreferencesKey("bookmarks_json")
        val LOCAL_GPS_LOGS_JSON = stringPreferencesKey("local_gps_logs_json")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
        val BILLING_CURRENCY = stringPreferencesKey("billing_currency")
        val PUSH_ALERTS = booleanPreferencesKey("push_alerts_enabled")
        val IDLE_ALERTS = booleanPreferencesKey("idle_alerts_enabled")
        val OVERSPEED_WARNING = booleanPreferencesKey("overspeed_warning_enabled")
        val VOICE_ALERTS = booleanPreferencesKey("voice_alerts_enabled")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val FCM_TOKEN = stringPreferencesKey("fcm_token")
        val ALARM_SOUND_ENABLED = booleanPreferencesKey("alarm_sound_enabled")
        val VIBRATE_ON_TAP_ENABLED = booleanPreferencesKey("vibrate_on_tap_enabled")
        val USE_24_HOUR_FORMAT = booleanPreferencesKey("use_24_hour_format")
        val DEFAULT_FUEL_PRICE = doublePreferencesKey("default_fuel_price")
        val DEFAULT_KM_PER_LITRE = doublePreferencesKey("default_km_per_litre")
        val APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val VEHICLE_ALERT_RULES_JSON = stringPreferencesKey("vehicle_alert_rules_json")
        val VEHICLE_OVERRIDES_JSON = stringPreferencesKey("vehicle_overrides_json")
        val SAVED_ACCOUNTS_JSON = stringPreferencesKey("saved_accounts_json")
        val SUPPORT_CONTACT_NUMBER = stringPreferencesKey("support_contact_number")
        val ADMIN_PIN_SALT = stringPreferencesKey("admin_pin_salt")
        val ADMIN_PIN_HASH = stringPreferencesKey("admin_pin_hash")
        val ADMIN_HEADLINE_TEXT = stringPreferencesKey("admin_headline_text")
        val ADMIN_HEADLINE_ENABLED = booleanPreferencesKey("admin_headline_enabled")
        val CUSTOM_SLIDER_IMAGES_JSON = stringPreferencesKey("custom_slider_images_json")
    }

    val preferencesFlow: Flow<PortalPreferences> = context.portalDataStore.data
        .catch { exception ->
            if (exception is CancellationException) throw exception
            emit(emptyPreferences())
        }
        .map { prefs ->
        val savedBookmarks = decodeBookmarks(prefs[Keys.BOOKMARKS_JSON])
            .filterNot { isRemovedServerUrl(it.url) }
            .ifEmpty { defaultBookmarks() }
        val savedAccounts = decodeSavedAccountsJson(prefs[Keys.SAVED_ACCOUNTS_JSON])
        val rawGateway = prefs[Keys.GATEWAY_URL]
        val wasRemovedGateway = isRemovedServerUrl(rawGateway)
        val gateway = if (rawGateway.isNullOrBlank() || wasRemovedGateway) {
            PRIMARY_PORTAL_URL
        } else {
            rawGateway
        }
        val rawActivePortal = prefs[Keys.ACTIVE_PORTAL_URL]
        val activePortal = if (rawActivePortal.isNullOrBlank() || isRemovedServerUrl(rawActivePortal)) {
            gateway
        } else {
            rawActivePortal
        }
        PortalPreferences(
            gatewayUrl = gateway,
            savedEmail = if (wasRemovedGateway) "" else (prefs[Keys.SAVED_EMAIL] ?: ""),
            savedAccounts = savedAccounts,
            rememberMe = prefs[Keys.REMEMBER_ME] ?: true,
            userApiHash = if (wasRemovedGateway) null else prefs[Keys.USER_API_HASH]?.takeIf { it.isNotBlank() },
            desktopMode = prefs[Keys.DESKTOP_MODE] ?: false,
            persistentCookies = prefs[Keys.PERSISTENT_COOKIES] ?: true,
            fullscreenPortal = prefs[Keys.FULLSCREEN_PORTAL] ?: false,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
            activePortalUrl = activePortal,
            bookmarks = savedBookmarks,
            themeMode = prefs[Keys.THEME_MODE] ?: "Light",
            appLanguage = prefs[Keys.APP_LANGUAGE] ?: "English",
            distanceUnit = prefs[Keys.DISTANCE_UNIT] ?: "Metric",
            billingCurrency = prefs[Keys.BILLING_CURRENCY] ?: "BDT",
            pushAlertsEnabled = prefs[Keys.PUSH_ALERTS] ?: true,
            idleAlertsEnabled = prefs[Keys.IDLE_ALERTS] ?: true,
            overspeedWarningEnabled = prefs[Keys.OVERSPEED_WARNING] ?: true,
            voiceAlertsEnabled = prefs[Keys.VOICE_ALERTS] ?: true,
            voiceVolume = (prefs[Keys.VOICE_VOLUME] ?: 1.0f).coerceIn(0.0f, 1.0f),
            voiceLanguage = prefs[Keys.VOICE_LANGUAGE]?.takeIf {
                it in setOf("Auto", "English", "বাংলা")
            } ?: "Auto",
            fcmToken = prefs[Keys.FCM_TOKEN]?.takeIf { it.isNotBlank() },
            alarmSoundEnabled = prefs[Keys.ALARM_SOUND_ENABLED] ?: true,
            vibrateOnTapEnabled = prefs[Keys.VIBRATE_ON_TAP_ENABLED] ?: true,
            use24HourFormat = prefs[Keys.USE_24_HOUR_FORMAT] ?: false,
            defaultFuelPrice = prefs[Keys.DEFAULT_FUEL_PRICE]?.takeIf { it > 0.0 },
            defaultKmPerLitre = prefs[Keys.DEFAULT_KM_PER_LITRE]?.takeIf { it > 0.0 },
            appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
            vehicleAlertRules = decodeVehicleAlertRules(prefs[Keys.VEHICLE_ALERT_RULES_JSON]),
            vehicleOverrides = decodeVehicleOverrides(prefs[Keys.VEHICLE_OVERRIDES_JSON]),
            supportContactNumber = prefs[Keys.SUPPORT_CONTACT_NUMBER]
                ?.takeIf { it.isNotBlank() }
                ?: DEFAULT_SUPPORT_CONTACT_LOCAL,
            adminPinSalt = prefs[Keys.ADMIN_PIN_SALT].orEmpty(),
            adminPinHash = prefs[Keys.ADMIN_PIN_HASH].orEmpty(),
            adminHeadlineText = prefs[Keys.ADMIN_HEADLINE_TEXT].orEmpty(),
            adminHeadlineEnabled = prefs[Keys.ADMIN_HEADLINE_ENABLED] ?: false,
            customSliderImages = decodeCustomSliderImagesJson(prefs[Keys.CUSTOM_SLIDER_IMAGES_JSON])
        )
    }

    val localGpsLogsFlow: Flow<List<GpsTrackLog>> = context.portalDataStore.data
        .catch { exception ->
            if (exception is CancellationException) throw exception
            emit(emptyPreferences())
        }
        .map { prefs ->
        decodeLocalGpsLogs(prefs[Keys.LOCAL_GPS_LOGS_JSON])
    }

    suspend fun saveAuthSession(
        gatewayUrl: String,
        email: String,
        rememberMe: Boolean,
        apiHash: String,
        password: String = ""
    ) {
        val normalizedGateway = normalizeUrl(gatewayUrl)
            ?.takeUnless { isRemovedServerUrl(it) }
            ?: PRIMARY_PORTAL_URL
        val cleanEmail = email.trim()
        context.portalDataStore.edit { prefs ->
            prefs[Keys.GATEWAY_URL] = normalizedGateway
            prefs[Keys.REMEMBER_ME] = rememberMe
            prefs[Keys.ACTIVE_PORTAL_URL] = normalizedGateway
            if (rememberMe) {
                prefs[Keys.SAVED_EMAIL] = cleanEmail
                prefs[Keys.USER_API_HASH] = apiHash
            } else {
                prefs.remove(Keys.SAVED_EMAIL)
                prefs.remove(Keys.USER_API_HASH)
            }
            if (cleanEmail.isNotBlank() && password.isNotBlank()) {
                val updatedAccounts = upsertSavedAccountsList(
                    existing = decodeSavedAccountsJson(prefs[Keys.SAVED_ACCOUNTS_JSON]),
                    newAccount = SavedLoginAccount(
                        email = cleanEmail,
                        password = password,
                        gatewayUrl = normalizedGateway,
                        lastUsedMillis = System.currentTimeMillis()
                    )
                )
                prefs[Keys.SAVED_ACCOUNTS_JSON] = encodeSavedAccountsJson(updatedAccounts)
            }
            val currentBookmarks = decodeBookmarks(prefs[Keys.BOOKMARKS_JSON]).toMutableList()
            if (currentBookmarks.none { it.url.equals(normalizedGateway, ignoreCase = true) }) {
                val hostName = android.net.Uri.parse(normalizedGateway).host ?: "Custom Server"
                currentBookmarks.add(
                    PortalBookmark(
                        id = stableBookmarkId(normalizedGateway),
                        name = hostName,
                        url = normalizedGateway,
                        isPrimary = false
                    )
                )
                prefs[Keys.BOOKMARKS_JSON] = encodeBookmarks(currentBookmarks)
            }
        }
    }

    suspend fun saveWebPortalSelection(
        gatewayUrl: String,
        portalUrl: String,
        email: String,
        rememberMe: Boolean,
        password: String
    ) {
        val normalizedGateway = normalizeUrl(gatewayUrl)
            ?.takeUnless { isRemovedServerUrl(it) }
            ?: PRIMARY_PORTAL_URL
        val safePortalUrl = normalizeUrl(portalUrl)
            ?.takeUnless { isRemovedServerUrl(it) }
            ?: normalizedGateway
        val cleanEmail = email.trim()
        context.portalDataStore.edit { prefs ->
            prefs[Keys.GATEWAY_URL] = normalizedGateway
            prefs[Keys.ACTIVE_PORTAL_URL] = safePortalUrl
            prefs[Keys.REMEMBER_ME] = rememberMe
            if (rememberMe && cleanEmail.isNotBlank()) {
                prefs[Keys.SAVED_EMAIL] = cleanEmail
            }
            if (rememberMe && cleanEmail.isNotBlank() && password.isNotBlank()) {
                val updatedAccounts = upsertSavedAccountsList(
                    existing = decodeSavedAccountsJson(prefs[Keys.SAVED_ACCOUNTS_JSON]),
                    newAccount = SavedLoginAccount(
                        email = cleanEmail,
                        password = password,
                        gatewayUrl = normalizedGateway,
                        lastUsedMillis = System.currentTimeMillis()
                    )
                )
                prefs[Keys.SAVED_ACCOUNTS_JSON] = encodeSavedAccountsJson(updatedAccounts)
            }
            val currentBookmarks = decodeBookmarks(prefs[Keys.BOOKMARKS_JSON]).toMutableList()
            if (currentBookmarks.none { it.url.equals(normalizedGateway, ignoreCase = true) }) {
                val hostName = okhttp3.HttpUrl.Companion.run {
                    normalizedGateway.toHttpUrlOrNull()?.host
                } ?: "Custom Server"
                currentBookmarks.add(
                    PortalBookmark(
                        id = stableBookmarkId(normalizedGateway),
                        name = hostName,
                        url = normalizedGateway,
                        isPrimary = false
                    )
                )
                prefs[Keys.BOOKMARKS_JSON] = encodeBookmarks(currentBookmarks)
            }
        }
    }

    suspend fun removeSavedAccount(account: SavedLoginAccount) {
        context.portalDataStore.edit { prefs ->
            val current = decodeSavedAccountsJson(prefs[Keys.SAVED_ACCOUNTS_JSON])
            val updated = removeSavedAccountFromList(current, account)
            prefs[Keys.SAVED_ACCOUNTS_JSON] = encodeSavedAccountsJson(updated)
        }
    }

    suspend fun updateSavedAccountPassword(
        gatewayUrl: String,
        email: String,
        newPassword: String
    ) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || newPassword.isBlank() || isRemovedServerUrl(gatewayUrl)) return
        val normalizedGateway = normalizeUrl(gatewayUrl) ?: PRIMARY_PORTAL_URL
        context.portalDataStore.edit { prefs ->
            val existing = decodeSavedAccountsJson(prefs[Keys.SAVED_ACCOUNTS_JSON])
            val updated = upsertSavedAccountsList(
                existing = existing,
                newAccount = SavedLoginAccount(
                    email = cleanEmail,
                    password = newPassword,
                    gatewayUrl = normalizedGateway,
                    lastUsedMillis = System.currentTimeMillis()
                )
            )
            prefs[Keys.SAVED_ACCOUNTS_JSON] = encodeSavedAccountsJson(updated)
        }
    }

    suspend fun setSupportContactNumber(rawPhone: String?) {
        val clean = rawPhone?.trim().orEmpty()
        context.portalDataStore.edit { prefs ->
            if (clean.isBlank()) {
                prefs.remove(Keys.SUPPORT_CONTACT_NUMBER)
            } else {
                val normalized = normalizeSupportContactNumber(clean)?.first ?: return@edit
                prefs[Keys.SUPPORT_CONTACT_NUMBER] = normalized
            }
        }
    }

    suspend fun setAdminPinHash(salt: String, hash: String) {
        context.portalDataStore.edit { prefs ->
            if (salt.isBlank() || hash.isBlank()) {
                prefs.remove(Keys.ADMIN_PIN_SALT)
                prefs.remove(Keys.ADMIN_PIN_HASH)
            } else {
                prefs[Keys.ADMIN_PIN_SALT] = salt
                prefs[Keys.ADMIN_PIN_HASH] = hash
            }
        }
    }

    suspend fun setAdminHeadline(text: String, enabled: Boolean) {
        val clean = text.trim().take(300)
        val effectiveEnabled = enabled && clean.isNotEmpty()
        context.portalDataStore.edit { prefs ->
            prefs[Keys.ADMIN_HEADLINE_TEXT] = clean
            prefs[Keys.ADMIN_HEADLINE_ENABLED] = effectiveEnabled
        }
    }

    suspend fun setCustomSliderImages(images: List<String>) {
        val normalized = normalizeCustomSliderSlots(images).map { slot ->
            if (isValidSliderImageSource(slot)) slot else ""
        }
        context.portalDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_SLIDER_IMAGES_JSON] = encodeCustomSliderImagesJson(normalized)
        }
    }

    suspend fun purgeRemovedServerData() {
        context.portalDataStore.edit { prefs ->
            val removedGateway = isRemovedServerUrl(prefs[Keys.GATEWAY_URL])
            val removedPortal = isRemovedServerUrl(prefs[Keys.ACTIVE_PORTAL_URL])
            if (removedGateway || removedPortal) {
                prefs[Keys.GATEWAY_URL] = PRIMARY_PORTAL_URL
                prefs[Keys.ACTIVE_PORTAL_URL] = PRIMARY_PORTAL_URL
            }
            if (removedGateway) {
                prefs.remove(Keys.USER_API_HASH)
                prefs.remove(Keys.SAVED_EMAIL)
            }
            val accountsJson = prefs[Keys.SAVED_ACCOUNTS_JSON]
            if (!accountsJson.isNullOrBlank()) {
                val filteredAccounts = decodeSavedAccountsJson(accountsJson)
                prefs[Keys.SAVED_ACCOUNTS_JSON] = encodeSavedAccountsJson(filteredAccounts)
            }
            val bookmarksJson = prefs[Keys.BOOKMARKS_JSON]
            if (!bookmarksJson.isNullOrBlank()) {
                val filteredBookmarks = decodeBookmarks(bookmarksJson)
                    .filterNot { isRemovedServerUrl(it.url) }
                    .ifEmpty { defaultBookmarks() }
                prefs[Keys.BOOKMARKS_JSON] = encodeBookmarks(filteredBookmarks)
            }
        }
    }

    suspend fun clearAuthSession() {
        context.portalDataStore.edit { prefs ->
            prefs.remove(Keys.USER_API_HASH)
        }
    }

    suspend fun setGatewayUrl(url: String) {
        val normalized = normalizeUrl(url)?.takeUnless { isRemovedServerUrl(it) } ?: return
        context.portalDataStore.edit {
            it[Keys.GATEWAY_URL] = normalized
            it[Keys.ACTIVE_PORTAL_URL] = normalized
        }
    }

    suspend fun setDesktopMode(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.DESKTOP_MODE] = enabled }
    }

    suspend fun setPersistentCookies(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.PERSISTENT_COOKIES] = enabled }
    }

    suspend fun setFullscreenPortal(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.FULLSCREEN_PORTAL] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setThemeMode(mode: String) {
        context.portalDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setAppLanguage(language: String) {
        context.portalDataStore.edit { it[Keys.APP_LANGUAGE] = language }
    }

    suspend fun setDistanceUnit(unit: String) {
        context.portalDataStore.edit { it[Keys.DISTANCE_UNIT] = unit }
    }

    suspend fun setBillingCurrency(currency: String) {
        context.portalDataStore.edit { it[Keys.BILLING_CURRENCY] = currency }
    }

    suspend fun setPushAlertsEnabled(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.PUSH_ALERTS] = enabled }
    }

    suspend fun setIdleAlertsEnabled(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.IDLE_ALERTS] = enabled }
    }

    suspend fun setOverspeedWarningEnabled(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.OVERSPEED_WARNING] = enabled }
    }

    suspend fun setVoiceAlertsEnabled(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.VOICE_ALERTS] = enabled }
    }

    suspend fun setVoiceVolume(volume: Float) {
        context.portalDataStore.edit { it[Keys.VOICE_VOLUME] = volume.coerceIn(0.0f, 1.0f) }
    }

    suspend fun setVoiceLanguage(language: String) {
        val safe = if (language in setOf("Auto", "English", "বাংলা")) language else "Auto"
        context.portalDataStore.edit { it[Keys.VOICE_LANGUAGE] = safe }
    }

    suspend fun setFcmToken(token: String?) {
        val clean = token?.trim().orEmpty()
        context.portalDataStore.edit { prefs ->
            if (clean.isNotBlank()) prefs[Keys.FCM_TOKEN] = clean
            else prefs.remove(Keys.FCM_TOKEN)
        }
    }

    suspend fun setAlarmSoundEnabled(enabled: Boolean) {
        context.portalDataStore.edit {
            it[Keys.ALARM_SOUND_ENABLED] = enabled
            it[Keys.OVERSPEED_WARNING] = enabled
        }
    }

    suspend fun setVibrateOnTapEnabled(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.VIBRATE_ON_TAP_ENABLED] = enabled }
    }

    suspend fun setUse24HourFormat(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.USE_24_HOUR_FORMAT] = enabled }
    }

    suspend fun setDefaultFuelPrice(pricePerLitre: Double?) {
        context.portalDataStore.edit { prefs ->
            if (pricePerLitre != null && pricePerLitre > 0.0) {
                prefs[Keys.DEFAULT_FUEL_PRICE] = pricePerLitre
            } else {
                prefs.remove(Keys.DEFAULT_FUEL_PRICE)
            }
        }
    }

    suspend fun setDefaultKmPerLitre(kmPerLitre: Double?) {
        context.portalDataStore.edit { prefs ->
            if (kmPerLitre != null && kmPerLitre > 0.0) {
                prefs[Keys.DEFAULT_KM_PER_LITRE] = kmPerLitre
            } else {
                prefs.remove(Keys.DEFAULT_KM_PER_LITRE)
            }
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.APP_LOCK] = enabled }
    }

    suspend fun saveVehicleAlertRule(deviceId: Long, rule: VehicleAlertRule) {
        context.portalDataStore.edit { prefs ->
            val current = decodeVehicleAlertRules(prefs[Keys.VEHICLE_ALERT_RULES_JSON]).toMutableMap()
            current[deviceId] = rule
            prefs[Keys.VEHICLE_ALERT_RULES_JSON] = encodeVehicleAlertRules(current)
        }
    }

    suspend fun setVehicleNotificationEnabled(deviceId: Long, enabled: Boolean) {
        context.portalDataStore.edit { prefs ->
            val current = decodeVehicleAlertRules(prefs[Keys.VEHICLE_ALERT_RULES_JSON]).toMutableMap()
            val existing = current[deviceId] ?: VehicleAlertRule()
            current[deviceId] = existing.copy(notificationsEnabled = enabled)
            prefs[Keys.VEHICLE_ALERT_RULES_JSON] = encodeVehicleAlertRules(current)
        }
    }

    suspend fun setAllVehicleNotificationsEnabled(deviceIds: List<Long>, enabled: Boolean) {
        context.portalDataStore.edit { prefs ->
            val current = decodeVehicleAlertRules(prefs[Keys.VEHICLE_ALERT_RULES_JSON]).toMutableMap()
            deviceIds.forEach { id ->
                val existing = current[id] ?: VehicleAlertRule()
                current[id] = existing.copy(notificationsEnabled = enabled)
            }
            prefs[Keys.VEHICLE_ALERT_RULES_JSON] = encodeVehicleAlertRules(current)
        }
    }

    suspend fun saveVehicleOverride(deviceId: Long, updater: (VehicleCustomOverride?) -> VehicleCustomOverride) {
        context.portalDataStore.edit { prefs ->
            val current = decodeVehicleOverrides(prefs[Keys.VEHICLE_OVERRIDES_JSON]).toMutableMap()
            current[deviceId] = updater(current[deviceId])
            prefs[Keys.VEHICLE_OVERRIDES_JSON] = encodeVehicleOverrides(current)
        }
    }

    suspend fun applyCloudTrackerConfig(config: UserTrackerConfig) {
        context.portalDataStore.edit { prefs ->
            if (config.themeMode in setOf("Dark", "Light")) {
                prefs[Keys.THEME_MODE] = config.themeMode
            }
            if (config.appLanguage in setOf("English", "বাংলা")) {
                prefs[Keys.APP_LANGUAGE] = config.appLanguage
            }
            if (config.distanceUnit in setOf("Metric", "Imperial")) {
                prefs[Keys.DISTANCE_UNIT] = config.distanceUnit
            }
            if (config.billingCurrency in setOf("BDT", "USD", "INR", "SAR")) {
                prefs[Keys.BILLING_CURRENCY] = config.billingCurrency
            }
            prefs[Keys.PUSH_ALERTS] = config.pushAlertsEnabled
            prefs[Keys.IDLE_ALERTS] = config.idleAlertsEnabled
            prefs[Keys.OVERSPEED_WARNING] = config.overspeedWarningEnabled
            prefs[Keys.VOICE_ALERTS] = config.voiceAlertsEnabled
            prefs[Keys.VOICE_VOLUME] = config.voiceVolume.toFloat().coerceIn(0.0f, 1.0f)
            if (config.voiceLanguage in setOf("Auto", "English", "বাংলা")) {
                prefs[Keys.VOICE_LANGUAGE] = config.voiceLanguage
            }
            val normalizedGateway = normalizeUrl(config.gatewayUrl)?.takeUnless { isRemovedServerUrl(it) }
            if (normalizedGateway != null && prefs[Keys.USER_API_HASH].isNullOrBlank()) {
                prefs[Keys.GATEWAY_URL] = normalizedGateway
                prefs[Keys.ACTIVE_PORTAL_URL] = normalizedGateway
            }
        }
    }

    suspend fun mergeCloudVehicleConfigs(cloudConfigs: List<VehicleCloudConfig>) {
        if (cloudConfigs.isEmpty()) return
        context.portalDataStore.edit { prefs ->
            val currentRules = decodeVehicleAlertRules(prefs[Keys.VEHICLE_ALERT_RULES_JSON]).toMutableMap()
            val currentOverrides = decodeVehicleOverrides(prefs[Keys.VEHICLE_OVERRIDES_JSON]).toMutableMap()
            var rulesChanged = false
            var overridesChanged = false

            cloudConfigs.forEach { cfg ->
                if (cfg.deviceId > 0L) {
                    val existingRule = currentRules[cfg.deviceId]
                    val nextRule = (existingRule ?: VehicleAlertRule()).copy(
                        notificationsEnabled = cfg.notificationsEnabled,
                        speedLimitKmh = cfg.speedLimitKmh.coerceIn(0, 300),
                        engineOnOffAlert = cfg.engineOnOffAlert,
                        parkingModeEnabled = cfg.parkingModeEnabled
                    )
                    if (existingRule != nextRule) {
                        currentRules[cfg.deviceId] = nextRule
                        rulesChanged = true
                    }
                    if (cfg.customName != null || cfg.iconTypeKey != null || cfg.customOdometerKm != null) {
                        val existingOv = currentOverrides[cfg.deviceId] ?: VehicleCustomOverride()
                        val nextOv = existingOv.copy(
                            customName = cfg.customName?.takeIf { it.isNotBlank() } ?: existingOv.customName,
                            iconTypeKey = cfg.iconTypeKey?.takeIf { it.isNotBlank() } ?: existingOv.iconTypeKey,
                            customOdometerKm = cfg.customOdometerKm ?: existingOv.customOdometerKm
                        )
                        if (existingOv != nextOv) {
                            currentOverrides[cfg.deviceId] = nextOv
                            overridesChanged = true
                        }
                    }
                }
            }
            if (rulesChanged) {
                prefs[Keys.VEHICLE_ALERT_RULES_JSON] = encodeVehicleAlertRules(currentRules)
            }
            if (overridesChanged) {
                prefs[Keys.VEHICLE_OVERRIDES_JSON] = encodeVehicleOverrides(currentOverrides)
            }
        }
    }

    suspend fun setActivePortalUrl(url: String) {
        val normalized = normalizeUrl(url)?.takeUnless { isRemovedServerUrl(it) } ?: return
        context.portalDataStore.edit { it[Keys.ACTIVE_PORTAL_URL] = normalized }
    }

    suspend fun addBookmark(name: String, rawUrl: String): Boolean {
        val normalized = normalizeUrl(rawUrl)?.takeUnless { isRemovedServerUrl(it) } ?: return false
        val cleanName = name.trim().ifEmpty {
            android.net.Uri.parse(normalized).host ?: "Custom Portal"
        }
        val deterministicId = stableBookmarkId(normalized)
        context.portalDataStore.edit { prefs ->
            val current = decodeBookmarks(prefs[Keys.BOOKMARKS_JSON]).toMutableList()
            if (current.none { it.url.equals(normalized, ignoreCase = true) }) {
                current.add(
                    PortalBookmark(
                        id = deterministicId,
                        name = cleanName,
                        url = normalized,
                        isPrimary = false
                    )
                )
            }
            prefs[Keys.BOOKMARKS_JSON] = encodeBookmarks(current)
        }
        return true
    }

    suspend fun removeBookmark(bookmarkId: String): String? {
        var removedUrl: String? = null
        context.portalDataStore.edit { prefs ->
            val existing = decodeBookmarks(prefs[Keys.BOOKMARKS_JSON])
            removedUrl = existing.firstOrNull { it.id == bookmarkId && !it.isPrimary }?.url
            val current = existing.filterNot { it.id == bookmarkId && !it.isPrimary }
            prefs[Keys.BOOKMARKS_JSON] = encodeBookmarks(current)
            val activeUrl = prefs[Keys.ACTIVE_PORTAL_URL]
            if (activeUrl != null && current.none { it.url == activeUrl }) {
                prefs[Keys.ACTIVE_PORTAL_URL] = PRIMARY_PORTAL_URL
            }
        }
        return removedUrl
    }

    private fun decodeBookmarks(json: String?): List<PortalBookmark> {
        val defaults = defaultBookmarks()
        if (json.isNullOrBlank()) return defaults
        return runCatching {
            val array = JSONArray(json)
            val list = mutableListOf<PortalBookmark>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val url = obj.optString("url")
                if (url.isNotBlank() && !isRemovedServerUrl(url)) {
                    list.add(
                        PortalBookmark(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            name = obj.optString("name", "Portal"),
                            url = url,
                            isPrimary = obj.optBoolean("isPrimary", false)
                        )
                    )
                }
            }
            if (list.none { it.isPrimary }) {
                defaults + list
            } else {
                list
            }
        }.getOrDefault(defaults)
    }

    private fun encodeBookmarks(bookmarks: List<PortalBookmark>): String {
        val array = JSONArray()
        bookmarks.forEach { bookmark ->
            array.put(
                JSONObject().apply {
                    put("id", bookmark.id)
                    put("name", bookmark.name)
                    put("url", bookmark.url)
                    put("isPrimary", bookmark.isPrimary)
                }
            )
        }
        return array.toString()
    }

    suspend fun addLocalGpsLog(label: String, telemetry: DeviceTelemetryState.Active) {
        val cleanLabel = label.trim().ifEmpty { "Device Checkpoint" }.take(80)
        val lat = telemetry.latitude.coerceIn(-90.0, 90.0)
        val lng = telemetry.longitude.coerceIn(-180.0, 180.0)
        val speedKmh = (((telemetry.speedMps ?: 0f) * 3.6).coerceIn(0.0, 2000.0) * 10.0)
            .roundToInt() / 10.0
        val bearing = ((telemetry.bearingDegrees ?: 0f).toDouble()).coerceIn(0.0, 360.0)
        val accuracy = ((telemetry.accuracyMeters ?: 0f).toDouble()).coerceIn(0.0, 50000.0)
        val provider = telemetry.provider.trim().ifEmpty { "fused" }.take(40)
        val nowMillis = System.currentTimeMillis()
        val newEntry = GpsTrackLog(
            id = UUID.randomUUID().toString(),
            userId = "local",
            label = cleanLabel,
            latitude = lat,
            longitude = lng,
            speedKmh = speedKmh,
            bearingDegrees = bearing,
            accuracyMeters = accuracy,
            provider = provider,
            createdAt = Timestamp(Date(nowMillis))
        )
        context.portalDataStore.edit { prefs ->
            val current = decodeLocalGpsLogs(prefs[Keys.LOCAL_GPS_LOGS_JSON]).toMutableList()
            current.add(0, newEntry)
            val trimmed = current.take(50)
            prefs[Keys.LOCAL_GPS_LOGS_JSON] = encodeLocalGpsLogs(trimmed)
        }
    }

    suspend fun deleteLocalGpsLog(logId: String) {
        context.portalDataStore.edit { prefs ->
            val updated = decodeLocalGpsLogs(prefs[Keys.LOCAL_GPS_LOGS_JSON])
                .filterNot { it.id == logId }
            prefs[Keys.LOCAL_GPS_LOGS_JSON] = encodeLocalGpsLogs(updated)
        }
    }

    private fun decodeLocalGpsLogs(json: String?): List<GpsTrackLog> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            val list = mutableListOf<GpsTrackLog>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val tsMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                list.add(
                    GpsTrackLog(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        userId = "local",
                        label = obj.optString("label", "Checkpoint"),
                        latitude = obj.optDouble("latitude", 0.0),
                        longitude = obj.optDouble("longitude", 0.0),
                        speedKmh = obj.optDouble("speedKmh", 0.0),
                        bearingDegrees = obj.optDouble("bearingDegrees", 0.0),
                        accuracyMeters = obj.optDouble("accuracyMeters", 0.0),
                        provider = obj.optString("provider", "fused"),
                        createdAt = Timestamp(Date(tsMillis))
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun encodeLocalGpsLogs(logs: List<GpsTrackLog>): String {
        val array = JSONArray()
        logs.forEach { log ->
            array.put(
                JSONObject().apply {
                    put("id", log.id)
                    put("label", log.label)
                    put("latitude", log.latitude)
                    put("longitude", log.longitude)
                    put("speedKmh", log.speedKmh)
                    put("bearingDegrees", log.bearingDegrees)
                    put("accuracyMeters", log.accuracyMeters)
                    put("provider", log.provider)
                    put("createdAtMillis", log.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                }
            )
        }
        return array.toString()
    }

    private fun decodeVehicleAlertRules(json: String?): Map<Long, VehicleAlertRule> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val map = mutableMapOf<Long, VehicleAlertRule>()
            obj.keys().forEach { k ->
                val id = k.toLongOrNull() ?: return@forEach
                val item = obj.optJSONObject(k) ?: return@forEach
                val lat = item.optDouble("parkingLat", Double.NaN).takeIf { !it.isNaN() }
                val lng = item.optDouble("parkingLng", Double.NaN).takeIf { !it.isNaN() }
                map[id] = VehicleAlertRule(
                    speedLimitKmh = item.optInt("speedLimitKmh", 0),
                    engineOnOffAlert = item.optBoolean("engineOnOffAlert", false),
                    parkingModeEnabled = item.optBoolean("parkingModeEnabled", false),
                    parkingAnchorLat = lat,
                    parkingAnchorLng = lng,
                    notificationsEnabled = item.optBoolean("notificationsEnabled", true)
                )
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun encodeVehicleAlertRules(rules: Map<Long, VehicleAlertRule>): String {
        val obj = JSONObject()
        rules.forEach { (id, rule) ->
            obj.put(
                id.toString(),
                JSONObject().apply {
                    put("speedLimitKmh", rule.speedLimitKmh)
                    put("engineOnOffAlert", rule.engineOnOffAlert)
                    put("parkingModeEnabled", rule.parkingModeEnabled)
                    put("notificationsEnabled", rule.notificationsEnabled)
                    if (rule.parkingAnchorLat != null && rule.parkingAnchorLng != null) {
                        put("parkingLat", rule.parkingAnchorLat)
                        put("parkingLng", rule.parkingAnchorLng)
                    }
                }
            )
        }
        return obj.toString()
    }

    private fun decodeVehicleOverrides(json: String?): Map<Long, VehicleCustomOverride> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val map = mutableMapOf<Long, VehicleCustomOverride>()
            obj.keys().forEach { k ->
                val id = k.toLongOrNull() ?: return@forEach
                val item = obj.optJSONObject(k) ?: return@forEach
                val odometer = item.optDouble("customOdometerKm", Double.NaN).takeIf { !it.isNaN() }
                val fuelPrice = item.optDouble("fuelPricePerLitre", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                val kmPerL = item.optDouble("kmPerLitre", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                val locked = if (item.has("engineLocked") && !item.isNull("engineLocked")) {
                    item.optBoolean("engineLocked")
                } else {
                    null
                }
                map[id] = VehicleCustomOverride(
                    customName = item.optString("customName").takeIf { it.isNotBlank() },
                    iconTypeKey = item.optString("iconTypeKey").takeIf { it.isNotBlank() },
                    customIconDataUri = item.optString("customIconDataUri").takeIf { it.isNotBlank() },
                    customOdometerKm = odometer,
                    engineLocked = locked,
                    fuelPricePerLitre = fuelPrice,
                    kmPerLitre = kmPerL,
                    simNumber = item.optString("simNumber").takeIf { it.isNotBlank() }
                )
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun encodeVehicleOverrides(overrides: Map<Long, VehicleCustomOverride>): String {
        val obj = JSONObject()
        overrides.forEach { (id, ov) ->
            obj.put(
                id.toString(),
                JSONObject().apply {
                    ov.customName?.let { put("customName", it) }
                    ov.iconTypeKey?.let { put("iconTypeKey", it) }
                    ov.customIconDataUri?.takeIf { it.isNotBlank() }?.let { put("customIconDataUri", it) }
                    ov.customOdometerKm?.let { put("customOdometerKm", it) }
                    ov.engineLocked?.let { put("engineLocked", it) }
                    ov.fuelPricePerLitre?.let { put("fuelPricePerLitre", it) }
                    ov.kmPerLitre?.let { put("kmPerLitre", it) }
                    ov.simNumber?.let { put("simNumber", it) }
                }
            )
        }
        return obj.toString()
    }

    companion object {
        fun isRemovedServerUrl(raw: String?): Boolean {
            val trimmed = raw
                ?.replace(Regex("[\\u200B-\\u200D\\uFEFF\\u00A0\\r\\n]"), "")
                ?.trim()
                ?.trim('"', '\'', '`')
                ?.trim()
                .orEmpty()
            if (trimmed.isEmpty()) return false
            val candidate = if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val host = candidate.toHttpUrlOrNull()?.host?.lowercase(java.util.Locale.US)
                ?: trimmed.lowercase(java.util.Locale.US)
            return host == "azantechltd.com" || host.endsWith(".azantechltd.com")
        }

        fun normalizeUrl(raw: String): String? {
            val cleaned = raw
                .replace(Regex("[\\u200B-\\u200D\\uFEFF\\u00A0\\r\\n]"), "")
                .trim()
                .trim('"', '\'', '`')
                .trim()
                .trimEnd('/')
            if (cleaned.isEmpty() || cleaned.any { it.isWhitespace() }) return null
            val candidate = if (cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true)
            ) {
                cleaned
            } else {
                "https://$cleaned"
            }
            val parsed = candidate.toHttpUrlOrNull() ?: return null
            val scheme = parsed.scheme.lowercase(java.util.Locale.US)
            val host = parsed.host.lowercase(java.util.Locale.US)
            if ((scheme != "https" && scheme != "http") || host.isBlank() ||
                (!host.contains(".") && !host.equals("localhost", ignoreCase = true) && !host.contains(":"))
            ) {
                return null
            }
            val port = parsed.port
            val portPart = when {
                port <= 0 -> ""
                scheme == "https" && port == 443 -> ""
                scheme == "http" && port == 80 -> ""
                else -> ":$port"
            }
            var path = parsed.encodedPath.trimEnd('/')
            val uiOrApiSuffixes = listOf(
                "/api/v2/login",
                "/api/v1/login",
                "/api/auth/login",
                "/api/user/login",
                "/api/login",
                "/api/session/token",
                "/api/session",
                "/api",
                "/mobile/func/fn_connect.php",
                "/func/fn_connect.php",
                "/mobile/func/fn_objects.php",
                "/func/fn_objects.php",
                "/authentication/create",
                "/authentication",
                "/auth/login",
                "/users/sign_in",
                "/sign-in",
                "/signin",
                "/login.php",
                "/login",
                "/objects",
                "/dashboard",
                "/tracking",
                "/index.php",
                "/index.html",
                "/home"
            )
            var changed: Boolean
            do {
                changed = false
                for (suffix in uiOrApiSuffixes) {
                    if (path.endsWith(suffix, ignoreCase = true)) {
                        path = path.dropLast(suffix.length).trimEnd('/')
                        changed = true
                        break
                    }
                }
            } while (changed && path.isNotEmpty())
            val safePath = if (path == "/") "" else path
            return "$scheme://$host$portPart$safePath"
        }

        fun stableBookmarkId(normalizedUrl: String): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(normalizedUrl.lowercase(java.util.Locale.US).toByteArray(Charsets.UTF_8))
            val hex = digest.take(12).joinToString("") { "%02x".format(it) }
            return "bm_$hex"
        }

        private const val MAX_SAVED_LOGIN_ACCOUNTS = 15

        fun decodeSavedAccountsJson(json: String?): List<SavedLoginAccount> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(json)
                val list = mutableListOf<SavedLoginAccount>()
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val email = obj.optString("email").trim()
                    val password = obj.optString("password")
                    val rawGateway = obj.optString("gatewayUrl").trim()
                    val gateway = normalizeUrl(rawGateway) ?: PRIMARY_PORTAL_URL
                    val lastUsed = obj.optLong("lastUsedMillis", 0L)
                    if (email.isNotBlank() && password.isNotBlank() && !isRemovedServerUrl(rawGateway) && !isRemovedServerUrl(gateway)) {
                        list.add(
                            SavedLoginAccount(
                                email = email,
                                password = password,
                                gatewayUrl = gateway,
                                lastUsedMillis = lastUsed
                            )
                        )
                    }
                }
                list.sortedByDescending { it.lastUsedMillis }.take(MAX_SAVED_LOGIN_ACCOUNTS)
            }.getOrDefault(emptyList())
        }

        fun encodeSavedAccountsJson(accounts: List<SavedLoginAccount>): String {
            val array = JSONArray()
            accounts
                .filterNot { isRemovedServerUrl(it.gatewayUrl) }
                .take(MAX_SAVED_LOGIN_ACCOUNTS)
                .forEach { acc ->
                    array.put(
                        JSONObject().apply {
                            put("email", acc.email.trim())
                            put("password", acc.password)
                            put("gatewayUrl", normalizeUrl(acc.gatewayUrl) ?: PRIMARY_PORTAL_URL)
                            put("lastUsedMillis", acc.lastUsedMillis)
                        }
                    )
                }
            return array.toString()
        }

        fun upsertSavedAccountsList(
            existing: List<SavedLoginAccount>,
            newAccount: SavedLoginAccount
        ): List<SavedLoginAccount> {
            val cleanEmail = newAccount.email.trim()
            if (cleanEmail.isBlank() || newAccount.password.isBlank()) return existing
            if (isRemovedServerUrl(newAccount.gatewayUrl)) return existing.filterNot { isRemovedServerUrl(it.gatewayUrl) }
            val cleanGateway = normalizeUrl(newAccount.gatewayUrl) ?: PRIMARY_PORTAL_URL
            val normalizedNew = newAccount.copy(
                email = cleanEmail,
                gatewayUrl = cleanGateway
            )
            val filtered = existing.filterNot {
                it.email.trim().equals(cleanEmail, ignoreCase = true) &&
                    (normalizeUrl(it.gatewayUrl) ?: PRIMARY_PORTAL_URL).equals(cleanGateway, ignoreCase = true)
            }
            return (listOf(normalizedNew) + filtered).take(MAX_SAVED_LOGIN_ACCOUNTS)
        }

        fun removeSavedAccountFromList(
            existing: List<SavedLoginAccount>,
            target: SavedLoginAccount
        ): List<SavedLoginAccount> {
            val cleanEmail = target.email.trim()
            val cleanGateway = normalizeUrl(target.gatewayUrl) ?: PRIMARY_PORTAL_URL
            return existing.filterNot {
                it.email.trim().equals(cleanEmail, ignoreCase = true) &&
                    (normalizeUrl(it.gatewayUrl) ?: PRIMARY_PORTAL_URL).equals(cleanGateway, ignoreCase = true)
            }
        }

        fun generateAdminPinSalt(): String {
            val bytes = ByteArray(16)
            java.security.SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun hashAdminPin(pin: String, salt: String): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            var acc = "$salt:${pin.trim()}".toByteArray(Charsets.UTF_8)
            repeat(10_000) {
                digest.reset()
                digest.update(salt.toByteArray(Charsets.UTF_8))
                digest.update(acc)
                acc = digest.digest()
            }
            return acc.joinToString("") { "%02x".format(it) }
        }

        fun verifyAdminPin(pin: String, salt: String, expectedHash: String): Boolean {
            if (pin.isBlank() || salt.isBlank() || expectedHash.isBlank()) return false
            val computed = hashAdminPin(pin, salt).toByteArray(Charsets.UTF_8)
            val expected = expectedHash.toByteArray(Charsets.UTF_8)
            return java.security.MessageDigest.isEqual(computed, expected)
        }

        fun decodeCustomSliderImagesJson(json: String?): List<String> {
            if (json.isNullOrBlank()) return defaultCustomSliderSlots()
            return runCatching {
                val arr = JSONArray(json)
                val items = List(OWNER_SLIDER_SLOT_COUNT) { idx ->
                    val raw = arr.optString(idx, "").trim()
                    if (isValidSliderImageSource(raw)) raw else ""
                }
                items
            }.getOrDefault(defaultCustomSliderSlots())
        }

        fun encodeCustomSliderImagesJson(images: List<String>): String {
            val normalized = normalizeCustomSliderSlots(images)
            val arr = JSONArray()
            normalized.forEach { arr.put(it) }
            return arr.toString()
        }
    }
}
