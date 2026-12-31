package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DeviceLocationTracker
import com.example.data.GpsTrackLog
import com.example.data.PRIMARY_PORTAL_URL
import com.example.data.PortalPreferencesRepository
import com.example.data.SavedPortal
import com.example.data.UserTrackerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name and provisioned firestore database id from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val dbId = context.getString(R.string.firestore_database_id)
        assertEquals("VIP GPS", appName)
        assertTrue(dbId.isNotBlank())
        assertTrue(dbId.startsWith("ai-studio-android"))
    }

    @Test
    fun `normalizeUrl handles valid and invalid portal addresses`() {
        assertEquals(PRIMARY_PORTAL_URL, PortalPreferencesRepository.normalizeUrl("moveongps.com"))
        assertEquals("https://portal.moveongps.com", PortalPreferencesRepository.normalizeUrl("https://portal.moveongps.com"))
        assertEquals("http://track.example.com", PortalPreferencesRepository.normalizeUrl("http://track.example.com"))
        assertEquals("https://track.example.com", PortalPreferencesRepository.normalizeUrl("https://track.example.com/login?lang=en#top"))
        assertEquals("https://track.example.com", PortalPreferencesRepository.normalizeUrl("track.example.com/api/login"))
        assertEquals("http://103.45.12.88:8082", PortalPreferencesRepository.normalizeUrl("http://103.45.12.88:8082/objects"))
        assertEquals("https://company.com/gps", PortalPreferencesRepository.normalizeUrl("https://company.com/gps/login"))
        assertNull(PortalPreferencesRepository.normalizeUrl(""))
        assertNull(PortalPreferencesRepository.normalizeUrl("not a url"))
    }

    @Test
    fun `firestore models provide no-arg defaults matching schema`() {
        val config = UserTrackerConfig()
        assertEquals(PRIMARY_PORTAL_URL, config.gatewayUrl)
        assertFalse(config.autoSyncGps)
        assertNull(config.createdAt)
        assertNull(config.updatedAt)

        val portal = SavedPortal()
        assertEquals("", portal.id)
        assertFalse(portal.primary)

        val log = GpsTrackLog()
        assertEquals("fused", log.provider)
        assertEquals(0.0, log.latitude, 0.0001)
        assertNull(log.createdAt)
    }

    @Test
    fun `device location tracker checks permission safely without crashing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tracker = DeviceLocationTracker(context)
        assertFalse(tracker.hasLocationPermission())
        assertNotNull(tracker.locationUpdates())
    }

    @Test
    fun `notification history store persists items prevents duplicates and tracks retry queue`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = com.example.data.NotificationHistoryStore(context)
        store.clearAll()

        val now = System.currentTimeMillis()
        assertTrue(store.shouldAcceptAndMark("overspeed_458_100", nowMillis = now))
        assertFalse(store.shouldAcceptAndMark("overspeed_458_100", nowMillis = now + 5_000L))
        assertTrue(store.shouldAcceptAndMark("overspeed_458_101", nowMillis = now + 5_000L))

        val item = com.example.data.NotificationHistoryItem(
            id = "overspeed_458_$now",
            dedupKey = "overspeed_458_100",
            vehicleId = 458L,
            vehicleName = "DM-11-4878",
            plateNumber = "DM-11-4878",
            eventType = com.example.data.AlertEventType.Overspeed,
            title = "Overspeed Alert",
            message = "64 km/h at Banani, Dhaka",
            spokenText = "Warning! Overspeed alert.",
            speedKmh = 64,
            address = "Banani, Dhaka",
            directionLabel = "North",
            engineLabel = "Engine ON",
            motionLabel = "Moving",
            timestampMillis = now,
            formattedDateTime = "05 Dec 2026, 09:30 AM",
            source = "local_transition",
            pushDelivered = false,
            voiceDelivered = true,
            needsRetry = true
        )
        store.recordAlert(item)
        assertEquals(1, store.historyFlow.value.size)
        assertEquals(1, store.pendingRetryItems(now + 1_000L).size)

        // Verify persistence across fresh instance
        val reloaded = com.example.data.NotificationHistoryStore(context)
        assertEquals(1, reloaded.historyFlow.value.size)
        assertEquals("DM-11-4878", reloaded.historyFlow.value.first().vehicleName)
        assertFalse(reloaded.shouldAcceptAndMark("overspeed_458_100", nowMillis = now + 10_000L))

        reloaded.updateDeliveryStatus(
            id = item.id,
            pushDelivered = true,
            voiceDelivered = true,
            needsRetry = false,
            incrementRetry = true
        )
        assertTrue(reloaded.pendingRetryItems(now + 2_000L).isEmpty())
        assertEquals(1, reloaded.historyFlow.value.first().retryCount)

        reloaded.clearAll()
        assertTrue(reloaded.historyFlow.value.isEmpty())
    }

    @Test
    fun `voice notifier and monitor language coordinator handle volume toggling channels and bilingual mode`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val notifier = com.example.data.FleetVoiceNotifier(context)

        notifier.setVoiceVolume(1.8f)
        assertEquals(1.0f, notifier.getVoiceVolume(), 0.001f)
        notifier.setVoiceVolume(-0.3f)
        assertEquals(0.0f, notifier.getVoiceVolume(), 0.001f)
        notifier.setVoiceVolume(0.75f)
        assertEquals(0.75f, notifier.getVoiceVolume(), 0.001f)

        notifier.setVoiceEnabled(false)
        assertFalse(notifier.isVoiceEnabled())
        assertFalse(notifier.speak("Test speech", preferBanglaVoice = false))
        notifier.setVoiceEnabled(true)
        assertTrue(notifier.isVoiceEnabled())

        val bgNotif = notifier.buildBackgroundMonitorNotification(
            title = "ভিআইপি জিপিএস ২৪/৭ মনিটর",
            body = "সক্রিয় আছে",
            preferBanglaChannel = true
        )
        assertNotNull(bgNotif)
        // On SDK 36 without granted runtime POST_NOTIFICATIONS, showSystemNotification safely returns false
        assertFalse(notifier.hasNotificationPermission())
        assertFalse(notifier.showSystemNotification("Test", "Body", preferBanglaChannel = false))
        notifier.shutdown()

        val coordinator = com.example.data.FleetMonitorCoordinator.getInstance(context)
        assertFalse(
            coordinator.shouldSpeakBangla(
                com.example.data.PortalPreferences(appLanguage = "English", voiceLanguage = "Auto")
            )
        )
        assertTrue(
            coordinator.shouldSpeakBangla(
                com.example.data.PortalPreferences(appLanguage = "বাংলা", voiceLanguage = "Auto")
            )
        )
        assertTrue(
            coordinator.shouldSpeakBangla(
                com.example.data.PortalPreferences(appLanguage = "English", voiceLanguage = "বাংলা")
            )
        )
        assertFalse(
            coordinator.shouldSpeakBangla(
                com.example.data.PortalPreferences(appLanguage = "বাংলা", voiceLanguage = "English")
            )
        )
        assertTrue(coordinator.isAppBangla(com.example.data.PortalPreferences(appLanguage = "বাংলা")))
        assertFalse(coordinator.isAppBangla(com.example.data.PortalPreferences(appLanguage = "English")))
    }

    @Test
    fun `inactive vehicle sprites produce distinct steel gray visuals from stopped and moving states`() =
        kotlinx.coroutines.runBlocking {
            val renderer = com.example.ui.screens.VehicleSpriteRenderer
            val movingPalette = renderer.paletteForStatus("moving")
            val stoppedPalette = renderer.paletteForStatus("stopped")
            val inactivePalette = renderer.paletteForStatus("inactive")
            val offlinePalette = renderer.paletteForStatus("offline")
            val expiredPalette = renderer.paletteForStatus("expired")

            assertEquals(android.graphics.Color.parseColor("#727F8F"), inactivePalette.first)
            assertEquals(android.graphics.Color.parseColor("#838F9E"), offlinePalette.first)
            assertEquals(android.graphics.Color.parseColor("#8B5CF6"), expiredPalette.first)
            assertTrue(inactivePalette != stoppedPalette)
            assertTrue(inactivePalette != movingPalette)

            val inactiveUri = renderer.getMapSpriteUri("car", "inactive")
            assertTrue(inactiveUri.startsWith("data:image/png;base64,"))

            val inactiveBmp = renderer.getStatusPreviewBitmap(
                com.example.data.VehicleIconType.Truck,
                "inactive"
            )
            val stoppedBmp = renderer.getStatusPreviewBitmap(
                com.example.data.VehicleIconType.Truck,
                "stopped"
            )
            assertEquals(192, inactiveBmp.width)
            assertTrue(inactiveBmp !== stoppedBmp)

            val redCarPixel = android.graphics.Color.argb(255, 220, 35, 40)
            val steelPixel = com.example.ui.screens.CarMapSpriteCache.applySteelGrayFilter(redCarPixel)
            val sr = android.graphics.Color.red(steelPixel)
            val sg = android.graphics.Color.green(steelPixel)
            val sb = android.graphics.Color.blue(steelPixel)
            assertEquals(255, android.graphics.Color.alpha(steelPixel))
            assertTrue("Red car pixel should become desaturated steel gray, got rgb($sr,$sg,$sb)", sb >= sr && sr < 110)

            val context = ApplicationProvider.getApplicationContext<Context>()
            val spriteSet = com.example.ui.screens.CarMapSpriteCache.getOrCreate(context)
            assertTrue(spriteSet.inactiveUri.startsWith("data:image/png;base64,"))
            assertTrue(spriteSet.offlineUri.startsWith("data:image/png;base64,"))
            assertTrue(spriteSet.expiredUri.startsWith("data:image/png;base64,"))
            org.junit.Assert.assertNotEquals(spriteSet.inactiveUri, spriteSet.offlineUri)
        }

    @Test
    fun `FleetMonitorRestartReceiver handles MY_PACKAGE_REPLACED safely without main-thread crash`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val receiver = com.example.data.FleetMonitorRestartReceiver()
        val intent = android.content.Intent(android.content.Intent.ACTION_MY_PACKAGE_REPLACED)
        receiver.onReceive(context, intent)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(200))
    }

    @Test
    fun `evaluatePasswordChangeJsonResponse distinguishes success, validation errors, and missing endpoints`() {
        val client = com.example.data.GpswoxApiClient()
        val okRes = client.evaluatePasswordChangeJsonResponse(
            httpCode = 200,
            rawBody = """{"status":1,"message":"Password updated"}"""
        )
        assertTrue(okRes.isSuccess)

        val badCurrentRes = client.evaluatePasswordChangeJsonResponse(
            httpCode = 422,
            rawBody = """{"status":0,"message":"Current password is incorrect"}"""
        )
        assertTrue(badCurrentRes.isFailure)
        assertTrue(badCurrentRes.exceptionOrNull()?.message?.contains("Current password") == true)

        val notFoundRes = client.evaluatePasswordChangeJsonResponse(
            httpCode = 404,
            rawBody = "<html>Not Found</html>"
        )
        assertTrue(notFoundRes.isFailure)
    }

    @Test
    fun `rear chase 3D vehicle sprites render distinctly across types and live statuses`() {
        val renderer = com.example.ui.screens.VehicleSpriteRenderer
        val suvMoving = renderer.getCompactChaseSpriteUri("suv", "moving")
        val suvStopped = renderer.getCompactChaseSpriteUri("suv", "stopped")
        val truckMoving = renderer.getCompactChaseSpriteUri("truck", "moving")
        val bikeMoving = renderer.getCompactChaseSpriteUri("motorcycle", "moving")
        val cngIdle = renderer.getCompactChaseSpriteUri("cng", "idle")
        val busMoving = renderer.getCompactChaseSpriteUri("bus", "moving")
        val boatMoving = renderer.getCompactChaseSpriteUri("boat", "moving")

        assertTrue(suvMoving.startsWith("data:image/webp;base64,"))
        assertTrue(suvStopped.startsWith("data:image/webp;base64,"))
        assertTrue(truckMoving.startsWith("data:image/webp;base64,"))
        assertTrue(bikeMoving.startsWith("data:image/webp;base64,"))
        assertTrue(cngIdle.startsWith("data:image/webp;base64,"))
        assertTrue(busMoving.startsWith("data:image/webp;base64,"))
        assertTrue(boatMoving.startsWith("data:image/webp;base64,"))

        org.junit.Assert.assertNotEquals(
            renderer.resolveChaseSpriteKey("suv", "moving"),
            renderer.resolveChaseSpriteKey("suv", "stopped")
        )
        org.junit.Assert.assertNotEquals(
            renderer.resolveChaseSpriteKey("suv", "moving"),
            renderer.resolveChaseSpriteKey("truck", "moving")
        )
        org.junit.Assert.assertNotEquals(
            renderer.resolveChaseSpriteKey("suv", "moving"),
            renderer.resolveChaseSpriteKey("motorcycle", "moving")
        )

        val movingPal = renderer.paletteForStatus("moving")
        val stoppedPal = renderer.paletteForStatus("stopped")
        org.junit.Assert.assertNotEquals(movingPal, stoppedPal)
        val bmp = renderer.renderRearChaseVehicleBitmap(
            iconType = com.example.data.VehicleIconType.SUV,
            primaryColor = movingPal.first,
            darkShade = movingPal.second,
            highlightColor = movingPal.third,
            isBrakingOrRunning = true,
            sizePx = 180
        )
        val stoppedBmp = renderer.renderRearChaseVehicleBitmap(
            iconType = com.example.data.VehicleIconType.Truck,
            primaryColor = stoppedPal.first,
            darkShade = stoppedPal.second,
            highlightColor = stoppedPal.third,
            isBrakingOrRunning = false,
            sizePx = 180
        )
        assertEquals(180, bmp.width)
        assertEquals(180, bmp.height)
        assertTrue(bmp !== stoppedBmp)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `top-down realistic vehicle sprites have zero white perimeter halo pixels`() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val renderer = com.example.ui.screens.VehicleSpriteRenderer
        renderer.init(ctx)

        val counts = mutableListOf<String>()
        listOf(
            "car" to "veh:car",
            "suv" to "veh:suv",
            "pickup" to "veh:pickup",
            "microbus" to "veh:microbus",
            "motorcycle" to "veh:bike",
            "cng" to "veh:cng_auto"
        ).forEach { (typeKey, presetKey) ->
            listOf("moving", "idle", "stopped").forEach { statusKey ->
                val uri = renderer.getMapSpriteUri(typeKey, statusKey, presetKey)
                val raw = android.util.Base64.decode(uri.removePrefix("data:image/png;base64,"), android.util.Base64.DEFAULT)
                val bmp = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size)
                var semiHaloCount = 0
                var brightPerimeterCount = 0
                for (y in 1 until bmp.height - 1) {
                    for (x in 1 until bmp.width - 1) {
                        val c = bmp.getPixel(x, y)
                        val a = android.graphics.Color.alpha(c)
                        if (a < 24) continue
                        val touchesTransparent =
                            android.graphics.Color.alpha(bmp.getPixel(x - 1, y)) < 16 ||
                            android.graphics.Color.alpha(bmp.getPixel(x + 1, y)) < 16 ||
                            android.graphics.Color.alpha(bmp.getPixel(x, y - 1)) < 16 ||
                            android.graphics.Color.alpha(bmp.getPixel(x, y + 1)) < 16
                        if (!touchesTransparent) continue
                        val r = android.graphics.Color.red(c)
                        val g = android.graphics.Color.green(c)
                        val b = android.graphics.Color.blue(c)
                        val minC = minOf(r, g, b)
                        val maxC = maxOf(r, g, b)
                        if (maxC - minC <= 30 && minC >= 150) {
                            brightPerimeterCount++
                            if (a < 236) semiHaloCount++
                        }
                    }
                }
                val maxBrightAllowed = if (presetKey == "veh:car" || presetKey == "veh:suv") 10 else 32
                val maxSemiAllowed = if (presetKey == "veh:car" || presetKey == "veh:suv") 10 else 24
                if (semiHaloCount > maxSemiAllowed || brightPerimeterCount > maxBrightAllowed) {
                    counts.add("$presetKey[$statusKey]:semi=$semiHaloCount,total=$brightPerimeterCount")
                }
            }
        }
        assertTrue("Expected clean cutouts with zero white/gray studio halo but found: $counts", counts.isEmpty())
    }

    @Test
    fun `loginWithResolvedGateway handles redirects 404 JSON routes BOM Traccar Laravel hash and web fallback`() {
        val targetServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        targetServer.createContext("/api/login") { ex ->
            val body = ex.requestBody.bufferedReader().readText()
            val statusAndResp = if (ex.requestMethod == "POST" && body.contains("email=ali") && body.contains("password=pass")) {
                200 to """{"status":1,"user_api_hash":"hash_after_redirect_999"}"""
            } else {
                422 to """{"status":0,"message":"The email field is required."}"""
            }
            val bytes = statusAndResp.second.toByteArray()
            ex.sendResponseHeaders(statusAndResp.first, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        targetServer.start()

        val redirectServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        redirectServer.createContext("/api/login") { ex ->
            ex.requestBody.readBytes()
            ex.responseHeaders.add("Location", "http://127.0.0.1:${targetServer.address.port}/api/login")
            ex.sendResponseHeaders(301, -1)
            ex.close()
        }
        redirectServer.start()

        val phpBomServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        phpBomServer.createContext("/api/login") { ex ->
            ex.requestBody.readBytes()
            val bytes = """{"message":"The route api/login could not be found."}""".toByteArray()
            ex.sendResponseHeaders(404, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        phpBomServer.createContext("/api/v1/login") { ex ->
            val ua = ex.requestHeaders.getFirst("User-Agent").orEmpty()
            assertFalse("Must not expose default okhttp UA", ua.contains("okhttp", ignoreCase = true))
            val body = ex.requestBody.bufferedReader().readText()
            val bytes = if (body.contains("username=driver1") && body.contains("password=secret")) {
                "\uFEFF<br/><b>Warning</b>: notice<br/>{\"data\":{\"token\":\"v1_bom_hash_777\"}}".toByteArray()
            } else {
                """{"status":0,"message":"Username field missing"}""".toByteArray()
            }
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        phpBomServer.start()

        val traccarServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        traccarServer.createContext("/api/session/token") { ex ->
            ex.requestBody.readBytes()
            val bytes = "traccar_tok_abc".toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        traccarServer.createContext("/api/session") { ex ->
            ex.requestBody.readBytes()
            val bytes = """{"id":7,"name":"Owner","email":"owner@trac.io"}""".toByteArray()
            ex.responseHeaders.add("Set-Cookie", "JSESSIONID=sid123; Path=/")
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        traccarServer.createContext("/api/devices") { ex ->
            ex.requestBody.readBytes()
            val bytes = """[{"id":55,"name":"TracCar-55","uniqueId":"IMEI55","status":"online","lastUpdate":"2026-12-23T05:00:00Z"}]""".toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        traccarServer.createContext("/api/positions") { ex ->
            ex.requestBody.readBytes()
            val bytes = """[{"deviceId":55,"latitude":23.81,"longitude":90.41,"speed":20.0,"course":90.0,"attributes":{"ignition":true}}]""".toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        traccarServer.start()

        val webHashServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        webHashServer.createContext("/login") { ex ->
            if (ex.requestMethod == "GET") {
                val html = """<html><form action="/login" method="POST"><input type="hidden" name="_token" value="csrf_42"><input type="text" name="email"><input type="password" name="password"></form></html>""".toByteArray()
                ex.sendResponseHeaders(200, html.size.toLong())
                ex.responseBody.use { it.write(html) }
            } else {
                val body = ex.requestBody.bufferedReader().readText()
                val html = if (body.contains("_token=csrf_42") && body.contains("email=webuser")) {
                    """<html><script>window.user_api_hash = "laravel_recovered_hash_888";</script></html>""".toByteArray()
                } else {
                    """<html><body>These credentials do not match our records.</body></html>""".toByteArray()
                }
                ex.sendResponseHeaders(200, html.size.toLong())
                ex.responseBody.use { it.write(html) }
            }
        }
        webHashServer.start()

        val htmlOnlyServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        htmlOnlyServer.createContext("/") { ex ->
            ex.requestBody.readBytes()
            val html = """<html><body><h1>Custom Proprietary GPS Portal</h1></body></html>""".toByteArray()
            ex.sendResponseHeaders(200, html.size.toLong())
            ex.responseBody.use { it.write(html) }
        }
        htmlOnlyServer.start()

        try {
            val client = com.example.data.GpswoxApiClient()
            kotlinx.coroutines.runBlocking {
                val r1 = client.loginWithResolvedGateway(
                    gatewayUrl = "http://127.0.0.1:${redirectServer.address.port}",
                    identifier = "ali",
                    password = "pass"
                ).getOrThrow()
                assertEquals("hash_after_redirect_999", r1.apiHash)
                assertEquals("http://127.0.0.1:${targetServer.address.port}", r1.resolvedGatewayUrl)

                val r2 = client.loginWithResolvedGateway(
                    gatewayUrl = "http://127.0.0.1:${phpBomServer.address.port}",
                    identifier = "driver1",
                    password = "secret"
                ).getOrThrow()
                assertEquals("v1_bom_hash_777", r2.apiHash)

                val r3 = client.loginWithResolvedGateway(
                    gatewayUrl = "http://127.0.0.1:${traccarServer.address.port}",
                    identifier = "owner@trac.io",
                    password = "pass"
                ).getOrThrow()
                assertEquals("${com.example.data.GpswoxApiClient.TRACCAR_TOKEN_PREFIX}traccar_tok_abc", r3.apiHash)
                val tracDevices = client.getDevices(r3.resolvedGatewayUrl, r3.apiHash).getOrThrow()
                assertEquals(1, tracDevices.size)
                assertEquals("TracCar-55", tracDevices.first().name)
                assertEquals(37, tracDevices.first().speedKmh)

                val r4 = client.loginWithResolvedGateway(
                    gatewayUrl = "http://127.0.0.1:${webHashServer.address.port}",
                    identifier = "webuser",
                    password = "pass"
                ).getOrThrow()
                assertEquals("laravel_recovered_hash_888", r4.apiHash)

                val r5 = client.loginWithResolvedGateway(
                    gatewayUrl = "http://127.0.0.1:${htmlOnlyServer.address.port}",
                    identifier = "u",
                    password = "p"
                )
                assertTrue(r5.exceptionOrNull() is com.example.data.GpswoxApiClient.WebPortalRequiredException)
            }
        } finally {
            redirectServer.stop(0)
            targetServer.stop(0)
            phpBomServer.stop(0)
            traccarServer.stop(0)
            webHashServer.stop(0)
            htmlOnlyServer.stop(0)
        }
    }

    @Test
    fun `loginWithResolvedGateway handles GPS-Server net JSON Traccar root HTML custom fields and cookie-only session`() {
        // 1) GPS-Server.net server (/func/fn_connect.php + /func/fn_objects.php)
        val gpsServerNet = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        gpsServerNet.createContext("/func/fn_connect.php") { ex ->
            val body = ex.requestBody.bufferedReader().readText()
            val resp = if (body.contains("cmd=login") && body.contains("username=fleet.user") && body.contains("password=okpass")) {
                ex.responseHeaders.add("Set-Cookie", "PHPSESSID=gs_sess_99; Path=/")
                "LOGIN_TRACKING"
            } else {
                "ERROR_USERNAME_PASSWORD_INCORRECT"
            }
            val bytes = resp.toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        gpsServerNet.createContext("/func/fn_objects.php") { ex ->
            ex.requestBody.readBytes()
            val json = """{"358999001122334":{"imei":"358999001122334","name":"Fleet Car 1","plate_number":"DM-GA-1234","conn":"1","active":"true","d":{"dt_tracker":"2026-12-23 12:00:00","lat":23.78,"lng":90.40,"angle":180,"speed":48,"params":{"acc":"1"}}}}"""
            val bytes = json.toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        gpsServerNet.start()

        // 2) Traccar server requiring JSON content-type on /api/session
        val jsonTraccarServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        jsonTraccarServer.createContext("/api/session") { ex ->
            val ct = ex.requestHeaders.getFirst("Content-Type").orEmpty()
            val body = ex.requestBody.bufferedReader().readText()
            if (!ct.contains("application/json", ignoreCase = true)) {
                ex.sendResponseHeaders(415, -1)
                ex.close()
                return@createContext
            }
            if (body.contains("\"email\":\"jt\"") && body.contains("\"password\":\"jpw\"")) {
                val bytes = """{"id":9,"email":"jt"}""".toByteArray()
                ex.responseHeaders.add("Set-Cookie", "JSESSIONID=jtsid; Path=/")
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            } else {
                ex.sendResponseHeaders(401, -1)
                ex.close()
            }
        }
        jsonTraccarServer.createContext("/api/session/token") { ex ->
            ex.requestBody.readBytes()
            val bytes = "jt_tok_123".toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        jsonTraccarServer.start()

        // 3) Root meta-refresh -> custom form field `user_id` + cookie-only /api/get_devices
        val cookieWebServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        cookieWebServer.createContext("/") { ex ->
            ex.requestBody.readBytes()
            val html = """<html><head><meta http-equiv="refresh" content="0;url=/panel-login"></head></html>""".toByteArray()
            ex.sendResponseHeaders(200, html.size.toLong())
            ex.responseBody.use { it.write(html) }
        }
        cookieWebServer.createContext("/panel-login") { ex ->
            if (ex.requestMethod == "GET") {
                val html = """<html><form action="/do-auth" method="POST"><input type="hidden" name="nonce" value="n77"><input type="text" name="user_id"><input type="password" name="user_pass"></form></html>""".toByteArray()
                ex.sendResponseHeaders(200, html.size.toLong())
                ex.responseBody.use { it.write(html) }
            } else {
                ex.requestBody.readBytes()
                ex.sendResponseHeaders(405, -1)
                ex.close()
            }
        }
        cookieWebServer.createContext("/do-auth") { ex ->
            val body = ex.requestBody.bufferedReader().readText()
            if (body.contains("nonce=n77") && body.contains("user_id=custom1") && body.contains("user_pass=pw1")) {
                ex.responseHeaders.add("Set-Cookie", "laravel_session=cok_ok_1; Path=/")
                val bytes = """<html><body>Welcome Dashboard</body></html>""".toByteArray()
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            } else {
                val bytes = """<html><body>Wrong login or password</body></html>""".toByteArray()
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }
        }
        cookieWebServer.createContext("/api/get_devices") { ex ->
            ex.requestBody.readBytes()
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            if (cookie.contains("cok_ok_1")) {
                val bytes = """[{"title":"Default","items":[{"id":701,"name":"Panel Car","lat":23.8,"lng":90.4,"speed":32,"online":"online"}]}]""".toByteArray()
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            } else {
                val bytes = """{"status":0,"message":"Unauthorized"}""".toByteArray()
                ex.sendResponseHeaders(401, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }
        }
        cookieWebServer.start()

        try {
            val client = com.example.data.GpswoxApiClient()
            kotlinx.coroutines.runBlocking {
                val gsOk = client.loginWithResolvedGateway(
                    gatewayUrl = "http://127.0.0.1:${gpsServerNet.address.port}",
                    identifier = "fleet.user",
                    password = "okpass"
                ).getOrThrow()
                assertTrue(gsOk.apiHash.startsWith(com.example.data.GpswoxApiClient.GPSSERVER_TOKEN_PREFIX))
                val gsVehicles = client.getDevices(gsOk.resolvedGatewayUrl, gsOk.apiHash).getOrThrow()
                assertEquals(1, gsVehicles.size)
                assertEquals("Fleet Car 1", gsVehicles.first().name)
                assertEquals(48, gsVehicles.first().speedKmh)

                val gsWrong = client.loginWithResolvedGateway(
                    gatewayUrl = "http://127.0.0.1:${gpsServerNet.address.port}",
                    identifier = "fleet.user",
                    password = "bad"
                )
                assertTrue(gsWrong.isFailure)
                assertFalse(gsWrong.exceptionOrNull() is com.example.data.GpswoxApiClient.WebPortalRequiredException)

                val jtOk = client.loginWithResolvedGateway(
                    gatewayUrl = "http://127.0.0.1:${jsonTraccarServer.address.port}",
                    identifier = "jt",
                    password = "jpw"
                ).getOrThrow()
                assertEquals("${com.example.data.GpswoxApiClient.TRACCAR_TOKEN_PREFIX}jt_tok_123", jtOk.apiHash)

                val ckOk = client.loginWithResolvedGateway(
                    gatewayUrl = "http://127.0.0.1:${cookieWebServer.address.port}",
                    identifier = "custom1",
                    password = "pw1"
                ).getOrThrow()
                assertTrue(ckOk.apiHash.startsWith(com.example.data.GpswoxApiClient.WEB_COOKIE_SESSION_PREFIX))
                val ckVehicles = client.getDevices(ckOk.resolvedGatewayUrl, ckOk.apiHash).getOrThrow()
                assertEquals(1, ckVehicles.size)
                assertEquals("Panel Car", ckVehicles.first().name)
            }
        } finally {
            gpsServerNet.stop(0)
            jsonTraccarServer.stop(0)
            cookieWebServer.stop(0)
        }
    }

    @Test
    fun `subpath base url extraction, strict username form with XSRF token, GET fn_objects fallback, and subdomain origin check work cleanly`() {
        val client = com.example.data.GpswoxApiClient()
        assertEquals(
            "https://company.com/gps",
            client.extractResolvedBaseUrl(okhttp3.HttpUrl.Builder().scheme("https").host("company.com").addPathSegments("gps/login").build())
        )
        assertEquals(
            "https://company.com/vts",
            client.extractResolvedBaseUrl(okhttp3.HttpUrl.Builder().scheme("https").host("company.com").addPathSegments("vts/func/fn_connect.php").build())
        )
        assertEquals(
            "https://gps.example.com",
            client.extractResolvedBaseUrl(okhttp3.HttpUrl.Builder().scheme("https").host("gps.example.com").addPathSegments("login").build())
        )

        assertTrue(com.example.ui.screens.isSamePortalOrigin("https://panel.example.com/login", "https://gps.example.com"))
        assertTrue(com.example.ui.screens.isSamePortalOrigin("https://gps.example.com/dashboard", "https://gps.example.com"))
        assertFalse(com.example.ui.screens.isSamePortalOrigin("https://untrusted-site.com/login", "https://gps.example.com"))

        // Server that rejects any extra `email` field when form uses `username`, requires decoded X-XSRF-TOKEN,
        // and accepts GPS-Server.net GET fallback on /func/fn_objects.php
        val strictServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        strictServer.createContext("/login") { ex ->
            if (ex.requestMethod == "GET") {
                ex.responseHeaders.add("Set-Cookie", "XSRF-TOKEN=abc%2B123; Path=/")
                val html = """<html><form action="/login" method="POST"><input type="text" name="username"><input type="password" name="password"></form></html>""".toByteArray()
                ex.sendResponseHeaders(200, html.size.toLong())
                ex.responseBody.use { it.write(html) }
            } else {
                val xsrf = ex.requestHeaders.getFirst("X-XSRF-TOKEN").orEmpty()
                val body = ex.requestBody.bufferedReader().readText()
                val hasEmailParam = body.split("&").any { it.startsWith("email=") }
                if (!hasEmailParam && xsrf == "abc+123" && body.contains("username=fleet.user") && body.contains("password=secret")) {
                    ex.responseHeaders.add("Set-Cookie", "laravel_session=strict_sess_1; Path=/")
                    val bytes = """<html><body>Dashboard Logged In</body></html>""".toByteArray()
                    ex.sendResponseHeaders(200, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                } else {
                    val bytes = """{"message":"The email must be a valid email address."}""".toByteArray()
                    ex.sendResponseHeaders(422, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
            }
        }
        strictServer.createContext("/func/fn_objects.php") { ex ->
            ex.requestBody.readBytes()
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            if (!cookie.contains("strict_sess_1")) {
                ex.sendResponseHeaders(401, -1)
                ex.close()
                return@createContext
            }
            if (ex.requestMethod == "POST") {
                ex.sendResponseHeaders(405, -1)
                ex.close()
                return@createContext
            }
            val json = """{"889900112233445":{"imei":"889900112233445","name":"FleetUser-Car","plate_number":"DM-KHA-555","conn":"1","active":"true","d":{"dt_tracker":"2026-12-23 13:00:00","lat":23.79,"lng":90.41,"angle":90,"speed":52,"params":{"acc":"1"}}}}"""
            val bytes = json.toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        strictServer.start()

        try {
            kotlinx.coroutines.runBlocking {
                val res = client.loginWithResolvedGateway(
                    gatewayUrl = "http://127.0.0.1:${strictServer.address.port}",
                    identifier = "fleet.user",
                    password = "secret"
                ).getOrThrow()
                assertTrue(res.apiHash.startsWith(com.example.data.GpswoxApiClient.GPSSERVER_TOKEN_PREFIX))
                val fleet = client.getDevices(res.resolvedGatewayUrl, res.apiHash).getOrThrow()
                assertEquals(1, fleet.size)
                assertEquals("FleetUser-Car", fleet.first().name)
                assertEquals(52, fleet.first().speedKmh)
            }
        } finally {
            strictServer.stop(0)
        }
    }

    @Test
    fun `js eval decoding, flexible device schemas, endpoint fallbacks, compact d array, and custom endpoint replay work cleanly`() {
        // 1. Chromium evaluateJavascript escapes '/' as '\/' in URLs and bcrypt hashes
        val escapedEval = "\"https:\\/\\/gps.example.com||\$2y\$10\$abc\\/def\""
        assertEquals(
            "https://gps.example.com||\$2y\$10\$abc/def",
            com.example.ui.screens.decodeJsEvalString(escapedEval)
        )

        val client = com.example.data.GpswoxApiClient()

        // 2. Nested wrappers, device_id / object_id, position / gps sub-objects, and ID-keyed maps
        val nestedVehiclesJson = """
            {"data":{"vehicles":[{
                "device_id":91,
                "title":"Fleet Truck",
                "position":{"lat":23.81,"lng":90.41,"speed":44,"course":180,"address":"Banani Road 11, Dhaka"},
                "online":"1"
            }]}}
        """.trimIndent()
        val nestedList = client.parseDevicesResponse(nestedVehiclesJson)
        assertEquals(1, nestedList.size)
        assertEquals(91L, nestedList[0].id)
        assertEquals("Fleet Truck", nestedList[0].name)
        assertEquals(23.81, nestedList[0].latitude, 0.0001)
        assertEquals(44, nestedList[0].speedKmh)

        val keyedMapJson = """
            {"items":{"458":{"name":"Keyed Van","lat":23.83,"lng":90.43,"speed":25,"online":"online"}}}
        """.trimIndent()
        val keyedList = client.parseDevicesResponse(keyedMapJson)
        assertEquals(1, keyedList.size)
        assertEquals(458L, keyedList[0].id)
        assertEquals("Keyed Van", keyedList[0].name)

        // 3. Fallback from /api/get_devices (404) -> /objects/items (cookie) and Bearer -> /api/v1/devices
        val objectsItemsServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        objectsItemsServer.createContext("/api/get_devices") { ex ->
            ex.sendResponseHeaders(404, -1)
            ex.close()
        }
        objectsItemsServer.createContext("/objects/items") { ex ->
            val bytes = """[{"title":"Fleet","items":[{"id":801,"name":"FleetUser-WebCar","lat":23.77,"lng":90.38,"speed":38,"online":"online"}]}]""".toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        objectsItemsServer.start()

        val bearerServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        bearerServer.createContext("/api/get_devices") { ex ->
            val bytes = "[]".toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        bearerServer.createContext("/objects/items") { ex ->
            ex.sendResponseHeaders(404, -1)
            ex.close()
        }
        bearerServer.createContext("/api/v1/devices") { ex ->
            val auth = ex.requestHeaders.getFirst("Authorization").orEmpty()
            if (auth == "Bearer tok_fleet_user") {
                val bytes = """{"vehicles":[{"object_id":902,"label":"Fleet Bearer SUV","gps":{"latitude":23.85,"longitude":90.40,"spd":61}}]}""".toByteArray()
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            } else {
                ex.sendResponseHeaders(401, -1)
                ex.close()
            }
        }
        bearerServer.start()

        // 4. Compact GPS-Server.net "d" array + wrapped "objects" & observed custom_endpoint POST replay
        val compactGpsServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        compactGpsServer.createContext("/func/fn_connect.php") { ex ->
            ex.requestBody.readBytes()
            ex.responseHeaders.add("Set-Cookie", "PHPSESSID=compact1; Path=/")
            val bytes = "LOGIN_TRACKING".toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        compactGpsServer.createContext("/func/fn_objects.php") { ex ->
            ex.requestBody.readBytes()
            val bytes = """{"objects":{"359123456789012":{"imei":"359123456789012","name":"Compact Array Bus","conn":"1","active":"true","d":["2026-12-23 13:00:00","2026-12-23 13:00:05",23.75,90.39,10,135,58]}}}""".toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        compactGpsServer.createContext("/custom/fleet/live") { ex ->
            val body = ex.requestBody.bufferedReader().readText()
            if (ex.requestMethod == "POST" && body.contains("action=all")) {
                val bytes = """{"result":{"rows":[{"device_id":999,"vehicle_name":"Custom Replay Car","lat":23.91,"lng":90.45,"speed":72}]}}""".toByteArray()
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            } else {
                ex.sendResponseHeaders(400, -1)
                ex.close()
            }
        }
        compactGpsServer.start()

        try {
            kotlinx.coroutines.runBlocking {
                val objBase = "http://127.0.0.1:${objectsItemsServer.address.port}"
                val objCars = client.getDevices(objBase, "${com.example.data.GpswoxApiClient.WEB_COOKIE_SESSION_PREFIX}active").getOrThrow()
                assertEquals(1, objCars.size)
                assertEquals("FleetUser-WebCar", objCars[0].name)

                val bearerBase = "http://127.0.0.1:${bearerServer.address.port}"
                val bearerCars = client.getDevices(bearerBase, "tok_fleet_user").getOrThrow()
                assertEquals(1, bearerCars.size)
                assertEquals(902L, bearerCars[0].id)
                assertEquals("Fleet Bearer SUV", bearerCars[0].name)
                assertEquals(61, bearerCars[0].speedKmh)

                val gsBase = "http://127.0.0.1:${compactGpsServer.address.port}"
                val gsLogin = client.loginWithResolvedGateway(gsBase, "fleet.user", "pw").getOrThrow()
                val gsCars = client.getDevices(gsLogin.resolvedGatewayUrl, gsLogin.apiHash).getOrThrow()
                assertEquals(1, gsCars.size)
                assertEquals("Compact Array Bus", gsCars[0].name)
                assertEquals(58, gsCars[0].speedKmh)
                assertEquals(23.75, gsCars[0].latitude, 0.0001)

                val customSpecJson = """{"url":"$gsBase/custom/fleet/live","method":"POST","body":"action=all","contentType":"application/x-www-form-urlencoded","auth":""}"""
                val b64 = android.util.Base64.encodeToString(customSpecJson.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
                val customCars = client.getDevices(gsBase, "${com.example.data.GpswoxApiClient.CUSTOM_ENDPOINT_PREFIX}$b64").getOrThrow()
                assertEquals(1, customCars.size)
                assertEquals("Custom Replay Car", customCars[0].name)
                assertEquals(72, customCars[0].speedKmh)

                // Cross-origin custom endpoint must be rejected
                val crossSpecJson = """{"url":"https://evil.example.com/fleet","method":"GET","body":"","contentType":"","auth":""}"""
                val crossB64 = android.util.Base64.encodeToString(crossSpecJson.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
                val crossResult = client.getDevices("https://gps.example.com", "${com.example.data.GpswoxApiClient.CUSTOM_ENDPOINT_PREFIX}$crossB64")
                assertTrue(crossResult.isFailure)
            }
        } finally {
            objectsItemsServer.stop(0)
            bearerServer.stop(0)
            compactGpsServer.stop(0)
        }
    }

    @Test
    fun `removed azantechltd server link is purged from startup cache and saved accounts restoring default portal`() {
        val removedUrl = "https://gps." + "azantechltd.com"
        assertTrue(PortalPreferencesRepository.isRemovedServerUrl(removedUrl))
        assertTrue(PortalPreferencesRepository.isRemovedServerUrl("azantechltd.com/login"))
        assertFalse(PortalPreferencesRepository.isRemovedServerUrl(PRIMARY_PORTAL_URL))

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val cache = com.example.data.FleetStartupCache(context)
        val accountsJson = org.json.JSONArray().apply {
            put(org.json.JSONObject().apply {
                put("email", "removed.user")
                put("password", "pass1")
                put("gatewayUrl", removedUrl)
                put("lastUsedMillis", 200L)
            })
            put(org.json.JSONObject().apply {
                put("email", "01771777389")
                put("password", "pass2")
                put("gatewayUrl", PRIMARY_PORTAL_URL)
                put("lastUsedMillis", 100L)
            })
        }.toString()
        context.getSharedPreferences("vipgps_fast_cache", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("gateway_url", removedUrl)
            .putString("saved_email", "removed.user")
            .putString("user_api_hash", "legacy_hash")
            .putString("saved_accounts_json", accountsJson)
            .commit()

        val recovered = cache.loadInitialPreferences()
        assertEquals(PRIMARY_PORTAL_URL, recovered.gatewayUrl)
        assertEquals(PRIMARY_PORTAL_URL, recovered.activePortalUrl)
        assertEquals("", recovered.savedEmail)
        assertEquals(null, recovered.userApiHash)
        assertEquals(1, recovered.savedAccounts.size)
        assertEquals("01771777389", recovered.savedAccounts.first().email)
        assertEquals(PRIMARY_PORTAL_URL, recovered.savedAccounts.first().gatewayUrl)
    }

    @Test
    fun `extractPaymentUrlFromJson handles camelCase PayStation URLs and rejects portal shell`() {
        val base = "https://moveongps.com"
        val camelJson = org.json.JSONObject(
            """{"status":1,"paymentUrl":"https://api.paystation.com.bd/checkout/DBILL-462-416"}"""
        )
        assertEquals(
            "https://api.paystation.com.bd/checkout/DBILL-462-416",
            com.example.data.GpswoxApiClient.extractPaymentUrlFromJson(camelJson, base)
        )

        val nestedJson = org.json.JSONObject(
            """{"status":1,"data":{"payStationUrl":"https://api.paystation.com.bd/checkout/DBILL-999-111"}}"""
        )
        assertEquals(
            "https://api.paystation.com.bd/checkout/DBILL-999-111",
            com.example.data.GpswoxApiClient.extractPaymentUrlFromJson(nestedJson, base)
        )

        val portalShellJson = org.json.JSONObject(
            """{"status":1,"redirect_url":"https://moveongps.com/objects"}"""
        )
        assertNull(com.example.data.GpswoxApiClient.extractPaymentUrlFromJson(portalShellJson, base))
    }

    @Test
    fun `resolveDirectApiPaymentGatewayOutcome resolves 1m, 1y, and 116-vehicle api_pay_bill directly and avoids objects redirect`() = kotlinx.coroutines.runBlocking {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/api/pay_bill") { exchange ->
                val query = exchange.requestURI.rawQuery.orEmpty()
                val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
                val payload = "$query&$body"
                val contentType = exchange.requestHeaders.getFirst("Content-Type").orEmpty()
                val (status, json) = when {
                    // Reject mixed scalar + array collision just like strict PHP controllers
                    body.contains("device_ids=") && body.contains("device_ids%5B%5D=") ->
                        500 to "<html>PHP TypeError</html>"
                    // Accept JSON body or CSV or pure array for multi-vehicle
                    contentType.contains("application/json") && body.contains("\"device_ids\":[") ->
                        200 to """{"status":1,"payment_url":"https://api.paystation.com.bd/checkout/DBILL-MULTI-JSON"}"""
                    body.contains("device_ids=") && body.contains("116") && !body.contains("device_ids%5B%5D=") ->
                        200 to """{"status":1,"payment_url":"https://api.paystation.com.bd/checkout/DBILL-MULTI-116"}"""
                    // Accept 1-year single vehicle
                    payload.contains("device_id=458") && payload.contains("months=12") ->
                        200 to """{"status":1,"url":"https://api.paystation.com.bd/checkout/DBILL-YEAR-458"}"""
                    // Accept 1-month single vehicle
                    payload.contains("device_id=458") && payload.contains("months=1") ->
                        200 to """\uFEFF{"status":1,"data":{"paymentUrl":"https://api.paystation.com.bd/checkout/DBILL-MONTH-458"}}"""
                    else ->
                        422 to """{"status":0,"message":"Unsupported billing request"}"""
                }
                val bytes = json.replace("\\uFEFF", "\uFEFF").toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.createContext("/payments/subscriptions") { exchange ->
                exchange.responseHeaders.add("Location", "http://127.0.0.1:${server.address.port}/objects")
                exchange.sendResponseHeaders(302, -1)
                exchange.close()
            }
            server.start()

            fun makeTestVehicle(id: Long, name: String, imei: String = "12345") = com.example.data.FleetVehicle(
                id = id,
                name = name,
                imei = imei,
                plateNumber = name,
                status = com.example.data.VehicleMotionStatus.Stopped,
                speedKmh = 0,
                latitude = 23.8,
                longitude = 90.4,
                courseDegrees = 0f,
                address = "",
                stopDuration = "",
                ignitionOn = false,
                todayMileageKm = 0.0,
                totalKm = 0.0,
                expirationDate = "2026-01-01",
                lastTime = "",
                isExpired = true
            )

            val base = "http://127.0.0.1:${server.address.port}"
            val apiClient = com.example.data.GpswoxApiClient()
            val single = listOf(makeTestVehicle(id = 458L, name = "Car 458", imei = "12345"))

            val monthOut = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "real_hash_123", single, 1)
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-MONTH-458", monthOut.url)
            assertTrue(monthOut.usedExternalGateway)

            val yearOut = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "real_hash_123", single, 12)
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-YEAR-458", yearOut.url)
            assertTrue(yearOut.usedExternalGateway)

            val bulk116 = (1L..116L).map { idx ->
                makeTestVehicle(id = idx, name = "Car $idx")
            }
            val bulkOut = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "real_hash_123", bulk116, 1)
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-MULTI-116", bulkOut.url)
            assertTrue(bulkOut.usedExternalGateway)

            // Verify portal web fallback does NOT return /payments/subscriptions -> /objects redirect when api/pay_bill exists
            val webBlocked = apiClient.resolvePortalWebPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "real_hash_123",
                vehicles = bulk116,
                periodMonths = 12,
                priorServerError = "Bulk rejected",
                allowPortalShellFallback = false
            )
            assertNull(webBlocked.url)
            assertEquals("Bulk rejected", webBlocked.serverError)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `resolvedPayBillStrategyByHost reuses winning strategy in 1 HTTP request across checkout retry and fast-aborts 429`() = kotlinx.coroutines.runBlocking {
        val payBillRequests = java.util.concurrent.atomic.AtomicInteger(0)
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/api/pay_bill") { exchange ->
                val count = payBillRequests.incrementAndGet()
                val query = exchange.requestURI.rawQuery.orEmpty()
                val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
                val payload = "$query&$body"
                val (status, json) = when {
                    payload.contains("trigger_rate_limit") ->
                        429 to """{"status":0,"message":"Too many requests"}"""
                    // Single vehicle 1y ONLY accepts duration_value=1&duration_type=years (Batch 2)
                    payload.contains("device_id=458") && payload.contains("duration_value=1") && payload.contains("duration_type=years") ->
                        200 to """{"status":1,"payment_url":"https://api.paystation.com.bd/checkout/DBILL-DUR-458-$count"}"""
                    // Multi vehicle ONLY accepts CSV device_ids=1,2,3 (Batch 1 concurrent race)
                    body.contains("device_ids=1%2C2%2C3") || body.contains("device_ids=1,2,3") ->
                        200 to """{"status":1,"payment_url":"https://api.paystation.com.bd/checkout/DBILL-CSV-$count"}"""
                    else ->
                        422 to """{"status":0,"message":"Unsupported params"}"""
                }
                val bytes = json.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()

            fun makeVehicle(id: Long) = com.example.data.FleetVehicle(
                id = id,
                name = "Car $id",
                imei = "IMEI$id",
                plateNumber = "P-$id",
                status = com.example.data.VehicleMotionStatus.Stopped,
                speedKmh = 0,
                latitude = 23.8,
                longitude = 90.4,
                courseDegrees = 0f,
                address = "",
                stopDuration = "",
                ignitionOn = false,
                todayMileageKm = 0.0,
                totalKm = 0.0,
                expirationDate = "2026-01-01",
                lastTime = "",
                isExpired = true
            )

            val base = "http://127.0.0.1:${server.address.port}"
            val apiClient = com.example.data.GpswoxApiClient()
            val single = listOf(makeVehicle(458L))
            val multi = listOf(makeVehicle(1L), makeVehicle(2L), makeVehicle(3L))

            // 1st single-vehicle 1y call discovers DURATION_VALUE_TYPE cleanly
            val y1 = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "hash_ok", single, 12)
            assertTrue(y1.url.orEmpty().contains("DBILL-DUR-458-"))
            assertTrue(y1.usedExternalGateway)

            // Clear payment URL cache (simulates checkout dismiss/retry) -> winning strategy MUST remain cached -> exactly 1 HTTP request!
            apiClient.clearResolvedPaymentCache()
            val beforeSingleRetry = payBillRequests.get()
            val y2 = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "hash_ok", single, 12)
            val afterSingleRetry = payBillRequests.get()
            assertEquals(1, afterSingleRetry - beforeSingleRetry)
            assertTrue(y2.url.orEmpty().contains("DBILL-DUR-458-"))

            // 1st multi-vehicle call discovers CSV in concurrent batch
            val m1 = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "hash_ok", multi, 1)
            assertTrue(m1.url.orEmpty().contains("DBILL-CSV-"))

            // Clear payment URL cache -> 2nd multi-vehicle call hits CSV directly in 1 HTTP request!
            apiClient.clearResolvedPaymentCache()
            val beforeMultiRetry = payBillRequests.get()
            val m2 = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "hash_ok", multi, 1)
            val afterMultiRetry = payBillRequests.get()
            assertEquals(1, afterMultiRetry - beforeMultiRetry)
            assertTrue(m2.url.orEmpty().contains("DBILL-CSV-"))

            // 429 rate-limit response sets abortFallback = true to avoid spamming web probes
            apiClient.clearResolvedPaymentCache()
            val rateLimited = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "trigger_rate_limit", single, 12)
            assertNull(rateLimited.url)
            assertTrue(rateLimited.abortFallback)
            assertTrue(rateLimited.payBillEndpointAvailable)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `payment resolver follows same-host checkout redirects and form POST 405 fallback to PayStation while blocking objects shell leaks`() = kotlinx.coroutines.runBlocking {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            server.createContext("/api/pay_bill") { exchange ->
                val query = exchange.requestURI.rawQuery.orEmpty()
                val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
                val payload = "$query&$body"
                val (status, headers, json) = when {
                    payload.contains("device_id=701") ->
                        Triple(
                            200,
                            emptyMap<String, String>(),
                            """{"status":1,"payment_url":"$base/payments/checkout?token=T701"}"""
                        )
                    payload.contains("device_id=702") && payload.contains("gateway=paystation") && payload.contains("months=1") ->
                        Triple(
                            200,
                            emptyMap<String, String>(),
                            """{"status":1,"html":"<script>window.location.href='https:\\u002F\\u002Fapi.paystation.com.bd\\u002Fcheckout\\u002FDBILL-702';</script>"}"""
                        )
                    payload.contains("device_id=703") && payload.contains("duration_months=1") ->
                        Triple(
                            200,
                            emptyMap<String, String>(),
                            """{"status":1,"payment_url":"https://api.paystation.com.bd/checkout/DBILL-COMPAT-703"}"""
                        )
                    else ->
                        Triple(
                            422,
                            emptyMap<String, String>(),
                            """{"status":0,"message":"Unsupported"}"""
                        )
                }
                headers.forEach { (k, v) -> exchange.responseHeaders.add(k, v) }
                val bytes = json.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.createContext("/payments/checkout") { exchange ->
                val query = exchange.requestURI.rawQuery.orEmpty()
                if (exchange.requestMethod.equals("POST", ignoreCase = true)) {
                    val empty = ByteArray(0)
                    exchange.sendResponseHeaders(405, empty.size.toLong())
                    exchange.responseBody.use { it.write(empty) }
                } else if (query.contains("token=T701") ||
                    (query.contains("gateway=paystation") && query.contains("months=12") && !query.contains("device_id=999"))
                ) {
                    exchange.responseHeaders.add("Location", "https://api.paystation.com.bd/checkout/DBILL-REDIRECT-$query")
                    exchange.sendResponseHeaders(302, -1)
                    exchange.close()
                } else {
                    exchange.responseHeaders.add("Location", "$base/objects")
                    exchange.sendResponseHeaders(302, -1)
                    exchange.close()
                }
            }
            server.createContext("/payments/subscriptions") { exchange ->
                if (exchange.requestURI.rawQuery.orEmpty().contains("device_id=888")) {
                    val html = """
                        <html><body>
                          <form action="/payments/checkout" method="POST">
                            <input type="hidden" name="gateway" value="paystation">
                            <select name="months"><option value="12">12 Months</option></select>
                          </form>
                        </body></html>
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "text/html")
                    exchange.sendResponseHeaders(200, html.size.toLong())
                    exchange.responseBody.use { it.write(html) }
                } else {
                    exchange.responseHeaders.add("Location", "$base/objects")
                    exchange.sendResponseHeaders(302, -1)
                    exchange.close()
                }
            }
            server.createContext("/objects") { exchange ->
                val html = """
                    <html><body>
                      <a href="$base/payments/subscriptions">Subscriptions</a>
                    </body></html>
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "text/html")
                exchange.sendResponseHeaders(200, html.size.toLong())
                exchange.responseBody.use { it.write(html) }
            }
            server.start()

            fun makeVehicle(id: Long) = com.example.data.FleetVehicle(
                id = id,
                name = "Car $id",
                imei = "IMEI$id",
                plateNumber = "P-$id",
                status = com.example.data.VehicleMotionStatus.Stopped,
                speedKmh = 0,
                latitude = 23.8,
                longitude = 90.4,
                courseDegrees = 0f,
                address = "",
                stopDuration = "",
                ignitionOn = false,
                todayMileageKm = 0.0,
                totalKm = 0.0,
                expirationDate = "2026-01-01",
                lastTime = "",
                isExpired = true
            )

            val apiClient = com.example.data.GpswoxApiClient()

            // 1. Same-host payment_url returned by api/pay_bill is followed cleanly to PayStation
            val out701 = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "real_hash_ok", listOf(makeVehicle(701L)), 1)
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-REDIRECT-token=T701", out701.url)
            assertTrue(out701.usedExternalGateway)

            // 2. gateway=paystation mode + \u002F escaped URL inside JSON resolves cleanly
            val out702 = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "real_hash_ok", listOf(makeVehicle(702L)), 1)
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-702", out702.url)
            assertTrue(out702.usedExternalGateway)

            // 3. FULL_COMPAT duration_months=1 mode works cleanly
            val out703 = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "real_hash_ok", listOf(makeVehicle(703L)), 1)
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-COMPAT-703", out703.url)
            assertTrue(out703.usedExternalGateway)

            // 4. POST -> 405 on /payments/checkout retries via GET with form fields and resolves to PayStation
            val out888 = apiClient.resolvePortalWebPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "real_hash_ok",
                vehicles = listOf(makeVehicle(888L)),
                periodMonths = 12,
                allowPortalShellFallback = false
            )
            assertTrue(out888.url.orEmpty().startsWith("https://api.paystation.com.bd/checkout/DBILL-REDIRECT-"))
            assertTrue(out888.usedExternalGateway)

            // 5. allowPortalShellFallback = false + 302 to /objects NEVER returns /payments/subscriptions or /objects
            val blocked = apiClient.resolvePortalWebPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "real_hash_ok",
                vehicles = listOf(makeVehicle(999L)),
                periodMonths = 1,
                allowPortalShellFallback = false
            )
            assertNull(blocked.url)

            // 6. verifyAndResolveSameHostCheckoutUrl catches /objects redirect before WebView ever loads
            val verifiedBlocked = apiClient.verifyAndResolveSameHostCheckoutUrl(
                gatewayUrl = base,
                candidateUrl = "$base/payments/subscriptions",
                vehicles = listOf(makeVehicle(999L)),
                periodMonths = 1
            )
            assertTrue(verifiedBlocked is com.example.data.GpswoxApiClient.SameHostCheckoutResolution.BlockedPortalShell)

            val verifiedExt = apiClient.verifyAndResolveSameHostCheckoutUrl(
                gatewayUrl = base,
                candidateUrl = "$base/payments/checkout?token=T701",
                vehicles = listOf(makeVehicle(701L)),
                periodMonths = 1
            )
            assertEquals(
                com.example.data.GpswoxApiClient.SameHostCheckoutResolution.ResolvedUrl(
                    url = "https://api.paystation.com.bd/checkout/DBILL-REDIRECT-token=T701",
                    isExternalGateway = true
                ),
                verifiedExt
            )
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `all-vehicles 55-car bulk billing resolves via device_id array, devices+paystation, and web checkout with params preserved`() = kotlinx.coroutines.runBlocking {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            server.createContext("/api/pay_bill") { exchange ->
                val query = exchange.requestURI.rawQuery.orEmpty()
                val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
                val payload = "$query&$body"
                val decoded = java.net.URLDecoder.decode(payload, "UTF-8")
                val has55DeviceIdArray = decoded.contains("device_id[]=1") && decoded.contains("device_id[]=55")
                val has55DevicesPaystation = decoded.contains("devices[]=1") &&
                    decoded.contains("devices[]=55") &&
                    decoded.contains("gateway=paystation")

                val (status, json) = when {
                    decoded.contains("user_api_hash=hash_arr") && has55DeviceIdArray ->
                        200 to """{"status":1,"payment_url":"https://api.paystation.com.bd/checkout/DBILL-BULK-ARR-55"}"""
                    decoded.contains("user_api_hash=hash_gw") && has55DevicesPaystation ->
                        200 to """{"status":1,"payment_url":"https://api.paystation.com.bd/checkout/DBILL-BULK-GW-55"}"""
                    else ->
                        422 to """{"status":0,"message":"Unsupported bulk params"}"""
                }
                val bytes = json.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.createContext("/payments/checkout") { exchange ->
                val query = exchange.requestURI.rawQuery.orEmpty()
                val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
                val decoded = java.net.URLDecoder.decode("$query&$body", "UTF-8")
                val hasAll55 = (decoded.contains("device_ids=1,2,3") && decoded.contains(",54,55")) ||
                    (decoded.contains("devices[]=1") && decoded.contains("devices[]=55"))
                if (hasAll55 && decoded.contains("months=12") && decoded.contains("gateway=paystation")) {
                    exchange.responseHeaders.add("Location", "https://api.paystation.com.bd/checkout/DBILL-WEB-ALL-55")
                    exchange.sendResponseHeaders(302, -1)
                    exchange.close()
                } else {
                    exchange.responseHeaders.add("Location", "$base/objects")
                    exchange.sendResponseHeaders(302, -1)
                    exchange.close()
                }
            }
            server.createContext("/objects") { exchange ->
                val html = "<html><body><div id=\"map\"></div></body></html>".toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "text/html")
                exchange.sendResponseHeaders(200, html.size.toLong())
                exchange.responseBody.use { it.write(html) }
            }
            server.start()

            val fleet55 = (1L..55L).map { id ->
                com.example.data.FleetVehicle(
                    id = id,
                    name = "Car $id",
                    imei = "IMEI$id",
                    plateNumber = "P-$id",
                    status = com.example.data.VehicleMotionStatus.Stopped,
                    speedKmh = 0,
                    latitude = 23.8,
                    longitude = 90.4,
                    courseDegrees = 0f,
                    address = "",
                    stopDuration = "",
                    ignitionOn = false,
                    todayMileageKm = 0.0,
                    totalKm = 0.0,
                    expirationDate = "2026-01-01",
                    lastTime = "",
                    isExpired = true
                )
            }

            val apiClient = com.example.data.GpswoxApiClient()

            // 1. Direct API bulk via device_id[]
            val outArr = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "hash_arr", fleet55, 1)
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-BULK-ARR-55", outArr.url)
            assertTrue(outArr.usedExternalGateway)

            // 2. Direct API bulk via devices[] + gateway=paystation
            apiClient.clearResolvedPaymentCache()
            val outGw = apiClient.resolveDirectApiPaymentGatewayOutcome(base, "hash_gw", fleet55, 12)
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-BULK-GW-55", outGw.url)
            assertTrue(outGw.usedExternalGateway)

            // 3. Web checkout preserves all 55 vehicles (>10 vehicles) and resolves directly to PayStation
            apiClient.clearResolvedPaymentCache()
            val outWeb = apiClient.resolvePortalWebPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "hash_web",
                vehicles = fleet55,
                periodMonths = 12,
                allowPortalShellFallback = false
            )
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-WEB-ALL-55", outWeb.url)
            assertTrue(outWeb.usedExternalGateway)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `1-year pay bill discovers yearly plan_id and sends yearly parameters on round 1 so server does not charge 1-month amount`() = kotlinx.coroutines.runBlocking {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            server.createContext("/api/get_user_data") { exchange ->
                // Returns account default rate (150 BDT/month) WITHOUT plans array
                val json = """{"status":1,"user":{"email":"u@test.com","plan":{"id":1,"title":"1 Month","price":150}}}""".toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, json.size.toLong())
                exchange.responseBody.use { it.write(json) }
            }
            server.createContext("/api/get_device_plans") { exchange ->
                val json = """
                    {
                      "status": 1,
                      "items": [
                        {"id": 11, "title": "1 Month Monthly", "duration_type": "months", "duration_value": 1, "price": 150},
                        {"id": 22, "title": "1 Year Annual", "duration_type": "years", "duration_value": 1, "price": 1500}
                      ]
                    }
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, json.size.toLong())
                exchange.responseBody.use { it.write(json) }
            }
            server.createContext("/api/pay_bill") { exchange ->
                val query = exchange.requestURI.rawQuery.orEmpty()
                val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
                val decoded = java.net.URLDecoder.decode("$query&$body", "UTF-8")
                // Simulate real GPSWOX bug: if only months=12 is sent WITHOUT plan_id=22 / duration_type=years / yearly=1, server defaults to 150 BDT!
                val isTrueYearlyRequest = decoded.contains("plan_id=22") &&
                    decoded.contains("duration_type=years") &&
                    decoded.contains("duration_value=1") &&
                    decoded.contains("yearly=1")
                val checkoutUrl = if (isTrueYearlyRequest) {
                    "https://api.paystation.com.bd/checkout/DBILL-YEARLY-1500BDT"
                } else {
                    "https://api.paystation.com.bd/checkout/DBILL-MONTHLY-150BDT"
                }
                val bytes = """{"status":1,"payment_url":"$checkoutUrl"}""".toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()

            val vehicle = com.example.data.FleetVehicle(
                id = 462L,
                name = "01339905052",
                imei = "353612098765432",
                plateNumber = "DM-462",
                status = com.example.data.VehicleMotionStatus.Stopped,
                speedKmh = 0,
                latitude = 23.8,
                longitude = 90.4,
                courseDegrees = 0f,
                address = "",
                stopDuration = "",
                ignitionOn = false,
                todayMileageKm = 0.0,
                totalKm = 0.0,
                expirationDate = "2026-01-01",
                lastTime = "",
                isExpired = true
            )

            val apiClient = com.example.data.GpswoxApiClient()
            // Even when fetchBillingRatesResult returns 150 from get_user_data, it must ALSO discover plan_id=22 for 1y
            val rates = apiClient.fetchBillingRatesResult(base, "hash_plan_test", listOf(vehicle))
            assertEquals(150.0, rates.accountDefaultRate ?: -1.0, 0.01)

            // 1 Year MUST NOT hit MINIMAL_MONTHS 150 BDT invoice; it must resolve 1500 BDT yearly invoice on Round 1!
            val yearlyOutcome = apiClient.resolveDirectApiPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "hash_plan_test",
                vehicles = listOf(vehicle),
                periodMonths = 12
            )
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-YEARLY-1500BDT", yearlyOutcome.url)

            // 1 Month MUST resolve 150 BDT monthly invoice
            val monthlyOutcome = apiClient.resolveDirectApiPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "hash_plan_test",
                vehicles = listOf(vehicle),
                periodMonths = 1
            )
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-MONTHLY-150BDT", monthlyOutcome.url)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `1-year pay bill rejects HTTP 200 1-month invoice and recovers yearly invoice via singular yearly params or web fallback`() = kotlinx.coroutines.runBlocking {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            server.createContext("/api/pay_bill") { exchange ->
                val query = exchange.requestURI.rawQuery.orEmpty()
                val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
                val decoded = java.net.URLDecoder.decode("$query&$body", "UTF-8")
                // Server ignores duration_type=years and returns a 1-month 150 BDT invoice JSON unless duration_type=year & period=yearly is sent!
                val json = if (decoded.contains("duration_type=year") && decoded.contains("period=yearly")) {
                    """{"status":1,"amount":"1440.00","months":12,"payment_url":"https://api.paystation.com.bd/checkout/DBILL-SINGULAR-1Y"}"""
                } else {
                    """{"status":1,"amount":"150.00","months":1,"payment_url":"https://api.paystation.com.bd/checkout/DBILL-WRONG-1M"}"""
                }
                val bytes = json.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()

            val vehicle = com.example.data.FleetVehicle(
                id = 462L,
                name = "01339905052",
                imei = "353612098765432",
                plateNumber = "DM-462",
                status = com.example.data.VehicleMotionStatus.Stopped,
                speedKmh = 0,
                latitude = 23.8,
                longitude = 90.4,
                courseDegrees = 0f,
                address = "",
                stopDuration = "",
                ignitionOn = false,
                todayMileageKm = 0.0,
                totalKm = 0.0,
                expirationDate = "2026-01-01",
                lastTime = "",
                isExpired = true,
                monthlyBillAmount = 150.0
            )

            val apiClient = com.example.data.GpswoxApiClient()
            val outcome = apiClient.resolveDirectApiPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "hash_mismatch_test",
                vehicles = listOf(vehicle),
                periodMonths = 12,
                expectedMonthlyTotal = 150.0
            )
            // Must reject DBILL-WRONG-1M (BDT 150) and accept DBILL-SINGULAR-1Y (BDT 1440)
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-SINGULAR-1Y", outcome.url)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `when api pay_bill always generates 1-month invoice, yearly flow triggers web fallback and builds PayStation SPA guard JS`() = kotlinx.coroutines.runBlocking {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            server.createContext("/api/pay_bill") { exchange ->
                exchange.requestBody.readBytes()
                val bytes = """{"status":1,"amount":"150.00","payment_url":"https://api.paystation.com.bd/checkout/DBILL-STUCK-1M"}"""
                    .toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.createContext("/payments/subscriptions") { exchange ->
                val html = """
                    <html><body>
                      <form action="/payments/checkout" method="POST">
                        <input type="hidden" name="gateway" value="paystation">
                        <label><input type="radio" name="plan_id" value="1"> 1 Month</label>
                        <label><input type="radio" name="plan_id" value="2"> 1 Year Annual</label>
                        <button type="submit">Pay</button>
                      </form>
                    </body></html>
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "text/html")
                exchange.sendResponseHeaders(200, html.size.toLong())
                exchange.responseBody.use { it.write(html) }
            }
            server.createContext("/payments/checkout") { exchange ->
                val query = exchange.requestURI.rawQuery.orEmpty()
                val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
                val decoded = java.net.URLDecoder.decode("$query&$body", "UTF-8")
                if (decoded.contains("plan_id=2") && decoded.contains("months=12")) {
                    val bytes = """{"status":1,"amount":"1440.00","payment_url":"https://api.paystation.com.bd/checkout/DBILL-WEB-YEARLY-1440"}"""
                        .toByteArray(Charsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                } else {
                    val bytes = """{"status":1,"amount":"150.00","payment_url":"https://api.paystation.com.bd/checkout/DBILL-WEB-1M"}"""
                        .toByteArray(Charsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
            }
            server.start()

            val vehicle = com.example.data.FleetVehicle(
                id = 462L,
                name = "01339905052",
                imei = "353612098765432",
                plateNumber = "DM-462",
                status = com.example.data.VehicleMotionStatus.Stopped,
                speedKmh = 0,
                latitude = 23.8,
                longitude = 90.4,
                courseDegrees = 0f,
                address = "",
                stopDuration = "",
                ignitionOn = false,
                todayMileageKm = 0.0,
                totalKm = 0.0,
                expirationDate = "2026-01-01",
                lastTime = "",
                isExpired = true,
                monthlyBillAmount = 150.0
            )

            val apiClient = com.example.data.GpswoxApiClient()
            val apiOutcome = apiClient.resolveDirectApiPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "hash_fallback_test",
                vehicles = listOf(vehicle),
                periodMonths = 12,
                expectedMonthlyTotal = 150.0
            )
            assertNull(apiOutcome.url)
            assertTrue(apiOutcome.monthlyMismatchDetected)

            val webOutcome = apiClient.resolvePortalWebPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "hash_fallback_test",
                vehicles = listOf(vehicle),
                periodMonths = 12,
                priorServerError = null,
                allowPortalShellFallback = true,
                expectedMonthlyTotal = 150.0
            )
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-WEB-YEARLY-1440", webOutcome.url)

            val spaGuardJs = com.example.ui.screens.buildPayStationAmountCheckJs(150.0)
            assertTrue(spaGuardJs.contains("var threshold = 375.0;"))
            assertTrue(spaGuardJs.contains("onYearlyAmountMismatch"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `multi-vehicle 1-year pay bill rejects 1-month mismatch and resolves combined yearly checkout URL`() = kotlinx.coroutines.runBlocking {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            server.createContext("/api/pay_bill") { exchange ->
                val query = exchange.requestURI.rawQuery.orEmpty()
                val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
                val decoded = java.net.URLDecoder.decode("$query&$body", "UTF-8")
                val hasBothDevices = decoded.contains("devices[]=101") && decoded.contains("devices[]=102")
                val isCleanYearly = decoded.contains("duration_type=months") && decoded.contains("duration_value=12") && decoded.contains("months=12")
                val json = if (hasBothDevices && isCleanYearly) {
                    """{"status":1,"amount":"2880.00","months":12,"payment_url":"https://api.paystation.com.bd/checkout/DBILL-MULTI-2Y"}"""
                } else {
                    """{"status":1,"amount":"300.00","months":1,"payment_url":"https://api.paystation.com.bd/checkout/DBILL-MULTI-1M"}"""
                }
                val bytes = json.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()

            fun makeVehicle(id: Long, name: String) = com.example.data.FleetVehicle(
                id = id,
                name = name,
                imei = "3536120987654$id",
                plateNumber = "DM-$id",
                status = com.example.data.VehicleMotionStatus.Stopped,
                speedKmh = 0,
                latitude = 23.8,
                longitude = 90.4,
                courseDegrees = 0f,
                address = "",
                stopDuration = "",
                ignitionOn = false,
                todayMileageKm = 0.0,
                totalKm = 0.0,
                expirationDate = "2026-01-01",
                lastTime = "",
                isExpired = true,
                monthlyBillAmount = 150.0
            )

            val vehicles = listOf(makeVehicle(101L, "Car A"), makeVehicle(102L, "Car B"))
            val apiClient = com.example.data.GpswoxApiClient()
            val outcome = apiClient.resolveDirectApiPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "hash_multi_1y",
                vehicles = vehicles,
                periodMonths = 12,
                expectedMonthlyTotal = 300.0
            )
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-MULTI-2Y", outcome.url)
            assertTrue(outcome.usedExternalGateway)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `excludeAttemptKeys skips blind 1-month winner and steps cleanly to next yearly parameter grammar plus multi ids array`() = kotlinx.coroutines.runBlocking {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            server.createContext("/api/pay_bill") { exchange ->
                val query = exchange.requestURI.rawQuery.orEmpty()
                val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
                val decoded = java.net.URLDecoder.decode("$query&$body", "UTF-8")
                // Simulate blind PayStation URL (no amount in JSON):
                // - YEARLY_CLEAN_MONTHS (duration_value=12) returns blind 1M URL
                // - YEARLY_EXPLICIT (duration=year & duration_value=1) returns blind 1M URL
                // - YEARLY_SINGULAR_TEXT (duration_type=year & period=yearly) returns true 1Y URL
                // - Multi-vehicle via ids[]=101&ids[]=102 returns bulk URL
                val checkoutUrl = when {
                    decoded.contains("ids[]=101") && decoded.contains("ids[]=102") ->
                        "https://api.paystation.com.bd/checkout/DBILL-BULK-IDS-ARR"
                    decoded.contains("duration_type=year") && decoded.contains("period=yearly") ->
                        "https://api.paystation.com.bd/checkout/DBILL-TRUE-1Y-SINGULAR"
                    decoded.contains("duration=year") && decoded.contains("duration_value=1") ->
                        "https://api.paystation.com.bd/checkout/DBILL-BLIND-1M-EXPLICIT"
                    else ->
                        "https://api.paystation.com.bd/checkout/DBILL-BLIND-1M-CLEAN"
                }
                val bytes = """{"status":1,"payment_url":"$checkoutUrl"}""".toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()

            fun makeVehicle(id: Long, name: String) = com.example.data.FleetVehicle(
                id = id,
                name = name,
                imei = "3536120987654$id",
                plateNumber = "DM-$id",
                status = com.example.data.VehicleMotionStatus.Stopped,
                speedKmh = 0,
                latitude = 23.8,
                longitude = 90.4,
                courseDegrees = 0f,
                address = "",
                stopDuration = "",
                ignitionOn = false,
                todayMileageKm = 0.0,
                totalKm = 0.0,
                expirationDate = "2026-01-01",
                lastTime = "",
                isExpired = true,
                monthlyBillAmount = 150.0
            )

            val v1 = makeVehicle(101L, "Car A")
            val v2 = makeVehicle(102L, "Car B")
            val apiClient = com.example.data.GpswoxApiClient()

            // Initial call wins with YEARLY_CLEAN_MONTHS
            val first = apiClient.resolveDirectApiPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "hash_retry_loop",
                vehicles = listOf(v1),
                periodMonths = 12,
                expectedMonthlyTotal = 150.0
            )
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-BLIND-1M-CLEAN", first.url)
            assertTrue(first.winningAttemptKey.orEmpty().startsWith("YEARLY_CLEAN_MONTHS:"))

            // Retry #1 excluding YEARLY_CLEAN_MONTHS steps cleanly to YEARLY_EXPLICIT
            val excluded1 = setOf(first.winningAttemptKey!!, "MODE:YEARLY_CLEAN_MONTHS")
            val second = apiClient.resolveDirectApiPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "hash_retry_loop",
                vehicles = listOf(v1),
                periodMonths = 12,
                expectedMonthlyTotal = 150.0,
                excludeAttemptKeys = excluded1
            )
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-BLIND-1M-EXPLICIT", second.url)
            assertTrue(second.winningAttemptKey.orEmpty().startsWith("YEARLY_EXPLICIT:"))

            // Retry #2 excluding both YEARLY_CLEAN_MONTHS & YEARLY_EXPLICIT hits YEARLY_SINGULAR_TEXT (1Y!)
            val excluded2 = excluded1 + setOf(second.winningAttemptKey!!, "MODE:YEARLY_EXPLICIT")
            val third = apiClient.resolveDirectApiPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "hash_retry_loop",
                vehicles = listOf(v1),
                periodMonths = 12,
                expectedMonthlyTotal = 150.0,
                excludeAttemptKeys = excluded2
            )
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-TRUE-1Y-SINGULAR", third.url)

            // Multi-vehicle resolves via ids[] array cleanly
            apiClient.clearPaymentUrlCache()
            val bulkIds = apiClient.resolveDirectApiPaymentGatewayOutcome(
                gatewayUrl = base,
                apiHash = "hash_multi_ids",
                vehicles = listOf(v1, v2),
                periodMonths = 1
            )
            assertEquals("https://api.paystation.com.bd/checkout/DBILL-BULK-IDS-ARR", bulkIds.url)
        } finally {
            server.stop(0)
        }
    }
}






