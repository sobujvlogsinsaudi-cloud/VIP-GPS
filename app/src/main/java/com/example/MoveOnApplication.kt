package com.example

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.example.data.AppTelemetryMonitor
import com.example.data.FleetAlertJobService
import com.example.data.FleetAlertRetryWorker
import com.example.data.FleetMonitorCoordinator
import com.example.data.FleetMonitorService
import com.example.data.GpswoxApiClient
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.messaging.FirebaseMessaging
import java.util.Collections

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MoveOnApplication : Application() {

    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + AppTelemetryMonitor.coroutineExceptionHandler("MoveOnApplication")
    )

    override fun onCreate() {
        super.onCreate()
        runCatching { com.example.ui.screens.VehicleSpriteRenderer.init(this) }
        runCatching { AppTelemetryMonitor.onApplicationCreated(this) }
        runCatching {
            registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) = Unit
                override fun onActivityResumed(activity: Activity) {
                    resumedActivityKeys.add(System.identityHashCode(activity))
                }

                override fun onActivityPaused(activity: Activity) {
                    resumedActivityKeys.remove(System.identityHashCode(activity))
                }

                override fun onActivityStopped(activity: Activity) {
                    resumedActivityKeys.remove(System.identityHashCode(activity))
                }

                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) {
                    resumedActivityKeys.remove(System.identityHashCode(activity))
                }
            })
        }
        runCatching { GpswoxApiClient.configureHttpCache(cacheDir) }
        runCatching { initFirebaseFastStack(this) }
        appScope.launch {
            kotlinx.coroutines.delay(250L)
            warmUpMonitoringAndVoice()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_MODERATE) {
            val severe = level >= TRIM_MEMORY_RUNNING_LOW || level >= TRIM_MEMORY_MODERATE
            runCatching { com.example.ui.screens.VehicleSpriteRenderer.trimMemory(severe = severe) }
            if (severe) {
                runCatching { com.example.ui.screens.CarMapSpriteCache.trimMemory() }
                runCatching { com.example.ui.components.BannerBitmapCache.trimMemory() }
                runCatching { com.example.ui.components.CustomVehicleIconCache.trimMemory() }
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { com.example.ui.screens.VehicleSpriteRenderer.trimMemory(severe = true) }
        runCatching { com.example.ui.screens.CarMapSpriteCache.trimMemory() }
        runCatching { com.example.ui.components.BannerBitmapCache.trimMemory() }
        runCatching { com.example.ui.components.CustomVehicleIconCache.trimMemory() }
    }

    private suspend fun warmUpMonitoringAndVoice() {
        runCatching {
            val coordinator = FleetMonitorCoordinator.getInstance(this)
            val prefs = coordinator.startupCache.loadInitialPreferences()
            coordinator.voiceNotifier.setVoiceVolume(prefs.voiceVolume)
            runCatching {
                FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                    if (!token.isNullOrBlank()) {
                        appScope.launch {
                            runCatching { coordinator.syncFcmToken(token) }
                        }
                    }
                }
            }
            if (!prefs.userApiHash.isNullOrBlank()) {
                coordinator.setActiveSession(prefs.gatewayUrl, prefs.userApiHash)
                coordinator.seedCachedVehiclesIfEmpty(prefs.gatewayUrl)
                // Let MainActivity's first frame settle before starting TTS & background schedulers
                kotlinx.coroutines.delay(450L)
                if (prefs.voiceAlertsEnabled) {
                    coordinator.voiceNotifier.warmUpTts()
                }
                if ((prefs.pushAlertsEnabled || prefs.voiceAlertsEnabled) &&
                    !coordinator.startupCache.isBackgroundMonitorPaused()
                ) {
                    runCatching { FleetAlertJobService.schedule(this) }
                    runCatching { FleetAlertRetryWorker.schedulePeriodic(this) }
                    if (isAppInForeground()) {
                        runCatching { FleetMonitorService.sync(this, prefs) }
                    }
                }
            }
            if (!"robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)) {
                appScope.launch(Dispatchers.Default) {
                    kotlinx.coroutines.delay(1000L)
                    runCatching {
                        com.example.ui.screens.VehicleSpriteRenderer.prewarmCommonSprites()
                    }
                }
            }
        }.onFailure { err ->
            runCatching { AppTelemetryMonitor.recordNonFatalError("StartupWarmup", err) }
            Log.w(TAG, "Non-fatal startup warmup issue", err)
        }
    }

    companion object {
        private const val TAG = "MoveOnApplication"
        private const val FIRESTORE_CACHE_SIZE_BYTES = 100L * 1024L * 1024L

        private val resumedActivityKeys: MutableSet<Int> =
            Collections.synchronizedSet(mutableSetOf())

        fun isAppInForeground(): Boolean = resumedActivityKeys.isNotEmpty()

        @Volatile
        private var firestoreConfigured = false

        fun initFirebaseFastStack(context: Context): FirebaseFirestore? {
            val appCtx = context.applicationContext
            return runCatching {
                if (FirebaseApp.getApps(appCtx).isEmpty()) {
                    FirebaseApp.initializeApp(appCtx)
                }
                val databaseId = appCtx.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                if (!firestoreConfigured) {
                    synchronized(this) {
                        if (!firestoreConfigured) {
                            runCatching {
                                db.firestoreSettings = firestoreSettings {
                                    setLocalCacheSettings(
                                        PersistentCacheSettings.newBuilder()
                                            .setSizeBytes(FIRESTORE_CACHE_SIZE_BYTES)
                                            .build()
                                    )
                                }
                            }.onFailure { err ->
                                Log.d(TAG, "Firestore settings already initialized: ${err.message}")
                            }
                            firestoreConfigured = true
                        }
                    }
                }
                db
            }.onFailure { err ->
                Log.w(TAG, "Unable to initialize Firebase stack", err)
            }.getOrNull()
        }
    }
}
