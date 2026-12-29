package com.example.data

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MoveOnApplication
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FleetMonitorService : Service() {

    private val serviceScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + AppTelemetryMonitor.coroutineExceptionHandler("FleetMonitorService")
    )
    private var monitorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = runCatching {
        val coordinator = FleetMonitorCoordinator.getInstance(applicationContext)
        if (intent == null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !MoveOnApplication.isAppInForeground()
        ) {
            isServiceRunning = false
            val cachedPrefs = coordinator.startupCache.loadInitialPreferences()
            if (!cachedPrefs.userApiHash.isNullOrBlank() &&
                (cachedPrefs.pushAlertsEnabled || cachedPrefs.voiceAlertsEnabled) &&
                !coordinator.backgroundPausedByUser
            ) {
                scheduleWatchdog(applicationContext)
                scheduleDozeWatchdog(applicationContext, delayMillis = 60_000L)
                FleetAlertJobService.schedule(applicationContext)
                FleetAlertRetryWorker.schedulePeriodic(applicationContext)
            }
            stopForegroundCompat()
            stopSelf()
            return@runCatching START_NOT_STICKY
        }

        val startedAsFgs = intent?.getBooleanExtra(EXTRA_STARTED_AS_FGS, false) == true

        if (intent?.action == ACTION_STOP_MONITORING) {
            isServiceRunning = false
            coordinator.setBackgroundPaused(true)
            coordinator.voiceNotifier.stopSpeakingNow()
            cancelWatchdog(applicationContext)
            releaseWakeLock()
            if (startedAsFgs) {
                ensureMinimalForegroundBeforeStop(coordinator)
            }
            stopForegroundCompat()
            stopSelf()
            return@runCatching START_NOT_STICKY
        }

        val livePrefs = coordinator.latestPreferencesSnapshot()
        val cachedPrefs = coordinator.startupCache.loadInitialPreferences()
        val hasSession = !livePrefs.userApiHash.isNullOrBlank() ||
            !coordinator.activeApiHash.isNullOrBlank() ||
            !cachedPrefs.userApiHash.isNullOrBlank()
        val alertsWanted = if (livePrefs.userApiHash != null) {
            livePrefs.pushAlertsEnabled || livePrefs.voiceAlertsEnabled
        } else {
            cachedPrefs.pushAlertsEnabled || cachedPrefs.voiceAlertsEnabled
        }
        if (!hasSession || !alertsWanted || coordinator.backgroundPausedByUser) {
            isServiceRunning = false
            if (startedAsFgs) {
                ensureMinimalForegroundBeforeStop(coordinator)
            }
            stopForegroundCompat()
            stopSelf()
            return@runCatching START_NOT_STICKY
        }

        val voiceEnabled = livePrefs.voiceAlertsEnabled || cachedPrefs.voiceAlertsEnabled
        val voiceVolume = if (livePrefs.userApiHash != null) livePrefs.voiceVolume else cachedPrefs.voiceVolume
        val isBangla = (if (livePrefs.userApiHash != null) livePrefs.appLanguage else cachedPrefs.appLanguage).contains("বাংলা")
        coordinator.voiceNotifier.setVoiceEnabled(voiceEnabled)
        coordinator.voiceNotifier.setVoiceVolume(voiceVolume)
        if (voiceEnabled) {
            runCatching { coordinator.voiceNotifier.warmUpTts() }
        }

        val enteredForeground = startForegroundCompat(
            coordinator = coordinator,
            isBangla = isBangla,
            startedAsFgs = startedAsFgs
        )
        if (startedAsFgs && !enteredForeground) {
            // Cannot safely remain alive if OS refused foreground commitment
            stopForegroundCompat()
            stopSelf()
            return@runCatching START_NOT_STICKY
        }

        scheduleWatchdog(applicationContext)
        scheduleDozeWatchdog(applicationContext)
        FleetAlertJobService.schedule(applicationContext)
        FleetAlertRetryWorker.schedulePeriodic(applicationContext)
        ensurePollingLoop(coordinator, enteredForeground)
        // Only stick when promoted to true foreground service; unpromoted foreground-launched services use START_NOT_STICKY
        if (enteredForeground) START_STICKY else START_NOT_STICKY
    }.getOrElse { err ->
        Log.w(TAG, "Non-fatal service command error", err)
        runCatching { AppTelemetryMonitor.recordNonFatalError("FleetMonitorServiceCmd", err) }
        runCatching { stopForegroundCompat() }
        runCatching { stopSelf() }
        START_NOT_STICKY
    }

    private fun buildMonitorNotificationCompat(
        coordinator: FleetMonitorCoordinator,
        isBangla: Boolean
    ): Notification {
        val notifTitle = if (isBangla) {
            "ভিআইপি জিপিএস ২৪/৭ লাইভ অ্যালার্ট"
        } else {
            "VIP GPS 24/7 Live Alerts"
        }
        val notifBody = if (isBangla) {
            "অ্যাপের বাইরেও মেয়েদের মিষ্টি কণ্ঠে ভয়েস ও পুশ নোটিফিকেশন সচল রয়েছে"
        } else {
            "Sweet female voice & push alerts stay active outside the app"
        }
        return runCatching {
            coordinator.voiceNotifier.buildBackgroundMonitorNotification(
                title = notifTitle,
                body = notifBody,
                preferBanglaChannel = isBangla
            )
        }.getOrElse {
            coordinator.voiceNotifier.ensureNotificationChannels(preferBangla = isBangla)
            NotificationCompat.Builder(this, FleetVoiceNotifier.BG_MONITOR_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_vip_gps)
                .setContentTitle(notifTitle)
                .setContentText(notifBody)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
        }
    }

    private fun ensureMinimalForegroundBeforeStop(coordinator: FleetMonitorCoordinator) {
        runCatching {
            val notification = buildMonitorNotificationCompat(coordinator, isBangla = false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    MONITOR_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(MONITOR_NOTIFICATION_ID, notification)
            }
        }
    }

    private fun startForegroundCompat(
        coordinator: FleetMonitorCoordinator,
        isBangla: Boolean,
        startedAsFgs: Boolean
    ): Boolean {
        val now = System.currentTimeMillis()
        val fgsCooldownUntil = coordinator.startupCache.getFgsCooldownUntilMillis()
        if (!startedAsFgs && fgsCooldownUntil > now) {
            // Stay running cleanly as a regular foreground-launched service without provoking dataSync quota crash
            isServiceRunning = true
            lastLoopHeartbeatMillis = now
            return false
        }
        val notification = buildMonitorNotificationCompat(coordinator, isBangla)
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    MONITOR_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(MONITOR_NOTIFICATION_ID, notification)
            }
            true
        }.getOrElse { err ->
            Log.w(TAG, "Unable to enter foreground (startedAsFgs=$startedAsFgs)", err)
            AppTelemetryMonitor.recordNonFatalError("FleetMonitorServiceForeground", err)
            coordinator.startupCache.setFgsCooldownMillis(FGS_FAILURE_COOLDOWN_MS)
            false
        }
        if (started) {
            isServiceRunning = true
            lastLoopHeartbeatMillis = now
        } else if (!startedAsFgs) {
            // Launched via startService() while app is open: continue background watchdogs cleanly without crashing
            isServiceRunning = MoveOnApplication.isAppInForeground()
            scheduleDozeWatchdog(applicationContext, delayMillis = 20_000L)
            FleetAlertJobService.schedule(applicationContext)
            FleetAlertRetryWorker.schedulePeriodic(applicationContext)
        } else {
            // Launched via startForegroundService(): fallback untyped startForeground is only valid pre-Android 14
            val fallbackStarted = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching {
                    startForeground(MONITOR_NOTIFICATION_ID, notification)
                    true
                }.getOrDefault(false)
            } else {
                false
            }
            if (fallbackStarted) {
                isServiceRunning = true
                lastLoopHeartbeatMillis = now
                return true
            }
            isServiceRunning = false
            scheduleDozeWatchdog(applicationContext, delayMillis = 45_000L)
            FleetAlertJobService.schedule(applicationContext)
            FleetAlertRetryWorker.schedulePeriodic(applicationContext)
        }
        return started
    }

    private fun ensurePollingLoop(coordinator: FleetMonitorCoordinator, enteredForeground: Boolean) {
        if (monitorJob?.isActive == true) return
        isServiceRunning = true
        lastLoopHeartbeatMillis = System.currentTimeMillis()
        monitorJob = serviceScope.launch {
            var lastEventsFetchMillis = 0L
            var lastWatchdogArmMillis = System.currentTimeMillis()
            while (isActive) {
                var loopDelayMs = 3_500L
                try {
                    lastLoopHeartbeatMillis = System.currentTimeMillis()

                    if (!enteredForeground && !MoveOnApplication.isAppInForeground()) {
                        isServiceRunning = false
                        releaseWakeLock()
                        scheduleDozeWatchdog(applicationContext, delayMillis = 60_000L)
                        FleetAlertJobService.schedule(applicationContext)
                        FleetAlertRetryWorker.schedulePeriodic(applicationContext)
                        stopForegroundCompat()
                        stopSelf()
                        break
                    }

                    val livePrefs = coordinator.currentPreferences()
                    val fallbackPrefs = coordinator.startupCache.loadInitialPreferences()
                    val apiHash = livePrefs.userApiHash
                        ?: coordinator.activeApiHash
                        ?: fallbackPrefs.userApiHash
                    val activeGateway = coordinator.activeGatewayUrl
                    val gatewayUrl = when {
                        !livePrefs.userApiHash.isNullOrBlank() -> livePrefs.gatewayUrl
                        !activeGateway.isNullOrBlank() -> activeGateway
                        else -> fallbackPrefs.gatewayUrl
                    }
                    val alertsWanted = livePrefs.pushAlertsEnabled || livePrefs.voiceAlertsEnabled
                    if (apiHash.isNullOrBlank() || !alertsWanted) {
                        isServiceRunning = false
                        cancelWatchdog(applicationContext)
                        releaseWakeLock()
                        stopForegroundCompat()
                        stopSelf()
                        break
                    }
                    coordinator.seedCachedVehiclesIfEmpty(gatewayUrl)
                    val pollStartedMs = System.currentTimeMillis()
                    if (pollStartedMs - lastWatchdogArmMillis >= 4L * 60L * 1000L) {
                        scheduleDozeWatchdog(applicationContext, delayMillis = 10L * 60L * 1000L)
                        lastWatchdogArmMillis = pollStartedMs
                    }
                    val fgRecent = coordinator.isUiForeground &&
                        (pollStartedMs - coordinator.lastFleetSyncMillis.value) < 5_000L

                    if (!fgRecent) {
                        val shouldFetchEvents = (pollStartedMs - lastEventsFetchMillis) >= 4_000L ||
                            coordinator.alerts.value.isEmpty()

                        val acquiredBriefLock = if (!coordinator.isUiForeground) {
                            acquireShortPollWakeLock()
                        } else {
                            false
                        }
                        try {
                            runCatching {
                                coordinator.pollOnce(
                                    gatewayUrl = gatewayUrl,
                                    apiHash = apiHash,
                                    fetchEvents = shouldFetchEvents,
                                    awaitTransitions = !coordinator.isUiForeground
                                )
                            }
                        } finally {
                            if (acquiredBriefLock) {
                                releaseWakeLock()
                            }
                        }

                        lastLoopHeartbeatMillis = System.currentTimeMillis()
                        if (shouldFetchEvents) {
                            lastEventsFetchMillis = System.currentTimeMillis()
                        }
                    }
                    val elapsedMs = System.currentTimeMillis() - pollStartedMs
                    val targetDelay = coordinator.recommendedDelayMillis()
                    loopDelayMs = (targetDelay - elapsedMs).coerceAtLeast(150L)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (err: Throwable) {
                    Log.w(TAG, "Non-fatal polling loop exception", err)
                    runCatching { AppTelemetryMonitor.recordNonFatalError("FleetMonitorLoop", err) }
                    loopDelayMs = 5_000L
                }
                delay(loopDelayMs)
            }
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireShortPollWakeLock(): Boolean = runCatching {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        val wl = wakeLock ?: pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vipgps:fleet_bg_monitor").apply {
            setReferenceCounted(false)
        }.also { wakeLock = it }
        if (!wl.isHeld) {
            wl.acquire(8_000L)
        }
        true
    }.getOrDefault(false)

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let { wl ->
                if (wl.isHeld) {
                    wl.release()
                }
            }
            wakeLock = null
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        runCatching {
            val coordinator = FleetMonitorCoordinator.getInstance(applicationContext)
            coordinator.updateUiVisibility(foreground = false, liveTracking = false)
            val cachedPrefs = coordinator.startupCache.loadInitialPreferences()
            val hasSession = !cachedPrefs.userApiHash.isNullOrBlank() || !coordinator.activeApiHash.isNullOrBlank()
            val alertsActive = cachedPrefs.pushAlertsEnabled || cachedPrefs.voiceAlertsEnabled
            if (hasSession && alertsActive && !coordinator.backgroundPausedByUser) {
                scheduleDozeWatchdog(applicationContext, delayMillis = 45_000L)
                FleetAlertJobService.schedule(applicationContext)
                FleetAlertRetryWorker.schedulePeriodic(applicationContext)
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun stopForegroundCompat() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.i(TAG, "Foreground service timeout reached; keeping 24h alerts alive via watchdog & JobScheduler")
        isServiceRunning = false
        monitorJob?.cancel()
        monitorJob = null
        releaseWakeLock()
        runCatching {
            val coordinator = FleetMonitorCoordinator.getInstance(applicationContext)
            coordinator.startupCache.setFgsCooldownMillis(FGS_FAILURE_COOLDOWN_MS)
            val cachedPrefs = coordinator.startupCache.loadInitialPreferences()
            if (!cachedPrefs.userApiHash.isNullOrBlank() &&
                (cachedPrefs.pushAlertsEnabled || cachedPrefs.voiceAlertsEnabled) &&
                !coordinator.backgroundPausedByUser
            ) {
                scheduleDozeWatchdog(applicationContext, delayMillis = 45_000L)
                FleetAlertJobService.schedule(applicationContext)
                FleetAlertRetryWorker.schedulePeriodic(applicationContext)
            }
        }
        stopForegroundCompat()
        stopSelf(startId)
    }

    override fun onDestroy() {
        isServiceRunning = false
        monitorJob?.cancel()
        monitorJob = null
        releaseWakeLock()
        runCatching {
            val coordinator = FleetMonitorCoordinator.getInstance(applicationContext)
            val cachedPrefs = coordinator.startupCache.loadInitialPreferences()
            if (!cachedPrefs.userApiHash.isNullOrBlank() &&
                (cachedPrefs.pushAlertsEnabled || cachedPrefs.voiceAlertsEnabled) &&
                !coordinator.backgroundPausedByUser
            ) {
                scheduleDozeWatchdog(applicationContext, delayMillis = 45_000L)
                FleetAlertJobService.schedule(applicationContext)
                FleetAlertRetryWorker.schedulePeriodic(applicationContext)
            }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FleetMonitorService"
        private const val MONITOR_NOTIFICATION_ID = 1001
        private const val ACTION_STOP_MONITORING = "com.example.action.STOP_FLEET_MONITOR"
        private const val EXTRA_STARTED_AS_FGS = "extra_started_as_fgs"
        private const val FGS_FAILURE_COOLDOWN_MS = 30L * 60L * 1000L
        const val ACTION_RESTART_MONITOR = "com.example.action.RESTART_FLEET_MONITOR"
        const val ACTION_WATCHDOG_TICK = "com.example.action.WATCHDOG_FLEET_MONITOR"

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        @Volatile
        var lastLoopHeartbeatMillis: Long = 0L
            private set

        fun isActivelyPolling(staleThresholdMillis: Long = 10_000L): Boolean {
            return isServiceRunning &&
                (System.currentTimeMillis() - lastLoopHeartbeatMillis) < staleThresholdMillis
        }

        fun shouldKeepRunning(
            hasSession: Boolean,
            pushEnabled: Boolean,
            voiceEnabled: Boolean,
            pausedByUser: Boolean
        ): Boolean = hasSession && (pushEnabled || voiceEnabled) && !pausedByUser

        fun sync(context: Context, prefs: PortalPreferences) {
            val coordinator = FleetMonitorCoordinator.getInstance(context)
            coordinator.voiceNotifier.setVoiceEnabled(prefs.voiceAlertsEnabled)
            coordinator.voiceNotifier.setVoiceVolume(prefs.voiceVolume)
            val hasSession = !prefs.userApiHash.isNullOrBlank() || !coordinator.activeApiHash.isNullOrBlank()
            val paused = coordinator.backgroundPausedByUser || coordinator.startupCache.isBackgroundMonitorPaused()
            val shouldRun = shouldKeepRunning(
                hasSession = hasSession,
                pushEnabled = prefs.pushAlertsEnabled,
                voiceEnabled = prefs.voiceAlertsEnabled,
                pausedByUser = paused
            )
            if (shouldRun) {
                scheduleWatchdog(context)
                scheduleDozeWatchdog(context)
                FleetAlertJobService.schedule(context)
                FleetAlertRetryWorker.schedulePeriodic(context)
                if (!isActivelyPolling(staleThresholdMillis = 12_000L) && canStartForegroundSafely(context)) {
                    start(context)
                }
            } else if (!hasSession || (!prefs.pushAlertsEnabled && !prefs.voiceAlertsEnabled)) {
                cancelWatchdog(context)
                FleetAlertJobService.cancel(context)
                FleetAlertRetryWorker.cancelAll(context)
                stop(context)
            }
        }

        fun canStartForegroundSafely(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            return MoveOnApplication.isAppInForeground()
        }

        fun start(context: Context): Boolean {
            val appCtx = context.applicationContext
            // Atomic foreground snapshot eliminates TOCTOU ForegroundServiceStartNotAllowedException race
            val inForeground = MoveOnApplication.isAppInForeground()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !inForeground) {
                Log.d(TAG, "Deferring FleetMonitorService start until app is foreground")
                return false
            }
            if (inForeground) {
                // App has a resumed activity: startService() avoids Android's 5s FGS crash timer completely
                val intent = Intent(appCtx, FleetMonitorService::class.java).apply {
                    putExtra(EXTRA_STARTED_AS_FGS, false)
                }
                return runCatching {
                    appCtx.startService(intent)
                    true
                }.getOrElse { err ->
                    Log.w(TAG, "Unable to start FleetMonitorService via startService", err)
                    AppTelemetryMonitor.recordNonFatalError("FleetMonitorServiceStart", err)
                    false
                }
            }
            val intent = Intent(appCtx, FleetMonitorService::class.java).apply {
                putExtra(EXTRA_STARTED_AS_FGS, true)
            }
            return runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
                true
            }.getOrElse { err ->
                Log.w(TAG, "Unable to start FleetMonitorService", err)
                AppTelemetryMonitor.recordNonFatalError("FleetMonitorServiceStart", err)
                false
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            cancelWatchdog(appCtx)
            runCatching {
                appCtx.stopService(Intent(appCtx, FleetMonitorService::class.java))
            }
        }

        fun scheduleImmediateRestart(context: Context, delayMillis: Long = 1_500L) {
            val appCtx = context.applicationContext
            runCatching {
                val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val restartIntent = Intent(appCtx, FleetMonitorRestartReceiver::class.java).apply {
                    action = ACTION_RESTART_MONITOR
                }
                val pi = PendingIntent.getBroadcast(
                    appCtx,
                    201,
                    restartIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val triggerAt = SystemClock.elapsedRealtime() + delayMillis
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                } else {
                    alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                }
            }
        }

        fun scheduleWatchdog(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val watchdogIntent = Intent(appCtx, FleetMonitorRestartReceiver::class.java).apply {
                    action = ACTION_WATCHDOG_TICK
                }
                val pi = PendingIntent.getBroadcast(
                    appCtx,
                    202,
                    watchdogIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setInexactRepeating(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
                    AlarmManager.INTERVAL_FIFTEEN_MINUTES,
                    pi
                )
            }
        }

        fun scheduleDozeWatchdog(context: Context, delayMillis: Long = 60_000L) {
            val appCtx = context.applicationContext
            runCatching {
                val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val watchdogIntent = Intent(appCtx, FleetMonitorRestartReceiver::class.java).apply {
                    action = ACTION_WATCHDOG_TICK
                }
                val pi = PendingIntent.getBroadcast(
                    appCtx,
                    203,
                    watchdogIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val triggerAt = SystemClock.elapsedRealtime() + delayMillis
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                } else {
                    alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                }
            }
        }

        fun cancelWatchdog(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                listOf(202, 203).forEach { reqCode ->
                    val watchdogIntent = Intent(appCtx, FleetMonitorRestartReceiver::class.java).apply {
                        action = ACTION_WATCHDOG_TICK
                    }
                    val pi = PendingIntent.getBroadcast(
                        appCtx,
                        reqCode,
                        watchdogIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    alarmManager.cancel(pi)
                }
            }
        }
    }
}
