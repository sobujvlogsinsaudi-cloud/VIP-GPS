package com.example.data

import android.content.Context
import com.example.MoveOnApplication
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

class FirebaseTrackerRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth? = runCatching { Firebase.auth }.getOrNull()
) {
    constructor(context: Context) : this(
        MoveOnApplication.initFirebaseFastStack(context.applicationContext)
    )

    private val knownTrackerConfigExists = ConcurrentHashMap<String, Boolean>()
    private val knownVehicleConfigExists = ConcurrentHashMap<String, Boolean>()

    private val _syncStatus = MutableStateFlow(CloudSyncStatus())
    val syncStatus: StateFlow<CloudSyncStatus> = _syncStatus.asStateFlow()

    fun resetSyncStatus() {
        knownTrackerConfigExists.clear()
        knownVehicleConfigExists.clear()
        _syncStatus.value = CloudSyncStatus(health = CloudSyncHealth.Disconnected)
    }

    private fun requireSignedInUid(expectedUserId: String): String {
        val uid = auth?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user Firestore operation." }
        return uid
    }

    private suspend fun <T> withFirestoreRetry(
        maxAttempts: Int = 3,
        block: suspend () -> T
    ): T {
        var attempt = 0
        var backoffMs = 180L
        while (true) {
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                val transient = e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                    e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ||
                    e.code == FirebaseFirestoreException.Code.ABORTED
                attempt++
                if (!transient || attempt >= maxAttempts) throw e
                delay(backoffMs)
                backoffMs *= 2
            }
        }
    }

    private fun markSnapshotMetadata(
        fromCache: Boolean,
        hasPendingWrites: Boolean,
        bookmarksCount: Int? = null,
        vehicleConfigsCount: Int? = null,
        logsCount: Int? = null
    ) {
        val now = System.currentTimeMillis()
        _syncStatus.update { curr ->
            curr.copy(
                health = when {
                    hasPendingWrites -> CloudSyncHealth.Syncing
                    fromCache -> CloudSyncHealth.OfflineCached
                    else -> CloudSyncHealth.Synced
                },
                lastSyncedAtMillis = if (!fromCache && !hasPendingWrites) now else curr.lastSyncedAtMillis,
                pendingWrites = hasPendingWrites,
                isFromCache = fromCache,
                syncedBookmarksCount = bookmarksCount ?: curr.syncedBookmarksCount,
                syncedVehicleConfigsCount = vehicleConfigsCount ?: curr.syncedVehicleConfigsCount,
                syncedLogsCount = logsCount ?: curr.syncedLogsCount,
                lastError = null
            )
        }
    }

    suspend fun prewarmUserCache(userId: String) {
        val database = db ?: return
        if (auth?.currentUser?.uid != userId) return
        _syncStatus.update { it.copy(health = CloudSyncHealth.Syncing, lastError = null) }
        runCatching {
            coroutineScope {
                val userRef = database.collection("users").document(userId)

                // Instantaneous local persistent cache warm-up; live snapshot listeners sync server deltas automatically
                val cacheConfig = async {
                    runCatching {
                        val snap = userRef.get(Source.CACHE).await()
                        knownTrackerConfigExists[userId] = snap.exists()
                        snap.exists()
                    }.getOrDefault(false)
                }
                val cacheBookmarks = async {
                    runCatching {
                        userRef.collection("bookmarks").get(Source.CACHE).await().size()
                    }.getOrNull()
                }
                val cacheVehicleConfigs = async {
                    runCatching {
                        val snap = userRef.collection("vehicleConfigs").get(Source.CACHE).await()
                        snap.documents.forEach { doc ->
                            knownVehicleConfigExists["$userId:${doc.id}"] = true
                        }
                        snap.size()
                    }.getOrNull()
                }
                val cacheLogs = async {
                    runCatching {
                        userRef.collection("gpsLogs")
                            .orderBy("createdAt", Query.Direction.DESCENDING)
                            .limit(50)
                            .get(Source.CACHE)
                            .await()
                            .size()
                    }.getOrNull()
                }
                cacheConfig.await()
                val bmCount = cacheBookmarks.await()
                val vcCount = cacheVehicleConfigs.await()
                val logCount = cacheLogs.await()
                markSnapshotMetadata(
                    fromCache = true,
                    hasPendingWrites = false,
                    bookmarksCount = bmCount,
                    vehicleConfigsCount = vcCount,
                    logsCount = logCount
                )
            }
        }.onFailure { err ->
            AppTelemetryMonitor.recordNonFatalError("Firestore:prewarm", err)
            _syncStatus.update {
                it.copy(
                    health = CloudSyncHealth.Error,
                    lastError = err.localizedMessage ?: "Cache warm failed"
                )
            }
        }
    }

    fun observeTrackerConfig(userId: String): Flow<UserTrackerConfig?> {
        val database = db ?: return flowOf(null)
        val path = "users/$userId"
        return database.collection("users").document(userId)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                knownTrackerConfigExists[userId] = snapshot.exists()
                markSnapshotMetadata(
                    fromCache = snapshot.metadata.isFromCache,
                    hasPendingWrites = snapshot.metadata.hasPendingWrites()
                )
                if (snapshot.exists()) {
                    snapshot.toObject(
                        UserTrackerConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )?.let { cfg ->
                        if (PortalPreferencesRepository.isRemovedServerUrl(cfg.gatewayUrl)) {
                            cfg.copy(gatewayUrl = PRIMARY_PORTAL_URL)
                        } else {
                            cfg
                        }
                    }
                } else {
                    null
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth?.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.GET, path)
                }
                _syncStatus.update {
                    it.copy(
                        health = CloudSyncHealth.Error,
                        lastError = exceptionToLog?.localizedMessage ?: error.localizedMessage
                    )
                }
                throw error
            }
    }

    fun observeVehicleConfigs(userId: String): Flow<List<VehicleCloudConfig>> {
        val database = db ?: return flowOf(emptyList())
        val path = "users/$userId/vehicleConfigs"
        return database.collection("users").document(userId)
            .collection("vehicleConfigs")
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val list = snapshot.toObjects(
                    VehicleCloudConfig::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                snapshot.documents.forEach { doc ->
                    knownVehicleConfigExists["$userId:${doc.id}"] = true
                }
                markSnapshotMetadata(
                    fromCache = snapshot.metadata.isFromCache,
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    vehicleConfigsCount = list.size
                )
                list
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth?.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun saveTrackerConfig(
        userId: String,
        gatewayUrl: String,
        autoSyncGps: Boolean,
        prefs: PortalPreferences? = null
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val database = db ?: return Result.failure(IllegalStateException("Cloud sync unavailable"))
            val uid = requireSignedInUid(userId)
            val normalizedUrl = (PortalPreferencesRepository.normalizeUrl(gatewayUrl) ?: PRIMARY_PORTAL_URL)
                .let { if (PortalPreferencesRepository.isRemovedServerUrl(it)) PRIMARY_PORTAL_URL else it }
                .take(300)
            require(normalizedUrl.length >= 8) { "Gateway URL must be at least 8 characters" }

            _syncStatus.update { it.copy(health = CloudSyncHealth.Syncing, pendingWrites = true) }

            val docRef = database.collection("users").document(uid)
            val cachedKnown = knownTrackerConfigExists[uid] ?: runCatching {
                docRef.get(Source.CACHE).await().exists()
            }.getOrNull()
            val exists = cachedKnown ?: run {
                val snap = withFirestoreRetry { docRef.get(Source.DEFAULT).await() }
                snap.exists().also { knownTrackerConfigExists[uid] = it }
            }

            val mutableFields = mutableMapOf<String, Any>(
                "gatewayUrl" to normalizedUrl,
                "autoSyncGps" to autoSyncGps,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (prefs != null) {
                val safeTheme = if (prefs.themeMode in setOf("Dark", "Light")) prefs.themeMode else "Dark"
                val safeLang = if (prefs.appLanguage in setOf("English", "বাংলা")) prefs.appLanguage else "English"
                val safeUnit = if (prefs.distanceUnit in setOf("Metric", "Imperial")) prefs.distanceUnit else "Metric"
                val safeCurrency = if (prefs.billingCurrency in setOf("BDT", "USD", "INR", "SAR")) prefs.billingCurrency else "BDT"
                mutableFields["themeMode"] = safeTheme
                mutableFields["appLanguage"] = safeLang
                mutableFields["distanceUnit"] = safeUnit
                mutableFields["billingCurrency"] = safeCurrency
                mutableFields["pushAlertsEnabled"] = prefs.pushAlertsEnabled
                mutableFields["idleAlertsEnabled"] = prefs.idleAlertsEnabled
                mutableFields["overspeedWarningEnabled"] = prefs.overspeedWarningEnabled
                mutableFields["voiceAlertsEnabled"] = prefs.voiceAlertsEnabled
                mutableFields["voiceVolume"] = prefs.voiceVolume.toDouble().coerceIn(0.0, 1.0)
                mutableFields["voiceLanguage"] = if (prefs.voiceLanguage in setOf("Auto", "English", "বাংলা")) {
                    prefs.voiceLanguage
                } else {
                    "Auto"
                }
                prefs.fcmToken?.trim()?.takeIf { it.isNotEmpty() }?.take(512)?.let { token ->
                    mutableFields["fcmToken"] = token
                }
            }

            withFirestoreRetry {
                if (exists) {
                    try {
                        docRef.update(mutableFields).await()
                        knownTrackerConfigExists[uid] = true
                    } catch (e: FirebaseFirestoreException) {
                        if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                            val createFields = mutableFields.toMutableMap().apply {
                                put("userId", uid)
                                put("createdAt", FieldValue.serverTimestamp())
                            }
                            docRef.set(createFields).await()
                            knownTrackerConfigExists[uid] = true
                        } else {
                            throw e
                        }
                    }
                } else {
                    val createFields = mutableFields.toMutableMap().apply {
                        put("userId", uid)
                        put("createdAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(createFields).await()
                    knownTrackerConfigExists[uid] = true
                }
            }
            markSnapshotMetadata(fromCache = false, hasPendingWrites = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            _syncStatus.update {
                it.copy(
                    health = CloudSyncHealth.Error,
                    pendingWrites = false,
                    lastError = e.localizedMessage ?: "Failed to sync settings"
                )
            }
            Result.failure(e)
        }
    }

    suspend fun saveFcmToken(
        userId: String,
        token: String,
        gatewayUrl: String,
        autoSyncGps: Boolean
    ): Result<Unit> {
        val cleanToken = token.trim().take(512)
        if (cleanToken.isEmpty()) return Result.failure(IllegalArgumentException("Blank FCM token"))
        val docPath = "users/$userId"
        return try {
            val database = db ?: return Result.failure(IllegalStateException("Cloud sync unavailable"))
            val uid = requireSignedInUid(userId)
            val normalizedUrl = (PortalPreferencesRepository.normalizeUrl(gatewayUrl) ?: PRIMARY_PORTAL_URL)
                .take(300)
            val docRef = database.collection("users").document(uid)
            val cachedKnown = knownTrackerConfigExists[uid] ?: runCatching {
                docRef.get(Source.CACHE).await().exists()
            }.getOrNull()
            val exists = cachedKnown ?: run {
                docRef.get(Source.DEFAULT).await().exists().also { knownTrackerConfigExists[uid] = it }
            }
            withFirestoreRetry {
                if (exists) {
                    try {
                        docRef.update(
                            mapOf(
                                "fcmToken" to cleanToken,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } catch (e: FirebaseFirestoreException) {
                        if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                            docRef.set(
                                mapOf(
                                    "userId" to uid,
                                    "gatewayUrl" to normalizedUrl,
                                    "autoSyncGps" to autoSyncGps,
                                    "fcmToken" to cleanToken,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        } else throw e
                    }
                } else {
                    docRef.set(
                        mapOf(
                            "userId" to uid,
                            "gatewayUrl" to normalizedUrl,
                            "autoSyncGps" to autoSyncGps,
                            "fcmToken" to cleanToken,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                knownTrackerConfigExists[uid] = true
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveNotificationHistory(
        userId: String,
        item: NotificationHistoryItem
    ): Result<Unit> {
        val safeDocId = item.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
            .ifBlank { "hist_${item.timestampMillis}" }
        val docPath = "users/$userId/notificationHistory/$safeDocId"
        return try {
            val database = db ?: return Result.failure(IllegalStateException("Cloud sync unavailable"))
            val uid = requireSignedInUid(userId)
            val docRef = database.collection("users").document(uid)
                .collection("notificationHistory").document(safeDocId)
            val payload = mapOf(
                "userId" to uid,
                "vehicleId" to item.vehicleId.coerceAtLeast(0L),
                "vehicleName" to item.vehicleName.trim().ifEmpty { "Vehicle" }.take(120),
                "plateNumber" to item.plateNumber.trim().take(60),
                "eventType" to item.eventType.code.take(40),
                "title" to item.title.trim().ifEmpty { "VIP GPS Alert" }.take(200),
                "message" to item.message.trim().ifEmpty { "Alert recorded" }.take(500),
                "spokenText" to item.spokenText.trim().take(1000),
                "speedKmh" to item.speedKmh.coerceIn(0, 2000),
                "address" to item.address.trim().take(300),
                "directionLabel" to item.directionLabel.trim().take(60),
                "engineLabel" to item.engineLabel.trim().take(60),
                "motionLabel" to item.motionLabel.trim().take(60),
                "eventTimeMillis" to item.timestampMillis.coerceAtLeast(0L),
                "source" to item.source.trim().ifEmpty { "local_monitor" }.take(40),
                "pushDelivered" to item.pushDelivered,
                "voiceDelivered" to item.voiceDelivered,
                "retryCount" to item.retryCount.coerceIn(0, 100),
                "createdAt" to FieldValue.serverTimestamp()
            )
            withFirestoreRetry {
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveVehicleConfig(
        userId: String,
        deviceId: Long,
        rule: VehicleAlertRule?,
        override: VehicleCustomOverride?
    ): Result<Unit> {
        if (deviceId <= 0L) return Result.failure(IllegalArgumentException("Invalid vehicle ID"))
        val docId = deviceId.toString()
        val docPath = "users/$userId/vehicleConfigs/$docId"
        return try {
            val database = db ?: return Result.failure(IllegalStateException("Cloud sync unavailable"))
            val uid = requireSignedInUid(userId)
            val docRef = database.collection("users").document(uid)
                .collection("vehicleConfigs").document(docId)

            val effectiveRule = rule ?: VehicleAlertRule()
            val mutableFields = buildVehicleConfigMutableFields(effectiveRule, override)
            val cacheKey = "$uid:$docId"
            val cachedKnown = knownVehicleConfigExists[cacheKey] ?: runCatching {
                docRef.get(Source.CACHE).await().exists()
            }.getOrNull()
            val exists = cachedKnown ?: run {
                val snap = withFirestoreRetry { docRef.get(Source.DEFAULT).await() }
                snap.exists().also { knownVehicleConfigExists[cacheKey] = it }
            }

            withFirestoreRetry {
                if (exists) {
                    try {
                        docRef.update(mutableFields).await()
                    } catch (e: FirebaseFirestoreException) {
                        if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                            val createFields = mutableFields.toMutableMap().apply {
                                put("userId", uid)
                                put("deviceId", deviceId)
                                put("createdAt", FieldValue.serverTimestamp())
                            }
                            docRef.set(createFields).await()
                        } else {
                            throw e
                        }
                    }
                } else {
                    val createFields = mutableFields.toMutableMap().apply {
                        put("userId", uid)
                        put("deviceId", deviceId)
                        put("createdAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(createFields).await()
                }
                knownVehicleConfigExists[cacheKey] = true
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun buildVehicleConfigMutableFields(
        rule: VehicleAlertRule,
        override: VehicleCustomOverride?
    ): MutableMap<String, Any> {
        val map = mutableMapOf<String, Any>(
            "notificationsEnabled" to rule.notificationsEnabled,
            "speedLimitKmh" to rule.speedLimitKmh.coerceIn(0, 300),
            "engineOnOffAlert" to rule.engineOnOffAlert,
            "parkingModeEnabled" to rule.parkingModeEnabled,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        override?.customName?.trim()?.takeIf { it.isNotEmpty() }?.take(80)?.let {
            map["customName"] = it
        }
        override?.iconTypeKey?.trim()?.takeIf { it.isNotEmpty() }?.take(40)?.let {
            map["iconTypeKey"] = it
        }
        override?.customOdometerKm?.takeIf { it.isFinite() && it >= 0.0 && it <= 10_000_000.0 }?.let {
            map["customOdometerKm"] = it
        }
        return map
    }

    suspend fun syncFullBackup(
        userId: String,
        prefs: PortalPreferences,
        autoSyncGps: Boolean
    ): Result<Unit> {
        val database = db ?: return Result.failure(IllegalStateException("Cloud sync unavailable"))
        return try {
            val uid = requireSignedInUid(userId)
            _syncStatus.update { it.copy(health = CloudSyncHealth.Syncing, pendingWrites = true, lastError = null) }

            saveTrackerConfig(
                userId = uid,
                gatewayUrl = prefs.gatewayUrl,
                autoSyncGps = autoSyncGps,
                prefs = prefs
            ).getOrThrow()

            val userRef = database.collection("users").document(uid)

            // Sync custom bookmarks using deterministic doc IDs so duplicates are impossible
            val existingBookmarkIds = runCatching {
                userRef.collection("bookmarks").get(Source.DEFAULT).await().documents.map { it.id }.toSet()
            }.getOrDefault(emptySet())

            val customBookmarks = prefs.bookmarks.filterNot { it.isPrimary }
            val bookmarkOps = customBookmarks.mapNotNull { bm ->
                val norm = PortalPreferencesRepository.normalizeUrl(bm.url)?.take(300) ?: return@mapNotNull null
                val docId = PortalPreferencesRepository.stableBookmarkId(norm)
                val cleanName = bm.name.trim().ifEmpty {
                    android.net.Uri.parse(norm).host ?: "Custom Portal"
                }.take(80)
                docId to Pair(norm, cleanName)
            }

            // Sync per-vehicle rules & overrides cleanly
            val allDeviceIds = (prefs.vehicleAlertRules.keys + prefs.vehicleOverrides.keys)
                .filter { it > 0L }
                .distinct()
            val existingVehicleIds = runCatching {
                userRef.collection("vehicleConfigs").get(Source.DEFAULT).await().documents.map { it.id }.toSet()
            }.getOrDefault(emptySet())

            var batch = database.batch()
            var opsInBatch = 0

            suspend fun flushIfFull() {
                if (opsInBatch >= 380) {
                    val toCommit = batch
                    withFirestoreRetry { toCommit.commit().await() }
                    batch = database.batch()
                    opsInBatch = 0
                }
            }

            for ((docId, urlAndName) in bookmarkOps) {
                val (normUrl, cleanName) = urlAndName
                val ref = userRef.collection("bookmarks").document(docId)
                if (existingBookmarkIds.contains(docId)) {
                    batch.update(
                        ref,
                        mapOf(
                            "name" to cleanName,
                            "url" to normUrl,
                            "primary" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        ref,
                        mapOf(
                            "userId" to uid,
                            "name" to cleanName,
                            "url" to normUrl,
                            "primary" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                opsInBatch++
                flushIfFull()
            }

            for (deviceId in allDeviceIds.take(350)) {
                val docId = deviceId.toString()
                val ref = userRef.collection("vehicleConfigs").document(docId)
                val rule = prefs.vehicleAlertRules[deviceId] ?: VehicleAlertRule()
                val ov = prefs.vehicleOverrides[deviceId]
                val mutableFields = buildVehicleConfigMutableFields(rule, ov)
                if (existingVehicleIds.contains(docId)) {
                    batch.update(ref, mutableFields)
                } else {
                    val createFields = mutableFields.toMutableMap().apply {
                        put("userId", uid)
                        put("deviceId", deviceId)
                        put("createdAt", FieldValue.serverTimestamp())
                    }
                    batch.set(ref, createFields)
                }
                knownVehicleConfigExists["$uid:$docId"] = true
                opsInBatch++
                flushIfFull()
            }

            if (opsInBatch > 0) {
                val finalBatch = batch
                withFirestoreRetry { finalBatch.commit().await() }
            }

            markSnapshotMetadata(
                fromCache = false,
                hasPendingWrites = false,
                bookmarksCount = bookmarkOps.size,
                vehicleConfigsCount = allDeviceIds.size
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$userId")
            _syncStatus.update {
                it.copy(
                    health = CloudSyncHealth.Error,
                    pendingWrites = false,
                    lastError = e.localizedMessage ?: "Cloud backup failed"
                )
            }
            Result.failure(e)
        }
    }

    fun observeBookmarks(userId: String): Flow<List<SavedPortal>> {
        val database = db ?: return flowOf(emptyList())
        val path = "users/$userId/bookmarks"
        return database.collection("users").document(userId)
            .collection("bookmarks")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val list = snapshot.toObjects(
                    SavedPortal::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                markSnapshotMetadata(
                    fromCache = snapshot.metadata.isFromCache,
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    bookmarksCount = list.size
                )
                list
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth?.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun addBookmark(userId: String, name: String, rawUrl: String): Result<Unit> {
        var docPath = "users/$userId/bookmarks"
        return try {
            val database = db ?: return Result.failure(IllegalStateException("Cloud sync unavailable"))
            val uid = requireSignedInUid(userId)
            val normalizedUrl = PortalPreferencesRepository.normalizeUrl(rawUrl)
                ?: throw IllegalArgumentException("Enter a valid http:// or https:// URL")
            require(normalizedUrl.length in 8..300) { "URL length must be 8..300 characters" }

            val cleanName = name.trim()
                .ifEmpty { android.net.Uri.parse(normalizedUrl).host ?: "Custom Portal" }
                .take(80)
            require(cleanName.isNotBlank()) { "Bookmark name cannot be blank" }

            val deterministicId = PortalPreferencesRepository.stableBookmarkId(normalizedUrl)
            val docRef = database.collection("users").document(uid)
                .collection("bookmarks").document(deterministicId)
            docPath = docRef.path

            val existingSnap = runCatching { docRef.get(Source.DEFAULT).await() }.getOrNull()
            withFirestoreRetry {
                if (existingSnap != null && existingSnap.exists()) {
                    docRef.update(
                        mapOf(
                            "name" to cleanName,
                            "url" to normalizedUrl,
                            "primary" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    docRef.set(
                        mapOf(
                            "userId" to uid,
                            "name" to cleanName,
                            "url" to normalizedUrl,
                            "primary" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeBookmark(
        userId: String,
        bookmarkId: String,
        bookmarkUrl: String? = null
    ): Result<Unit> {
        val docPath = "users/$userId/bookmarks/$bookmarkId"
        return try {
            val database = db ?: return Result.failure(IllegalStateException("Cloud sync unavailable"))
            val uid = requireSignedInUid(userId)
            require(bookmarkId.isNotBlank()) { "Bookmark ID must not be blank" }
            val bookmarksCol = database.collection("users").document(uid).collection("bookmarks")
            withFirestoreRetry {
                bookmarksCol.document(bookmarkId).delete().await()
                val normalizedUrl = bookmarkUrl?.let { PortalPreferencesRepository.normalizeUrl(it) }
                if (normalizedUrl != null) {
                    val stableId = PortalPreferencesRepository.stableBookmarkId(normalizedUrl)
                    if (stableId != bookmarkId) {
                        bookmarksCol.document(stableId).delete().await()
                    }
                    val matchingDocs = bookmarksCol.whereEqualTo("url", normalizedUrl).get().await()
                    matchingDocs.documents.forEach { doc ->
                        doc.reference.delete().await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeGpsLogs(userId: String): Flow<List<GpsTrackLog>> {
        val database = db ?: return flowOf(emptyList())
        val path = "users/$userId/gpsLogs"
        return database.collection("users").document(userId)
            .collection("gpsLogs")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val list = snapshot.toObjects(
                    GpsTrackLog::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                markSnapshotMetadata(
                    fromCache = snapshot.metadata.isFromCache,
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    logsCount = list.size
                )
                list
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth?.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun addGpsLog(
        userId: String,
        label: String,
        telemetry: DeviceTelemetryState.Active
    ): Result<Unit> {
        var docPath = "users/$userId/gpsLogs"
        return try {
            val database = db ?: return Result.failure(IllegalStateException("Cloud sync unavailable"))
            val uid = requireSignedInUid(userId)
            val cleanLabel = label.trim().ifEmpty { "Device Checkpoint" }.take(80)
            val lat = telemetry.latitude.coerceIn(-90.0, 90.0)
            val lng = telemetry.longitude.coerceIn(-180.0, 180.0)
            val speedKmh = (((telemetry.speedMps ?: 0f) * 3.6).coerceIn(0.0, 2000.0) * 10.0)
                .roundToInt() / 10.0
            val bearing = ((telemetry.bearingDegrees ?: 0f).toDouble()).coerceIn(0.0, 360.0)
            val accuracy = ((telemetry.accuracyMeters ?: 0f).toDouble()).coerceIn(0.0, 50000.0)
            val provider = telemetry.provider.trim().ifEmpty { "fused" }.take(40)

            val docRef = database.collection("users").document(uid).collection("gpsLogs").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "label" to cleanLabel,
                "latitude" to lat,
                "longitude" to lng,
                "speedKmh" to speedKmh,
                "bearingDegrees" to bearing,
                "accuracyMeters" to accuracy,
                "provider" to provider,
                "createdAt" to FieldValue.serverTimestamp()
            )
            withFirestoreRetry {
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteGpsLog(userId: String, logId: String): Result<Unit> {
        val docPath = "users/$userId/gpsLogs/$logId"
        return try {
            val database = db ?: return Result.failure(IllegalStateException("Cloud sync unavailable"))
            val uid = requireSignedInUid(userId)
            require(logId.isNotBlank()) { "GPS log ID must not be blank" }
            withFirestoreRetry {
                database.collection("users").document(uid)
                    .collection("gpsLogs").document(logId)
                    .delete()
                    .await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeGlobalNotice(): Flow<GlobalNoticeConfig?> {
        val database = db ?: return flowOf(null)
        val docPath = "$APP_CONFIG_COLLECTION/$GLOBAL_NOTICE_DOC_ID"
        return database.collection(APP_CONFIG_COLLECTION)
            .document(GLOBAL_NOTICE_DOC_ID)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        GlobalNoticeConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else {
                    null
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null) {
                    handleFirestoreError(exceptionToLog, OperationType.GET, docPath)
                }
                emit(null)
            }
    }

    suspend fun saveGlobalNotice(
        headlineText: String,
        enabled: Boolean
    ): Result<Unit> {
        val docPath = "$APP_CONFIG_COLLECTION/$GLOBAL_NOTICE_DOC_ID"
        return try {
            val database = db ?: return Result.failure(IllegalStateException("Cloud sync unavailable"))
            val uid = auth?.currentUser?.uid
                ?: throw IllegalStateException("Google Sign-In required to publish headline to all users.")
            val cleanText = headlineText.trim().take(300)
            val effectiveActive = enabled && cleanText.isNotEmpty()
            if (effectiveActive) {
                require(cleanText.isNotEmpty()) { "Headline text cannot be blank when active." }
            }
            val docRef = database.collection(APP_CONFIG_COLLECTION).document(GLOBAL_NOTICE_DOC_ID)
            withFirestoreRetry {
                try {
                    docRef.update(
                        mapOf(
                            "headlineText" to cleanText,
                            "headlineActive" to effectiveActive,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                        docRef.set(
                            mapOf(
                                "ownerUid" to uid,
                                "headlineText" to cleanText,
                                "headlineActive" to effectiveActive,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        throw e
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveGlobalSliderImages(slides: List<String>): Result<Unit> {
        val docPath = "$APP_CONFIG_COLLECTION/$GLOBAL_NOTICE_DOC_ID"
        return try {
            val database = db ?: return Result.failure(IllegalStateException("Cloud sync unavailable"))
            val uid = auth?.currentUser?.uid
                ?: throw IllegalStateException("Google Sign-In required to publish slider images to all users.")
            val normalized = normalizeCustomSliderSlots(slides)
            require(normalized.all { isValidSliderImageSource(it) }) {
                "Each banner must be empty, HTTPS URL, or compressed image."
            }
            val updateFields = mapOf(
                "slide1Image" to normalized[0],
                "slide2Image" to normalized[1],
                "slide3Image" to normalized[2],
                "slide4Image" to normalized[3],
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val docRef = database.collection(APP_CONFIG_COLLECTION).document(GLOBAL_NOTICE_DOC_ID)
            withFirestoreRetry {
                try {
                    docRef.update(updateFields).await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                        docRef.set(
                            updateFields + mapOf(
                                "ownerUid" to uid,
                                "headlineText" to "",
                                "headlineActive" to false,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        throw e
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private companion object {
        const val APP_CONFIG_COLLECTION = "appConfig"
        const val GLOBAL_NOTICE_DOC_ID = "globalNotice"
    }
}
