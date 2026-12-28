package com.example

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.FleetMonitorRestartReceiver
import com.example.data.FleetMonitorService
import com.example.data.FleetStartupCache
import com.example.data.PRIMARY_PORTAL_URL
import com.example.data.PortalPreferences
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = MoveOnApplication::class)
class BackgroundMonitorSafetyRobolectricTest {

    @Test
    fun `background boot receiver never calls illegal foreground service start on API 36`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val cache = FleetStartupCache(app)
        cache.syncPreferencesSnapshot(
            PortalPreferences(
                gatewayUrl = PRIMARY_PORTAL_URL,
                savedEmail = "01771777389",
                userApiHash = "test-api-hash-123",
                appLanguage = "বাংলা",
                pushAlertsEnabled = true,
                voiceAlertsEnabled = true
            )
        )

        assertFalse(MoveOnApplication.isAppInForeground())
        assertFalse(FleetMonitorService.canStartForegroundSafely(app))
        assertFalse(FleetMonitorService.start(app))

        val receiver = FleetMonitorRestartReceiver()
        receiver.onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        cache.clearSessionAndFleet()
    }

    @Test
    fun `foreground state toggles cleanly across MainActivity lifecycle`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertFalse(MoveOnApplication.isAppInForeground())
        assertFalse(FleetMonitorService.canStartForegroundSafely(app))

        val actController = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        assertTrue(MoveOnApplication.isAppInForeground())
        assertTrue(FleetMonitorService.canStartForegroundSafely(app))

        actController.pause().stop().destroy()
        assertFalse(MoveOnApplication.isAppInForeground())
        assertFalse(FleetMonitorService.canStartForegroundSafely(app))
    }

    @Test
    fun `foreground service start uses startService and survives FGS timeout cooldown cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val cache = FleetStartupCache(app)
        val repo = com.example.data.PortalPreferencesRepository(app)
        kotlinx.coroutines.runBlocking {
            repo.saveAuthSession(
                gatewayUrl = PRIMARY_PORTAL_URL,
                email = "01771777389",
                rememberMe = true,
                apiHash = "test-api-hash-123"
            )
            repo.setAppLanguage("বাংলা")
            repo.setPushAlertsEnabled(true)
            repo.setVoiceAlertsEnabled(true)
        }
        cache.syncPreferencesSnapshot(
            PortalPreferences(
                gatewayUrl = PRIMARY_PORTAL_URL,
                savedEmail = "01771777389",
                userApiHash = "test-api-hash-123",
                appLanguage = "বাংলা",
                pushAlertsEnabled = true,
                voiceAlertsEnabled = true
            )
        )
        cache.setFgsCooldownMillis(60_000L)

        val actController = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        try {
            val shadowApp = org.robolectric.Shadows.shadowOf(app)
            shadowApp.clearStartedServices()

            assertTrue(FleetMonitorService.start(app))
            val startedIntent = requireNotNull(shadowApp.nextStartedService)
            assertFalse(startedIntent.getBooleanExtra("extra_started_as_fgs", true))

            val serviceController = Robolectric.buildService(FleetMonitorService::class.java, startedIntent)
                .create()
                .startCommand(0, 1)
            assertTrue(FleetMonitorService.isServiceRunning)
            serviceController.destroy()
        } finally {
            actController.pause().stop().destroy()
            kotlinx.coroutines.runBlocking { repo.clearAuthSession() }
            cache.clearFgsCooldown()
            cache.clearSessionAndFleet()
        }
    }

    @Test
    fun `webViewSecurityHelper blocks unsafe schemes and sanitizes intent redirection`() {
        assertTrue(com.example.ui.components.WebViewSecurityHelper.isBlockedDangerousScheme("file"))
        assertTrue(com.example.ui.components.WebViewSecurityHelper.isBlockedDangerousScheme("content"))
        assertTrue(com.example.ui.components.WebViewSecurityHelper.isBlockedDangerousScheme("javascript"))
        assertTrue(com.example.ui.components.WebViewSecurityHelper.isBlockedDangerousScheme("data"))
        assertFalse(com.example.ui.components.WebViewSecurityHelper.isBlockedDangerousScheme("https"))

        assertTrue(com.example.ui.components.WebViewSecurityHelper.isSafeHttpOrHttpsUrl("https://mygps.live/login"))
        assertFalse(com.example.ui.components.WebViewSecurityHelper.isSafeHttpOrHttpsUrl("javascript:alert(1)"))
        assertFalse(com.example.ui.components.WebViewSecurityHelper.isSafeHttpOrHttpsUrl("file:///etc/passwd"))

        val sanitized = com.example.ui.components.WebViewSecurityHelper.buildSafeExternalIntent(
            "intent://pay#Intent;scheme=bkash;package=com.bKash.customerapp;component=com.example/.InternalActivity;end"
        )
        assertTrue(sanitized != null)
        assertTrue(sanitized?.component == null)
        assertTrue(sanitized?.selector == null)
        assertTrue(sanitized?.categories?.contains(Intent.CATEGORY_BROWSABLE) == true)
    }

    @Test
    fun `null intent background service restart exits cleanly and trimMemory safely evicts caches`() {
        val app = ApplicationProvider.getApplicationContext<MoveOnApplication>()
        assertFalse(MoveOnApplication.isAppInForeground())

        val serviceController = Robolectric.buildService(FleetMonitorService::class.java, null)
            .create()
            .startCommand(0, 1)
        assertFalse(FleetMonitorService.isServiceRunning)
        serviceController.destroy()

        app.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        app.onLowMemory()

        val notifier = com.example.data.FleetVoiceNotifier(app)
        notifier.shutdown()
        assertFalse(notifier.speak("Test alert", preferBanglaVoice = false))
    }
}
