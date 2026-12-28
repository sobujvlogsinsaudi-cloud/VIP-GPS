package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.PowerManager
import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class MoveOnFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i(TAG, "Refreshed FCM registration token")
        val appCtx = applicationContext
        runCatching {
            val coordinator = FleetMonitorCoordinator.getInstance(appCtx)
            runBlocking {
                withTimeoutOrNull(8_000L) {
                    coordinator.syncFcmToken(token)
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Non-fatal error syncing refreshed FCM token", err)
        }
    }

    @SuppressLint("WakelockTimeout")
    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val appCtx = applicationContext
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = runCatching {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vipgps:fcm_alert")?.apply {
                setReferenceCounted(false)
                acquire(25_000L)
            }
        }.getOrNull()

        try {
            val data = message.data
            val notif = message.notification
            val payload = RemoteFcmAlertPayload(
                eventId = data["event_id"] ?: data["id"] ?: message.messageId.orEmpty(),
                eventType = data["event_type"] ?: data["type"] ?: data["alert_type"].orEmpty(),
                vehicleId = data["vehicle_id"]?.toLongOrNull() ?: data["device_id"]?.toLongOrNull() ?: 0L,
                vehicleName = (data["vehicle_name"] ?: data["device_name"] ?: data["object"] ?: notif?.title).orEmpty(),
                plateNumber = (data["plate"] ?: data["plate_number"]).orEmpty(),
                speedKmh = data["speed"]?.toDoubleOrNull()?.toInt() ?: data["speed_kmh"]?.toIntOrNull(),
                courseDegrees = data["course"]?.toFloatOrNull() ?: data["heading"]?.toFloatOrNull(),
                ignitionOn = parseOptionalBoolean(data["ignition"] ?: data["engine"]),
                moving = parseOptionalBoolean(data["moving"]),
                address = (data["address"] ?: data["location"]).orEmpty(),
                latitude = data["lat"]?.toDoubleOrNull() ?: data["latitude"]?.toDoubleOrNull(),
                longitude = data["lng"]?.toDoubleOrNull() ?: data["lon"]?.toDoubleOrNull() ?: data["longitude"]?.toDoubleOrNull(),
                title = (data["title"] ?: notif?.title).orEmpty(),
                body = (data["body"] ?: data["message"] ?: notif?.body).orEmpty(),
                timestampMillis = data["timestamp"]?.toLongOrNull()?.takeIf { it > 0L }
                    ?: message.sentTime.takeIf { it > 0L }
                    ?: System.currentTimeMillis()
            )
            val coordinator = FleetMonitorCoordinator.getInstance(appCtx)
            runBlocking {
                withTimeoutOrNull(18_000L) {
                    coordinator.handleRemoteFcmMessage(payload)
                    val prefs = coordinator.currentPreferences()
                    if (prefs.voiceAlertsEnabled) {
                        coordinator.voiceNotifier.awaitSpeechCompletion(maxWaitMs = 12_000L)
                    }
                }
            }
            val cachedPrefs = coordinator.startupCache.loadInitialPreferences()
            if (FleetMonitorService.shouldKeepRunning(
                    hasSession = !cachedPrefs.userApiHash.isNullOrBlank() || !coordinator.activeApiHash.isNullOrBlank(),
                    pushEnabled = cachedPrefs.pushAlertsEnabled,
                    voiceEnabled = cachedPrefs.voiceAlertsEnabled,
                    pausedByUser = coordinator.backgroundPausedByUser
                ) && !FleetMonitorService.isActivelyPolling(15_000L)
            ) {
                FleetAlertJobService.schedule(appCtx)
                FleetAlertRetryWorker.schedulePeriodic(appCtx)
                if (FleetMonitorService.canStartForegroundSafely(appCtx)) {
                    runCatching { FleetMonitorService.start(appCtx) }
                }
            }
        } catch (err: Throwable) {
            Log.w(TAG, "Error handling FCM payload", err)
        } finally {
            runCatching {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
            }
        }
    }

    companion object {
        private const val TAG = "MoveOnFcmService"

        internal fun parseOptionalBoolean(raw: String?): Boolean? {
            val clean = raw?.trim()?.lowercase() ?: return null
            return when (clean) {
                "true", "1", "yes", "on", "started", "active" -> true
                "false", "0", "no", "off", "stopped", "inactive" -> false
                else -> null
            }
        }
    }
}

data class RemoteFcmAlertPayload(
    val eventId: String,
    val eventType: String,
    val vehicleId: Long,
    val vehicleName: String,
    val plateNumber: String,
    val speedKmh: Int?,
    val courseDegrees: Float?,
    val ignitionOn: Boolean?,
    val moving: Boolean?,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
    val title: String,
    val body: String,
    val timestampMillis: Long
)
