package com.example.data

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

class FleetAlertRetryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val appCtx = applicationContext
        val coordinator = FleetMonitorCoordinator.getInstance(appCtx)
        val prefs = coordinator.startupCache.loadInitialPreferences()

        coordinator.voiceNotifier.setVoiceEnabled(prefs.voiceAlertsEnabled)
        coordinator.voiceNotifier.setVoiceVolume(prefs.voiceVolume)
        if (prefs.voiceAlertsEnabled) {
            coordinator.voiceNotifier.warmUpTts()
        }

        val pendingLeft = runCatching { coordinator.retryPendingNotifications() }.getOrDefault(0)

        val apiHash = prefs.userApiHash ?: coordinator.activeApiHash
        val gatewayUrl = if (!prefs.userApiHash.isNullOrBlank()) prefs.gatewayUrl else (coordinator.activeGatewayUrl ?: prefs.gatewayUrl)
        val alertsActive = prefs.pushAlertsEnabled || prefs.voiceAlertsEnabled
        val paused = coordinator.backgroundPausedByUser || coordinator.startupCache.isBackgroundMonitorPaused()

        if (!apiHash.isNullOrBlank() && alertsActive && !paused) {
            coordinator.setActiveSession(gatewayUrl, apiHash)
            coordinator.seedCachedVehiclesIfEmpty(gatewayUrl)
            if (!FleetMonitorService.isActivelyPolling(staleThresholdMillis = 18_000L)) {
                withTimeoutOrNull(18_000L) {
                    coordinator.pollOnce(
                        gatewayUrl = gatewayUrl,
                        apiHash = apiHash,
                        fetchEvents = true,
                        awaitTransitions = true
                    )
                }
                if (FleetMonitorService.canStartForegroundSafely(appCtx)) {
                    runCatching { FleetMonitorService.start(appCtx) }
                }
            }
        }

        if (prefs.voiceAlertsEnabled) {
            withTimeoutOrNull(14_000L) {
                coordinator.voiceNotifier.awaitSpeechCompletion(maxWaitMs = 13_000L)
            }
        }

        return if (pendingLeft > 0 && runAttemptCount < 3) {
            Log.i(TAG, "$pendingLeft pending alerts remain; scheduling WorkManager retry")
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        private const val TAG = "FleetAlertRetryWorker"
        private const val PERIODIC_WORK_NAME = "vipgps_periodic_alert_watchdog"
        private const val RETRY_WORK_NAME = "vipgps_immediate_alert_retry"

        fun schedulePeriodic(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val req = PeriodicWorkRequestBuilder<FleetAlertRetryWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
            }.onFailure { err ->
                Log.w(TAG, "Unable to schedule periodic alert worker", err)
            }
        }

        fun enqueueImmediate(context: Context) {
            runCatching {
                val req = OneTimeWorkRequestBuilder<FleetAlertRetryWorker>()
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(RETRY_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
            }.onFailure { err ->
                Log.w(TAG, "Unable to enqueue immediate alert retry worker", err)
            }
        }

        fun cancelAll(context: Context) {
            runCatching {
                val wm = WorkManager.getInstance(context.applicationContext)
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                wm.cancelUniqueWork(RETRY_WORK_NAME)
            }
        }
    }
}
