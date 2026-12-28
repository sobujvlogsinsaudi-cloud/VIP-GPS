package com.example.data

import android.annotation.SuppressLint
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@SuppressLint("SpecifyJobSchedulerIdRange")
class FleetAlertJobService : JobService() {

    private val jobScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + AppTelemetryMonitor.coroutineExceptionHandler("FleetAlertJobService")
    )
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val appCtx = applicationContext
        val startupCache = FleetStartupCache(appCtx)
        val prefs = startupCache.loadInitialPreferences()
        val apiHash = prefs.userApiHash
        val hasSession = !apiHash.isNullOrBlank()
        val alertsActive = prefs.pushAlertsEnabled || prefs.voiceAlertsEnabled
        val userPaused = startupCache.isBackgroundMonitorPaused()

        if (!hasSession || !alertsActive || userPaused) {
            if (!hasSession || !alertsActive) {
                cancel(appCtx)
            }
            return false
        }

        val coordinator = FleetMonitorCoordinator.getInstance(appCtx)
        coordinator.voiceNotifier.setVoiceEnabled(prefs.voiceAlertsEnabled)
        coordinator.voiceNotifier.setVoiceVolume(prefs.voiceVolume)
        if (prefs.voiceAlertsEnabled) {
            coordinator.voiceNotifier.warmUpTts()
        }
        coordinator.setActiveSession(prefs.gatewayUrl, apiHash)
        coordinator.seedCachedVehiclesIfEmpty(prefs.gatewayUrl)

        activeJob?.cancel()
        activeJob = jobScope.launch {
            val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val wl = runCatching {
                pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vipgps:alert_job_service")?.apply {
                    setReferenceCounted(false)
                    acquire(28_000L)
                }
            }.getOrNull()
            try {
                withTimeoutOrNull(24_000L) {
                    coordinator.retryPendingNotifications()
                    coordinator.pollOnce(
                        gatewayUrl = prefs.gatewayUrl,
                        apiHash = apiHash,
                        fetchEvents = true,
                        awaitTransitions = true
                    )
                    if (prefs.voiceAlertsEnabled) {
                        coordinator.voiceNotifier.awaitSpeechCompletion(maxWaitMs = 14_000L)
                    }
                }
                FleetMonitorService.scheduleWatchdog(appCtx)
                FleetMonitorService.scheduleDozeWatchdog(appCtx, delayMillis = 45_000L)
                FleetAlertRetryWorker.schedulePeriodic(appCtx)
                if (FleetMonitorService.canStartForegroundSafely(appCtx) &&
                    !FleetMonitorService.isActivelyPolling(staleThresholdMillis = 15_000L)
                ) {
                    runCatching { FleetMonitorService.start(appCtx) }
                }
            } catch (err: Throwable) {
                Log.w(TAG, "Background alert job failed", err)
            } finally {
                runCatching {
                    if (wl?.isHeld == true) wl.release()
                }
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        activeJob = null
        return true
    }

    override fun onDestroy() {
        activeJob?.cancel()
        jobScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FleetAlertJobService"
        private const val JOB_ID = 7001
        private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1000L

        fun schedule(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                val alreadyScheduled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    scheduler.getPendingJob(JOB_ID) != null
                } else {
                    scheduler.allPendingJobs.any { it.id == JOB_ID }
                }
                if (alreadyScheduled) return

                val component = ComponentName(appCtx, FleetAlertJobService::class.java)
                val builder = JobInfo.Builder(JOB_ID, component)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    builder.setPeriodic(PERIODIC_INTERVAL_MS, 5L * 60L * 1000L)
                } else {
                    builder.setPeriodic(PERIODIC_INTERVAL_MS)
                }
                scheduler.schedule(builder.build())
            }.onFailure { err ->
                Log.w(TAG, "Unable to schedule periodic alert JobService", err)
            }
        }

        fun cancel(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                scheduler.cancel(JOB_ID)
            }
        }
    }
}
