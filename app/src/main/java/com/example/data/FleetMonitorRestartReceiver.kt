package com.example.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class FleetMonitorRestartReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        runCatching {
            val action = intent?.action ?: return
            val relevant = action == Intent.ACTION_BOOT_COMPLETED ||
                action == "android.intent.action.QUICKBOOT_POWERON" ||
                action == "com.htc.intent.action.QUICKBOOT_POWERON" ||
                action == Intent.ACTION_MY_PACKAGE_REPLACED ||
                action == FleetMonitorService.ACTION_RESTART_MONITOR ||
                action == FleetMonitorService.ACTION_WATCHDOG_TICK
            if (!relevant) return

            val appCtx = context.applicationContext ?: return
            val pendingResult = runCatching { goAsync() }.getOrNull()
            CoroutineScope(
                SupervisorJob() + Dispatchers.IO + AppTelemetryMonitor.coroutineExceptionHandler("RestartReceiver:$action")
            ).launch {
                try {
                    runCatching {
                        val startupCache = FleetStartupCache(appCtx)
                        val prefs = startupCache.loadInitialPreferences()
                        val apiHash = prefs.userApiHash
                        val hasSession = !apiHash.isNullOrBlank()
                        val alertsActive = prefs.pushAlertsEnabled || prefs.voiceAlertsEnabled
                        val userPaused = startupCache.isBackgroundMonitorPaused()

                        if (!hasSession || !alertsActive || userPaused) {
                            if (!hasSession || !alertsActive) {
                                runCatching { FleetMonitorService.cancelWatchdog(appCtx) }
                                runCatching { FleetAlertJobService.cancel(appCtx) }
                            }
                            return@runCatching
                        }

                        // Let MIUI/ColorOS package-install security scanners finish cleanly before heavy work
                        if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                            runCatching { AppTelemetryMonitor.clearCrashLogs(appCtx) }
                            delay(2_500L)
                        }

                        val coordinator = FleetMonitorCoordinator.getInstance(appCtx)
                        coordinator.voiceNotifier.setVoiceEnabled(prefs.voiceAlertsEnabled)
                        coordinator.voiceNotifier.setVoiceVolume(prefs.voiceVolume)
                        if (prefs.voiceAlertsEnabled && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
                            runCatching { coordinator.voiceNotifier.warmUpTts() }
                        }
                        coordinator.setActiveSession(prefs.gatewayUrl, apiHash)
                        coordinator.seedCachedVehiclesIfEmpty(prefs.gatewayUrl)
                        runCatching { FleetAlertJobService.schedule(appCtx) }
                        runCatching { FleetAlertRetryWorker.schedulePeriodic(appCtx) }
                        runCatching { FleetMonitorService.scheduleDozeWatchdog(appCtx, delayMillis = 35_000L) }

                        if (action != Intent.ACTION_MY_PACKAGE_REPLACED &&
                            !FleetMonitorService.isActivelyPolling(staleThresholdMillis = 12_000L)
                        ) {
                            val fgsStarted = if (FleetMonitorService.canStartForegroundSafely(appCtx)) {
                                Log.i(TAG, "Restarting FleetMonitorService from $action")
                                runCatching { FleetMonitorService.start(appCtx) }.getOrDefault(false)
                            } else {
                                false
                            }
                            if (!fgsStarted || !FleetMonitorService.isServiceRunning) {
                                withTimeoutOrNull(7_500L) {
                                    withTimeoutOrNull(4_500L) {
                                        coordinator.retryPendingNotifications()
                                        coordinator.pollOnce(
                                            gatewayUrl = prefs.gatewayUrl,
                                            apiHash = apiHash,
                                            fetchEvents = true,
                                            awaitTransitions = true
                                        )
                                    }
                                    if (prefs.voiceAlertsEnabled) {
                                        coordinator.voiceNotifier.awaitSpeechCompletion(maxWaitMs = 2_000L)
                                    }
                                }
                                if (!FleetMonitorService.isServiceRunning) {
                                    runCatching {
                                        FleetMonitorService.scheduleDozeWatchdog(appCtx, delayMillis = 20_000L)
                                    }
                                }
                            }
                        }
                    }.onFailure { err ->
                        Log.w(TAG, "Non-fatal receiver error on $action", err)
                        runCatching { AppTelemetryMonitor.recordNonFatalError("RestartReceiver:$action", err) }
                    }
                } finally {
                    runCatching { pendingResult?.finish() }
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Non-fatal broadcast dispatch error", err)
        }
    }

    companion object {
        private const val TAG = "FleetRestartReceiver"
    }
}
