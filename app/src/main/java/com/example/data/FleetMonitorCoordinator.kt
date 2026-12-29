package com.example.data

import android.content.Context
import android.location.Location
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class FleetMonitorCoordinator private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val coordinatorScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + AppTelemetryMonitor.coroutineExceptionHandler("FleetMonitorCoordinator")
    )
    val apiClient = GpswoxApiClient()
    val startupCache = FleetStartupCache(appContext)
    val preferencesRepository = PortalPreferencesRepository(appContext)
    private val locationTracker = DeviceLocationTracker(appContext)
    val voiceNotifier = FleetVoiceNotifier(appContext)
    val historyStore = NotificationHistoryStore(appContext)
    val notificationHistory: StateFlow<List<NotificationHistoryItem>> = historyStore.historyFlow

    private val pollMutex = Mutex()
    private var eventsJob: Job? = null
    private var geofencesJob: Job? = null
    private var addressEnrichmentJob: Job? = null
    private var mileageEnrichmentJob: Job? = null
    @Volatile
    private var lastMileageEnrichMillis: Long = 0L
    @Volatile
    private var lastFullDevicesSyncMillis: Long = 0L
    @Volatile
    private var lastDeltaServerTimeSec: Long = 0L
    @Volatile
    private var consecutivePollFailures: Int = 0

    private val _vehicles = MutableStateFlow<List<FleetVehicle>>(emptyList())
    val vehicles: StateFlow<List<FleetVehicle>> = _vehicles.asStateFlow()

    private val _alerts = MutableStateFlow<List<FleetAlert>>(emptyList())
    val alerts: StateFlow<List<FleetAlert>> = _alerts.asStateFlow()

    private val _geofences = MutableStateFlow<List<FleetGeofence>>(emptyList())
    val geofences: StateFlow<List<FleetGeofence>> = _geofences.asStateFlow()

    private val _lastFleetSyncMillis = MutableStateFlow(0L)
    val lastFleetSyncMillis: StateFlow<Long> = _lastFleetSyncMillis.asStateFlow()

    private val _fleetError = MutableStateFlow<String?>(null)
    val fleetError: StateFlow<String?> = _fleetError.asStateFlow()

    private val _liveVoiceBanner = MutableStateFlow<String?>(null)
    val liveVoiceBanner: StateFlow<String?> = _liveVoiceBanner.asStateFlow()

    private val _vehicleTrails = MutableStateFlow<Map<Long, List<Pair<Double, Double>>>>(emptyMap())
    val vehicleTrails: StateFlow<Map<Long, List<Pair<Double, Double>>>> = _vehicleTrails.asStateFlow()

    @Volatile
    var isUiForeground: Boolean = false
        private set

    @Volatile
    var isLiveTrackingView: Boolean = false
        private set

    @Volatile
    var backgroundPausedByUser: Boolean = runCatching {
        startupCache.isBackgroundMonitorPaused()
    }.getOrDefault(false)
        private set

    @Volatile
    var activeGatewayUrl: String? = null
        private set

    @Volatile
    var activeApiHash: String? = null
        private set

    @Volatile
    private var latestPrefs: PortalPreferences = runCatching {
        startupCache.loadInitialPreferences()
    }.getOrDefault(PortalPreferences())

    @Volatile
    private var pendingVoiceOverride: Boolean? = null

    @Volatile
    private var pendingPushOverride: Boolean? = null

    private val addressCache = ConcurrentHashMap<String, String>()
    private val failedAddressCooldown = ConcurrentHashMap<String, Long>()
    private val inFlightAddressKeys = ConcurrentHashMap.newKeySet<String>()
    private val nominatimMutex = Mutex()
    @Volatile
    private var lastNominatimCallMillis: Long = 0L
    private val todayMileageCache = ConcurrentHashMap<Long, Pair<Long, Double>>()
    private val previousPositions = ConcurrentHashMap<Long, Pair<Double, Double>>()
    private val vehicleSnapshots = ConcurrentHashMap<Long, VehicleTransitionSnapshot>()
    private val savedGeofenceMembership = ConcurrentHashMap<Long, Set<Long>>()
    private val seenEventIds = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var vehicleBaselineCaptured = false

    @Volatile
    private var eventBaselineCaptured = false

    private data class VehicleTransitionSnapshot(
        val status: VehicleMotionStatus,
        val ignitionOn: Boolean?,
        val notifiedLat: Double,
        val notifiedLng: Double,
        val notifiedAddress: String,
        val lastLocationNotifyMillis: Long,
        val lastOverspeedNotifyMillis: Long = 0L,
        val lastParkingBreachMillis: Long = 0L,
        val isOffline: Boolean = false,
        val hasValidGps: Boolean = true,
        val insideGeofenceIds: Set<Long> = emptySet()
    )

    init {
        runCatching {
            voiceNotifier.setVoiceEnabled(latestPrefs.voiceAlertsEnabled)
            voiceNotifier.setVoiceVolume(latestPrefs.voiceVolume)
        }
        coordinatorScope.launch {
            runCatching {
                savedGeofenceMembership.putAll(startupCache.loadSavedGeofenceIds())
            }
            runCatching {
                val cachedIds = startupCache.loadSeenEventIds()
                if (cachedIds.isNotEmpty()) {
                    seenEventIds.addAll(cachedIds)
                    eventBaselineCaptured = true
                }
            }
            runCatching {
                val cachedAddresses = startupCache.loadResolvedAddressCache()
                if (cachedAddresses.isNotEmpty()) {
                    addressCache.putAll(cachedAddresses)
                }
            }
        }
        coordinatorScope.launch {
            preferencesRepository.preferencesFlow
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(latestPrefs)
                }
                .collect { prefs ->
                    val voiceOverride = pendingVoiceOverride
                    val resolvedVoice = if (voiceOverride != null) {
                        if (prefs.voiceAlertsEnabled == voiceOverride) {
                            pendingVoiceOverride = null
                        }
                        voiceOverride
                    } else {
                        prefs.voiceAlertsEnabled
                    }
                    val pushOverride = pendingPushOverride
                    val resolvedPush = if (pushOverride != null) {
                        if (prefs.pushAlertsEnabled == pushOverride) {
                            pendingPushOverride = null
                        }
                        pushOverride
                    } else {
                        prefs.pushAlertsEnabled
                    }
                    val effective = prefs.copy(
                        voiceAlertsEnabled = resolvedVoice,
                        pushAlertsEnabled = resolvedPush
                    )
                    latestPrefs = effective
                    startupCache.syncPreferencesSnapshot(effective)
                    voiceNotifier.setVoiceEnabled(effective.voiceAlertsEnabled)
                    voiceNotifier.setVoiceVolume(effective.voiceVolume)
                }
        }
    }

    fun updateUiVisibility(foreground: Boolean, liveTracking: Boolean) {
        isUiForeground = foreground
        isLiveTrackingView = liveTracking
        if (foreground) {
            backgroundPausedByUser = false
            startupCache.setBackgroundMonitorPaused(false)
        }
    }

    fun setBackgroundPaused(paused: Boolean) {
        backgroundPausedByUser = paused
        startupCache.setBackgroundMonitorPaused(paused)
    }

    fun setVoiceAlertsEnabledImmediate(enabled: Boolean) {
        pendingVoiceOverride = enabled
        latestPrefs = latestPrefs.copy(voiceAlertsEnabled = enabled)
        startupCache.setVoiceAlertsEnabled(enabled)
        voiceNotifier.setVoiceEnabled(enabled)
        if (enabled) {
            voiceNotifier.warmUpTts()
        } else {
            _liveVoiceBanner.value = null
        }
    }

    fun setPushAlertsEnabledImmediate(enabled: Boolean) {
        pendingPushOverride = enabled
        latestPrefs = latestPrefs.copy(pushAlertsEnabled = enabled)
        startupCache.setPushAlertsEnabled(enabled)
    }

    fun setVoiceVolumeImmediate(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        latestPrefs = latestPrefs.copy(voiceVolume = clamped)
        startupCache.syncPreferencesSnapshot(latestPrefs)
        voiceNotifier.setVoiceVolume(clamped)
    }

    fun setVoiceLanguageImmediate(language: String) {
        latestPrefs = latestPrefs.copy(voiceLanguage = language)
        startupCache.syncPreferencesSnapshot(latestPrefs)
    }

    suspend fun syncFcmToken(token: String) {
        val clean = token.trim()
        if (clean.isBlank()) return
        startupCache.saveFcmToken(clean)
        latestPrefs = latestPrefs.copy(fcmToken = clean)
        runCatching { preferencesRepository.setFcmToken(clean) }

        val prefs = currentPreferences()
        val hash = activeApiHash ?: prefs.userApiHash
        val gateway = activeGatewayUrl ?: prefs.gatewayUrl
        if (!hash.isNullOrBlank()) {
            runCatching { apiClient.sendFcmToken(gateway, hash, clean) }
        }
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        if (!uid.isNullOrBlank()) {
            runCatching {
                FirebaseTrackerRepository(appContext).saveFcmToken(
                    userId = uid,
                    token = clean,
                    gatewayUrl = gateway,
                    autoSyncGps = !backgroundPausedByUser
                )
            }
        }
    }

    fun recommendedDelayMillis(): Long {
        val list = _vehicles.value
        val hasMovingVehicle = list.any {
            it.status == VehicleMotionStatus.Moving && !it.isOffline && !it.isExpired && !it.isInactive
        }
        val baseDelay = when {
            isLiveTrackingView -> 1_100L
            isUiForeground -> 1_800L
            hasMovingVehicle -> 3_500L
            else -> 6_000L
        }
        val maxBackoff = if (isUiForeground) 4_000L else 18_000L
        return PerformanceUtils.computeAdaptivePollDelayMs(
            baseDelayMs = baseDelay,
            consecutiveFailures = consecutivePollFailures,
            maxBackoffMs = maxBackoff
        )
    }

    fun setActiveSession(gatewayUrl: String?, apiHash: String?) {
        activeGatewayUrl = gatewayUrl
        activeApiHash = apiHash
        if (!apiHash.isNullOrBlank()) {
            backgroundPausedByUser = false
            startupCache.setBackgroundMonitorPaused(false)
        }
    }

    fun applyPreloadedVehicles(gatewayUrl: String, list: List<FleetVehicle>) {
        if (list.isEmpty()) return
        val now = System.currentTimeMillis()
        _vehicles.value = list
        _fleetError.value = null
        _lastFleetSyncMillis.value = now
        lastFullDevicesSyncMillis = now
        consecutivePollFailures = 0
        coordinatorScope.launch {
            startupCache.saveVehiclesIfDue(gatewayUrl, list, force = true)
        }
    }

    fun seedCachedVehiclesIfEmpty(gatewayUrl: String) {
        if (_vehicles.value.isEmpty()) {
            val cached = startupCache.loadVehicles(gatewayUrl)
            if (cached.isNotEmpty()) {
                _vehicles.value = cached
            }
        }
        seedBaselineFromCacheIfNeeded(gatewayUrl)
    }

    private fun seedBaselineFromCacheIfNeeded(gatewayUrl: String) {
        if (vehicleBaselineCaptured) return
        val recent = startupCache.loadRecentVehiclesForBaseline(gatewayUrl)
        if (recent.isEmpty()) return
        val now = System.currentTimeMillis()
        recent.forEach { v ->
            val validCoords = v.latitude.isFinite() && v.longitude.isFinite() && (v.latitude != 0.0 || v.longitude != 0.0)
            vehicleSnapshots[v.id] = VehicleTransitionSnapshot(
                status = v.status,
                ignitionOn = v.ignitionOn,
                notifiedLat = v.latitude,
                notifiedLng = v.longitude,
                notifiedAddress = v.address,
                lastLocationNotifyMillis = now,
                isOffline = v.isOffline,
                hasValidGps = validCoords,
                insideGeofenceIds = savedGeofenceMembership[v.id].orEmpty()
            )
        }
        vehicleBaselineCaptured = true
    }

    fun clearSession(clearApiSession: Boolean = true) {
        activeGatewayUrl = null
        activeApiHash = null
        lastFullDevicesSyncMillis = 0L
        lastDeltaServerTimeSec = 0L
        addressEnrichmentJob?.cancel()
        addressEnrichmentJob = null
        mileageEnrichmentJob?.cancel()
        mileageEnrichmentJob = null
        addressCache.clear()
        todayMileageCache.clear()
        vehicleSnapshots.clear()
        savedGeofenceMembership.clear()
        vehicleBaselineCaptured = false
        seenEventIds.clear()
        eventBaselineCaptured = false
        previousPositions.clear()
        backgroundPausedByUser = false
        pendingVoiceOverride = null
        pendingPushOverride = null
        voiceNotifier.stopSpeakingNow()
        if (clearApiSession) {
            apiClient.clearPaymentUrlCache()
        }
        startupCache.clearSessionAndFleet()
        _vehicles.value = emptyList()
        _alerts.value = emptyList()
        _geofences.value = emptyList()
        _fleetError.value = null
        _lastFleetSyncMillis.value = 0L
        _vehicleTrails.value = emptyMap()
        _liveVoiceBanner.value = null
    }

    fun latestPreferencesSnapshot(): PortalPreferences = latestPrefs

    suspend fun currentPreferences(): PortalPreferences {
        return latestPrefs
    }

    suspend fun pollOnce(
        gatewayUrl: String,
        apiHash: String,
        fetchEvents: Boolean = true,
        awaitTransitions: Boolean = false,
        forceFullSync: Boolean = false
    ): Result<List<FleetVehicle>> = pollMutex.withLock {
        val prefs = currentPreferences()
        seedBaselineFromCacheIfNeeded(gatewayUrl)

        var syncEventsJob: Job? = null
        if (fetchEvents) {
            if (eventsJob?.isActive != true) {
                val job = coordinatorScope.launch {
                    apiClient.getEvents(gatewayUrl, apiHash).onSuccess { list ->
                        _alerts.value = list
                        evaluateNewServerAlerts(gatewayUrl, apiHash, list, currentPreferences())
                    }
                }
                eventsJob = job
                syncEventsJob = job
            } else {
                syncEventsJob = eventsJob
            }
            if (_geofences.value.isEmpty() && geofencesJob?.isActive != true) {
                geofencesJob = coordinatorScope.launch {
                    apiClient.getGeofences(gatewayUrl, apiHash).onSuccess { zones ->
                        _geofences.value = zones
                    }
                }
            }
        }

        val pollNowMs = System.currentTimeMillis()
        val currentVehicles = _vehicles.value
        val canUseDelta = !forceFullSync &&
            currentVehicles.isNotEmpty() &&
            !apiClient.isLatestDeltaUnsupported(gatewayUrl) &&
            lastDeltaServerTimeSec > 0L &&
            (pollNowMs - lastFullDevicesSyncMillis) < 90_000L

        var devicesResult: Result<List<FleetVehicle>>? = null
        if (canUseDelta) {
            val existingMap = currentVehicles.associateBy { it.id }
            val deltaResult = apiClient.getDevicesLatest(
                gatewayUrl = gatewayUrl,
                apiHash = apiHash,
                sinceUnixSec = (lastDeltaServerTimeSec - 1L).coerceAtLeast(0L),
                existingById = existingMap
            )
            val delta = deltaResult.getOrNull()
            if (deltaResult.isSuccess && delta != null) {
                lastDeltaServerTimeSec = delta.serverTimeSec
                val mergedList = if (delta.updates.isEmpty()) {
                    currentVehicles
                } else {
                    val deltaById = delta.updates.associateBy { it.id }
                    val updatedExisting = currentVehicles.map { existing -> deltaById[existing.id] ?: existing }
                    val newOnes = delta.updates.filter { it.id !in existingMap }
                    if (newOnes.isEmpty()) updatedExisting else updatedExisting + newOnes
                }
                devicesResult = Result.success(mergedList)
            }
        }

        if (devicesResult == null) {
            devicesResult = apiClient.getDevices(gatewayUrl, apiHash).also { fullRes ->
                if (fullRes.isSuccess) {
                    val doneNow = System.currentTimeMillis()
                    lastFullDevicesSyncMillis = doneNow
                    if (lastDeltaServerTimeSec <= 0L) {
                        lastDeltaServerTimeSec = doneNow / 1000L
                    }
                }
            }
        }

        val resolvedDevicesResult = devicesResult
        var evaluatedVehicles: List<FleetVehicle>? = null
        resolvedDevicesResult.onSuccess { list ->
            consecutivePollFailures = 0
            val freshPrefs = currentPreferences()
            val (enrichedImmediate, movingCount) = kotlinx.coroutines.withContext(Dispatchers.Default) {
                val processed = updateTrailsAndBearings(list.map { applyCachedEnrichment(it, freshPrefs) })
                PerformanceUtils.enforceMapCapacity(addressCache, 400)
                PerformanceUtils.enforceMapCapacity(todayMileageCache, 300)
                PerformanceUtils.enforceMapCapacity(previousPositions, 400)
                PerformanceUtils.enforceMapCapacity(vehicleSnapshots, 400)
                if (seenEventIds.size > 250) {
                    val keep = seenEventIds.take(150).toList()
                    seenEventIds.clear()
                    seenEventIds.addAll(keep)
                }
                processed to processed.count { it.status == VehicleMotionStatus.Moving }
            }
            evaluatedVehicles = enrichedImmediate
            if (_vehicles.value != enrichedImmediate) {
                _vehicles.value = enrichedImmediate
            }
            _fleetError.value = null
            _lastFleetSyncMillis.value = System.currentTimeMillis()
            AppTelemetryMonitor.markInitialFleetLoaded()
            AppTelemetryMonitor.updateFleetState(
                trackedCount = enrichedImmediate.size,
                movingCount = movingCount,
                consecutiveFailures = 0,
                backoffDelayMs = recommendedDelayMillis()
            )
            if (!awaitTransitions) {
                coordinatorScope.launch {
                    startupCache.saveVehiclesIfDue(gatewayUrl, enrichedImmediate)
                    evaluateVehicleTransitions(gatewayUrl, apiHash, enrichedImmediate, currentPreferences())
                }
            }
            launchVehicleEnrichment(gatewayUrl, apiHash, enrichedImmediate)
        }.onFailure { err ->
            consecutivePollFailures = (consecutivePollFailures + 1).coerceAtMost(8)
            val movingCount = _vehicles.value.count { it.status == VehicleMotionStatus.Moving }
            AppTelemetryMonitor.updateFleetState(
                trackedCount = _vehicles.value.size,
                movingCount = movingCount,
                consecutiveFailures = consecutivePollFailures,
                backoffDelayMs = recommendedDelayMillis()
            )
            Log.w(TAG, "Fleet poll failed (failures=$consecutivePollFailures): ${err.message}")
            if (_vehicles.value.isEmpty()) {
                _fleetError.value = err.message ?: "Unable to fetch vehicles"
            }
        }

        if (awaitTransitions) {
            evaluatedVehicles?.let { list ->
                val anyTriggered = evaluateVehicleTransitions(gatewayUrl, apiHash, list, currentPreferences())
                startupCache.saveVehiclesIfDue(gatewayUrl, list, force = anyTriggered || isUiForeground.not())
            }
            runCatching { syncEventsJob?.join() }
        }

        return resolvedDevicesResult
    }

    suspend fun refreshGeofences(
        gatewayUrl: String,
        apiHash: String
    ): Result<List<FleetGeofence>> {
        val result = apiClient.getGeofences(gatewayUrl, apiHash)
        result.onSuccess { zones ->
            _geofences.value = zones
        }
        return result
    }

    fun applyExternalVehicleUpdate(
        vehicleId: Long,
        newAddress: String?,
        newTodayMileage: Double?
    ) {
        _vehicles.value = _vehicles.value.map { current ->
            if (current.id != vehicleId) {
                current
            } else {
                current.copy(
                    address = newAddress ?: current.address,
                    todayMileageKm = newTodayMileage ?: current.todayMileageKm
                )
            }
        }
    }

    fun applyBatchVehicleUpdates(
        addressUpdates: Map<Long, String>,
        mileageUpdates: Map<Long, Double>
    ) {
        if (addressUpdates.isEmpty() && mileageUpdates.isEmpty()) return
        var anyChanged = false
        val updated = _vehicles.value.map { current ->
            val nextAddr = addressUpdates[current.id]
            val nextKm = mileageUpdates[current.id]
            if (nextAddr == null && nextKm == null) {
                current
            } else {
                anyChanged = true
                current.copy(
                    address = nextAddr ?: current.address,
                    todayMileageKm = nextKm ?: current.todayMileageKm
                )
            }
        }
        if (anyChanged) {
            _vehicles.value = updated
        }
    }

    fun applyLocalVehicleOverride(vehicleId: Long, override: VehicleCustomOverride) {
        _vehicles.value = _vehicles.value.map { current ->
            if (current.id != vehicleId) current else applyOverrideToVehicle(current, override)
        }
    }

    private fun applyOverrideToVehicle(vehicle: FleetVehicle, ov: VehicleCustomOverride?): FleetVehicle {
        if (ov == null) return vehicle
        return vehicle.copy(
            name = ov.customName?.takeIf { it.isNotBlank() } ?: vehicle.name,
            iconTypeKey = ov.iconTypeKey?.takeIf { it.isNotBlank() } ?: vehicle.iconTypeKey,
            customIconDataUri = ov.customIconDataUri?.takeIf { it.isNotBlank() },
            totalKm = ov.customOdometerKm ?: vehicle.totalKm,
            engineLocked = ov.engineLocked ?: vehicle.engineLocked,
            simNumber = ov.simNumber?.takeIf { it.isNotBlank() } ?: vehicle.simNumber
        )
    }

    private fun updateTrailsAndBearings(vehicles: List<FleetVehicle>): List<FleetVehicle> {
        var updatedTrails: MutableMap<Long, List<Pair<Double, Double>>>? = null
        fun ensureTrailsMap(): MutableMap<Long, List<Pair<Double, Double>>> {
            return updatedTrails ?: _vehicleTrails.value.toMutableMap().also { updatedTrails = it }
        }
        val movingIds = HashSet<Long>()
        val updatedList = vehicles.map { v ->
            if (!v.latitude.isFinite() || !v.longitude.isFinite() || (v.latitude == 0.0 && v.longitude == 0.0)) return@map v
            val isMoving = v.status == VehicleMotionStatus.Moving
            if (isMoving) movingIds.add(v.id)
            val prev = previousPositions[v.id]
            val currentPt = v.latitude to v.longitude
            var effectiveCourse = v.courseDegrees

            if (prev != null) {
                val moved = distanceMetersBetween(prev.first, prev.second, v.latitude, v.longitude)
                val minTrailStepMeters = if (isMoving) 2.5f else 6f
                if (moved > 800f) {
                    previousPositions[v.id] = currentPt
                    if (isMoving) {
                        ensureTrailsMap()[v.id] = listOf(currentPt)
                    } else if (_vehicleTrails.value.containsKey(v.id)) {
                        ensureTrailsMap().remove(v.id)
                    }
                } else if (moved >= 1.5f) {
                    val computed = computeBearingDegrees(prev.first, prev.second, v.latitude, v.longitude)
                    if (effectiveCourse == 0f) {
                        effectiveCourse = computed
                    }
                    if (moved >= minTrailStepMeters) {
                        if (isMoving) {
                            val map = ensureTrailsMap()
                            val existing = map[v.id].orEmpty().toMutableList()
                            existing.add(currentPt)
                            map[v.id] = if (existing.size > 24) existing.takeLast(24) else existing
                        } else if (_vehicleTrails.value.containsKey(v.id)) {
                            ensureTrailsMap().remove(v.id)
                        }
                        previousPositions[v.id] = currentPt
                    }
                }
            } else {
                previousPositions[v.id] = currentPt
                if (isMoving) {
                    ensureTrailsMap()[v.id] = listOf(currentPt)
                }
            }

            if (effectiveCourse != v.courseDegrees) {
                v.copy(courseDegrees = effectiveCourse)
            } else {
                v
            }
        }
        updatedTrails?.let { map ->
            if (map.size > 80) {
                val iter = map.keys.iterator()
                while (iter.hasNext() && map.size > 80) {
                    val key = iter.next()
                    if (!movingIds.contains(key)) iter.remove()
                }
                PerformanceUtils.enforceMapCapacity(map, 80)
            }
            _vehicleTrails.value = map
        }
        return updatedList
    }

    fun shouldSpeakBangla(prefs: PortalPreferences = latestPrefs): Boolean = when {
        prefs.voiceLanguage.equals("বাংলা", ignoreCase = true) -> true
        prefs.voiceLanguage.equals("English", ignoreCase = true) -> false
        else -> prefs.appLanguage.contains("বাংলা")
    }

    fun isAppBangla(prefs: PortalPreferences = latestPrefs): Boolean =
        prefs.appLanguage.contains("বাংলা")

    private suspend fun evaluateVehicleTransitions(
        gatewayUrl: String,
        apiHash: String,
        vehicles: List<FleetVehicle>,
        prefs: PortalPreferences
    ): Boolean {
        if (vehicles.isEmpty()) return false
        val now = System.currentTimeMillis()
        var anyNotified = false
        val activeGeofences = _geofences.value.filter { it.active }
        val appBangla = isAppBangla(prefs)
        val speakBangla = shouldSpeakBangla(prefs)
        var geofenceMapDirty = false

        if (!vehicleBaselineCaptured) {
            vehicles.forEach { v ->
                val hasValidCoords = hasValidCoordinates(v.latitude, v.longitude) && !v.isInactive && !v.isExpired
                val currentZones = if (activeGeofences.isNotEmpty() && hasValidCoords) {
                    savedGeofenceMembership[v.id] ?: findContainingGeofenceIds(v.latitude, v.longitude, activeGeofences).also {
                        savedGeofenceMembership[v.id] = it
                        geofenceMapDirty = true
                    }
                } else {
                    savedGeofenceMembership[v.id].orEmpty()
                }
                vehicleSnapshots[v.id] = VehicleTransitionSnapshot(
                    status = v.status,
                    ignitionOn = v.ignitionOn,
                    notifiedLat = v.latitude,
                    notifiedLng = v.longitude,
                    notifiedAddress = v.address,
                    lastLocationNotifyMillis = now,
                    isOffline = v.isOffline,
                    hasValidGps = hasValidCoords,
                    insideGeofenceIds = currentZones
                )
            }
            if (geofenceMapDirty) {
                startupCache.saveGeofenceMembership(savedGeofenceMembership)
            }
            vehicleBaselineCaptured = true
            return false
        }

        for (rawVehicle in vehicles) {
            val prev = vehicleSnapshots[rawVehicle.id]
            val hasValidCoords = hasValidCoordinates(rawVehicle.latitude, rawVehicle.longitude) &&
                !rawVehicle.isInactive && !rawVehicle.isExpired

            if (prev == null) {
                val initZones = if (activeGeofences.isNotEmpty() && hasValidCoords) {
                    findContainingGeofenceIds(rawVehicle.latitude, rawVehicle.longitude, activeGeofences).also {
                        savedGeofenceMembership[rawVehicle.id] = it
                        geofenceMapDirty = true
                    }
                } else {
                    savedGeofenceMembership[rawVehicle.id].orEmpty()
                }
                vehicleSnapshots[rawVehicle.id] = VehicleTransitionSnapshot(
                    status = rawVehicle.status,
                    ignitionOn = rawVehicle.ignitionOn,
                    notifiedLat = rawVehicle.latitude,
                    notifiedLng = rawVehicle.longitude,
                    notifiedAddress = rawVehicle.address,
                    lastLocationNotifyMillis = now,
                    isOffline = rawVehicle.isOffline,
                    hasValidGps = hasValidCoords,
                    insideGeofenceIds = initZones
                )
                continue
            }

            val vehicleRule = prefs.vehicleAlertRules[rawVehicle.id]
            if (vehicleRule?.notificationsEnabled == false) {
                vehicleSnapshots[rawVehicle.id] = prev.copy(
                    status = rawVehicle.status,
                    ignitionOn = rawVehicle.ignitionOn,
                    isOffline = rawVehicle.isOffline,
                    hasValidGps = hasValidCoords
                )
                continue
            }

            val engineRuleActive = vehicleRule?.engineOnOffAlert == true
            val engineTurnedOn = prev.ignitionOn != true && rawVehicle.ignitionOn == true
            val engineTurnedOff = prev.ignitionOn == true && rawVehicle.ignitionOn == false
            val startedMoving = prev.status == VehicleMotionStatus.Stopped && rawVehicle.status != VehicleMotionStatus.Stopped
            val stoppedMoving = prev.status != VehicleMotionStatus.Stopped && rawVehicle.status == VehicleMotionStatus.Stopped
            val started = engineTurnedOn || startedMoving
            val stopped = engineTurnedOff || stoppedMoving
            val idling = prefs.idleAlertsEnabled &&
                prev.status != VehicleMotionStatus.Idle &&
                rawVehicle.status == VehicleMotionStatus.Idle

            val wentOffline = !prev.isOffline && rawVehicle.isOffline && !rawVehicle.isExpired && !rawVehicle.isInactive
            val cameOnline = prev.isOffline && !rawVehicle.isOffline && !rawVehicle.isExpired && !rawVehicle.isInactive
            val gpsLost = prev.hasValidGps && !hasValidCoords && !rawVehicle.isExpired && !rawVehicle.isInactive
            val gpsRestored = !prev.hasValidGps && hasValidCoords && !rawVehicle.isExpired && !rawVehicle.isInactive

            val currentZoneIds = if (activeGeofences.isNotEmpty() && hasValidCoords) {
                val computed = findContainingGeofenceIds(rawVehicle.latitude, rawVehicle.longitude, activeGeofences)
                if (!savedGeofenceMembership.containsKey(rawVehicle.id)) {
                    // Seed geofence baseline silently the first time zones are fetched
                    savedGeofenceMembership[rawVehicle.id] = computed
                    geofenceMapDirty = true
                    computed
                } else {
                    computed
                }
            } else {
                prev.insideGeofenceIds
            }
            val previouslyInside = if (savedGeofenceMembership.containsKey(rawVehicle.id)) {
                prev.insideGeofenceIds
            } else {
                currentZoneIds
            }
            val enteredZoneIds = currentZoneIds - previouslyInside
            val exitedZoneIds = previouslyInside - currentZoneIds
            if (currentZoneIds != prev.insideGeofenceIds && activeGeofences.isNotEmpty() && hasValidCoords) {
                savedGeofenceMembership[rawVehicle.id] = currentZoneIds
                geofenceMapDirty = true
            }

            val effectiveSpeedLimit = when {
                vehicleRule != null && vehicleRule.speedLimitKmh > 0 -> vehicleRule.speedLimitKmh
                prefs.overspeedWarningEnabled -> DEFAULT_OVERSPEED_LIMIT_KMH
                else -> 0
            }
            val overspeeding = effectiveSpeedLimit > 0 &&
                rawVehicle.speedKmh > effectiveSpeedLimit &&
                (now - prev.lastOverspeedNotifyMillis >= 60_000L)

            val hasCoords = hasValidCoords && (prev.notifiedLat != 0.0 || prev.notifiedLng != 0.0)
            val parkingBreached = if (vehicleRule?.parkingModeEnabled == true &&
                vehicleRule.parkingAnchorLat != null &&
                vehicleRule.parkingAnchorLng != null &&
                hasValidCoords &&
                (now - prev.lastParkingBreachMillis >= 45_000L)
            ) {
                distanceMetersBetween(
                    vehicleRule.parkingAnchorLat,
                    vehicleRule.parkingAnchorLng,
                    rawVehicle.latitude,
                    rawVehicle.longitude
                ) >= 60f
            } else {
                false
            }
            val movedMeters = if (hasCoords) {
                distanceMetersBetween(prev.notifiedLat, prev.notifiedLng, rawVehicle.latitude, rawVehicle.longitude)
            } else {
                0f
            }
            val cooldownOk = now - prev.lastLocationNotifyMillis >= 45_000L
            val mightNotifyMove = !started && !stopped && !idling && !overspeeding && !parkingBreached &&
                hasCoords && cooldownOk && movedMeters >= 450f

            val needsAddressNow = (started || stopped || idling || overspeeding || parkingBreached ||
                mightNotifyMove || cameOnline || gpsRestored || enteredZoneIds.isNotEmpty() || exitedZoneIds.isNotEmpty())
            val v = if (needsAddressNow && needsAddressResolution(rawVehicle)) {
                resolveAddressQuick(gatewayUrl, apiHash, rawVehicle)
            } else {
                rawVehicle
            }

            val speakDir = compassDirectionLabel(v.courseDegrees, preferBangla = speakBangla)
            val uiDir = compassDirectionLabel(v.courseDegrees, preferBangla = appBangla)
            val displayPlace = v.address.takeIf { GpswoxApiClient.isValidAddressString(it) }
                ?: if (hasValidCoords) coordCacheKey(v.latitude, v.longitude)
                else if (appBangla) "লোকেশন আপডেট হচ্ছে" else "Location updating"
            val formattedDtPush = formatEventDateTime(now, prefs.use24HourFormat, preferBangla = appBangla)
            val formattedDtVoice = formatEventDateTime(now, prefs.use24HourFormat, preferBangla = speakBangla)

            var nextSnapshot = prev.copy(
                status = v.status,
                ignitionOn = v.ignitionOn,
                isOffline = v.isOffline,
                hasValidGps = hasValidCoords,
                insideGeofenceIds = currentZoneIds
            )

            // 1. Connectivity transitions (Online / Offline)
            if (wentOffline) {
                val eventType = AlertEventType.VehicleOffline
                val title = if (appBangla) "${v.name} • গাড়ি অফলাইন" else "${v.name} • Vehicle Offline"
                val body = if (appBangla) {
                    "ডিভাইস অফলাইনে গেছে • সর্বশেষ স্থান: $displayPlace • $formattedDtPush"
                } else {
                    "Tracker went offline • Last location: $displayPlace • $formattedDtPush"
                }
                val spoken = buildVoiceAlertReport(
                    preferBangla = speakBangla,
                    vehicleName = v.name,
                    plateNumber = v.plateNumber,
                    speedKmh = v.speedKmh,
                    directionLabel = speakDir,
                    ignitionOn = v.ignitionOn,
                    status = v.status,
                    engineLocked = v.engineLocked,
                    address = v.address,
                    latitude = v.latitude,
                    longitude = v.longitude,
                    speedLimitKmh = effectiveSpeedLimit,
                    eventPrefix = if (speakBangla) "সতর্কতা! গাড়িটি অফলাইনে চলে গেছে।" else "Alert! Vehicle went offline.",
                    locationPrefixBangla = "সর্বশেষ অবস্থান করছিল",
                    eventDateTime = formattedDtVoice
                )
                dispatchTrackedAlert(
                    vehicle = v,
                    eventType = eventType,
                    dedupKey = "offline_${v.id}_${now / 45_000L}",
                    title = title,
                    body = body,
                    spokenText = spoken,
                    timestampMillis = now,
                    formattedDateTime = formattedDtPush,
                    source = "local_transition",
                    prefs = prefs
                )
                anyNotified = true
            } else if (cameOnline) {
                val eventType = AlertEventType.VehicleOnline
                val title = if (appBangla) "${v.name} • গাড়ি অনলাইন" else "${v.name} • Vehicle Online"
                val body = if (appBangla) {
                    "ডিভাইস আবার অনলাইনে ফিরেছে • গতি ${v.speedKmh} কিমি/ঘণ্টা ($uiDir) • স্থান: $displayPlace • $formattedDtPush"
                } else {
                    "Tracker is back online • ${v.speedKmh} km/h ($uiDir) • Location: $displayPlace • $formattedDtPush"
                }
                val spoken = buildVoiceAlertReport(
                    preferBangla = speakBangla,
                    vehicleName = v.name,
                    plateNumber = v.plateNumber,
                    speedKmh = v.speedKmh,
                    directionLabel = speakDir,
                    ignitionOn = v.ignitionOn,
                    status = v.status,
                    engineLocked = v.engineLocked,
                    address = v.address,
                    latitude = v.latitude,
                    longitude = v.longitude,
                    speedLimitKmh = effectiveSpeedLimit,
                    eventPrefix = if (speakBangla) "সুখবর! গাড়িটি আবার অনলাইনে ফিরে এসেছে।" else "Vehicle is back online.",
                    eventDateTime = formattedDtVoice
                )
                dispatchTrackedAlert(
                    vehicle = v,
                    eventType = eventType,
                    dedupKey = "online_${v.id}_${now / 45_000L}",
                    title = title,
                    body = body,
                    spokenText = spoken,
                    timestampMillis = now,
                    formattedDateTime = formattedDtPush,
                    source = "local_transition",
                    prefs = prefs
                )
                anyNotified = true
            }

            // 2. GPS Signal Lost / Restored transitions
            if (gpsLost) {
                val title = if (appBangla) "${v.name} • জিপিএস সিগন্যাল বিচ্ছিন্ন" else "${v.name} • GPS Signal Lost"
                val body = if (appBangla) {
                    "স্যাটেলাইট জিপিএস সিগন্যাল পাওয়া যাচ্ছে না • সর্বশেষ স্থান: $displayPlace • $formattedDtPush"
                } else {
                    "GPS satellite fix lost • Last location: $displayPlace • $formattedDtPush"
                }
                val spoken = buildVoiceAlertReport(
                    preferBangla = speakBangla,
                    vehicleName = v.name,
                    plateNumber = v.plateNumber,
                    speedKmh = v.speedKmh,
                    directionLabel = speakDir,
                    ignitionOn = v.ignitionOn,
                    status = v.status,
                    engineLocked = v.engineLocked,
                    address = v.address,
                    latitude = v.latitude.takeIf { it != 0.0 },
                    longitude = v.longitude.takeIf { it != 0.0 },
                    speedLimitKmh = effectiveSpeedLimit,
                    eventPrefix = if (speakBangla) "সতর্কতা! গাড়িটির জিপিএস সিগন্যাল বিচ্ছিন্ন হয়েছে।" else "Alert! GPS signal has been lost.",
                    locationPrefixBangla = "সর্বশেষ অবস্থান করছিল",
                    eventDateTime = formattedDtVoice
                )
                dispatchTrackedAlert(
                    vehicle = v,
                    eventType = AlertEventType.GpsLost,
                    dedupKey = "gps_lost_${v.id}_${now / 45_000L}",
                    title = title,
                    body = body,
                    spokenText = spoken,
                    timestampMillis = now,
                    formattedDateTime = formattedDtPush,
                    source = "local_transition",
                    prefs = prefs
                )
                anyNotified = true
            } else if (gpsRestored) {
                val title = if (appBangla) "${v.name} • জিপিএস সিগন্যাল পুনরুদ্ধার" else "${v.name} • GPS Signal Restored"
                val body = if (appBangla) {
                    "জিপিএস সিগন্যাল ফিরে এসেছে • গতি ${v.speedKmh} কিমি/ঘণ্টা ($uiDir) • স্থান: $displayPlace • $formattedDtPush"
                } else {
                    "GPS satellite fix restored • ${v.speedKmh} km/h ($uiDir) • Location: $displayPlace • $formattedDtPush"
                }
                val spoken = buildVoiceAlertReport(
                    preferBangla = speakBangla,
                    vehicleName = v.name,
                    plateNumber = v.plateNumber,
                    speedKmh = v.speedKmh,
                    directionLabel = speakDir,
                    ignitionOn = v.ignitionOn,
                    status = v.status,
                    engineLocked = v.engineLocked,
                    address = v.address,
                    latitude = v.latitude,
                    longitude = v.longitude,
                    speedLimitKmh = effectiveSpeedLimit,
                    eventPrefix = if (speakBangla) "গাড়িটির জিপিএস সিগন্যাল পুনরায় পাওয়া গেছে।" else "GPS signal restored.",
                    eventDateTime = formattedDtVoice
                )
                dispatchTrackedAlert(
                    vehicle = v,
                    eventType = AlertEventType.GpsRestored,
                    dedupKey = "gps_restored_${v.id}_${now / 45_000L}",
                    title = title,
                    body = body,
                    spokenText = spoken,
                    timestampMillis = now,
                    formattedDateTime = formattedDtPush,
                    source = "local_transition",
                    prefs = prefs
                )
                anyNotified = true
            }

            // 3. Geofence Entry / Exit transitions (deduped against server geofence events)
            for (zoneId in enteredZoneIds) {
                val zoneName = activeGeofences.firstOrNull { it.id == zoneId }?.name ?: "#$zoneId"
                val title = if (appBangla) "${v.name} • জিওফেন্সে প্রবেশ ($zoneName)" else "${v.name} • Entered Geofence ($zoneName)"
                val body = if (appBangla) {
                    "$zoneName এলাকায় প্রবেশ করেছে • গতি ${v.speedKmh} কিমি/ঘণ্টা • স্থান: $displayPlace • $formattedDtPush"
                } else {
                    "Entered zone $zoneName • ${v.speedKmh} km/h ($uiDir) • Location: $displayPlace • $formattedDtPush"
                }
                val spoken = buildVoiceAlertReport(
                    preferBangla = speakBangla,
                    vehicleName = v.name,
                    plateNumber = v.plateNumber,
                    speedKmh = v.speedKmh,
                    directionLabel = speakDir,
                    ignitionOn = v.ignitionOn,
                    status = v.status,
                    engineLocked = v.engineLocked,
                    address = v.address,
                    latitude = v.latitude,
                    longitude = v.longitude,
                    speedLimitKmh = effectiveSpeedLimit,
                    eventPrefix = if (speakBangla) "জিওফেন্স অ্যালার্ট! গাড়িটি $zoneName এলাকার ভেতরে প্রবেশ করেছে।" else "Geofence alert! Vehicle entered $zoneName.",
                    eventDateTime = formattedDtVoice
                )
                dispatchTrackedAlert(
                    vehicle = v,
                    eventType = AlertEventType.GeofenceEnter,
                    dedupKey = "geo_in_${v.id}_${zoneId}_${now / 90_000L}",
                    title = title,
                    body = body,
                    spokenText = spoken,
                    timestampMillis = now,
                    formattedDateTime = formattedDtPush,
                    source = "local_geofence",
                    prefs = prefs
                )
                anyNotified = true
            }
            for (zoneId in exitedZoneIds) {
                val zoneName = activeGeofences.firstOrNull { it.id == zoneId }?.name ?: "#$zoneId"
                val title = if (appBangla) "${v.name} • জিওফেন্স থেকে প্রস্থান ($zoneName)" else "${v.name} • Exited Geofence ($zoneName)"
                val body = if (appBangla) {
                    "$zoneName এলাকা থেকে বের হয়েছে • গতি ${v.speedKmh} কিমি/ঘণ্টা • স্থান: $displayPlace • $formattedDtPush"
                } else {
                    "Exited zone $zoneName • ${v.speedKmh} km/h ($uiDir) • Location: $displayPlace • $formattedDtPush"
                }
                val spoken = buildVoiceAlertReport(
                    preferBangla = speakBangla,
                    vehicleName = v.name,
                    plateNumber = v.plateNumber,
                    speedKmh = v.speedKmh,
                    directionLabel = speakDir,
                    ignitionOn = v.ignitionOn,
                    status = v.status,
                    engineLocked = v.engineLocked,
                    address = v.address,
                    latitude = v.latitude,
                    longitude = v.longitude,
                    speedLimitKmh = effectiveSpeedLimit,
                    eventPrefix = if (speakBangla) "জিওফেন্স সতর্কতা! গাড়িটি $zoneName এলাকা থেকে বের হয়ে গেছে।" else "Geofence alert! Vehicle exited $zoneName.",
                    eventDateTime = formattedDtVoice
                )
                dispatchTrackedAlert(
                    vehicle = v,
                    eventType = AlertEventType.GeofenceExit,
                    dedupKey = "geo_out_${v.id}_${zoneId}_${now / 90_000L}",
                    title = title,
                    body = body,
                    spokenText = spoken,
                    timestampMillis = now,
                    formattedDateTime = formattedDtPush,
                    source = "local_geofence",
                    prefs = prefs
                )
                anyNotified = true
            }

            // 4. Primary motion, engine, overspeed, and parking mode transitions
            when {
                parkingBreached -> {
                    val title = if (appBangla) "${v.name} • পার্কিং নিরাপত্তা সতর্কতা" else "${v.name} • Parking Mode Alert"
                    val body = if (appBangla) {
                        "পার্ক করা স্থান থেকে সরে গেছে! গতি: ${v.speedKmh} কিমি/ঘণ্টা ($uiDir) • স্থান: $displayPlace • $formattedDtPush"
                    } else {
                        "Left parked spot! Speed: ${v.speedKmh} km/h ($uiDir) • Location: $displayPlace • $formattedDtPush"
                    }
                    val spoken = buildVoiceAlertReport(
                        preferBangla = speakBangla,
                        vehicleName = v.name,
                        plateNumber = v.plateNumber,
                        speedKmh = v.speedKmh,
                        directionLabel = speakDir,
                        ignitionOn = v.ignitionOn,
                        status = v.status,
                        engineLocked = v.engineLocked,
                        address = v.address,
                        latitude = v.latitude,
                        longitude = v.longitude,
                        speedLimitKmh = effectiveSpeedLimit,
                        eventPrefix = if (speakBangla) "জরুরি পার্কিং সতর্কতা! গাড়িটি পার্ক করা জায়গা থেকে সরে গেছে।" else "Urgent parking alert! Vehicle moved from its parked location.",
                        eventDateTime = formattedDtVoice
                    )
                    dispatchTrackedAlert(
                        vehicle = v,
                        eventType = AlertEventType.ParkingBreach,
                        dedupKey = "parking_${v.id}_${now / 45_000L}",
                        title = title,
                        body = body,
                        spokenText = spoken,
                        timestampMillis = now,
                        formattedDateTime = formattedDtPush,
                        source = "local_transition",
                        prefs = prefs
                    )
                    nextSnapshot = nextSnapshot.copy(lastParkingBreachMillis = now)
                    anyNotified = true
                }

                overspeeding -> {
                    val title = if (appBangla) {
                        "${v.name} • অতিরিক্ত গতির সতর্কতা (${v.speedKmh} কিমি/ঘণ্টা)"
                    } else {
                        "${v.name} • Overspeed Alert (${v.speedKmh} km/h)"
                    }
                    val body = if (appBangla) {
                        "সতর্কতা: নির্ধারিত $effectiveSpeedLimit কিমি/ঘণ্টার বেশি (${v.speedKmh} কিমি/ঘণ্টা, $uiDir) • স্থান: $displayPlace • $formattedDtPush"
                    } else {
                        "Warning: Exceeding $effectiveSpeedLimit km/h limit • ${v.speedKmh} km/h ($uiDir) • Location: $displayPlace • $formattedDtPush"
                    }
                    val spoken = buildVoiceAlertReport(
                        preferBangla = speakBangla,
                        vehicleName = v.name,
                        plateNumber = v.plateNumber,
                        speedKmh = v.speedKmh,
                        directionLabel = speakDir,
                        ignitionOn = v.ignitionOn,
                        status = v.status,
                        engineLocked = v.engineLocked,
                        address = v.address,
                        latitude = v.latitude,
                        longitude = v.longitude,
                        speedLimitKmh = effectiveSpeedLimit,
                        eventDateTime = formattedDtVoice
                    )
                    dispatchTrackedAlert(
                        vehicle = v,
                        eventType = AlertEventType.Overspeed,
                        dedupKey = "overspeed_${v.id}_${now / 60_000L}",
                        title = title,
                        body = body,
                        spokenText = spoken,
                        timestampMillis = now,
                        formattedDateTime = formattedDtPush,
                        source = "local_transition",
                        prefs = prefs
                    )
                    nextSnapshot = nextSnapshot.copy(lastOverspeedNotifyMillis = now)
                    anyNotified = true
                }

                started -> {
                    val eventType = if (engineTurnedOn || engineRuleActive) AlertEventType.EngineOn else AlertEventType.VehicleStarted
                    val title = if (appBangla) {
                        if (engineTurnedOn || engineRuleActive) "${v.name} • ইঞ্জিন চালু হয়েছে" else "${v.name} • গাড়ি চলা শুরু করেছে"
                    } else {
                        if (engineTurnedOn || engineRuleActive) "${v.name} • Engine ON" else "${v.name} • Vehicle Started"
                    }
                    val body = if (appBangla) {
                        if (v.speedKmh > 0) {
                            "ইঞ্জিন চালু • চলছে ${v.speedKmh} কিমি/ঘণ্টা ($uiDir) • স্থান: $displayPlace • $formattedDtPush"
                        } else {
                            "ইঞ্জিন চালু • স্থির রয়েছে (০ কিমি/ঘণ্টা) • স্থান: $displayPlace • $formattedDtPush"
                        }
                    } else {
                        if (v.speedKmh > 0) {
                            "Engine ON • Moving ${v.speedKmh} km/h ($uiDir) • Location: $displayPlace • $formattedDtPush"
                        } else {
                            "Engine ON • Stationary (0 km/h) • Location: $displayPlace • $formattedDtPush"
                        }
                    }
                    val spoken = buildVoiceAlertReport(
                        preferBangla = speakBangla,
                        vehicleName = v.name,
                        plateNumber = v.plateNumber,
                        speedKmh = v.speedKmh,
                        directionLabel = speakDir,
                        ignitionOn = v.ignitionOn ?: true,
                        status = v.status,
                        engineLocked = v.engineLocked,
                        address = v.address,
                        latitude = v.latitude,
                        longitude = v.longitude,
                        speedLimitKmh = effectiveSpeedLimit,
                        eventPrefix = if (speakBangla) {
                            if (engineTurnedOn) "গাড়ির ইঞ্জিন চালু হয়েছে।" else "গাড়ি চলা শুরু করেছে।"
                        } else {
                            if (engineTurnedOn) "Engine turned ON." else "Vehicle started moving."
                        },
                        eventDateTime = formattedDtVoice
                    )
                    dispatchTrackedAlert(
                        vehicle = v,
                        eventType = eventType,
                        dedupKey = "start_${v.id}_${now / 30_000L}",
                        title = title,
                        body = body,
                        spokenText = spoken,
                        timestampMillis = now,
                        formattedDateTime = formattedDtPush,
                        source = "local_transition",
                        prefs = prefs
                    )
                    nextSnapshot = nextSnapshot.copy(
                        notifiedLat = v.latitude,
                        notifiedLng = v.longitude,
                        notifiedAddress = v.address,
                        lastLocationNotifyMillis = now
                    )
                    anyNotified = true
                }

                stopped -> {
                    val eventType = if (engineTurnedOff || engineRuleActive) AlertEventType.EngineOff else AlertEventType.VehicleStopped
                    val title = if (appBangla) {
                        if (engineTurnedOff || engineRuleActive) "${v.name} • ইঞ্জিন বন্ধ হয়েছে" else "${v.name} • গাড়ি থেমেছে"
                    } else {
                        if (engineTurnedOff || engineRuleActive) "${v.name} • Engine OFF" else "${v.name} • Vehicle Stopped"
                    }
                    val body = if (appBangla) {
                        "ইঞ্জিন বন্ধ • থেমে আছে (০ কিমি/ঘণ্টা) • স্থান: $displayPlace • $formattedDtPush"
                    } else {
                        "Engine OFF • Stopped (0 km/h) • Location: $displayPlace • $formattedDtPush"
                    }
                    val spoken = buildVoiceAlertReport(
                        preferBangla = speakBangla,
                        vehicleName = v.name,
                        plateNumber = v.plateNumber,
                        speedKmh = v.speedKmh,
                        directionLabel = speakDir,
                        ignitionOn = v.ignitionOn ?: false,
                        status = v.status,
                        engineLocked = v.engineLocked,
                        address = v.address,
                        latitude = v.latitude,
                        longitude = v.longitude,
                        speedLimitKmh = effectiveSpeedLimit,
                        eventPrefix = if (speakBangla) {
                            if (engineTurnedOff) "গাড়ির ইঞ্জিন বন্ধ হয়েছে।" else "গাড়িটি থেমেছে।"
                        } else {
                            if (engineTurnedOff) "Engine turned OFF." else "Vehicle stopped."
                        },
                        eventDateTime = formattedDtVoice
                    )
                    dispatchTrackedAlert(
                        vehicle = v,
                        eventType = eventType,
                        dedupKey = "stop_${v.id}_${now / 30_000L}",
                        title = title,
                        body = body,
                        spokenText = spoken,
                        timestampMillis = now,
                        formattedDateTime = formattedDtPush,
                        source = "local_transition",
                        prefs = prefs
                    )
                    nextSnapshot = nextSnapshot.copy(
                        notifiedLat = v.latitude,
                        notifiedLng = v.longitude,
                        notifiedAddress = v.address,
                        lastLocationNotifyMillis = now
                    )
                    anyNotified = true
                }

                idling -> {
                    val title = if (appBangla) "${v.name} • গাড়ি আইডল অবস্থায়" else "${v.name} • Vehicle Idling"
                    val body = if (appBangla) {
                        "ইঞ্জিন চালু রেখে দাঁড়িয়ে আছে (০ কিমি/ঘণ্টা) • স্থান: $displayPlace • $formattedDtPush"
                    } else {
                        "Engine ON while stationary (0 km/h) • Location: $displayPlace • $formattedDtPush"
                    }
                    val spoken = buildVoiceAlertReport(
                        preferBangla = speakBangla,
                        vehicleName = v.name,
                        plateNumber = v.plateNumber,
                        speedKmh = v.speedKmh,
                        directionLabel = speakDir,
                        ignitionOn = v.ignitionOn ?: true,
                        status = v.status,
                        engineLocked = v.engineLocked,
                        address = v.address,
                        latitude = v.latitude,
                        longitude = v.longitude,
                        speedLimitKmh = effectiveSpeedLimit,
                        eventPrefix = if (speakBangla) "গাড়িটি স্টার্ট অবস্থায় দাঁড়িয়ে আছে।" else "Vehicle is idling with engine on.",
                        eventDateTime = formattedDtVoice
                    )
                    dispatchTrackedAlert(
                        vehicle = v,
                        eventType = AlertEventType.VehicleIdling,
                        dedupKey = "idle_${v.id}_${now / 45_000L}",
                        title = title,
                        body = body,
                        spokenText = spoken,
                        timestampMillis = now,
                        formattedDateTime = formattedDtPush,
                        source = "local_transition",
                        prefs = prefs
                    )
                    nextSnapshot = nextSnapshot.copy(lastLocationNotifyMillis = now)
                    anyNotified = true
                }

                mightNotifyMove -> {
                    val validNamedAddr = GpswoxApiClient.isValidAddressString(v.address) &&
                        !GpswoxApiClient.isCoordinateOnlyAddress(v.address)
                    val placeChanged = validNamedAddr &&
                        !v.address.equals(prev.notifiedAddress, ignoreCase = true)
                    if ((movedMeters >= 450f && placeChanged) || movedMeters >= 1200f) {
                        val title = if (appBangla) {
                            "${v.name} • $uiDir দিকে চলছে (${v.speedKmh} কিমি/ঘণ্টা)"
                        } else {
                            "${v.name} • Moving $uiDir (${v.speedKmh} km/h)"
                        }
                        val body = if (appBangla) {
                            "চলছে ${v.speedKmh} কিমি/ঘণ্টা ($uiDir) • ইঞ্জিন ${if (v.ignitionOn == false) "বন্ধ" else "চালু"} • স্থান: $displayPlace • $formattedDtPush"
                        } else {
                            "Moving ${v.speedKmh} km/h ($uiDir) • Engine ${if (v.ignitionOn == false) "OFF" else "ON"} • Location: $displayPlace • $formattedDtPush"
                        }
                        val spoken = buildVoiceAlertReport(
                            preferBangla = speakBangla,
                            vehicleName = v.name,
                            plateNumber = v.plateNumber,
                            speedKmh = v.speedKmh,
                            directionLabel = speakDir,
                            ignitionOn = v.ignitionOn,
                            status = v.status,
                            engineLocked = v.engineLocked,
                            address = v.address,
                            latitude = v.latitude,
                            longitude = v.longitude,
                            speedLimitKmh = effectiveSpeedLimit,
                            eventDateTime = formattedDtVoice
                        )
                        dispatchTrackedAlert(
                            vehicle = v,
                            eventType = AlertEventType.VehicleMoving,
                            dedupKey = "move_${v.id}_${now / 45_000L}",
                            title = title,
                            body = body,
                            spokenText = spoken,
                            timestampMillis = now,
                            formattedDateTime = formattedDtPush,
                            source = "local_transition",
                            prefs = prefs
                        )
                        nextSnapshot = nextSnapshot.copy(
                            notifiedLat = v.latitude,
                            notifiedLng = v.longitude,
                            notifiedAddress = v.address,
                            lastLocationNotifyMillis = now
                        )
                        anyNotified = true
                    }
                }
            }

            vehicleSnapshots[v.id] = nextSnapshot
        }
        if (geofenceMapDirty) {
            startupCache.saveGeofenceMembership(savedGeofenceMembership)
        }
        return anyNotified
    }

    private suspend fun evaluateNewServerAlerts(
        gatewayUrl: String,
        apiHash: String,
        alerts: List<FleetAlert>,
        prefs: PortalPreferences
    ) {
        if (alerts.isEmpty()) return
        if (!eventBaselineCaptured) {
            alerts.forEach { seenEventIds.add(it.id) }
            eventBaselineCaptured = true
            startupCache.saveSeenEventIds(alerts.map { it.id })
            return
        }
        val fresh = alerts.filter { seenEventIds.add(it.id) }
        if (fresh.isNotEmpty()) {
            startupCache.saveSeenEventIds(alerts.map { it.id } + seenEventIds.take(20))
        }
        val appBangla = isAppBangla(prefs)
        val speakBangla = shouldSpeakBangla(prefs)
        val now = System.currentTimeMillis()
        for (alert in fresh) {
            val matchedVehicle = _vehicles.value.firstOrNull { v ->
                (alert.deviceId != null && v.id == alert.deviceId) ||
                    v.name.equals(alert.deviceName, ignoreCase = true)
            }
            if (matchedVehicle != null && prefs.vehicleAlertRules[matchedVehicle.id]?.notificationsEnabled == false) {
                continue
            }

            val bestLat = alert.latitude?.takeIf { it.isFinite() && it != 0.0 }
                ?: matchedVehicle?.latitude?.takeIf { it.isFinite() && it != 0.0 }
            val bestLng = alert.longitude?.takeIf { it.isFinite() && it != 0.0 }
                ?: matchedVehicle?.longitude?.takeIf { it.isFinite() && it != 0.0 }

            var resolvedWhere = alert.address
                ?.takeIf { GpswoxApiClient.isValidAddressString(it) && !GpswoxApiClient.isCoordinateOnlyAddress(it) }
                ?: matchedVehicle?.address
                    ?.takeIf { GpswoxApiClient.isValidAddressString(it) && !GpswoxApiClient.isCoordinateOnlyAddress(it) }

            if (resolvedWhere == null && bestLat != null && bestLng != null) {
                resolvedWhere = resolveAddressForCoordinates(
                    gatewayUrl = gatewayUrl,
                    apiHash = apiHash,
                    latitude = bestLat,
                    longitude = bestLng,
                    vehicleId = matchedVehicle?.id
                )
            }

            val vehicleName = matchedVehicle?.name ?: alert.deviceName
            val eventType = inferEventTypeFromAlertMessage("${alert.type} ${alert.message}")
            val localizedEvent = if (appBangla) translateAlertMessageToBangla(alert.message) else alert.message
            val spokenEvent = if (speakBangla) "${translateAlertMessageToBangla(alert.message)}।" else "${alert.message}."
            val effectiveSpeed = alert.speedKmh ?: matchedVehicle?.speedKmh ?: 0
            val effectiveCourse = matchedVehicle?.courseDegrees ?: 0f
            val uiDir = compassDirectionLabel(effectiveCourse, preferBangla = appBangla)
            val speakDir = compassDirectionLabel(effectiveCourse, preferBangla = speakBangla)
            val effectiveIgnition = matchedVehicle?.ignitionOn ?: inferIgnitionFromAlertMessage(alert.message)
            val effectiveStatus = matchedVehicle?.status ?: when {
                effectiveSpeed > 0 -> VehicleMotionStatus.Moving
                effectiveIgnition == true -> VehicleMotionStatus.Idle
                else -> VehicleMotionStatus.Stopped
            }
            val vehicleRule = matchedVehicle?.let { prefs.vehicleAlertRules[it.id] }
            val effectiveSpeedLimit = when {
                vehicleRule != null && vehicleRule.speedLimitKmh > 0 -> vehicleRule.speedLimitKmh
                prefs.overspeedWarningEnabled -> DEFAULT_OVERSPEED_LIMIT_KMH
                else -> 0
            }
            val formattedDtPush = alert.time.takeIf { it.isNotBlank() }
                ?: formatEventDateTime(now, prefs.use24HourFormat, preferBangla = appBangla)
            val formattedDtVoice = formatEventDateTime(now, prefs.use24HourFormat, preferBangla = speakBangla)
            val title = "$vehicleName • $localizedEvent"
            val speedSummary = if (appBangla) {
                if (effectiveSpeed > 0) "$effectiveSpeed কিমি/ঘণ্টা ($uiDir)" else "০ কিমি/ঘণ্টা"
            } else {
                if (effectiveSpeed > 0) "$effectiveSpeed km/h ($uiDir)" else "0 km/h"
            }
            val body = listOfNotNull(
                localizedEvent,
                speedSummary,
                resolvedWhere ?: if (bestLat != null && bestLng != null) coordCacheKey(bestLat, bestLng) else null,
                formattedDtPush
            ).joinToString(" • ")

            val spoken = buildVoiceAlertReport(
                preferBangla = speakBangla,
                vehicleName = vehicleName,
                plateNumber = matchedVehicle?.plateNumber.orEmpty(),
                speedKmh = effectiveSpeed,
                directionLabel = speakDir,
                ignitionOn = effectiveIgnition,
                status = effectiveStatus,
                engineLocked = matchedVehicle?.engineLocked,
                address = resolvedWhere.orEmpty(),
                latitude = bestLat,
                longitude = bestLng,
                speedLimitKmh = effectiveSpeedLimit,
                eventPrefix = spokenEvent,
                eventDateTime = formattedDtVoice
            )

            val dedupKey = "srv_${eventType.code}_${matchedVehicle?.id ?: vehicleName}_${alert.id}"
            dispatchTrackedAlert(
                vehicle = matchedVehicle,
                fallbackVehicleName = vehicleName,
                eventType = eventType,
                dedupKey = dedupKey,
                title = title,
                body = body,
                spokenText = spoken,
                speedKmh = effectiveSpeed,
                address = resolvedWhere.orEmpty(),
                directionLabel = uiDir,
                ignitionOn = effectiveIgnition,
                status = effectiveStatus,
                timestampMillis = now,
                formattedDateTime = formattedDtPush,
                source = "server_event",
                prefs = prefs
            )
        }
    }

    suspend fun handleRemoteFcmMessage(payload: RemoteFcmAlertPayload) {
        val prefs = currentPreferences()
        val livePrefs = latestPrefs.let { if (it.userApiHash != null || prefs.userApiHash == null) it else prefs }
        val appBangla = isAppBangla(livePrefs)
        val speakBangla = shouldSpeakBangla(livePrefs)
        val ts = payload.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()

        val matchedVehicle = _vehicles.value.firstOrNull { v ->
            (payload.vehicleId > 0L && v.id == payload.vehicleId) ||
                (payload.vehicleName.isNotBlank() && v.name.equals(payload.vehicleName, ignoreCase = true)) ||
                (payload.plateNumber.isNotBlank() && v.plateNumber.equals(payload.plateNumber, ignoreCase = true))
        }
        val vehicleName = matchedVehicle?.name ?: payload.vehicleName.ifBlank {
            if (appBangla) "ভিআইপি জিপিএস গাড়ি" else "VIP GPS Vehicle"
        }
        val plateNumber = payload.plateNumber.ifBlank { matchedVehicle?.plateNumber.orEmpty() }
        val bestLat = payload.latitude?.takeIf { it.isFinite() && it != 0.0 }
            ?: matchedVehicle?.latitude?.takeIf { it.isFinite() && it != 0.0 }
        val bestLng = payload.longitude?.takeIf { it.isFinite() && it != 0.0 }
            ?: matchedVehicle?.longitude?.takeIf { it.isFinite() && it != 0.0 }

        var resolvedAddr = payload.address.takeIf { GpswoxApiClient.isValidAddressString(it) && !GpswoxApiClient.isCoordinateOnlyAddress(it) }
            ?: matchedVehicle?.address?.takeIf { GpswoxApiClient.isValidAddressString(it) && !GpswoxApiClient.isCoordinateOnlyAddress(it) }
        val gateway = activeGatewayUrl ?: livePrefs.gatewayUrl
        val hash = activeApiHash ?: livePrefs.userApiHash
        if (resolvedAddr == null && bestLat != null && bestLng != null) {
            resolvedAddr = if (!hash.isNullOrBlank()) {
                resolveAddressForCoordinates(gateway, hash, bestLat, bestLng, matchedVehicle?.id)
            } else {
                locationTracker.reverseGeocode(bestLat, bestLng)
                    ?: apiClient.reverseGeocodeNominatim(bestLat, bestLng)
            }
        }

        val effectiveSpeed = payload.speedKmh ?: matchedVehicle?.speedKmh ?: 0
        val effectiveCourse = payload.courseDegrees ?: matchedVehicle?.courseDegrees ?: 0f
        val effectiveIgnition = payload.ignitionOn ?: matchedVehicle?.ignitionOn ?: inferIgnitionFromAlertMessage("${payload.eventType} ${payload.body}")
        val effectiveStatus = when {
            payload.moving == true || effectiveSpeed > 0 -> VehicleMotionStatus.Moving
            matchedVehicle != null -> matchedVehicle.status
            effectiveIgnition == true -> VehicleMotionStatus.Idle
            else -> VehicleMotionStatus.Stopped
        }
        val eventType = inferEventTypeFromAlertMessage("${payload.eventType} ${payload.title} ${payload.body}")
        val uiDir = compassDirectionLabel(effectiveCourse, preferBangla = appBangla)
        val speakDir = compassDirectionLabel(effectiveCourse, preferBangla = speakBangla)
        val vehicleRule = matchedVehicle?.let { livePrefs.vehicleAlertRules[it.id] }
        val effectiveSpeedLimit = when {
            vehicleRule != null && vehicleRule.speedLimitKmh > 0 -> vehicleRule.speedLimitKmh
            livePrefs.overspeedWarningEnabled -> DEFAULT_OVERSPEED_LIMIT_KMH
            else -> 0
        }

        val formattedDtPush = formatEventDateTime(ts, livePrefs.use24HourFormat, preferBangla = appBangla)
        val formattedDtVoice = formatEventDateTime(ts, livePrefs.use24HourFormat, preferBangla = speakBangla)
        val rawBodyOrType = payload.body.ifBlank { payload.title.ifBlank { eventType.englishTitle } }
        val localizedEvent = if (appBangla) translateAlertMessageToBangla(rawBodyOrType) else rawBodyOrType
        val spokenEvent = if (speakBangla) "${translateAlertMessageToBangla(rawBodyOrType)}।" else "$rawBodyOrType."

        val title = payload.title.takeIf { it.isNotBlank() && !appBangla }
            ?: "$vehicleName • ${if (appBangla) eventType.banglaTitle else eventType.englishTitle}"
        val placeDisplay = resolvedAddr ?: if (bestLat != null && bestLng != null) coordCacheKey(bestLat, bestLng) else ""
        val speedSummary = if (appBangla) "$effectiveSpeed কিমি/ঘণ্টা ($uiDir)" else "$effectiveSpeed km/h ($uiDir)"
        val body = listOfNotNull(
            localizedEvent,
            speedSummary,
            placeDisplay.takeIf { it.isNotBlank() },
            formattedDtPush
        ).joinToString(" • ")

        val spoken = buildVoiceAlertReport(
            preferBangla = speakBangla,
            vehicleName = vehicleName,
            plateNumber = plateNumber,
            speedKmh = effectiveSpeed,
            directionLabel = speakDir,
            ignitionOn = effectiveIgnition,
            status = effectiveStatus,
            engineLocked = matchedVehicle?.engineLocked,
            address = resolvedAddr.orEmpty(),
            latitude = bestLat,
            longitude = bestLng,
            speedLimitKmh = effectiveSpeedLimit,
            eventPrefix = spokenEvent,
            eventDateTime = formattedDtVoice
        )

        val dedupKey = if (payload.eventId.isNotBlank()) {
            "fcm_${payload.eventId}"
        } else {
            "fcm_${eventType.code}_${matchedVehicle?.id ?: vehicleName}_${ts / 45_000L}"
        }
        dispatchTrackedAlert(
            vehicle = matchedVehicle,
            fallbackVehicleName = vehicleName,
            fallbackPlateNumber = plateNumber,
            eventType = eventType,
            dedupKey = dedupKey,
            title = title,
            body = body,
            spokenText = spoken,
            speedKmh = effectiveSpeed,
            address = placeDisplay,
            directionLabel = uiDir,
            ignitionOn = effectiveIgnition,
            status = effectiveStatus,
            timestampMillis = ts,
            formattedDateTime = formattedDtPush,
            source = "fcm_push",
            prefs = livePrefs
        )
    }

    private fun dispatchTrackedAlert(
        vehicle: FleetVehicle?,
        fallbackVehicleName: String = vehicle?.name ?: "",
        fallbackPlateNumber: String = vehicle?.plateNumber.orEmpty(),
        eventType: AlertEventType,
        dedupKey: String,
        title: String,
        body: String,
        spokenText: String,
        speedKmh: Int = vehicle?.speedKmh ?: 0,
        address: String = vehicle?.address.orEmpty(),
        directionLabel: String = compassDirectionLabel(vehicle?.courseDegrees ?: 0f, isAppBangla(latestPrefs)),
        ignitionOn: Boolean? = vehicle?.ignitionOn,
        status: VehicleMotionStatus = vehicle?.status ?: VehicleMotionStatus.Stopped,
        timestampMillis: Long = System.currentTimeMillis(),
        formattedDateTime: String = formatEventDateTime(timestampMillis, latestPrefs.use24HourFormat, isAppBangla(latestPrefs)),
        source: String = "local_monitor",
        prefs: PortalPreferences = latestPrefs
    ) {
        val livePrefs = latestPrefs
        val allowPush = livePrefs.pushAlertsEnabled
        val allowVoice = livePrefs.voiceAlertsEnabled && voiceNotifier.isVoiceEnabled()
        if (!allowPush && !allowVoice) return

        if (!historyStore.shouldAcceptAndMark(dedupKey, nowMillis = timestampMillis)) {
            return
        }

        val appBangla = isAppBangla(livePrefs)
        val speakBangla = shouldSpeakBangla(livePrefs)
        val engineLabel = when (ignitionOn) {
            true -> if (appBangla) "ইঞ্জিন চালু" else "Engine ON"
            false -> if (appBangla) "ইঞ্জিন বন্ধ" else "Engine OFF"
            null -> if (appBangla) "অজানা" else "Unknown"
        }
        val motionLabel = when (status) {
            VehicleMotionStatus.Moving -> if (appBangla) "চলছে" else "Moving"
            VehicleMotionStatus.Idle -> if (appBangla) "আইডল" else "Idling"
            VehicleMotionStatus.Stopped -> if (appBangla) "থেমে আছে" else "Stopped"
        }
        val recordId = "${eventType.code}_${vehicle?.id ?: 0L}_$timestampMillis"
        val initialItem = NotificationHistoryItem(
            id = recordId,
            dedupKey = dedupKey,
            vehicleId = vehicle?.id ?: 0L,
            vehicleName = fallbackVehicleName,
            plateNumber = fallbackPlateNumber,
            eventType = eventType,
            title = title,
            message = body,
            spokenText = spokenText,
            speedKmh = speedKmh,
            address = address,
            directionLabel = directionLabel,
            engineLabel = engineLabel,
            motionLabel = motionLabel,
            timestampMillis = timestampMillis,
            formattedDateTime = formattedDateTime,
            source = source
        )
        historyStore.recordAlert(initialItem)

        if (allowVoice) {
            _liveVoiceBanner.value = spokenText
        }
        voiceNotifier.setVoiceVolume(livePrefs.voiceVolume)
        val outcome = voiceNotifier.notifyVehicleEvent(
            title = title,
            body = body,
            spokenText = spokenText,
            preferBanglaVoice = speakBangla,
            postSystemNotification = allowPush,
            speakVoiceAlert = allowVoice,
            preferBanglaChannel = appBangla
        )
        val needsRetry = (allowPush && !outcome.pushDelivered) || (allowVoice && !outcome.voiceDelivered)
        val updated = historyStore.updateDeliveryStatus(
            id = recordId,
            pushDelivered = outcome.pushDelivered,
            voiceDelivered = outcome.voiceDelivered,
            needsRetry = needsRetry,
            incrementRetry = false,
            lastError = if (needsRetry) "Partial delivery — queued for retry" else null
        ) ?: initialItem

        if (needsRetry) {
            FleetAlertRetryWorker.enqueueImmediate(appContext)
        }

        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        if (!uid.isNullOrBlank()) {
            coordinatorScope.launch {
                runCatching { FirebaseTrackerRepository(appContext).saveNotificationHistory(uid, updated) }
            }
        }
    }

    fun retryPendingNotifications(): Int {
        val pending = historyStore.pendingRetryItems()
        if (pending.isEmpty()) return 0
        val livePrefs = latestPrefs
        val allowPush = livePrefs.pushAlertsEnabled
        val allowVoice = livePrefs.voiceAlertsEnabled && voiceNotifier.isVoiceEnabled()
        val appBangla = isAppBangla(livePrefs)
        val speakBangla = shouldSpeakBangla(livePrefs)
        voiceNotifier.setVoiceVolume(livePrefs.voiceVolume)

        var stillPending = 0
        for (item in pending) {
            val needPush = allowPush && !item.pushDelivered
            val needVoice = allowVoice && !item.voiceDelivered
            if (!needPush && !needVoice) {
                historyStore.updateDeliveryStatus(
                    id = item.id,
                    pushDelivered = item.pushDelivered,
                    voiceDelivered = item.voiceDelivered,
                    needsRetry = false
                )
                continue
            }
            val outcome = voiceNotifier.notifyVehicleEvent(
                title = item.title,
                body = item.message,
                spokenText = item.spokenText,
                preferBanglaVoice = speakBangla,
                postSystemNotification = needPush,
                speakVoiceAlert = needVoice,
                preferBanglaChannel = appBangla
            )
            val totalPush = item.pushDelivered || outcome.pushDelivered
            val totalVoice = item.voiceDelivered || outcome.voiceDelivered
            val remaining = (allowPush && !totalPush) || (allowVoice && !totalVoice)
            if (remaining) stillPending++
            historyStore.updateDeliveryStatus(
                id = item.id,
                pushDelivered = outcome.pushDelivered,
                voiceDelivered = outcome.voiceDelivered,
                needsRetry = remaining,
                incrementRetry = true,
                lastError = if (remaining) "Retry attempt ${item.retryCount + 1}" else null
            )
        }
        return stillPending
    }

    fun replayNotificationHistoryItem(item: NotificationHistoryItem) {
        val livePrefs = latestPrefs
        val speakBangla = shouldSpeakBangla(livePrefs)
        voiceNotifier.setVoiceEnabled(true)
        voiceNotifier.setVoiceVolume(livePrefs.voiceVolume)
        _liveVoiceBanner.value = item.spokenText
        voiceNotifier.speak(item.spokenText, preferBanglaVoice = speakBangla)
    }

    fun clearNotificationHistory() {
        historyStore.clearAll()
    }

    fun announceActionNotification(
        title: String,
        body: String,
        spokenBangla: String,
        prefs: PortalPreferences
    ) {
        val livePrefs = latestPrefs
        val allowPush = livePrefs.pushAlertsEnabled
        val allowVoice = livePrefs.voiceAlertsEnabled && voiceNotifier.isVoiceEnabled()
        if (!allowPush && !allowVoice) return
        val appBangla = isAppBangla(livePrefs)
        val speakBangla = shouldSpeakBangla(livePrefs)
        if (allowVoice) {
            _liveVoiceBanner.value = spokenBangla
        }
        voiceNotifier.setVoiceVolume(livePrefs.voiceVolume)
        voiceNotifier.notifyVehicleEvent(
            title = title,
            body = body,
            spokenText = spokenBangla,
            preferBanglaVoice = speakBangla,
            postSystemNotification = allowPush,
            speakVoiceAlert = allowVoice,
            preferBanglaChannel = appBangla
        )
    }

    private fun dispatchVoiceAndNotification(
        title: String,
        body: String,
        spokenText: String,
        preferBangla: Boolean,
        prefs: PortalPreferences
    ) {
        val livePrefs = latestPrefs
        val allowPush = livePrefs.pushAlertsEnabled
        val allowVoice = livePrefs.voiceAlertsEnabled && voiceNotifier.isVoiceEnabled()
        if (!allowPush && !allowVoice) return
        if (allowVoice) {
            _liveVoiceBanner.value = spokenText
        }
        voiceNotifier.setVoiceVolume(livePrefs.voiceVolume)
        voiceNotifier.notifyVehicleEvent(
            title = title,
            body = body,
            spokenText = spokenText,
            preferBanglaVoice = preferBangla,
            postSystemNotification = allowPush,
            speakVoiceAlert = allowVoice,
            preferBanglaChannel = isAppBangla(livePrefs)
        )
    }

    fun testVoiceAlert(prefs: PortalPreferences, preferredVehicle: FleetVehicle? = null) {
        val livePrefs = latestPrefs
        if (!livePrefs.voiceAlertsEnabled || !voiceNotifier.isVoiceEnabled()) return
        val speakBangla = shouldSpeakBangla(livePrefs)
        val appBangla = isAppBangla(livePrefs)
        voiceNotifier.setVoiceVolume(livePrefs.voiceVolume)
        val fleet = _vehicles.value
        val sampleVehicle = preferredVehicle
            ?: fleet.firstOrNull { it.status == VehicleMotionStatus.Moving }
            ?: fleet.firstOrNull { it.status == VehicleMotionStatus.Idle }
            ?: fleet.firstOrNull { !it.isExpired && !it.isInactive }
            ?: fleet.firstOrNull()

        if (sampleVehicle == null) {
            val dt = formatEventDateTime(System.currentTimeMillis(), livePrefs.use24HourFormat, preferBangla = speakBangla)
            val spoken = if (speakBangla) {
                "আসসালামু আলাইকুম, ভিআইপি জিপিএস লাইভ মেয়েদের মিষ্টি ভয়েস অ্যালার্ট এখন চালু রয়েছে। আপনার প্রতিটি গাড়ির নম্বর, ইঞ্জিনের অবস্থা, গতি, পূর্ণ ঠিকানা, দিক এবং সময় সুন্দরভাবে জানিয়ে দেওয়া হবে। $dt"
            } else {
                "Hello, VIP GPS live sweet female voice alerts are now active. You will receive clear voice updates with registration number, engine status, motion, speed, address, direction, and event time. $dt"
            }
            val title = if (appBangla) "ভিআইপি জিপিএস • ভয়েস ও পুশ সক্রিয়" else "VIP GPS • Voice & Push Alerts Active"
            _liveVoiceBanner.value = spoken
            voiceNotifier.notifyVehicleEvent(
                title = title,
                body = spoken,
                spokenText = spoken,
                preferBanglaVoice = speakBangla,
                postSystemNotification = livePrefs.pushAlertsEnabled,
                speakVoiceAlert = true,
                preferBanglaChannel = appBangla
            )
            return
        }

        coordinatorScope.launch {
            val resolvedVehicle = ensureVehicleAddressResolved(sampleVehicle)
            val movingCount = fleet.count { it.status == VehicleMotionStatus.Moving }
            val summaryPrefix = if (speakBangla) {
                if (movingCount > 0) {
                    "আসসালামু আলাইকুম, ভিআইপি জিপিএস ভয়েস অ্যালার্ট চালু রয়েছে, এখন আপনার মোট $movingCount টি গাড়ি চলছে।"
                } else {
                    "আসসালামু আলাইকুম, ভিআইপি জিপিএস ভয়েস অ্যালার্ট চালু রয়েছে।"
                }
            } else {
                if (movingCount > 0) {
                    "Hello, VIP GPS voice alerts are active, currently $movingCount vehicles are moving."
                } else {
                    "Hello, VIP GPS voice alerts are active."
                }
            }
            val detailedVehicleLine = buildLiveVehicleStatusSpeech(
                vehicle = resolvedVehicle,
                includeTodayMileage = false
            )
            val spoken = "$summaryPrefix $detailedVehicleLine"
            val title = if (appBangla) "ভিআইপি জিপিএস • ${resolvedVehicle.name} অবস্থা" else "VIP GPS • ${resolvedVehicle.name} Status"
            _liveVoiceBanner.value = spoken
            voiceNotifier.notifyVehicleEvent(
                title = title,
                body = spoken,
                spokenText = spoken,
                preferBanglaVoice = speakBangla,
                postSystemNotification = livePrefs.pushAlertsEnabled,
                speakVoiceAlert = true,
                preferBanglaChannel = appBangla
            )
        }
    }

    fun announceVehicle(vehicle: FleetVehicle, prefs: PortalPreferences) {
        val livePrefs = latestPrefs
        if (!livePrefs.voiceAlertsEnabled || !voiceNotifier.isVoiceEnabled()) return
        val speakBangla = shouldSpeakBangla(livePrefs)
        val appBangla = isAppBangla(livePrefs)
        voiceNotifier.setVoiceVolume(livePrefs.voiceVolume)
        coordinatorScope.launch {
            val resolvedVehicle = ensureVehicleAddressResolved(vehicle)
            val spoken = buildLiveVehicleStatusSpeech(
                vehicle = resolvedVehicle,
                includeTodayMileage = true
            )
            val title = if (appBangla) "${resolvedVehicle.name} • লাইভ অবস্থা" else "${resolvedVehicle.name} • Live Status"
            _liveVoiceBanner.value = spoken
            voiceNotifier.notifyVehicleEvent(
                title = title,
                body = spoken,
                spokenText = spoken,
                preferBanglaVoice = speakBangla,
                postSystemNotification = false,
                speakVoiceAlert = true,
                preferBanglaChannel = appBangla
            )
        }
    }

    fun formatActionVehicleContext(vehicle: FleetVehicle, eventPrefixBangla: String? = null): String {
        val liveVehicle = _vehicles.value.firstOrNull { it.id == vehicle.id } ?: vehicle
        val cachedOrCurrentAddr = if (needsAddressResolution(liveVehicle)) {
            addressCache[coordCacheKey(liveVehicle.latitude, liveVehicle.longitude)] ?: liveVehicle.address
        } else {
            liveVehicle.address
        }
        val effectiveVehicle = liveVehicle.copy(address = cachedOrCurrentAddr)
        val speakBangla = shouldSpeakBangla(latestPrefs)
        val dirLabel = compassDirectionLabel(effectiveVehicle.courseDegrees, preferBangla = speakBangla)
        val vehicleRule = latestPrefs.vehicleAlertRules[effectiveVehicle.id]
        val effectiveSpeedLimit = when {
            vehicleRule != null && vehicleRule.speedLimitKmh > 0 -> vehicleRule.speedLimitKmh
            latestPrefs.overspeedWarningEnabled -> DEFAULT_OVERSPEED_LIMIT_KMH
            else -> 0
        }
        return buildVoiceAlertReport(
            preferBangla = speakBangla,
            vehicleName = effectiveVehicle.name,
            plateNumber = effectiveVehicle.plateNumber,
            speedKmh = effectiveVehicle.speedKmh,
            directionLabel = dirLabel,
            ignitionOn = effectiveVehicle.ignitionOn,
            status = effectiveVehicle.status,
            engineLocked = effectiveVehicle.engineLocked,
            address = effectiveVehicle.address,
            latitude = effectiveVehicle.latitude.takeIf { it != 0.0 },
            longitude = effectiveVehicle.longitude.takeIf { it != 0.0 },
            speedLimitKmh = effectiveSpeedLimit,
            eventPrefix = eventPrefixBangla,
            eventDateTime = formatEventDateTime(System.currentTimeMillis(), latestPrefs.use24HourFormat, preferBangla = speakBangla)
        )
    }

    private suspend fun resolveDetailedAddress(
        gatewayUrl: String?,
        apiHash: String?,
        latitude: Double,
        longitude: Double
    ): String? {
        if (!hasValidCoordinates(latitude, longitude)) return null
        val key = coordCacheKey(latitude, longitude)
        GpswoxApiClient.sanitizeAddressForDisplay(addressCache[key])?.let { return it }

        val now = System.currentTimeMillis()
        val lastFail = failedAddressCooldown[key]
        if (lastFail != null && (now - lastFail) < 30_000L) {
            return null
        }

        val fromGeocoder = GpswoxApiClient.sanitizeAddressForDisplay(
            locationTracker.reverseGeocode(latitude, longitude)
        )
        if (fromGeocoder != null) {
            failedAddressCooldown.remove(key)
            addressCache[key] = fromGeocoder
            return fromGeocoder
        }

        if (!gatewayUrl.isNullOrBlank() && !apiHash.isNullOrBlank()) {
            val fromServer = GpswoxApiClient.sanitizeAddressForDisplay(
                apiClient.reverseGeocodeServer(gatewayUrl, apiHash, latitude, longitude)
            )
            if (fromServer != null) {
                failedAddressCooldown.remove(key)
                addressCache[key] = fromServer
                return fromServer
            }
        }

        val fromNominatim = nominatimMutex.withLock {
            val elapsed = System.currentTimeMillis() - lastNominatimCallMillis
            if (elapsed in 0L..349L) {
                kotlinx.coroutines.delay(350L - elapsed)
            }
            lastNominatimCallMillis = System.currentTimeMillis()
            GpswoxApiClient.sanitizeAddressForDisplay(
                apiClient.reverseGeocodeNominatim(latitude, longitude)
            )
        }
        return if (fromNominatim != null) {
            failedAddressCooldown.remove(key)
            addressCache[key] = fromNominatim
            if (addressCache.size > 1200) {
                PerformanceUtils.enforceMapCapacity(addressCache, 1000)
            }
            fromNominatim
        } else {
            failedAddressCooldown[key] = System.currentTimeMillis()
            if (failedAddressCooldown.size > 600) {
                PerformanceUtils.enforceMapCapacity(failedAddressCooldown, 500)
            }
            null
        }
    }

    private fun applyResolvedAddressForCoordinateKey(key: String, resolved: String) {
        val clean = GpswoxApiClient.sanitizeAddressForDisplay(resolved) ?: return
        addressCache[key] = clean
        val matchingUpdates = HashMap<Long, String>()
        _vehicles.value.forEach { current ->
            if (hasValidCoordinates(current.latitude, current.longitude) &&
                coordCacheKey(current.latitude, current.longitude) == key &&
                needsAddressResolution(current)
            ) {
                matchingUpdates[current.id] = clean
            }
        }
        if (matchingUpdates.isNotEmpty()) {
            applyBatchVehicleUpdates(addressUpdates = matchingUpdates, mileageUpdates = emptyMap())
        }
        startupCache.saveResolvedAddressCache(addressCache)
    }

    fun requestPriorityAddressResolution(vehicle: FleetVehicle) {
        if (!hasValidCoordinates(vehicle.latitude, vehicle.longitude)) return
        val key = coordCacheKey(vehicle.latitude, vehicle.longitude)
        val cached = GpswoxApiClient.sanitizeAddressForDisplay(addressCache[key])
        if (cached != null) {
            applyResolvedAddressForCoordinateKey(key, cached)
            return
        }
        if (!needsAddressResolution(vehicle)) return
        val lastFail = failedAddressCooldown[key]
        if (lastFail != null && (System.currentTimeMillis() - lastFail) < 30_000L) return
        if (!inFlightAddressKeys.add(key)) return

        coordinatorScope.launch {
            try {
                val resolved = resolveDetailedAddress(
                    gatewayUrl = activeGatewayUrl ?: latestPrefs.gatewayUrl,
                    apiHash = activeApiHash ?: latestPrefs.userApiHash,
                    latitude = vehicle.latitude,
                    longitude = vehicle.longitude
                )
                if (resolved != null) {
                    applyResolvedAddressForCoordinateKey(key, resolved)
                }
            } finally {
                inFlightAddressKeys.remove(key)
            }
        }
    }

    private suspend fun ensureVehicleAddressResolved(vehicle: FleetVehicle): FleetVehicle {
        val cachedOrLive = applyCachedEnrichment(vehicle, latestPrefs)
        if (!needsAddressResolution(cachedOrLive)) return cachedOrLive
        val key = coordCacheKey(cachedOrLive.latitude, cachedOrLive.longitude)
        val resolved = resolveDetailedAddress(
            gatewayUrl = activeGatewayUrl,
            apiHash = activeApiHash,
            latitude = cachedOrLive.latitude,
            longitude = cachedOrLive.longitude
        )
        return if (resolved != null) {
            applyResolvedAddressForCoordinateKey(key, resolved)
            cachedOrLive.copy(address = resolved)
        } else {
            cachedOrLive
        }
    }

    private suspend fun resolveAddressForCoordinates(
        gatewayUrl: String,
        apiHash: String,
        latitude: Double,
        longitude: Double,
        vehicleId: Long?
    ): String? {
        val key = coordCacheKey(latitude, longitude)
        val resolved = resolveDetailedAddress(gatewayUrl, apiHash, latitude, longitude)
        return if (resolved != null) {
            applyResolvedAddressForCoordinateKey(key, resolved)
            if (vehicleId != null) {
                applyExternalVehicleUpdate(vehicleId, newAddress = resolved, newTodayMileage = null)
            }
            resolved
        } else {
            null
        }
    }

    private fun buildLiveVehicleStatusSpeech(
        vehicle: FleetVehicle,
        includeTodayMileage: Boolean
    ): String {
        val speakBangla = shouldSpeakBangla(latestPrefs)
        val dir = compassDirectionLabel(vehicle.courseDegrees, preferBangla = speakBangla)
        val vehicleRule = latestPrefs.vehicleAlertRules[vehicle.id]
        val effectiveSpeedLimit = when {
            vehicleRule != null && vehicleRule.speedLimitKmh > 0 -> vehicleRule.speedLimitKmh
            latestPrefs.overspeedWarningEnabled -> DEFAULT_OVERSPEED_LIMIT_KMH
            else -> 0
        }
        val mileageClause = if (includeTodayMileage && (vehicle.todayMileageKm ?: 0.0) >= 0.1) {
            val kmStr = String.format(Locale.US, "%.1f", vehicle.todayMileageKm)
            if (speakBangla) "আজ মোট $kmStr কিলোমিটার চলেছে।" else "Today's total distance is $kmStr kilometres."
        } else {
            null
        }
        val dt = formatEventDateTime(System.currentTimeMillis(), latestPrefs.use24HourFormat, preferBangla = speakBangla)
        val eventHeadline = when {
            vehicle.isExpired -> if (speakBangla) "প্যাকেজের মেয়াদ শেষ হয়ে গেছে।" else "Subscription package has expired."
            vehicle.isInactive -> if (speakBangla) "ডিভাইসটি বর্তমানে নিষ্ক্রিয় অবস্থায় রয়েছে।" else "Device is currently inactive."
            vehicle.isOffline -> if (speakBangla) "গাড়িটি এখন অফলাইনে রয়েছে।" else "Vehicle is currently offline."
            else -> null
        }
        val locPrefix = if (vehicle.isExpired || vehicle.isOffline) {
            if (speakBangla) "সর্বশেষ অবস্থান করছিল" else "Last known location"
        } else {
            if (speakBangla) "বর্তমানে অবস্থান করছে" else "Current location"
        }
        return buildVoiceAlertReport(
            preferBangla = speakBangla,
            vehicleName = vehicle.name,
            plateNumber = vehicle.plateNumber,
            speedKmh = vehicle.speedKmh,
            directionLabel = dir,
            ignitionOn = vehicle.ignitionOn,
            status = vehicle.status,
            engineLocked = vehicle.engineLocked,
            address = vehicle.address,
            latitude = vehicle.latitude.takeIf { it != 0.0 },
            longitude = vehicle.longitude.takeIf { it != 0.0 },
            speedLimitKmh = effectiveSpeedLimit,
            eventPrefix = eventHeadline,
            locationPrefixBangla = locPrefix,
            extraDetail = mileageClause,
            eventDateTime = dt
        )
    }

    private fun translateAlertMessageToBangla(rawMessage: String): String {
        val lower = rawMessage.trim().lowercase(Locale.US)
        return when {
            lower.contains("ignition on") || lower.contains("engine on") -> "ইঞ্জিন চালু হয়েছে"
            lower.contains("ignition off") || lower.contains("engine off") -> "ইঞ্জিন বন্ধ হয়েছে"
            lower.contains("engine stop") || lower.contains("immobiliz") || lower.contains("locked") -> "ইঞ্জিন লক করা হয়েছে"
            lower.contains("engine resume") || lower.contains("unlocked") -> "ইঞ্জিন আনলক করা হয়েছে"
            lower.contains("overspeed") || lower.contains("over speed") -> "অতিরিক্ত গতির সতর্কতা পাওয়া গেছে"
            lower.contains("geofence") && (lower.contains("in") || lower.contains("enter")) -> "নির্ধারিত এলাকার ভেতরে প্রবেশ করেছে"
            lower.contains("geofence") && (lower.contains("out") || lower.contains("exit")) -> "নির্ধারিত এলাকা থেকে বের হয়ে গেছে"
            lower.contains("zone") && (lower.contains("in") || lower.contains("enter")) -> "নির্ধারিত জোনে প্রবেশ করেছে"
            lower.contains("zone") && (lower.contains("out") || lower.contains("exit")) -> "নির্ধারিত জোন থেকে বের হয়েছে"
            lower.contains("gps") && lower.contains("lost") -> "জিপিএস সিগন্যাল বিচ্ছিন্ন হয়েছে"
            lower.contains("gps") && (lower.contains("restor") || lower.contains("fix") || lower.contains("found")) -> "জিপিএস সিগন্যাল ফিরে এসেছে"
            lower.contains("vibration") || lower.contains("shock") -> "কম্পন বা ধাক্কার সতর্কতা এসেছে"
            lower.contains("tow") -> "গাড়ি টেনে নিয়ে যাওয়ার সতর্কতা পাওয়া গেছে"
            lower.contains("tamper") -> "ডিভাইসে হাত দেওয়ার সতর্কতা এসেছে"
            lower.contains("harsh") && lower.contains("brak") -> "হঠাৎ ব্রেক করার সতর্কতা এসেছে"
            lower.contains("harsh") && lower.contains("accel") -> "হঠাৎ গতি বাড়ানোর সতর্কতা এসেছে"
            lower.contains("door") && lower.contains("open") -> "দরজা খোলা হয়েছে"
            lower.contains("door") && lower.contains("clos") -> "দরজা বন্ধ হয়েছে"
            lower.contains("ac") && lower.contains("on") -> "এসি চালু করা হয়েছে"
            lower.contains("ac") && lower.contains("off") -> "এসি বন্ধ করা হয়েছে"
            lower.contains("fuel") && (lower.contains("drain") || lower.contains("theft") || lower.contains("drop")) -> "তেল কমে যাওয়ার সতর্কতা পাওয়া গেছে"
            lower.contains("fuel") && (lower.contains("refill") || lower.contains("fill")) -> "তেল ভরা হয়েছে"
            lower.contains("idle") || lower.contains("idling") -> "গাড়ি স্টার্ট অবস্থায় দাঁড়িয়ে আছে"
            lower.contains("power") && (lower.contains("cut") || lower.contains("off")) -> "ডিভাইসের পাওয়ার সংযোগ বিচ্ছিন্ন হয়েছে"
            lower.contains("low battery") || lower.contains("battery") -> "ব্যাটারি চার্জ কমে গেছে"
            lower.contains("sos") -> "জরুরি এস ও এস সতর্কতা এসেছে"
            lower.contains("offline") -> "নেটওয়ার্ক অফলাইন হয়ে গেছে"
            lower.contains("online") -> "ডিভাইস আবার অনলাইনে ফিরে এসেছে"
            else -> rawMessage.trim()
        }
    }

    fun dismissVoiceBanner() {
        _liveVoiceBanner.value = null
    }

    private suspend fun resolveAddressQuick(
        gatewayUrl: String,
        apiHash: String,
        vehicle: FleetVehicle
    ): FleetVehicle {
        val key = coordCacheKey(vehicle.latitude, vehicle.longitude)
        val resolved = resolveDetailedAddress(gatewayUrl, apiHash, vehicle.latitude, vehicle.longitude)
        return if (resolved != null) {
            applyResolvedAddressForCoordinateKey(key, resolved)
            vehicle.copy(address = resolved)
        } else {
            vehicle
        }
    }

    private fun applyCachedEnrichment(vehicle: FleetVehicle, prefs: PortalPreferences): FleetVehicle {
        var updated = applyOverrideToVehicle(vehicle, prefs.vehicleOverrides[vehicle.id])
        val sanitizedCurrent = GpswoxApiClient.sanitizeAddressForDisplay(updated.address)
        if (sanitizedCurrent != null) {
            if (sanitizedCurrent != updated.address) {
                updated = updated.copy(address = sanitizedCurrent)
            }
        } else {
            val cachedAddr = if (hasValidCoordinates(updated.latitude, updated.longitude)) {
                GpswoxApiClient.sanitizeAddressForDisplay(
                    addressCache[coordCacheKey(updated.latitude, updated.longitude)]
                )
            } else {
                null
            }
            updated = updated.copy(address = cachedAddr.orEmpty())
        }
        if (updated.todayMileageKm == null) {
            val cachedMileage = todayMileageCache[updated.id]?.second
            if (cachedMileage != null) {
                updated = updated.copy(todayMileageKm = cachedMileage)
            }
        }
        return updated
    }

    private fun launchVehicleEnrichment(
        gatewayUrl: String,
        apiHash: String,
        vehiclesSnapshot: List<FleetVehicle>
    ) {
        val now = System.currentTimeMillis()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))

        val largeFleet = vehiclesSnapshot.size > 40
        val addrLimit = when {
            !isUiForeground -> 2
            largeFleet -> 16
            else -> 14
        }
        val needAddr = vehiclesSnapshot
            .asSequence()
            .filter { v ->
                if (!needsAddressResolution(v)) return@filter false
                val key = coordCacheKey(v.latitude, v.longitude)
                if (addressCache.containsKey(key)) return@filter false
                val failTs = failedAddressCooldown[key]
                failTs == null || (now - failTs) >= 30_000L
            }
            .sortedWith(
                compareByDescending<FleetVehicle> { it.status == VehicleMotionStatus.Moving }
                    .thenByDescending { it.status == VehicleMotionStatus.Idle }
                    .thenBy { it.isOffline || it.isExpired || it.isInactive }
            )
            .distinctBy { coordCacheKey(it.latitude, it.longitude) }
            .take(addrLimit)
            .toList()

        if (needAddr.isNotEmpty() && addressEnrichmentJob?.isActive != true) {
            addressEnrichmentJob = coordinatorScope.launch {
                val gate = Semaphore(if (largeFleet) 5 else 5)
                val resolvedByCoordKey = ConcurrentHashMap<String, String>()
                needAddr.map { vehicle ->
                    async {
                        gate.withPermit {
                            val key = coordCacheKey(vehicle.latitude, vehicle.longitude)
                            if (inFlightAddressKeys.add(key)) {
                                try {
                                    val resolved = resolveDetailedAddress(
                                        gatewayUrl = gatewayUrl,
                                        apiHash = apiHash,
                                        latitude = vehicle.latitude,
                                        longitude = vehicle.longitude
                                    )
                                    if (resolved != null) {
                                        resolvedByCoordKey[key] = resolved
                                    }
                                } finally {
                                    inFlightAddressKeys.remove(key)
                                }
                            }
                        }
                    }
                }.awaitAll()
                if (resolvedByCoordKey.isNotEmpty()) {
                    val resolvedMap = HashMap<Long, String>()
                    _vehicles.value.forEach { current ->
                        if (hasValidCoordinates(current.latitude, current.longitude) && needsAddressResolution(current)) {
                            val k = coordCacheKey(current.latitude, current.longitude)
                            resolvedByCoordKey[k]?.let { addr ->
                                resolvedMap[current.id] = addr
                            }
                        }
                    }
                    if (resolvedMap.isNotEmpty()) {
                        applyBatchVehicleUpdates(addressUpdates = resolvedMap, mileageUpdates = emptyMap())
                    }
                    startupCache.saveResolvedAddressCache(addressCache, force = true)
                }
            }
        }

        val mileageCooldownMs = if (largeFleet) 8_000L else 5_000L
        val mileageCooldownOk = (now - lastMileageEnrichMillis) >= mileageCooldownMs
        val needMileage = if (isUiForeground && mileageCooldownOk) {
            vehiclesSnapshot
                .filter { v ->
                    if (v.isInactive || v.isExpired) return@filter false
                    if (v.todayMileageKm != null) {
                        val cached = todayMileageCache[v.id]
                        val ttl = if (v.status == VehicleMotionStatus.Stopped) 180_000L else 30_000L
                        cached != null && (now - cached.first) > ttl
                    } else {
                        true
                    }
                }
                .sortedWith(
                    compareByDescending<FleetVehicle> { it.status == VehicleMotionStatus.Moving }
                        .thenByDescending { it.status == VehicleMotionStatus.Idle }
                        .thenBy { it.isOffline }
                )
                .take(if (largeFleet) 12 else 18)
        } else {
            emptyList()
        }

        if (needMileage.isNotEmpty() && mileageEnrichmentJob?.isActive != true) {
            lastMileageEnrichMillis = now
            mileageEnrichmentJob = coordinatorScope.launch {
                val gate = Semaphore(if (largeFleet) 3 else 4)
                val mileageMap = ConcurrentHashMap<Long, Double>()
                needMileage.map { vehicle ->
                    async {
                        gate.withPermit {
                            val km = apiClient.getTodayMileageKm(gatewayUrl, apiHash, vehicle, today)
                            if (km != null) {
                                todayMileageCache[vehicle.id] = System.currentTimeMillis() to km
                                mileageMap[vehicle.id] = km
                            }
                        }
                    }
                }.awaitAll()
                if (mileageMap.isNotEmpty()) {
                    applyBatchVehicleUpdates(addressUpdates = emptyMap(), mileageUpdates = mileageMap)
                }
            }
        }
    }

    private fun coordCacheKey(lat: Double, lng: Double): String =
        String.format(Locale.US, "%.4f,%.4f", lat, lng)

    private fun needsAddressResolution(vehicle: FleetVehicle): Boolean {
        if (!hasValidCoordinates(vehicle.latitude, vehicle.longitude)) return false
        return GpswoxApiClient.sanitizeAddressForDisplay(vehicle.address) == null
    }

    private fun formatPlaceSuffix(address: String, preferBangla: Boolean): String {
        val clean = GpswoxApiClient.sanitizeAddressForDisplay(address) ?: return ""
        return if (preferBangla) ", স্থান $clean" else " at $clean"
    }

    private fun distanceMetersBetween(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        return PerformanceUtils.fastDistanceMeters(lat1, lng1, lat2, lng2)
    }

    private fun computeBearingDegrees(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lng2 - lng1)
        val y = sin(dLon) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x)).toFloat()
        return (deg + 360f) % 360f
    }

    fun compassDirectionLabel(degrees: Float, preferBangla: Boolean): String {
        val normalized = ((degrees % 360f) + 360f) % 360f
        val idx = ((normalized + 22.5f) / 45f).toInt() % 8
        return if (preferBangla) {
            listOf("উত্তর", "উত্তর-পূর্ব", "পূর্ব", "দক্ষিণ-পূর্ব", "দক্ষিণ", "দক্ষিণ-পশ্চিম", "পশ্চিম", "উত্তর-পশ্চিম")[idx]
        } else {
            listOf("North", "North-East", "East", "South-East", "South", "South-West", "West", "North-West")[idx]
        }
    }

    companion object {
        private const val TAG = "FleetMonitorCoordinator"
        internal const val DEFAULT_OVERSPEED_LIMIT_KMH = 50

        @Volatile
        private var instance: FleetMonitorCoordinator? = null

        fun getInstance(context: Context): FleetMonitorCoordinator {
            return instance ?: synchronized(this) {
                instance ?: FleetMonitorCoordinator(context.applicationContext).also { instance = it }
            }
        }

        internal fun formatVehicleNameForSpeech(rawName: String): String {
            val cleaned = rawName.trim().replace('_', ' ').replace(Regex("""\s+"""), " ")
            if (cleaned.isBlank()) return "নির্ধারিত"
            // If a token is a long phone/ID number (7+ digits), space the digits so TTS reads it clearly digit-by-digit
            return cleaned.split(" ").joinToString(" ") { token ->
                if (token.length >= 7 && token.all { it.isDigit() }) {
                    token.toCharArray().joinToString(" ") { digit -> toBanglaDigit(digit) }
                } else {
                    token
                }
            }
        }

        internal fun formatVehicleNumberForSpeech(rawName: String, plateNumber: String = ""): String {
            val spokenName = formatVehicleNameForSpeech(rawName)
            val cleanPlate = plateNumber.trim()
            val shouldIncludePlate = cleanPlate.isNotBlank() &&
                cleanPlate != "-" &&
                cleanPlate != "—" &&
                !cleanPlate.equals(rawName.trim(), ignoreCase = true) &&
                !rawName.contains(cleanPlate, ignoreCase = true)
            return if (shouldIncludePlate) {
                "$spokenName, প্লেট নম্বর ${formatVehicleNameForSpeech(cleanPlate)}"
            } else {
                spokenName
            }
        }

        internal fun toBanglaDigit(ch: Char): String = when (ch) {
            '0' -> "০"
            '1' -> "১"
            '2' -> "২"
            '3' -> "৩"
            '4' -> "৪"
            '5' -> "৫"
            '6' -> "৬"
            '7' -> "৭"
            '8' -> "৮"
            '9' -> "৯"
            else -> ch.toString()
        }

        internal fun inferIgnitionFromAlertMessage(rawMessage: String): Boolean? {
            val lower = rawMessage.trim().lowercase(Locale.US)
            return when {
                lower.contains("ignition on") || lower.contains("engine on") -> true
                lower.contains("ignition off") || lower.contains("engine off") -> false
                lower.contains("engine stop") || lower.contains("immobiliz") -> false
                lower.contains("overspeed") || lower.contains("over speed") -> true
                else -> null
            }
        }

        internal fun hasValidCoordinates(lat: Double, lng: Double): Boolean =
            lat.isFinite() && lng.isFinite() && (lat != 0.0 || lng != 0.0)

        internal fun findContainingGeofenceIds(
            lat: Double,
            lng: Double,
            geofences: List<FleetGeofence>
        ): Set<Long> {
            if (!hasValidCoordinates(lat, lng) || geofences.isEmpty()) return emptySet()
            return buildSet {
                for (zone in geofences) {
                    if (zone.active && isPointInsideGeofence(lat, lng, zone)) {
                        add(zone.id)
                    }
                }
            }
        }

        internal fun isPointInsideGeofence(lat: Double, lng: Double, zone: FleetGeofence): Boolean {
            if (zone.coordinates.size >= 3) {
                return isPointInPolygon(lat, lng, zone.coordinates)
            }
            val cLat = zone.centerLat
            val cLng = zone.centerLng
            val radius = zone.radiusMeters
            if (cLat != null && cLng != null && radius != null && radius > 0.0) {
                return PerformanceUtils.fastDistanceMeters(lat, lng, cLat, cLng) <= radius
            }
            return false
        }

        internal fun isPointInPolygon(lat: Double, lng: Double, polygon: List<GeoPoint>): Boolean {
            if (polygon.size < 3) return false
            var inside = false
            var j = polygon.lastIndex
            for (i in polygon.indices) {
                val xi = polygon[i].lat
                val yi = polygon[i].lng
                val xj = polygon[j].lat
                val yj = polygon[j].lng
                val intersect = ((yi > lng) != (yj > lng)) &&
                    (lat < (xj - xi) * (lng - yi) / ((yj - yi).let { if (it == 0.0) 1e-12 else it }) + xi)
                if (intersect) inside = !inside
                j = i
            }
            return inside
        }

        internal fun inferEventTypeFromAlertMessage(raw: String): AlertEventType {
            val lower = raw.lowercase(Locale.US)
            return when {
                lower.contains("overspeed") || lower.contains("over speed") || lower.contains("speed") -> AlertEventType.Overspeed
                lower.contains("ignition on") || lower.contains("engine on") -> AlertEventType.EngineOn
                lower.contains("ignition off") || lower.contains("engine off") || lower.contains("engine stop") -> AlertEventType.EngineOff
                lower.contains("geofence") && (lower.contains("exit") || lower.contains("out")) -> AlertEventType.GeofenceExit
                lower.contains("geofence") || lower.contains("zone") -> {
                    if (lower.contains("out") || lower.contains("exit")) AlertEventType.GeofenceExit else AlertEventType.GeofenceEnter
                }
                lower.contains("gps") && lower.contains("lost") -> AlertEventType.GpsLost
                lower.contains("gps") && (lower.contains("restor") || lower.contains("fix") || lower.contains("found")) -> AlertEventType.GpsRestored
                lower.contains("offline") -> AlertEventType.VehicleOffline
                lower.contains("online") -> AlertEventType.VehicleOnline
                lower.contains("idle") || lower.contains("idling") -> AlertEventType.VehicleIdling
                lower.contains("park") -> AlertEventType.ParkingBreach
                lower.contains("start") -> AlertEventType.VehicleStarted
                lower.contains("stop") -> AlertEventType.VehicleStopped
                else -> AlertEventType.ServerAlert
            }
        }

        internal fun formatEventDateTime(
            timestampMillis: Long = System.currentTimeMillis(),
            use24HourFormat: Boolean = false,
            preferBangla: Boolean = true
        ): String {
            val pattern = if (use24HourFormat) "dd MMMM yyyy, HH:mm" else "dd MMMM yyyy, hh:mm a"
            val formatted = SimpleDateFormat(pattern, Locale.ENGLISH).format(Date(timestampMillis))
            return if (preferBangla) "তারিখ ও সময়: $formatted" else "Date and time: $formatted"
        }

        internal fun buildVoiceAlertReport(
            preferBangla: Boolean,
            vehicleName: String,
            plateNumber: String = "",
            speedKmh: Int,
            directionLabel: String,
            ignitionOn: Boolean?,
            status: VehicleMotionStatus,
            engineLocked: Boolean? = null,
            address: String = "",
            latitude: Double? = null,
            longitude: Double? = null,
            speedLimitKmh: Int = DEFAULT_OVERSPEED_LIMIT_KMH,
            eventPrefix: String? = null,
            locationPrefixBangla: String = "বর্তমানে অবস্থান করছে",
            extraDetail: String? = null,
            eventDateTime: String = formatEventDateTime(System.currentTimeMillis(), false, preferBangla)
        ): String {
            return if (preferBangla) {
                buildOrderedBanglaVoiceReport(
                    vehicleName = vehicleName,
                    plateNumber = plateNumber,
                    speedKmh = speedKmh,
                    directionBangla = directionLabel,
                    ignitionOn = ignitionOn,
                    status = status,
                    engineLocked = engineLocked,
                    address = address,
                    latitude = latitude,
                    longitude = longitude,
                    speedLimitKmh = speedLimitKmh,
                    eventPrefixBangla = eventPrefix,
                    locationPrefixBangla = locationPrefixBangla,
                    extraDetailBangla = extraDetail,
                    eventDateTimeBangla = eventDateTime
                )
            } else {
                buildOrderedEnglishVoiceReport(
                    vehicleName = vehicleName,
                    plateNumber = plateNumber,
                    speedKmh = speedKmh,
                    directionEnglish = directionLabel,
                    ignitionOn = ignitionOn,
                    status = status,
                    engineLocked = engineLocked,
                    address = address,
                    latitude = latitude,
                    longitude = longitude,
                    speedLimitKmh = speedLimitKmh,
                    eventPrefixEnglish = eventPrefix,
                    extraDetailEnglish = extraDetail,
                    eventDateTimeEnglish = eventDateTime
                )
            }
        }

        internal fun buildOrderedEnglishVoiceReport(
            vehicleName: String,
            plateNumber: String = "",
            speedKmh: Int,
            directionEnglish: String,
            ignitionOn: Boolean?,
            status: VehicleMotionStatus,
            engineLocked: Boolean? = null,
            address: String = "",
            latitude: Double? = null,
            longitude: Double? = null,
            speedLimitKmh: Int = DEFAULT_OVERSPEED_LIMIT_KMH,
            eventPrefixEnglish: String? = null,
            extraDetailEnglish: String? = null,
            eventDateTimeEnglish: String = formatEventDateTime(System.currentTimeMillis(), false, false)
        ): String {
            val parts = mutableListOf<String>()
            val effectiveLimit = if (speedLimitKmh > 0) speedLimitKmh else 0
            val isOverspeed = effectiveLimit > 0 && speedKmh > effectiveLimit

            if (isOverspeed) {
                parts.add("Warning! Overspeed alert.")
            }
            eventPrefixEnglish?.trim()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }

            // 1. Vehicle registration number
            val cleanName = vehicleName.trim().ifBlank { "Selected vehicle" }
            val cleanPlate = plateNumber.trim().takeIf {
                it.isNotBlank() && it != "-" && it != "—" && !it.equals(cleanName, ignoreCase = true) && !cleanName.contains(it, ignoreCase = true)
            }
            val regLabel = if (cleanPlate != null) "$cleanName, plate number $cleanPlate" else cleanName
            parts.add("Vehicle registration number $regLabel.")

            // 2. Engine ON/OFF & Moving/Stopped status
            val effectiveEngineOn = when {
                ignitionOn == true -> true
                ignitionOn == false && speedKmh == 0 && status != VehicleMotionStatus.Moving -> false
                speedKmh > 0 || status == VehicleMotionStatus.Moving || status == VehicleMotionStatus.Idle -> true
                ignitionOn == false -> false
                else -> null
            }
            val engineStatusSentence = when (effectiveEngineOn) {
                true -> if (engineLocked == true) "Engine is ON, with immobilizer locked." else "Engine is ON."
                false -> if (engineLocked == true) "Engine is OFF and locked." else "Engine is OFF."
                null -> if (engineLocked == true) "Engine immobilizer is locked." else "Engine status is normal."
            }
            parts.add(engineStatusSentence)

            val motionSentence = when {
                speedKmh > 0 || status == VehicleMotionStatus.Moving ->
                    "Vehicle is currently moving heading $directionEnglish."
                status == VehicleMotionStatus.Idle ->
                    "Vehicle is currently idling while stationary."
                else ->
                    "Vehicle is currently stopped."
            }
            parts.add(motionSentence)

            // 3. Current speed
            val speedSentence = when {
                isOverspeed -> "Alert, current speed is $speedKmh kilometres per hour, exceeding the $effectiveLimit kilometres per hour limit."
                speedKmh > 0 -> "Current speed is $speedKmh kilometres per hour."
                else -> "Current speed is 0 kilometres per hour."
            }
            parts.add(speedSentence)

            // 4. Full current location and address details
            val cleanAddress = address.trim()
            val hasValidAddr = GpswoxApiClient.isValidAddressString(cleanAddress) &&
                !GpswoxApiClient.isCoordinateOnlyAddress(cleanAddress)
            if (hasValidAddr) {
                parts.add("Current location is $cleanAddress.")
            } else if (latitude != null && longitude != null && latitude.isFinite() && longitude.isFinite() && (latitude != 0.0 || longitude != 0.0)) {
                val latStr = String.format(Locale.US, "%.4f", latitude)
                val lngStr = String.format(Locale.US, "%.4f", longitude)
                parts.add("Current location is GPS coordinates $latStr, $lngStr.")
            }

            if (isOverspeed) {
                parts.add("Please slow down to stay safe.")
            }
            extraDetailEnglish?.trim()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }

            // 5. Event date and time
            if (eventDateTimeEnglish.isNotBlank()) {
                parts.add("$eventDateTimeEnglish.")
            }

            return parts.joinToString(" ").replace(Regex("""\s+"""), " ").trim()
        }

        internal fun buildOrderedBanglaVoiceReport(
            vehicleName: String,
            plateNumber: String = "",
            speedKmh: Int,
            directionBangla: String,
            ignitionOn: Boolean?,
            status: VehicleMotionStatus,
            engineLocked: Boolean? = null,
            address: String = "",
            latitude: Double? = null,
            longitude: Double? = null,
            speedLimitKmh: Int = DEFAULT_OVERSPEED_LIMIT_KMH,
            eventPrefixBangla: String? = null,
            locationPrefixBangla: String = "বর্তমানে অবস্থান করছে",
            extraDetailBangla: String? = null,
            eventDateTimeBangla: String = formatEventDateTime(System.currentTimeMillis(), false, true)
        ): String {
            val parts = mutableListOf<String>()
            val effectiveLimit = if (speedLimitKmh > 0) speedLimitKmh else 0
            val isOverspeed = effectiveLimit > 0 && speedKmh > effectiveLimit

            // Optional alert headline before vehicle details
            val cleanEvent = eventPrefixBangla?.trim()?.takeIf { it.isNotBlank() }
            if (isOverspeed) {
                parts.add("সতর্কতা! অতিরিক্ত গতির অ্যালার্ট।")
            }
            if (cleanEvent != null) {
                parts.add(cleanEvent)
            }

            // 1. প্রথমে গাড়ির নাম্বার
            val vehicleNumber = formatVehicleNumberForSpeech(vehicleName, plateNumber)
            parts.add("গাড়ি নম্বর $vehicleNumber।")

            // 2. পরে গাড়ির ইঞ্জিন চালু নাকি বন্ধ এবং চলমান না থেমে আছে
            val effectiveEngineOn = when {
                ignitionOn == true -> true
                ignitionOn == false && speedKmh == 0 && status != VehicleMotionStatus.Moving -> false
                speedKmh > 0 || status == VehicleMotionStatus.Moving || status == VehicleMotionStatus.Idle -> true
                ignitionOn == false -> false
                else -> null
            }
            val onOffSentence = when (effectiveEngineOn) {
                true -> if (engineLocked == true) {
                    "গাড়িটির ইঞ্জিন এখন চালু আছে, তবে ইঞ্জিন লক করা আছে।"
                } else {
                    "গাড়িটির ইঞ্জিন এখন চালু আছে।"
                }
                false -> if (engineLocked == true) {
                    "গাড়িটির ইঞ্জিন এখন বন্ধ এবং ইঞ্জিন লক করা আছে।"
                } else {
                    "গাড়িটির ইঞ্জিন এখন বন্ধ আছে।"
                }
                null -> if (engineLocked == true) {
                    "গাড়ির ইঞ্জিন লক করা আছে।"
                } else {
                    "গাড়ির ইঞ্জিনের অবস্থা স্বাভাবিক।"
                }
            }
            parts.add(onOffSentence)

            // 3. তারপর কতোটুকু গতিতে চলছে (৫০ কিমি/ঘণ্টার বেশি হলে সতর্ক ভয়েস)
            val speedSentence = when {
                isOverspeed ->
                    "সতর্কতা, গাড়িটি নির্ধারিত $effectiveLimit কিলোমিটারের বেশি, ঘণ্টায় $speedKmh কিলোমিটার গতিতে চলছে।"
                speedKmh > 0 ->
                    "গাড়িটি ঘণ্টায় $speedKmh কিলোমিটার গতিতে চলছে।"
                else ->
                    "গাড়িটির বর্তমান গতি ঘণ্টায় ০ কিলোমিটার।"
            }
            parts.add(speedSentence)

            // 4. পরে কোন জায়গায় অবস্থান করছে (পূর্ণ ঠিকানা)
            val placeSentence = formatNaturalBanglaPlace(
                address = address,
                latitude = latitude,
                longitude = longitude,
                prefix = locationPrefixBangla
            )
            if (placeSentence.isNotBlank()) {
                parts.add(placeSentence)
            }

            // 5. গাড়িটি চলমান না থেমে আছে এবং কোন দিকে যাচ্ছে
            val directionSentence = when {
                speedKmh > 0 || status == VehicleMotionStatus.Moving ->
                    "গাড়িটি চলমান রয়েছে এবং $directionBangla দিকে যাচ্ছে।"
                status == VehicleMotionStatus.Idle ->
                    "গাড়িটি স্টার্ট অবস্থায়, একই জায়গায় দাঁড়িয়ে রয়েছে।"
                else ->
                    "গাড়িটি বর্তমানে থেমে আছে, এবং একই জায়গায় স্থির রয়েছে।"
            }
            parts.add(directionSentence)

            if (isOverspeed) {
                parts.add("নিরাপদ থাকতে, অনুগ্রহ করে গতি কমান।")
            }
            extraDetailBangla?.trim()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }

            // 6. ইভেন্টের তারিখ ও সময়
            if (eventDateTimeBangla.isNotBlank()) {
                parts.add("${eventDateTimeBangla}।")
            }

            return parts.joinToString(" ").replace(Regex("""\s+"""), " ").trim()
        }

        internal fun buildMotionAndEngineClause(
            speedKmh: Int,
            directionBangla: String,
            ignitionOn: Boolean?,
            status: VehicleMotionStatus,
            engineLocked: Boolean?
        ): String {
            val effectiveEngineOn = when {
                ignitionOn == true -> true
                ignitionOn == false && speedKmh == 0 && status != VehicleMotionStatus.Moving -> false
                speedKmh > 0 || status == VehicleMotionStatus.Moving || status == VehicleMotionStatus.Idle -> true
                ignitionOn == false -> false
                else -> null
            }
            val enginePhrase = when (effectiveEngineOn) {
                true -> "ইঞ্জিন চালু আছে"
                false -> "ইঞ্জিন বন্ধ আছে"
                null -> "ইঞ্জিনের অবস্থা স্বাভাবিক"
            }
            val lockPhrase = if (engineLocked == true) " ইঞ্জিন লক করা আছে।" else ""
            val motionPhrase = if (speedKmh > 0) {
                "গাড়িটি এখন $directionBangla দিকে ঘণ্টায় $speedKmh কিলোমিটার গতিতে চলছে, এবং $enginePhrase।"
            } else {
                "গাড়িটি এখন দাঁড়িয়ে আছে, গতি ঘণ্টায় ০ কিলোমিটার, এবং $enginePhrase।"
            }
            return "$motionPhrase$lockPhrase"
        }

        internal fun cleanBanglaPlaceName(rawAddress: String): String {
            val trimmed = rawAddress.trim()
            if (!GpswoxApiClient.isValidAddressString(trimmed) || GpswoxApiClient.isCoordinateOnlyAddress(trimmed)) {
                return ""
            }
            // Strip Google Plus Codes like "PF9R+MPJ, " so TTS doesn't spell random characters
            var normalized = trimmed
                .replace(Regex("""^[A-Z0-9]{4,8}\+[A-Z0-9]{2,4}\s*,\s*""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\bRd\b""", RegexOption.IGNORE_CASE), "রোড")
                .replace(Regex("""\bSt\b""", RegexOption.IGNORE_CASE), "স্ট্রিট")
                .replace(Regex("""\bAve\b""", RegexOption.IGNORE_CASE), "এভিনিউ")
                .replace(Regex("""\bLn\b""", RegexOption.IGNORE_CASE), "লেন")
                .replace(Regex("""\bHwy\b""", RegexOption.IGNORE_CASE), "হাইওয়ে")
                .replace(Regex("""\bUpazila\b""", RegexOption.IGNORE_CASE), "উপজেলা")
                .replace(Regex("""\bThana\b""", RegexOption.IGNORE_CASE), "থানা")
                .replace(Regex("""\b(?:Zila|District)\b""", RegexOption.IGNORE_CASE), "জেলা")
                .replace(Regex("""\bDivision\b""", RegexOption.IGNORE_CASE), "বিভাগ")
                .replace(Regex("""\bBangladesh\b""", RegexOption.IGNORE_CASE), "বাংলাদেশ")
                .replace(Regex("""\bDhaka\b""", RegexOption.IGNORE_CASE), "ঢাকা")
                .replace(Regex("""\b(?:Chattogram|Chittagong)\b""", RegexOption.IGNORE_CASE), "চট্টগ্রাম")
                .replace(Regex("""\bBrahmanbaria\b""", RegexOption.IGNORE_CASE), "ব্রাহ্মণবাড়িয়া")
                .replace(Regex("""\bDemra\b""", RegexOption.IGNORE_CASE), "ডেমরা")
                .replace(Regex("""\bGazipur\b""", RegexOption.IGNORE_CASE), "গাজীপুর")
                .replace(Regex("""\bNarayanganj\b""", RegexOption.IGNORE_CASE), "নারায়ণগঞ্জ")
                .replace(Regex("""\bSylhet\b""", RegexOption.IGNORE_CASE), "সিলেট")
                .replace(Regex("""\bRajshahi\b""", RegexOption.IGNORE_CASE), "রাজশাহী")
                .replace(Regex("""\bKhulna\b""", RegexOption.IGNORE_CASE), "খুলনা")
                .replace(Regex("""\b(?:Cumilla|Comilla)\b""", RegexOption.IGNORE_CASE), "কুমিল্লা")
                .replace(Regex("""\b(?:Barishal|Barisal)\b""", RegexOption.IGNORE_CASE), "বরিশাল")
                .replace(Regex("""\bRangpur\b""", RegexOption.IGNORE_CASE), "রংপুর")
                .replace(Regex("""\bMymensingh\b""", RegexOption.IGNORE_CASE), "ময়মনসিংহ")
                .replace(Regex("""\bSavar\b""", RegexOption.IGNORE_CASE), "সাভার")
                .replace(Regex("""\bUttara\b""", RegexOption.IGNORE_CASE), "উত্তরা")
                .replace(Regex("""\bMirpur\b""", RegexOption.IGNORE_CASE), "মিরপুর")
                .replace(Regex("""\bGulshan\b""", RegexOption.IGNORE_CASE), "গুলশান")
                .replace(Regex("""\bBanani\b""", RegexOption.IGNORE_CASE), "বনানী")
                .replace(Regex("""\bMotijheel\b""", RegexOption.IGNORE_CASE), "মতিঝিল")
                .replace(Regex("""\bJatrabari\b""", RegexOption.IGNORE_CASE), "যাত্রাবাড়ী")
                .replace(Regex("""\bNabinagar\b""", RegexOption.IGNORE_CASE), "নবীনগর")
                .replace(Regex("""\s*,\s*"""), ", ")
                .trim(',', ' ')

            // Strip standalone 4-5 digit postal code segment when flanked by named segments
            val parts = normalized.split(", ")
                .map { it.trim() }
                .filter { it.isNotBlank() }
            val filtered = if (parts.size >= 3) {
                parts.filterIndexed { idx, seg ->
                    !(idx > 0 && seg.matches(Regex("""\d{4,5}""")))
                }
            } else {
                parts
            }
            return filtered.joinToString(", ")
        }

        internal fun formatNaturalBanglaPlace(
            address: String,
            latitude: Double? = null,
            longitude: Double? = null,
            prefix: String = "গাড়িটি এখন অবস্থান করছে"
        ): String {
            val cleanPlace = cleanBanglaPlaceName(address)
            if (cleanPlace.isNotBlank()) {
                return "$prefix, $cleanPlace এলাকায়।"
            }
            if (latitude != null && longitude != null &&
                latitude.isFinite() && longitude.isFinite() &&
                (latitude != 0.0 || longitude != 0.0)
            ) {
                val latStr = String.format(Locale.US, "%.4f", latitude)
                val lngStr = String.format(Locale.US, "%.4f", longitude)
                return "$prefix, জিপিএস কো-অর্ডিনেট $latStr ও $lngStr অবস্থানে।"
            }
            return ""
        }
    }
}
