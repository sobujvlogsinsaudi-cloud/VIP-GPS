package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class FleetVoiceNotifier(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var triedGoogleEngineFallback = false
    @Volatile
    private var currentRequestedEnginePackage: String? = null

    @Volatile
    private var voiceEnabled = true
    @Volatile
    private var voiceVolume = 1.0f
    @Volatile
    private var ttsReady = false
    @Volatile
    private var ttsInitializing = false
    @Volatile
    private var isShutDown = false
    private val speechLock = Any()
    private val pendingSpeech = ArrayDeque<Pair<String, Boolean>>()
    private val activeUtterances = ConcurrentHashMap.newKeySet<String>()
    private val pendingStaggerCount = AtomicInteger(0)
    private val utteranceCounter = AtomicInteger(1)
    private val notificationIdCounter = AtomicInteger(2000)
    private var focusRequest: AudioFocusRequest? = null
    private var speechWakeLock: PowerManager.WakeLock? = null

    init {
        ensureNotificationChannels()
    }

    fun isVoiceEnabled(): Boolean = voiceEnabled

    fun getVoiceVolume(): Float = voiceVolume

    fun setVoiceVolume(volume: Float) {
        voiceVolume = volume.coerceIn(0f, 1f)
    }

    fun setVoiceEnabled(enabled: Boolean) {
        synchronized(speechLock) {
            voiceEnabled = enabled
            if (!enabled) {
                pendingSpeech.clear()
                activeUtterances.clear()
                pendingStaggerCount.set(0)
                runCatching { tts?.stop() }
                abandonTransientAudioFocus()
                releaseSpeechWakeLock()
            }
        }
        if (!enabled) {
            mainHandler.post {
                if (!voiceEnabled) {
                    synchronized(speechLock) {
                        pendingSpeech.clear()
                        activeUtterances.clear()
                        pendingStaggerCount.set(0)
                        runCatching { tts?.stop() }
                    }
                    abandonTransientAudioFocus()
                    releaseSpeechWakeLock()
                }
            }
        }
    }

    fun stopSpeakingNow() {
        synchronized(speechLock) {
            pendingSpeech.clear()
            activeUtterances.clear()
            pendingStaggerCount.set(0)
            runCatching { tts?.stop() }
            abandonTransientAudioFocus()
            releaseSpeechWakeLock()
        }
        mainHandler.post {
            synchronized(speechLock) {
                runCatching { tts?.stop() }
            }
            abandonTransientAudioFocus()
            releaseSpeechWakeLock()
        }
    }

    internal fun pendingSpeechCountForTest(): Int = synchronized(speechLock) { pendingSpeech.size }

    suspend fun awaitSpeechCompletion(maxWaitMs: Long = 15_000L) {
        val deadline = android.os.SystemClock.elapsedRealtime() + maxWaitMs
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            val hasPendingWork = synchronized(speechLock) {
                pendingSpeech.isNotEmpty() || activeUtterances.isNotEmpty() || pendingStaggerCount.get() > 0
            }
            val engineSpeaking = runCatching { tts?.isSpeaking == true }.getOrDefault(false)
            if (!hasPendingWork && !engineSpeaking) {
                break
            }
            kotlinx.coroutines.delay(140L)
        }
    }

    fun warmUpTts() {
        if (isShutDown || !voiceEnabled) return
        initTtsIfNeeded()
    }

    private fun initTtsIfNeeded(
        forceRecreate: Boolean = false,
        preferredEnginePackage: String? = null
    ) {
        if (isShutDown) return
        if (!forceRecreate && (tts != null || ttsInitializing)) return
        ttsInitializing = true
        mainHandler.post {
            if (isShutDown) {
                ttsInitializing = false
                return@post
            }
            if (forceRecreate) {
                runCatching {
                    tts?.stop()
                    tts?.shutdown()
                }
                tts = null
                ttsReady = false
            }
            if (tts == null) {
                currentRequestedEnginePackage = preferredEnginePackage
                runCatching {
                    tts = if (preferredEnginePackage.isNullOrBlank()) {
                        TextToSpeech(appContext, this)
                    } else {
                        TextToSpeech(appContext, this, preferredEnginePackage)
                    }
                }.onFailure { err ->
                    ttsInitializing = false
                    Log.w(TAG, "Unable to initialize TextToSpeech", err)
                }
            } else {
                ttsInitializing = false
            }
        }
    }

    override fun onInit(status: Int) {
        ttsInitializing = false
        if (isShutDown) {
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            tts = null
            ttsReady = false
            return
        }
        if (status != TextToSpeech.SUCCESS) {
            Log.w(TAG, "TextToSpeech init failed with status $status (googleFallback=$triedGoogleEngineFallback)")
            ttsReady = false
            tts = null
            if (!triedGoogleEngineFallback && voiceEnabled) {
                triedGoogleEngineFallback = true
                initTtsIfNeeded(
                    forceRecreate = true,
                    preferredEnginePackage = GOOGLE_TTS_ENGINE
                )
            }
            return
        }
        val engine = tts ?: return
        val hasBangla = resolveBestBanglaLocale(engine) != null
        val bestBnVoice = if (hasBangla) selectPreferredFemaleVoice(engine, "bn") else null
        val hasConfirmedBnFemale = bestBnVoice != null && isConfirmedFemaleVoiceName(
            name = bestBnVoice.name.orEmpty(),
            features = bestBnVoice.features.orEmpty()
        )
        val activeEnginePkg = currentRequestedEnginePackage ?: runCatching { engine.defaultEngine }.getOrNull()
        val googleTtsAvailable = runCatching {
            engine.engines.any { it.name == GOOGLE_TTS_ENGINE }
        }.getOrDefault(false)
        if ((!hasBangla || !hasConfirmedBnFemale) &&
            !triedGoogleEngineFallback &&
            googleTtsAvailable &&
            activeEnginePkg != GOOGLE_TTS_ENGINE &&
            voiceEnabled
        ) {
            triedGoogleEngineFallback = true
            Log.i(TAG, "Switching TTS engine from $activeEnginePkg to Google TTS for sweet female Bangla voice")
            initTtsIfNeeded(
                forceRecreate = true,
                preferredEnginePackage = GOOGLE_TTS_ENGINE
            )
            return
        }

        runCatching {
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            if (bestBnVoice != null) {
                bestBnVoice.locale?.let { engine.language = it }
                engine.voice = bestBnVoice
            } else {
                resolveBestBanglaLocale(engine)?.let { engine.language = it }
            }
            engine.setSpeechRate(SWEET_FEMALE_SPEECH_RATE)
            engine.setPitch(if (hasConfirmedBnFemale) FEMALE_CONFIRMED_PITCH else FEMALE_FALLBACK_PITCH)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    if (utteranceId != null) activeUtterances.remove(utteranceId)
                    if (activeUtterances.isEmpty()) {
                        abandonTransientAudioFocus()
                        releaseSpeechWakeLock()
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId != null) activeUtterances.remove(utteranceId)
                    if (activeUtterances.isEmpty()) {
                        abandonTransientAudioFocus()
                        releaseSpeechWakeLock()
                    }
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId != null) activeUtterances.remove(utteranceId)
                    if (activeUtterances.isEmpty()) {
                        abandonTransientAudioFocus()
                        releaseSpeechWakeLock()
                    }
                    if (errorCode == TextToSpeech.ERROR_NOT_INSTALLED_YET || errorCode == TextToSpeech.ERROR_SERVICE) {
                        initTtsIfNeeded(forceRecreate = true, preferredEnginePackage = currentRequestedEnginePackage)
                    }
                }
                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    if (utteranceId != null) activeUtterances.remove(utteranceId)
                    if (activeUtterances.isEmpty()) {
                        abandonTransientAudioFocus()
                        releaseSpeechWakeLock()
                    }
                }
            })
        }
        ttsReady = true
        val queued = synchronized(speechLock) {
            if (!voiceEnabled) {
                pendingSpeech.clear()
                emptyList()
            } else {
                pendingSpeech.toList().also { pendingSpeech.clear() }
            }
        }
        queued.forEach { (text, preferBangla) ->
            if (voiceEnabled) {
                speakInternal(text, preferBangla, allowRetryOnError = false)
            }
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    data class NotificationDeliveryOutcome(
        val pushDelivered: Boolean,
        val voiceDelivered: Boolean
    )

    fun notifyVehicleEvent(
        title: String,
        body: String,
        spokenText: String,
        preferBanglaVoice: Boolean,
        postSystemNotification: Boolean,
        speakVoiceAlert: Boolean,
        preferBanglaChannel: Boolean = preferBanglaVoice
    ): NotificationDeliveryOutcome {
        val postedNotification = if (postSystemNotification) {
            showSystemNotification(
                title = title,
                body = body,
                preferBanglaChannel = preferBanglaChannel
            )
        } else {
            false
        }
        var voiceQueued = false
        if (shouldSpeakAlert(speakVoiceAlert, voiceEnabled, spokenText)) {
            voiceQueued = true
            if (postedNotification) {
                // Keep CPU awake across chime stagger so push chime never ducks/clips female TTS speech
                acquireSpeechWakeLock(35_000L)
                pendingStaggerCount.incrementAndGet()
                mainHandler.postDelayed({
                    try {
                        if (!isShutDown && voiceEnabled) {
                            speak(spokenText, preferBanglaVoice)
                        } else if (activeUtterances.isEmpty()) {
                            releaseSpeechWakeLock()
                        }
                    } finally {
                        pendingStaggerCount.decrementAndGet().coerceAtLeast(0)
                    }
                }, 750L)
            } else {
                voiceQueued = speak(spokenText, preferBanglaVoice)
            }
        }
        return NotificationDeliveryOutcome(
            pushDelivered = postedNotification,
            voiceDelivered = voiceQueued
        )
    }

    fun speak(text: String, preferBanglaVoice: Boolean = false): Boolean {
        if (isShutDown || !voiceEnabled || text.isBlank()) return false
        initTtsIfNeeded()
        synchronized(speechLock) {
            if (!voiceEnabled) return false
            if (!ttsReady || tts == null) {
                enqueuePendingSpeechLocked(text, preferBanglaVoice)
                return true
            }
        }
        speakInternal(text, preferBanglaVoice, allowRetryOnError = true)
        return true
    }

    private fun enqueuePendingSpeech(text: String, preferBanglaVoice: Boolean) {
        synchronized(speechLock) {
            if (!voiceEnabled) return
            enqueuePendingSpeechLocked(text, preferBanglaVoice)
        }
    }

    private fun enqueuePendingSpeechLocked(text: String, preferBanglaVoice: Boolean) {
        if (pendingSpeech.size >= 25) {
            pendingSpeech.removeFirst()
        }
        pendingSpeech.addLast(text to preferBanglaVoice)
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireSpeechWakeLock(timeoutMs: Long = 35_000L) {
        runCatching {
            val pm = powerManager ?: return
            val wl = speechWakeLock ?: pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vipgps:voice_alert").apply {
                setReferenceCounted(false)
            }.also { speechWakeLock = it }
            wl.acquire(timeoutMs)
        }
    }

    private fun releaseSpeechWakeLock() {
        runCatching {
            speechWakeLock?.let { wl ->
                if (wl.isHeld) {
                    wl.release()
                }
            }
        }
    }

    private fun speakInternal(
        text: String,
        preferBanglaVoice: Boolean,
        allowRetryOnError: Boolean = true
    ) {
        if (!voiceEnabled) return
        val engine = tts
        if (engine == null) {
            if (allowRetryOnError && voiceEnabled) {
                enqueuePendingSpeech(text, preferBanglaVoice)
                initTtsIfNeeded(forceRecreate = true)
            }
            return
        }
        val utteranceId = "vip_gps_${utteranceCounter.incrementAndGet()}"
        runCatching {
            acquireSpeechWakeLock(35_000L)
            requestTransientAudioFocus()

            val targetLocale = if (preferBanglaVoice) {
                resolveBestBanglaLocale(engine) ?: Locale.US
            } else {
                val usRes = engine.isLanguageAvailable(Locale.US)
                if (usRes >= TextToSpeech.LANG_AVAILABLE) Locale.US else Locale.getDefault()
            }
            val selectedLanguageCode = if (targetLocale.language.equals("bn", ignoreCase = true)) "bn" else "en"
            val selectedFemaleVoice = selectPreferredFemaleVoice(engine, selectedLanguageCode)
            if (selectedFemaleVoice != null) {
                selectedFemaleVoice.locale?.let { engine.language = it }
                val applied = runCatching { engine.setVoice(selectedFemaleVoice) == TextToSpeech.SUCCESS }.getOrDefault(false)
                if (!applied) {
                    engine.language = selectedFemaleVoice.locale ?: targetLocale
                    engine.voice = selectedFemaleVoice
                }
            } else {
                engine.language = targetLocale
            }

            val confirmedFemale = selectedFemaleVoice != null && isConfirmedFemaleVoiceName(
                name = selectedFemaleVoice.name.orEmpty(),
                features = selectedFemaleVoice.features.orEmpty()
            )
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            engine.setSpeechRate(SWEET_FEMALE_SPEECH_RATE)
            engine.setPitch(if (confirmedFemale) FEMALE_CONFIRMED_PITCH else FEMALE_FALLBACK_PITCH)

            val speechParams = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, voiceVolume.coerceIn(0f, 1f))
            }
            val cleanText = prepareTextForSweetSpeech(text, preferBangla = (selectedLanguageCode == "bn"))
            val res = synchronized(speechLock) {
                if (!voiceEnabled) {
                    abandonTransientAudioFocus()
                    releaseSpeechWakeLock()
                    return
                }
                val shouldQueue = engine.isSpeaking || activeUtterances.isNotEmpty()
                activeUtterances.add(utteranceId)
                val queueMode = if (shouldQueue) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
                engine.speak(cleanText, queueMode, speechParams, utteranceId)
            }
            if (res == TextToSpeech.ERROR) {
                activeUtterances.remove(utteranceId)
                if (activeUtterances.isEmpty()) {
                    abandonTransientAudioFocus()
                    releaseSpeechWakeLock()
                }
                if (allowRetryOnError && voiceEnabled) {
                    enqueuePendingSpeech(text, preferBanglaVoice)
                    initTtsIfNeeded(forceRecreate = true)
                }
            }
        }.onFailure { err ->
            activeUtterances.remove(utteranceId)
            if (activeUtterances.isEmpty()) {
                abandonTransientAudioFocus()
                releaseSpeechWakeLock()
            }
            Log.w(TAG, "Failed speaking alert", err)
            if (allowRetryOnError && voiceEnabled) {
                enqueuePendingSpeech(text, preferBanglaVoice)
                initTtsIfNeeded(forceRecreate = true)
            }
        }
    }

    private fun resolveBestBanglaLocale(engine: TextToSpeech): Locale? {
        selectPreferredFemaleVoice(engine, "bn")?.let { femaleVoice ->
            if (isConfirmedFemaleVoiceName(femaleVoice.name.orEmpty(), femaleVoice.features.orEmpty())) {
                femaleVoice.locale?.let { return it }
            }
        }
        // Fallback order: bn-IN hosts Google TTS sweet Bangla female voices (bnf/bnx) by default when explicit voice selection is unavailable
        val candidates = listOf(
            Locale("bn", "IN"),
            Locale("bn", "BD"),
            Locale("bn")
        )
        for (loc in candidates) {
            val availability = runCatching { engine.isLanguageAvailable(loc) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (availability >= TextToSpeech.LANG_AVAILABLE) {
                return loc
            }
        }
        return null
    }

    private fun selectPreferredFemaleVoice(engine: TextToSpeech, languageCode: String): Voice? {
        return runCatching {
            val voices = engine.voices ?: return null
            val matching = voices.filter { v ->
                v.locale?.language.equals(languageCode, ignoreCase = true)
            }
            if (matching.isEmpty()) return null
            val installed = matching.filterNot { v ->
                isVoiceNotInstalled(v.features.orEmpty())
            }
            val pool = installed.ifEmpty { matching }
            pool.maxByOrNull { v ->
                scoreFemaleVoiceCandidate(
                    name = v.name.orEmpty(),
                    localeCountry = v.locale?.country.orEmpty(),
                    features = v.features.orEmpty(),
                    isNetworkRequired = v.isNetworkConnectionRequired,
                    quality = v.quality,
                    preferLanguageCode = languageCode
                )
            }
        }.getOrNull()
    }

    private fun requestTransientAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setWillPauseWhenDucked(false)
                    .build()
                    .also { focusRequest = it }
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    private fun abandonTransientAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }

    fun showSystemNotification(
        title: String,
        body: String,
        preferBanglaChannel: Boolean = false
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        ensureNotificationChannels(preferBangla = preferBanglaChannel)
        return try {
            val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(appContext, ALERTS_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_vip_gps)
                .setColor(0xFFE52D27.toInt())
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            NotificationManagerCompat.from(appContext)
                .notify(notificationIdCounter.incrementAndGet(), notification)
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification permission missing", se)
            false
        } catch (err: Exception) {
            Log.w(TAG, "Unable to show system notification", err)
            false
        }
    }

    fun buildBackgroundMonitorNotification(
        title: String,
        body: String,
        preferBanglaChannel: Boolean = false
    ): Notification {
        ensureNotificationChannels(preferBangla = preferBanglaChannel)
        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            appContext,
            101,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(appContext, BG_MONITOR_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_vip_gps)
            .setColor(0xFFE52D27.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
            .build()
    }

    fun ensureNotificationChannels(preferBangla: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            // Remove superseded v1 channel if present so user sees only one active high-priority alerts channel
            if (manager.getNotificationChannel(LEGACY_ALERTS_CHANNEL_ID) != null) {
                runCatching { manager.deleteNotificationChannel(LEGACY_ALERTS_CHANNEL_ID) }
            }
            val alertsTitle = if (preferBangla) "ভিআইপি জিপিএস গাড়ির অ্যালার্ট" else "VIP GPS Vehicle Alerts"
            val alertsDesc = if (preferBangla) {
                "গাড়ি চালু, বন্ধ, ওভারস্পিড, জিওফেন্স এবং লোকেশনের জন্য লাইভ পুশ ও মেয়েদের মিষ্টি কণ্ঠে ভয়েস অ্যালার্ট।"
            } else {
                "Live sweet female voice and push notifications when vehicles start, stop, overspeed, or trigger events."
            }
            val alertsChannel = NotificationChannel(
                ALERTS_CHANNEL_ID,
                alertsTitle,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = alertsDesc
                enableVibration(true)
                enableLights(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(alertsChannel)

            val monitorTitle = if (preferBangla) "ভিআইপি জিপিএস ২৪/৭ ব্যাকগ্রাউন্ড মনিটর" else "VIP GPS 24/7 Background Monitor"
            val monitorDesc = if (preferBangla) {
                "অ্যাপ বন্ধ থাকলেও লাইভ ভয়েস ও পুশ নোটিফিকেশন সচল রাখে।"
            } else {
                "Keeps live fleet voice and message notifications active outside the app."
            }
            val monitorChannel = NotificationChannel(
                BG_MONITOR_CHANNEL_ID,
                monitorTitle,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = monitorDesc
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(monitorChannel)
        }.onFailure { err ->
            Log.w(TAG, "Unable to create notification channels", err)
        }
    }

    fun shutdown() {
        isShutDown = true
        mainHandler.removeCallbacksAndMessages(null)
        synchronized(speechLock) {
            pendingSpeech.clear()
            activeUtterances.clear()
            pendingStaggerCount.set(0)
            abandonTransientAudioFocus()
            releaseSpeechWakeLock()
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            tts = null
            ttsReady = false
        }
    }

    companion object {
        private const val TAG = "FleetVoiceNotifier"
        private const val GOOGLE_TTS_ENGINE = "com.google.android.tts"
        private const val LEGACY_ALERTS_CHANNEL_ID = "vip_gps_vehicle_alerts"
        const val ALERTS_CHANNEL_ID = "vip_gps_vehicle_alerts_v2"
        const val BG_MONITOR_CHANNEL_ID = "vip_gps_background_monitor"

        private const val FEMALE_CONFIRMED_PITCH = 1.04f
        private const val FEMALE_FALLBACK_PITCH = 1.12f
        private const val SWEET_FEMALE_SPEECH_RATE = 0.92f

        private val FEMALE_VOICE_TOKENS = setOf(
            "female", "woman", "girl", "nabanita", "tanishaa",
            "bnx", "bnf", "bdf", "bna", "bnc",
            "enf", "usf", "ene", "ena", "enc", "gba", "gbc", "fis", "afa", "afc",
            "sfg", "tpf", "tpc", "iob", "iog", "kpf",
            "f0", "f1", "f2", "f3", "wavenet-a", "wavenet-c", "wavenet-e",
            "standard-a", "standard-c", "standard-e", "neural2-a", "neural2-c", "neural2-e"
        )
        private val SWEET_FEMALE_VOICE_TOKENS = setOf(
            "bdf", "bnf", "bnx", "bna", "bnc", "nabanita", "tanishaa",
            "sfg", "tpf", "tpc", "iob", "iog", "kpf",
            "neural2-a", "neural2-c", "neural2-e", "wavenet-a", "wavenet-c", "wavenet-e"
        )
        private val MALE_VOICE_TOKENS = setOf(
            "male", "man", "boy", "pradeep", "bashkar",
            "ban", "bnm", "bdm", "bdb", "bnd", "bne",
            "enm", "usm", "end", "enb", "gbb", "rjs",
            "iom", "iol", "tpd", "sfb", "m0", "m1", "m2",
            "wavenet-b", "wavenet-d", "standard-b", "standard-d",
            "neural2-b", "neural2-d"
        )

        fun shouldSpeakAlert(
            speakVoiceAlert: Boolean,
            voiceEnabled: Boolean,
            spokenText: String
        ): Boolean = speakVoiceAlert && voiceEnabled && spokenText.isNotBlank()

        internal fun prepareTextForSweetSpeech(text: String, preferBangla: Boolean): String {
            var formatted = text
                .replace(Regex("""[•|]+"""), ", ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (formatted.isBlank()) return ""
            formatted = if (preferBangla) {
                formatted
                    .replace(Regex("""(?i)\bkm\s*/\s*h(?:r|rs)?\b"""), " কিলোমিটার প্রতি ঘণ্টায়")
                    .replace(Regex("""কি\.?মি\.?\s*/\s*ঘণ্টায়?"""), " কিলোমিটার প্রতি ঘণ্টায়")
                    .replace(Regex("""(?i)(?<=\d)\s*km\b"""), " কিলোমিটার")
                    .replace(Regex("""\s*।\s*"""), "। ")
                    .replace(Regex("""\s*,\s*"""), ", ")
            } else {
                formatted
                    .replace(Regex("""(?i)\bkm\s*/\s*h(?:r|rs)?\b"""), " kilometres per hour")
                    .replace(Regex("""(?i)(?<=\d)\s*km\b"""), " kilometres")
                    .replace(Regex("""\s*,\s*"""), ", ")
                    .replace(Regex("""\s*\.\s*"""), ". ")
            }
            return formatted.replace(Regex("""\s+"""), " ").trim()
        }

        internal fun isVoiceNotInstalled(features: Set<String>): Boolean {
            return features.any {
                it.equals(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED, ignoreCase = true) ||
                    it.equals("notinstalled", ignoreCase = true)
            }
        }

        internal fun isConfirmedFemaleVoiceName(name: String, features: Set<String> = emptySet()): Boolean {
            val combined = (name + " " + features.joinToString(" ")).lowercase(Locale.US)
            if (combined.contains("gender=male") || combined.contains("male_") || combined.contains("-x-ban")) {
                if (!combined.contains("female")) return false
            }
            val tokens = combined.split('-', '_', ':', '.', ' ', '/', ',', '=').filter { it.isNotBlank() }
            if (tokens.any { it in FEMALE_VOICE_TOKENS }) return true
            return combined.contains("female") ||
                combined.contains("woman") ||
                combined.contains("-bnx") ||
                combined.contains("-bnf") ||
                combined.contains("-bdf") ||
                combined.contains("wavenet-a") ||
                combined.contains("wavenet-c") ||
                combined.contains("wavenet-e") ||
                combined.contains("standard-a") ||
                combined.contains("standard-c") ||
                combined.contains("standard-e")
        }

        internal fun isConfirmedMaleVoiceName(name: String, features: Set<String> = emptySet()): Boolean {
            val combined = (name + " " + features.joinToString(" ")).lowercase(Locale.US)
            if (combined.contains("gender=female") || combined.contains("female")) {
                return false
            }
            if (isConfirmedFemaleVoiceName(name, features)) {
                return false
            }
            val tokens = combined.split('-', '_', ':', '.', ' ', '/', ',', '=').filter { it.isNotBlank() }
            if (tokens.any { it in MALE_VOICE_TOKENS }) return true
            return combined.contains("gender=male") ||
                combined.contains("-x-ban") ||
                combined.contains("-bnm") ||
                combined.contains("-bdm") ||
                combined.contains("-bdb") ||
                combined.contains("-bnd") ||
                combined.contains("-bne") ||
                combined.contains("-enm") ||
                combined.contains("-iol") ||
                combined.contains("-iom") ||
                combined.contains("-tpd") ||
                combined.contains("-rjs") ||
                combined.contains("wavenet-b") ||
                combined.contains("wavenet-d") ||
                combined.contains("standard-b") ||
                combined.contains("standard-d") ||
                combined.contains("neural2-b") ||
                combined.contains("neural2-d")
        }

        internal fun scoreFemaleVoiceCandidate(
            name: String,
            localeCountry: String,
            features: Set<String> = emptySet(),
            isNetworkRequired: Boolean,
            quality: Int,
            preferLanguageCode: String
        ): Int {
            if (isVoiceNotInstalled(features)) return -100_000
            var score = 0
            val combined = (name + " " + features.joinToString(" ")).lowercase(Locale.US)
            val tokens = combined.split('-', '_', ':', '.', ' ', '/', ',', '=').filter { it.isNotBlank() }
            val isFemale = isConfirmedFemaleVoiceName(name, features)
            val isMale = !isFemale && isConfirmedMaleVoiceName(name, features)

            if (isFemale) score += 20_000
            if (isMale) score -= 20_000
            if (isFemale && tokens.any { it in SWEET_FEMALE_VOICE_TOKENS }) {
                score += 400
            }
            if (!isFemale && name.endsWith("-language", ignoreCase = true)) {
                score -= 600
            }

            if (preferLanguageCode.equals("bn", ignoreCase = true)) {
                if (isFemale) {
                    if (localeCountry.equals("BD", ignoreCase = true)) score += 2_400
                    else if (localeCountry.equals("IN", ignoreCase = true)) score += 2_200
                } else {
                    if (localeCountry.equals("IN", ignoreCase = true)) score += 400
                }
            } else {
                when {
                    localeCountry.equals("US", ignoreCase = true) -> score += 2_000
                    localeCountry.equals("GB", ignoreCase = true) -> score += 1_400
                }
            }

            if (!isNetworkRequired) score += 400
            score += quality
            return score
        }
    }
}
