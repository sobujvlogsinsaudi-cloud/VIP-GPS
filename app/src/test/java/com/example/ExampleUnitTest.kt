package com.example

import com.example.data.AppTelemetryMonitor
import com.example.data.CrashLogEntry
import com.example.data.DeviceTelemetryState
import com.example.data.FleetVehicle
import com.example.data.GpsTrackLog
import com.example.data.GpswoxApiClient
import com.example.data.PRIMARY_PORTAL_URL
import com.example.data.PerformanceSnapshot
import com.example.data.PerformanceUtils
import com.example.data.PlaybackPoint
import com.example.data.SavedPortal
import com.example.data.UiState
import com.example.data.UserTrackerConfig
import com.example.data.VehicleMotionStatus
import com.example.data.defaultBookmarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class ExampleUnitTest {

    @Test
    fun `firestore entity defaults match blueprint schema`() {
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
    fun `default bookmarks contain primary moveon portal`() {
        val defaults = defaultBookmarks()
        assertEquals(1, defaults.size)
        assertTrue(defaults.first().isPrimary)
        assertEquals(PRIMARY_PORTAL_URL, defaults.first().url)
    }

    @Test
    fun `telemetry and ui states construct cleanly`() {
        val active = DeviceTelemetryState.Active(
            latitude = 23.8103,
            longitude = 90.4125,
            altitudeMeters = 12.0,
            speedMps = 10f,
            bearingDegrees = 90f,
            accuracyMeters = 5f,
            timestampMillis = 1_700_000_000_000L,
            provider = "gps"
        )
        assertEquals("gps", active.provider)
        val uiState: UiState<List<GpsTrackLog>> = UiState.Success(emptyList())
        assertTrue(uiState is UiState.Success)
    }

    @Test
    fun `address validation and distance parsing handle edge cases`() {
        assertFalse(GpswoxApiClient.isValidAddressString("-"))
        assertFalse(GpswoxApiClient.isValidAddressString("  ---  "))
        assertFalse(GpswoxApiClient.isValidAddressString("null"))
        assertTrue(GpswoxApiClient.isValidAddressString("Mirpur Road, Dhaka"))
        assertTrue(GpswoxApiClient.isCoordinateOnlyAddress("23.81030, 90.41250"))
        assertFalse(GpswoxApiClient.isCoordinateOnlyAddress("Banani, Dhaka"))

        assertEquals(24.5, GpswoxApiClient.parseDistanceStringKm("24.5 km") ?: -1.0, 0.01)
        assertEquals(0.45, GpswoxApiClient.parseDistanceStringKm("450 m") ?: -1.0, 0.01)
        assertEquals(1812.0, GpswoxApiClient.parseDistanceStringKm("1,812 km") ?: -1.0, 0.01)

        val dist = GpswoxApiClient.computePathDistanceKm(
            listOf(
                PlaybackPoint(23.8103, 90.4125, 30, "10:00"),
                PlaybackPoint(23.8203, 90.4125, 35, "10:05")
            )
        )
        assertTrue(dist > 1.0 && dist < 1.3)
    }

    private fun testVehicle(
        id: Long,
        name: String,
        onlineStatus: String = "ack",
        isActive: Boolean = true,
        isExpired: Boolean = false
    ) = com.example.data.FleetVehicle(
        id = id,
        name = name,
        imei = "35900000000000$id",
        plateNumber = "DM-$id",
        status = com.example.data.VehicleMotionStatus.Stopped,
        speedKmh = 0,
        latitude = 23.8103,
        longitude = 90.4125,
        courseDegrees = 0f,
        address = "Dhaka",
        stopDuration = "10m",
        ignitionOn = false,
        todayMileageKm = 0.0,
        totalKm = 100.0,
        expirationDate = "2028-12-31",
        lastTime = "2026-11-28 10:00:00",
        onlineStatus = onlineStatus,
        isActive = isActive,
        isExpired = isExpired
    )

    @Test
    fun `vehicle offline expired and inactive classification works accurately`() {
        val nowMillis = 1_750_000_000_000L // 2025-06-15 approx

        assertTrue(GpswoxApiClient.isExpirationDatePast("2024-01-10 00:00:00", nowMillis))
        assertFalse(GpswoxApiClient.isExpirationDatePast("2028-12-31 23:59:59", nowMillis))
        assertFalse(GpswoxApiClient.isExpirationDatePast("-", nowMillis))

        val offlineVehicle = testVehicle(
            id = 1L,
            name = "CNG-01",
            onlineStatus = "offline",
            isActive = true,
            isExpired = false
        )
        assertTrue(offlineVehicle.isOffline)
        assertFalse(offlineVehicle.isExpired)
        assertFalse(offlineVehicle.isInactive)

        val expiredVehicle = testVehicle(
            id = 2L,
            name = "CNG-02",
            onlineStatus = "offline",
            isActive = true,
            isExpired = true
        )
        assertTrue(expiredVehicle.isExpired)
        assertFalse(expiredVehicle.isOffline)
        assertFalse(expiredVehicle.isInactive)

        val inactiveVehicle = testVehicle(
            id = 3L,
            name = "CNG-03",
            onlineStatus = "offline",
            isActive = false,
            isExpired = false
        )
        assertTrue(inactiveVehicle.isInactive)
        assertFalse(inactiveVehicle.isOffline)
        assertFalse(inactiveVehicle.isExpired)
    }

    @Test
    fun `vehicle icon types alert rules and overrides behave as expected`() {
        assertEquals(21, com.example.data.VehicleIconType.entries.size)
        assertEquals(com.example.data.VehicleIconType.Car, com.example.data.VehicleIconType.fromKey("unknown_key"))
        assertEquals(com.example.data.VehicleIconType.Ambulance, com.example.data.VehicleIconType.fromKey("ambulance"))
        assertEquals(com.example.data.VehicleIconType.EasyBike, com.example.data.VehicleIconType.fromKey("EASY_BIKE"))
        assertEquals(com.example.data.VehicleIconType.SportsBike, com.example.data.VehicleIconType.fromKey("sports_bike"))
        assertEquals(com.example.data.VehicleIconType.Cycle, com.example.data.VehicleIconType.fromKey("cycle"))
        assertEquals(com.example.data.VehicleIconType.Police, com.example.data.VehicleIconType.fromKey("police"))

        val defaultRule = com.example.data.VehicleAlertRule()
        assertEquals(0, defaultRule.speedLimitKmh)
        assertFalse(defaultRule.engineOnOffAlert)
        assertFalse(defaultRule.parkingModeEnabled)
        assertNull(defaultRule.parkingAnchorLat)

        val rule = com.example.data.VehicleAlertRule(
            speedLimitKmh = 80,
            engineOnOffAlert = true,
            parkingModeEnabled = true,
            parkingAnchorLat = 23.8103,
            parkingAnchorLng = 90.4125
        )
        assertEquals(80, rule.speedLimitKmh)
        assertTrue(rule.engineOnOffAlert)
        assertTrue(rule.parkingModeEnabled)

        val override = com.example.data.VehicleCustomOverride(
            customName = "Dhaka Metro 11",
            iconTypeKey = "cng",
            customOdometerKm = 5596.0,
            engineLocked = true
        )
        assertEquals("Dhaka Metro 11", override.customName)
        assertEquals("cng", override.iconTypeKey)
        assertEquals(5596.0, override.customOdometerKm ?: 0.0, 0.01)
        assertEquals(true, override.engineLocked)

        val vehicle = testVehicle(id = 99L, name = "01709697201").copy(
            groupName = "Ungrouped",
            iconTypeKey = "cng",
            carBatteryLabel = "Connected",
            deviceBatteryPercent = "100%",
            engineLocked = false
        )
        assertEquals("Ungrouped", vehicle.groupName)
        assertEquals("cng", vehicle.iconTypeKey)
        assertEquals("Connected", vehicle.carBatteryLabel)
        assertEquals("100%", vehicle.deviceBatteryPercent)
        assertEquals(false, vehicle.engineLocked)
    }

    @Test
    fun `pay bill button appears only within 3 days before expiration or when expired`() {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val refMillis = fmt.parse("2026-11-29")!!.time

        val fourDaysLeft = testVehicle(id = 10L, name = "V4").copy(expirationDate = "2026-12-03 02:15:00")
        assertEquals(4L, GpswoxApiClient.computeDaysUntilExpiry(fourDaysLeft.expirationDate, refMillis))
        assertFalse(GpswoxApiClient.isWithinPayBillWindow(fourDaysLeft, refMillis))

        val threeDaysLeft = testVehicle(id = 11L, name = "V3").copy(expirationDate = "2026-12-02 23:59:59")
        assertEquals(3L, GpswoxApiClient.computeDaysUntilExpiry(threeDaysLeft.expirationDate, refMillis))
        assertTrue(GpswoxApiClient.isWithinPayBillWindow(threeDaysLeft, refMillis))

        val todayExpires = testVehicle(id = 12L, name = "V0").copy(expirationDate = "2026-11-29 18:00:00")
        assertTrue(GpswoxApiClient.isWithinPayBillWindow(todayExpires, refMillis))

        val pastExpired = testVehicle(id = 13L, name = "V-1").copy(expirationDate = "2026-11-25 00:00:00")
        assertTrue(GpswoxApiClient.isWithinPayBillWindow(pastExpired, refMillis))

        val flaggedExpired = testVehicle(id = 14L, name = "VExp", isExpired = true).copy(expirationDate = null)
        assertTrue(GpswoxApiClient.isWithinPayBillWindow(flaggedExpired, refMillis))

        val activeNoDate = testVehicle(id = 15L, name = "VActive").copy(expirationDate = null)
        assertFalse(GpswoxApiClient.isWithinPayBillWindow(activeNoDate, refMillis))
    }

    @Test
    fun `renewal date formatter and due bill months computation match expected output`() {
        assertEquals("23 Jul 2026", GpswoxApiClient.formatExpiredDateDdMmmYyyy("2026-07-23 12:00:00"))
        assertEquals("29 Jul 2026", GpswoxApiClient.formatExpiredDateDdMmmYyyy("2026-07-29"))
        assertNull(GpswoxApiClient.formatExpiredDateDdMmmYyyy("0000-00-00 00:00:00"))

        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val refMillis = fmt.parse("2026-12-01")!!.time
        assertEquals(4L, GpswoxApiClient.computeDueBillMonths("2026-08-15", refMillis))
        assertEquals(1L, GpswoxApiClient.computeDueBillMonths("2026-11-25", refMillis))
        assertNull(GpswoxApiClient.computeDueBillMonths("2026-12-20", refMillis))
    }

    @Test
    fun `playback timeline summary preserves idle duration and trip stop segments`() {
        val trip = com.example.data.PlaybackTripSegment(
            distanceKm = 3.42,
            maxSpeedKmh = 41,
            startTime = "8:12:00 AM - 29 Nov 2026",
            endTime = "8:18:25 AM - 29 Nov 2026",
            durationLabel = "6m 25s",
            startIndex = 0,
            endIndex = 12
        )
        val stop = com.example.data.PlaybackStopSegment(
            stopNumber = 1,
            latitude = 23.7945,
            longitude = 90.4152,
            startTime = "8:18:25 AM - 29 Nov 2026",
            endTime = "8:56:33 AM - 29 Nov 2026",
            durationLabel = "38m 08s",
            engineOnLabel = "engine on 4m",
            startIndex = 13,
            endIndex = 48
        )
        val summary = com.example.data.VehiclePlaybackSummary(
            deviceId = 101L,
            deviceName = "Covered van 3",
            distanceLabel = "10.2 km",
            topSpeedKmh = 44,
            moveDuration = "19min",
            stopDuration = "2h 53min",
            points = listOf(
                PlaybackPoint(23.7900, 90.4100, 32, "2026-11-29 08:12:00", engineOn = true),
                PlaybackPoint(23.7945, 90.4152, 0, "2026-11-29 08:18:25", engineOn = true)
            ),
            idleDuration = "16m",
            segments = listOf(trip, stop)
        )
        assertEquals("16m", summary.idleDuration)
        assertEquals(2, summary.segments.size)
        assertTrue(summary.segments[0] is com.example.data.PlaybackTripSegment)
        assertTrue(summary.segments[1] is com.example.data.PlaybackStopSegment)
        assertEquals("engine on 4m", (summary.segments[1] as com.example.data.PlaybackStopSegment).engineOnLabel)
    }

    @Test
    fun `whatsapp support message and url include vehicle id user id phone and support number`() {
        assertEquals("01721197074", com.example.ui.screens.SUPPORT_WHATSAPP_NUMBER_LOCAL)
        assertEquals("8801721197074", com.example.ui.screens.SUPPORT_WHATSAPP_NUMBER_E164)

        val extractedFromAccount = com.example.ui.screens.extractSupportPhoneCandidate("8801712345678", "Toyota Axio")
        assertEquals("01712345678", extractedFromAccount)

        val extractedFromVehicleName = com.example.ui.screens.extractSupportPhoneCandidate("demo", "01709697201")
        assertEquals("01709697201", extractedFromVehicleName)

        val vehicle = testVehicle(id = 458L, name = "Toyota Axio")
        val msg = com.example.ui.screens.buildWhatsAppSupportMessage(
            accountIdentifier = "demo_user",
            userPhoneNumber = "01811223344",
            vehicle = vehicle
        )
        assertTrue(msg.contains("User ID / Account: demo_user"))
        assertTrue(msg.contains("Phone Number: 01811223344"))
        assertTrue(msg.contains("Vehicle ID: 458"))
        assertTrue(msg.contains("Vehicle Name: Toyota Axio"))

        val url = com.example.ui.screens.buildWhatsAppSupportUrl(msg)
        assertTrue(url.startsWith("https://wa.me/8801721197074?text="))
        assertTrue(url.contains("458"))
        assertTrue(url.contains("01811223344"))
        assertFalse(url.contains("+"))
    }

    @Test
    fun `normalizePaymentUrl resolves server paths preserves gateway links and rejects login`() {
        val base = "https://moveongps.com"
        assertEquals(
            "https://moveongps.com/subscriptions/renew?device_id=12",
            GpswoxApiClient.normalizePaymentUrl("/subscriptions/renew?device_id=12", base)
        )
        assertEquals(
            "https://moveongps.com/payments/order",
            GpswoxApiClient.normalizePaymentUrl("payments/order", "https://moveongps.com/")
        )
        assertEquals(
            "https://sandbox.sslcommerz.com/gw/pay/abc123",
            GpswoxApiClient.normalizePaymentUrl("https://sandbox.sslcommerz.com/gw/pay/abc123", base)
        )
        assertNull(GpswoxApiClient.normalizePaymentUrl("https://moveongps.com/login", base))
        assertNull(GpswoxApiClient.normalizePaymentUrl("https://moveongps.com/login?next=/pay", base))
        assertNull(GpswoxApiClient.normalizePaymentUrl("null", base))
        assertNull(GpswoxApiClient.normalizePaymentUrl("", base))
    }

    @Test
    fun `background monitor service stays active outside app whenever session and alerts are enabled`() {
        assertTrue(
            com.example.data.FleetMonitorService.shouldKeepRunning(
                hasSession = true,
                pushEnabled = true,
                voiceEnabled = false,
                pausedByUser = false
            )
        )
        assertTrue(
            com.example.data.FleetMonitorService.shouldKeepRunning(
                hasSession = true,
                pushEnabled = false,
                voiceEnabled = true,
                pausedByUser = false
            )
        )
        assertFalse(
            com.example.data.FleetMonitorService.shouldKeepRunning(
                hasSession = false,
                pushEnabled = true,
                voiceEnabled = true,
                pausedByUser = false
            )
        )
        assertFalse(
            com.example.data.FleetMonitorService.shouldKeepRunning(
                hasSession = true,
                pushEnabled = false,
                voiceEnabled = false,
                pausedByUser = false
            )
        )
        assertFalse(
            com.example.data.FleetMonitorService.shouldKeepRunning(
                hasSession = true,
                pushEnabled = true,
                voiceEnabled = true,
                pausedByUser = true
            )
        )
    }

    @Test
    fun `portal branding never runs on paystation or payment gateway pages`() {
        assertFalse(
            com.example.ui.screens.shouldApplyPortalBranding(
                pageUrl = "https://api.paystation.com.bd/checkout/DBILL-462-416",
                gatewayUrl = "https://moveongps.com"
            )
        )
        assertFalse(
            com.example.ui.screens.shouldApplyPortalBranding(
                pageUrl = "https://sandbox.sslcommerz.com/gwprocess/v4/",
                gatewayUrl = "https://moveongps.com"
            )
        )
        assertFalse(
            com.example.ui.screens.shouldApplyPortalBranding(
                pageUrl = "https://moveongps.com/billing",
                gatewayUrl = "https://moveongps.com"
            )
        )
        assertTrue(
            com.example.ui.screens.shouldApplyPortalBranding(
                pageUrl = "https://moveongps.com/objects",
                gatewayUrl = "https://moveongps.com"
            )
        )
    }

    @Test
    fun `buildEngineOnOffReport groups ACC transitions into ON and OFF sessions`() {
        val vehicle = testVehicle(id = 77L, name = "01709697201")
        val summary = com.example.data.VehiclePlaybackSummary(
            deviceId = 77L,
            deviceName = "01709697201",
            distanceLabel = "12.5 km",
            topSpeedKmh = 48,
            moveDuration = "30m",
            stopDuration = "15m",
            points = listOf(
                PlaybackPoint(23.8100, 90.4100, 0, "2026-11-30 09:00:00", engineOn = false),
                PlaybackPoint(23.8100, 90.4100, 0, "2026-11-30 09:10:00", engineOn = false),
                PlaybackPoint(23.8105, 90.4105, 25, "2026-11-30 09:15:00", engineOn = true),
                PlaybackPoint(23.8200, 90.4200, 48, "2026-11-30 09:45:00", engineOn = true),
                PlaybackPoint(23.8200, 90.4200, 0, "2026-11-30 09:50:00", engineOn = false)
            ),
            idleDuration = "2m"
        )
        val report = GpswoxApiClient().buildEngineOnOffReport(
            vehicle = vehicle,
            summary = summary,
            fromDate = "2026-11-30",
            toDate = "2026-11-30"
        )
        assertEquals(1, report.totalOnCount)
        assertEquals(2, report.totalOffCount)
        assertEquals(3, report.sessions.size)
        assertFalse(report.sessions[0].isOn)
        assertTrue(report.sessions[1].isOn)
        assertEquals(48, report.sessions[1].maxSpeedKmh)
        assertFalse(report.sessions[2].isOn)
    }

    @Test
    fun `buildMileageReport computes daily breakdown across date range`() {
        val vehicle = testVehicle(id = 77L, name = "01709697201")
        val summary = com.example.data.VehiclePlaybackSummary(
            deviceId = 77L,
            deviceName = "01709697201",
            distanceLabel = "25.0 km",
            topSpeedKmh = 62,
            moveDuration = "45m",
            stopDuration = "1h 10m",
            points = listOf(
                PlaybackPoint(23.8100, 90.4100, 30, "2026-11-29 10:00:00"),
                PlaybackPoint(23.8500, 90.4100, 50, "2026-11-29 10:15:00"),
                PlaybackPoint(23.8500, 90.4100, 40, "2026-11-30 11:00:00"),
                PlaybackPoint(23.9000, 90.4100, 62, "2026-11-30 11:20:00")
            ),
            idleDuration = "4m"
        )
        val report = GpswoxApiClient().buildMileageReport(
            vehicle = vehicle,
            summary = summary,
            fromDate = "2026-11-29",
            toDate = "2026-11-30"
        )
        assertEquals(25.0, report.totalDistanceKm, 0.01)
        assertEquals(62, report.topSpeedKmh)
        assertEquals(2, report.dailyBreakdown.size)
        assertEquals("2026-11-29", report.dailyBreakdown[0].dateIso)
        assertEquals("2026-11-30", report.dailyBreakdown[1].dateIso)
        assertTrue(report.dailyBreakdown.sumOf { it.distanceKm } > 24.9)
    }

    @Test
    fun `circleToPolygon generates valid closed ring around center at target radius`() {
        val centerLat = 23.7805
        val centerLng = 90.4125
        val radiusM = 500.0
        val ring = GpswoxApiClient().circleToPolygon(centerLat, centerLng, radiusM, vertices = 24)
        assertEquals(24, ring.size)
        val firstDistKm = GpswoxApiClient.computePathDistanceKm(
            listOf(
                PlaybackPoint(centerLat, centerLng, 0, ""),
                PlaybackPoint(ring.first().lat, ring.first().lng, 0, "")
            )
        )
        assertEquals(0.5, firstDistKm, 0.03)

        val zone = com.example.data.FleetGeofence(
            id = 5L,
            name = "Dhaka Garage",
            active = true,
            colorHex = "#D91E2A",
            centerLat = centerLat,
            centerLng = centerLng,
            type = "polygon",
            radiusMeters = radiusM,
            coordinates = ring
        )
        assertEquals(24, zone.coordinates.size)
        assertEquals("Dhaka Garage", zone.name)
    }

    @Test
    fun `vehicle notification rule defaults on and server alert rule preserves devices`() {
        val defaultRule = com.example.data.VehicleAlertRule()
        assertTrue(defaultRule.notificationsEnabled)

        val mutedRule = defaultRule.copy(notificationsEnabled = false)
        assertFalse(mutedRule.notificationsEnabled)

        val serverRule = com.example.data.ServerAlertRule(
            id = 42L,
            name = "01603432706 ignition: All",
            type = "ignition",
            active = true,
            deviceIds = listOf(101L, 102L),
            deviceCount = 2
        )
        assertEquals(42L, serverRule.id)
        assertEquals("ignition", serverRule.type)
        assertTrue(serverRule.active)
        assertEquals(2, serverRule.deviceCount)
        assertEquals(listOf(101L, 102L), serverRule.deviceIds)
    }

    @Test
    fun `voice notifier speech gate blocks voice when disabled and allows when re-enabled`() {
        assertTrue(
            com.example.data.FleetVoiceNotifier.shouldSpeakAlert(
                speakVoiceAlert = true,
                voiceEnabled = true,
                spokenText = "গাড়ি চালু হয়েছে"
            )
        )
        assertFalse(
            com.example.data.FleetVoiceNotifier.shouldSpeakAlert(
                speakVoiceAlert = true,
                voiceEnabled = false,
                spokenText = "গাড়ি চালু হয়েছে"
            )
        )
        assertFalse(
            com.example.data.FleetVoiceNotifier.shouldSpeakAlert(
                speakVoiceAlert = false,
                voiceEnabled = true,
                spokenText = "গাড়ি চালু হয়েছে"
            )
        )
        assertFalse(
            com.example.data.FleetVoiceNotifier.shouldSpeakAlert(
                speakVoiceAlert = true,
                voiceEnabled = true,
                spokenText = "   "
            )
        )
    }

    @Test
    fun `deterministic bookmark id and extended cloud sync models have valid defaults`() {
        val id1 = com.example.data.PortalPreferencesRepository.stableBookmarkId("https://MoveOnGPS.com")
        val id2 = com.example.data.PortalPreferencesRepository.stableBookmarkId("https://moveongps.com")
        val id3 = com.example.data.PortalPreferencesRepository.stableBookmarkId("https://other.gps.com")
        assertEquals(id1, id2)
        assertTrue(id1.startsWith("bm_"))
        assertTrue(id1.length == 27)
        assertTrue(id1 != id3)

        val trackerConfig = UserTrackerConfig()
        assertEquals("Dark", trackerConfig.themeMode)
        assertEquals("English", trackerConfig.appLanguage)
        assertEquals("Metric", trackerConfig.distanceUnit)
        assertEquals("BDT", trackerConfig.billingCurrency)
        assertTrue(trackerConfig.pushAlertsEnabled)
        assertTrue(trackerConfig.voiceAlertsEnabled)

        val vehicleConfig = com.example.data.VehicleCloudConfig(deviceId = 458L, speedLimitKmh = 75)
        assertEquals(458L, vehicleConfig.deviceId)
        assertEquals(75, vehicleConfig.speedLimitKmh)
        assertTrue(vehicleConfig.notificationsEnabled)

        val syncStatus = com.example.data.CloudSyncStatus()
        assertEquals(com.example.data.CloudSyncHealth.Disconnected, syncStatus.health)
        assertFalse(syncStatus.pendingWrites)
    }

    @Test
    fun `fastDistanceMeters accurately computes geo distance and scales for large fleets`() {
        val dZero = PerformanceUtils.fastDistanceMeters(23.7805, 90.4125, 23.7805, 90.4125)
        assertEquals(0f, dZero, 0.001f)

        // ~1.11 km per 0.01 deg latitude
        val dLat = PerformanceUtils.fastDistanceMeters(23.7800, 90.4125, 23.7900, 90.4125)
        assertEquals(1111.9f, dLat, 15f)

        val dInvalid = PerformanceUtils.fastDistanceMeters(Double.NaN, 90.4, 23.7, 90.4)
        assertEquals(0f, dInvalid, 0.001f)

        // Throughput benchmark: 500 vehicles x 200 poll cycles = 100,000 calculations
        val startNs = System.nanoTime()
        var acc = 0.0
        for (cycle in 0 until 200) {
            for (v in 0 until 500) {
                acc += PerformanceUtils.fastDistanceMeters(
                    23.7 + (v % 50) * 0.001,
                    90.3 + (v / 50) * 0.001,
                    23.7 + (v % 50) * 0.001 + 0.0002,
                    90.3 + (v / 50) * 0.001 + 0.0002
                )
            }
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        assertTrue("Expected non-zero sum", acc > 0.0)
        assertTrue("100k fastDistanceMeters took too long: ${elapsedMs}ms", elapsedMs < 1_000L)
    }

    @Test
    fun `adaptive poll backoff scales under weak network and resets immediately on recovery`() {
        assertEquals(1_000L, PerformanceUtils.computeAdaptivePollDelayMs(1_000L, 0))
        assertEquals(2_000L, PerformanceUtils.computeAdaptivePollDelayMs(1_000L, 1))
        assertEquals(4_000L, PerformanceUtils.computeAdaptivePollDelayMs(1_000L, 2))
        assertEquals(8_000L, PerformanceUtils.computeAdaptivePollDelayMs(1_000L, 3))
        assertEquals(16_000L, PerformanceUtils.computeAdaptivePollDelayMs(1_000L, 4))
        // Capped at maxBackoffMs
        assertEquals(16_000L, PerformanceUtils.computeAdaptivePollDelayMs(1_000L, 8, maxBackoffMs = 16_000L))
        // Recovers to baseDelayMs
        assertEquals(3_500L, PerformanceUtils.computeAdaptivePollDelayMs(3_500L, 0))
    }

    @Test
    fun `enforceMapCapacity evicts excess cache entries to prevent unbounded RAM growth`() {
        val map = ConcurrentHashMap<Long, String>()
        for (i in 1L..500L) {
            map[i] = "val_$i"
        }
        PerformanceUtils.enforceMapCapacity(map, maxEntries = 300)
        assertTrue("Cache should shrink <= 300, was ${map.size}", map.size <= 300)
    }

    @Test
    fun `computeVehicleDiffSignature is stable for identical fleet and detects changes across 250 vehicles`() {
        val fleet = (1L..250L).map { id ->
            FleetVehicle(
                id = id,
                name = "VIP-$id",
                imei = "86000000000$id",
                plateNumber = "DM-$id",
                status = if (id % 3L == 0L) VehicleMotionStatus.Moving else VehicleMotionStatus.Stopped,
                speedKmh = if (id % 3L == 0L) 45 else 0,
                latitude = 23.75 + (id % 20) * 0.01,
                longitude = 90.35 + (id / 20) * 0.01,
                courseDegrees = 90f,
                address = "Dhaka Sector $id",
                stopDuration = "5m",
                ignitionOn = id % 3L == 0L,
                todayMileageKm = 18.5,
                totalKm = 12450.0,
                expirationDate = "2026-12-31",
                lastTime = "2026-11-30 12:00:00"
            )
        }
        val trails = mapOf(3L to listOf(23.75 to 90.35, 23.76 to 90.36))

        val startNs = System.nanoTime()
        val sig1 = PerformanceUtils.computeVehicleDiffSignature(fleet, focusedVehicleId = 3L, trails = trails)
        val sig2 = PerformanceUtils.computeVehicleDiffSignature(fleet, focusedVehicleId = 3L, trails = trails)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        assertEquals(sig1, sig2)
        assertTrue("250-vehicle signature diff took too long: ${elapsedMs}ms", elapsedMs < 200L)

        // Move one vehicle slightly -> signature changes
        val movedFleet = fleet.toMutableList().apply {
            this[10] = this[10].copy(latitude = this[10].latitude + 0.0005, speedKmh = 52)
        }
        val sigMoved = PerformanceUtils.computeVehicleDiffSignature(movedFleet, focusedVehicleId = 3L, trails = trails)
        assertNotEquals(sig1, sigMoved)

        // Focus change -> signature changes
        val sigFocus = PerformanceUtils.computeVehicleDiffSignature(fleet, focusedVehicleId = 9L, trails = trails)
        assertNotEquals(sig1, sigFocus)
    }

    @Test
    fun `telemetry monitor tracks api latency, coalescing, weak network and crash serialization`() {
        AppTelemetryMonitor.recordApiMetric(durationMs = 180L, success = true, fromCache = false)
        AppTelemetryMonitor.recordApiMetric(durationMs = 20L, success = true, fromCache = true)
        AppTelemetryMonitor.recordCoalescedCall()
        AppTelemetryMonitor.updateActiveScreen("Map")
        AppTelemetryMonitor.updateFleetState(
            trackedCount = 120,
            movingCount = 42,
            consecutiveFailures = 3,
            backoffDelayMs = 8_000L
        )
        val snap: PerformanceSnapshot = AppTelemetryMonitor.snapshot.value
        assertTrue(snap.totalApiCalls >= 2L)
        assertTrue(snap.cacheHits >= 1L)
        assertTrue(snap.coalescedCallsSaved >= 1L)
        assertEquals(120, snap.trackedVehicleCount)
        assertEquals(42, snap.movingVehicleCount)
        assertTrue(snap.isWeakNetwork)
        assertEquals("Map", snap.activeScreen)

        val entries = listOf(
            CrashLogEntry(
                timestampMillis = 1_700_000_123_000L,
                isFatal = true,
                source = "Thread:main",
                message = "OutOfMemoryError test",
                stackTrace = "at com.example.MapTab.render",
                screenContext = "Map",
                memorySummary = "48MB/512MB"
            )
        )
        val json = AppTelemetryMonitor.serializeCrashLogsJson(entries)
        assertTrue(json.contains("OutOfMemoryError test"))
        val report = AppTelemetryMonitor.buildDiagnosticsReportText()
        assertTrue(report.contains("VIP GPS Performance & Diagnostics"))
        assertTrue(report.contains("Tracked Vehicles: 120"))
    }

    @Test
    fun `expired vehicle card formats expiry date and due bill months accurately`() {
        val refFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val refMillis = refFmt.parse("2026-11-30")!!.time

        assertEquals("15-11-2026", GpswoxApiClient.formatExpiredDateDdMmYyyy("2026-11-15 12:42:00"))
        assertEquals("30-11-2026", GpswoxApiClient.formatExpiredDateDdMmYyyy("2026-11-30"))
        assertEquals("27-11-2026", GpswoxApiClient.formatExpiredDateDdMmYyyy("27-11-2026"))
        assertEquals(null, GpswoxApiClient.formatExpiredDateDdMmYyyy("0000-00-00"))

        assertEquals("Due bill 1 month", GpswoxApiClient.formatDueBillLabel("2026-11-15", refMillis))
        assertEquals(null, GpswoxApiClient.formatDueBillLabel("2026-11-30", refMillis))
        assertEquals("Due bill 1 month", GpswoxApiClient.formatDueBillLabel("2026-11-27", refMillis))
        assertEquals("Due bill 2 months", GpswoxApiClient.formatDueBillLabel("2026-10-20", refMillis))
    }

    @Test
    fun `direct whatsapp scheme url targets configured 01721197074 support number`() {
        val vehicles = listOf(
            testVehicle(id = 301L, name = "01300314051"),
            testVehicle(id = 302L, name = "Dhaka Metro 11")
        )
        val summary = com.example.ui.screens.buildDirectSupportSummary(
            accountIdentifier = "01721197000@gmail.com",
            vehicles = vehicles
        )
        assertTrue(summary.contains("User ID / Account: 01721197000@gmail.com"))
        assertTrue(summary.contains("Total Vehicles: 2"))

        val schemeUrl = com.example.ui.screens.buildWhatsAppDirectSchemeUrl(summary)
        assertTrue(schemeUrl.startsWith("whatsapp://send?phone=8801721197074&text="))
        assertTrue(schemeUrl.contains("01721197000"))
    }

    @Test
    fun `server overspeed alerts extract speed limits per device with single-device priority`() {
        val rules = listOf(
            com.example.data.ServerAlertRule(
                id = 10L,
                name = "Fleet Speed Limit",
                type = "overspeed",
                active = true,
                deviceIds = listOf(101L, 102L),
                deviceCount = 2,
                overspeedSpeedKmh = 80
            ),
            com.example.data.ServerAlertRule(
                id = 11L,
                name = "01709697201 Speed Limit",
                type = "overspeed",
                active = true,
                deviceIds = listOf(101L),
                deviceCount = 1,
                overspeedSpeedKmh = 65
            ),
            com.example.data.ServerAlertRule(
                id = 12L,
                name = "Inactive Speed Limit",
                type = "overspeed",
                active = false,
                deviceIds = listOf(103L),
                deviceCount = 1,
                overspeedSpeedKmh = 50
            )
        )

        val client = GpswoxApiClient()
        val limitsByDevice = client.parseVehicleSpeedLimitsFromAlerts(rules)
        assertEquals(65, limitsByDevice[101L])
        assertEquals(80, limitsByDevice[102L])
        assertEquals(null, limitsByDevice[103L])
    }

    @Test
    fun `female voice candidate scoring prioritizes sweet female Bangla and English voices over male voices`() {
        assertTrue(com.example.data.FleetVoiceNotifier.isConfirmedFemaleVoiceName("bn-bd-x-bdf-local"))
        assertTrue(com.example.data.FleetVoiceNotifier.isConfirmedFemaleVoiceName("bn-in-x-bnf-local"))
        assertTrue(com.example.data.FleetVoiceNotifier.isConfirmedFemaleVoiceName("bn-in-x-bnx-local"))
        assertTrue(com.example.data.FleetVoiceNotifier.isConfirmedFemaleVoiceName("en-us-x-sfg-local"))
        assertTrue(com.example.data.FleetVoiceNotifier.isConfirmedFemaleVoiceName("en-us-x-tpf-local"))
        assertFalse(com.example.data.FleetVoiceNotifier.isConfirmedFemaleVoiceName("bn-bd-x-ban-local"))
        assertFalse(com.example.data.FleetVoiceNotifier.isConfirmedFemaleVoiceName("bn-bd-x-bdm-local"))
        assertFalse(com.example.data.FleetVoiceNotifier.isConfirmedFemaleVoiceName("bn-in-x-bnm-local"))

        val bnBdFemaleBdf = com.example.data.FleetVoiceNotifier.scoreFemaleVoiceCandidate(
            name = "bn-bd-x-bdf-local",
            localeCountry = "BD",
            isNetworkRequired = false,
            quality = 400,
            preferLanguageCode = "bn"
        )
        val bnInFemaleBnf = com.example.data.FleetVoiceNotifier.scoreFemaleVoiceCandidate(
            name = "bn-in-x-bnf-local",
            localeCountry = "IN",
            isNetworkRequired = false,
            quality = 400,
            preferLanguageCode = "bn"
        )
        val bnInFemaleBnx = com.example.data.FleetVoiceNotifier.scoreFemaleVoiceCandidate(
            name = "bn-in-x-bnx-local",
            localeCountry = "IN",
            isNetworkRequired = false,
            quality = 400,
            preferLanguageCode = "bn"
        )
        val bnBdMaleBan = com.example.data.FleetVoiceNotifier.scoreFemaleVoiceCandidate(
            name = "bn-bd-x-ban-local",
            localeCountry = "BD",
            isNetworkRequired = false,
            quality = 500,
            preferLanguageCode = "bn"
        )
        val bnNotInstalledFemale = com.example.data.FleetVoiceNotifier.scoreFemaleVoiceCandidate(
            name = "bn-bd-x-bdf-local",
            localeCountry = "BD",
            features = setOf("notInstalled"),
            isNetworkRequired = false,
            quality = 500,
            preferLanguageCode = "bn"
        )
        val bnBdGeneric = com.example.data.FleetVoiceNotifier.scoreFemaleVoiceCandidate(
            name = "bn-BD-language",
            localeCountry = "BD",
            isNetworkRequired = false,
            quality = 500,
            preferLanguageCode = "bn"
        )
        assertTrue("BD bdf female ($bnBdFemaleBdf) must outrank BD ban male ($bnBdMaleBan)", bnBdFemaleBdf > bnBdMaleBan)
        assertTrue("IN bnf female ($bnInFemaleBnf) must outrank BD ban male ($bnBdMaleBan)", bnInFemaleBnf > bnBdMaleBan)
        assertTrue("IN bnx female ($bnInFemaleBnx) must outrank BD ban male ($bnBdMaleBan)", bnInFemaleBnx > bnBdMaleBan)
        assertTrue("BD bdf female ($bnBdFemaleBdf) must outrank generic BD wrapper ($bnBdGeneric)", bnBdFemaleBdf > bnBdGeneric)
        assertTrue("Installed female ($bnBdFemaleBdf) must outrank notInstalled ($bnNotInstalledFemale)", bnBdFemaleBdf > bnNotInstalledFemale)

        val enUsFemale = com.example.data.FleetVoiceNotifier.scoreFemaleVoiceCandidate(
            name = "en-us-x-sfg-local",
            localeCountry = "US",
            isNetworkRequired = false,
            quality = 400,
            preferLanguageCode = "en"
        )
        val enUsMale = com.example.data.FleetVoiceNotifier.scoreFemaleVoiceCandidate(
            name = "en-us-x-iol-local",
            localeCountry = "US",
            isNetworkRequired = false,
            quality = 500,
            preferLanguageCode = "en"
        )
        assertTrue("US female ($enUsFemale) must outrank US male ($enUsMale)", enUsFemale > enUsMale)

        assertEquals(
            "গাড়ি নম্বর ০১, গতি 45 কিলোমিটার প্রতি ঘণ্টায়",
            com.example.data.FleetVoiceNotifier.prepareTextForSweetSpeech("গাড়ি নম্বর ০১ • গতি 45 km/h", preferBangla = true)
        )
        assertEquals(
            "Vehicle 01, speed 45 kilometres per hour",
            com.example.data.FleetVoiceNotifier.prepareTextForSweetSpeech("Vehicle 01 • speed 45 km/h", preferBangla = false)
        )
    }

    @Test
    fun `cleanAndNormalizePlaybackPoints sorts timestamps deduplicates overlaps and strips bounce spikes`() {
        val raw = listOf(
            PlaybackPoint(23.8120, 90.4100, 32, "2026-12-01 09:02:00"),
            PlaybackPoint(23.8100, 90.4100, 28, "2026-12-01 09:00:00"),
            // Exact duplicate timestamp & coordinate
            PlaybackPoint(23.8100, 90.4100, 28, "2026-12-01 09:00:00"),
            // GPS bounce V-spike (> 300m jump out and back within 15s)
            PlaybackPoint(23.8110, 90.4100, 30, "2026-12-01 09:01:00"),
            PlaybackPoint(23.8160, 90.4150, 30, "2026-12-01 09:01:10"),
            PlaybackPoint(23.8111, 90.4100, 30, "2026-12-01 09:01:20")
        )
        val cleaned = GpswoxApiClient.cleanAndNormalizePlaybackPoints(raw)
        // Sorted chronologically: 09:00:00 first, 09:02:00 last, duplicate & spike removed
        assertEquals("2026-12-01 09:00:00", cleaned.first().time)
        assertEquals("2026-12-01 09:02:00", cleaned.last().time)
        assertFalse(cleaned.any { it.latitude > 23.815 })
    }

    @Test
    fun `buildEngineHoursReport and fleet breakdown compute driving idle and total engine hours`() {
        val vehicle1 = testVehicle(id = 201L, name = "Van-01")
        val vehicle2 = testVehicle(id = 202L, name = "Van-02")
        val summary1 = com.example.data.VehiclePlaybackSummary(
            deviceId = 201L,
            deviceName = "Van-01",
            distanceLabel = "40.0 km",
            topSpeedKmh = 55,
            moveDuration = "1h 0m",
            stopDuration = "2h 0m",
            points = listOf(
                PlaybackPoint(23.8100, 90.4100, 35, "2026-12-01 08:00:00", engineOn = true),
                PlaybackPoint(23.8200, 90.4100, 40, "2026-12-01 08:30:00", engineOn = true),
                PlaybackPoint(23.8200, 90.4100, 0, "2026-12-01 08:40:00", engineOn = true),
                PlaybackPoint(23.8200, 90.4100, 0, "2026-12-01 09:00:00", engineOn = false)
            ),
            idleDuration = "10m"
        )
        val singleReport = GpswoxApiClient().buildEngineHoursReport(
            vehicle = vehicle1,
            summary = summary1,
            fromDate = "2026-12-01",
            toDate = "2026-12-01"
        )
        assertFalse(singleReport.isAllVehicles)
        assertEquals(201L, singleReport.vehicleId)
        assertTrue(singleReport.totalEngineMillis > 0L)
        assertTrue(singleReport.drivingMillis > 0L)
        assertEquals(1, singleReport.dailyBreakdown.size)

        val summary2 = summary1.copy(deviceId = 202L, deviceName = "Van-02")
        val fleetReport = GpswoxApiClient().buildFleetEngineHoursReport(
            vehicleSummaries = listOf(vehicle1 to summary1, vehicle2 to summary2),
            fromDate = "2026-12-01",
            toDate = "2026-12-01"
        )
        assertTrue(fleetReport.isAllVehicles)
        assertEquals(2, fleetReport.vehicleBreakdown.size)
        assertEquals(singleReport.totalEngineMillis * 2L, fleetReport.totalEngineMillis)
    }

    @Test
    fun `buildMileageReport calculates estimated fuel litres and cost accurately`() {
        val vehicle = testVehicle(id = 301L, name = "Truck-01")
        val summary = com.example.data.VehiclePlaybackSummary(
            deviceId = 301L,
            deviceName = "Truck-01",
            distanceLabel = "50.0 km",
            topSpeedKmh = 60,
            moveDuration = "1h 15m",
            stopDuration = "30m",
            points = listOf(
                PlaybackPoint(23.8100, 90.4100, 40, "2026-12-01 10:00:00"),
                PlaybackPoint(23.9000, 90.4100, 50, "2026-12-01 11:15:00")
            ),
            idleDuration = "5m"
        )
        val report = GpswoxApiClient().buildMileageReport(
            vehicle = vehicle,
            summary = summary,
            fromDate = "2026-12-01",
            toDate = "2026-12-01",
            fuelPricePerLitre = 120.0,
            kmPerLitre = 10.0,
            currencyCode = "BDT"
        )
        assertEquals(5.0, report.estimatedFuelLitres ?: -1.0, 0.01)
        assertEquals(600.0, report.estimatedFuelCost ?: -1.0, 0.01)
        assertEquals("BDT", report.currencyCode)
        assertEquals(600.0, report.dailyBreakdown.first().estimatedFuelCost ?: -1.0, 0.01)
    }

    @Test
    fun `set fuel price helpers compute cost per km and default fallbacks cleanly`() {
        assertNull(com.example.ui.screens.computeFuelCostPerKm(null, 10.0))
        assertNull(com.example.ui.screens.computeFuelCostPerKm(120.0, 0.0))
        assertEquals(12.0, com.example.ui.screens.computeFuelCostPerKm(120.0, 10.0) ?: -1.0, 0.001)

        val (effPrice, effMileage) = com.example.ui.screens.resolveEffectiveFuelPair(
            vehiclePrice = null,
            vehicleMileage = 12.0,
            defaultPrice = 120.0,
            defaultMileage = 8.0
        )
        assertEquals(120.0, effPrice ?: -1.0, 0.001)
        assertEquals(12.0, effMileage ?: -1.0, 0.001)
        assertEquals(10.0, com.example.ui.screens.computeFuelCostPerKm(effPrice, effMileage) ?: -1.0, 0.001)
    }

    @Test
    fun `live ignition resolution distinguishes ACC sensors and traccar XML from Engine Hours and Engine Lock`() {
        val client = GpswoxApiClient()

        // Case 1: Ignition sensor with rawValue=true beats unrelated Engine Hours sensor
        val sensorsCase1 = listOf(
            com.example.data.VehicleSensor(name = "Engine Hours", type = "engine_hours", formattedValue = "120 h", rawValue = "120"),
            com.example.data.VehicleSensor(name = "Ignition", type = "acc", formattedValue = "On", rawValue = "true")
        )
        assertEquals(true, client.resolveIgnitionFromSensors(sensorsCase1))

        // Case 2: Logical ACC sensor where formattedValue="-" and rawValue="1", alongside Engine Lock "0"
        val sensorsCase2 = listOf(
            com.example.data.VehicleSensor(name = "Engine Lock", type = "blocked", formattedValue = "Unlocked", rawValue = "0"),
            com.example.data.VehicleSensor(name = "ACC", type = "logical", formattedValue = "-", rawValue = "1")
        )
        assertEquals(true, client.resolveIgnitionFromSensors(sensorsCase2))

        // Case 3: Traccar <other> XML ignition=true
        assertEquals(
            true,
            client.parseIgnitionFromOtherText("<info><ignition>true</ignition><sat>10</sat></info>")
        )
        assertEquals(
            false,
            client.parseIgnitionFromOtherText("<info><acc>0</acc></info>")
        )

        // Case 4: Ignition OFF
        val sensorsOff = listOf(
            com.example.data.VehicleSensor(name = "Ignition", type = "acc", formattedValue = "Off", rawValue = "false")
        )
        assertEquals(false, client.resolveIgnitionFromSensors(sensorsOff))
        assertEquals(true, client.parseIgnitionStateString("চালু"))
        assertEquals(false, client.parseIgnitionStateString("বন্ধ"))
    }

    @Test
    fun `engine lock and unlock template matching and non-json response validation are strict`() {
        val client = GpswoxApiClient()

        assertTrue(client.matchesLockOrUnlockTemplate("Engine Lock", "RELAY,1#", isLockIntent = true, isUnlockIntent = false))
        assertFalse(client.matchesLockOrUnlockTemplate("Engine Unlock", "RELAY,0#", isLockIntent = true, isUnlockIntent = false))
        assertTrue(client.matchesLockOrUnlockTemplate("Engine Unlock", "RELAY,0#", isLockIntent = false, isUnlockIntent = true))
        assertFalse(client.matchesLockOrUnlockTemplate("Engine Lock", "RELAY,1#", isLockIntent = false, isUnlockIntent = true))

        // Response validation: HTML login page, plain-text error/failed, and non-2xx HTTP must throw
        assertTrue(
            runCatching {
                client.validateCommandHttpResponse(200, true, "<html><body>Login</body></html>")
            }.isFailure
        )
        assertTrue(
            runCatching {
                client.validateCommandHttpResponse(200, true, "error: device is offline")
            }.isFailure
        )
        assertTrue(
            runCatching {
                client.validateCommandHttpResponse(400, false, "Bad request")
            }.isFailure
        )
    }

    @Test
    fun `history error classifier and multi-day summary merger handle HTTP 400 cases cleanly`() {
        val client = GpswoxApiClient()

        val (emptyKind, emptyMsg) = client.classifyHistoryHttpError(
            400,
            """{"status":0,"message":"No data found for selected period"}"""
        )
        assertEquals(GpswoxApiClient.HistoryHttp400Kind.EMPTY_DATA, emptyKind)
        assertTrue(emptyMsg.contains("No data", ignoreCase = true))

        val (rangeKind, _) = client.classifyHistoryHttpError(
            400,
            """{"status":0,"message":"Date interval exceeds max 7 days"}"""
        )
        assertEquals(GpswoxApiClient.HistoryHttp400Kind.DATE_RANGE_LIMIT, rangeKind)

        val (expiredKind, _) = client.classifyHistoryHttpError(
            400,
            """{"status":0,"error":"Device subscription expired"}"""
        )
        assertEquals(GpswoxApiClient.HistoryHttp400Kind.EXPIRED_DEVICE, expiredKind)

        val (authKind, _) = client.classifyHistoryHttpError(
            401,
            """{"status":0,"message":"Invalid user_api_hash"}"""
        )
        assertEquals(GpswoxApiClient.HistoryHttp400Kind.AUTH_ERROR, authKind)

        val vehicle = testVehicle(id = 14L, name = "অটো১৪")
        val day1 = com.example.data.VehiclePlaybackSummary(
            deviceId = 14L,
            deviceName = "অটো১৪",
            distanceLabel = "12.5 km",
            topSpeedKmh = 42,
            moveDuration = "30m",
            stopDuration = "1h",
            points = listOf(
                PlaybackPoint(23.7200, 90.4900, 30, "2026-12-03 10:00:00"),
                PlaybackPoint(23.7300, 90.4950, 42, "2026-12-03 10:30:00")
            ),
            idleDuration = "5m"
        )
        val day2 = com.example.data.VehiclePlaybackSummary(
            deviceId = 14L,
            deviceName = "অটো১৪",
            distanceLabel = "7.5 km",
            topSpeedKmh = 55,
            moveDuration = "20m",
            stopDuration = "30m",
            points = listOf(
                PlaybackPoint(23.7300, 90.4950, 40, "2026-12-04 09:00:00"),
                PlaybackPoint(23.7450, 90.5000, 55, "2026-12-04 09:20:00")
            ),
            idleDuration = "10m"
        )
        val merged = client.mergePlaybackSummaries(vehicle, listOf(day1, day2))
        assertEquals("20.0 km", merged.distanceLabel)
        assertEquals(55, merged.topSpeedKmh)
        assertEquals(4, merged.points.size)
    }

    @Test
    fun `straight-line distance calculator matches Dhaka to Riyadh scale and metric imperial formats`() {
        val meters = com.example.ui.screens.computeStraightLineDistanceMeters(
            lat1 = 24.7136,
            lng1 = 46.6753, // Riyadh
            lat2 = 23.7200,
            lng2 = 90.4900  // Brahmanbaria / Dhaka east
        )
        assertTrue(meters in 4_400_000.0..4_600_000.0)
        assertEquals("4468 km", com.example.ui.screens.formatStraightLineDistanceLabel(4_468_200.0, "Metric"))
        assertEquals("4.5 km", com.example.ui.screens.formatStraightLineDistanceLabel(4_520.0, "Metric"))
        assertEquals("350 m", com.example.ui.screens.formatStraightLineDistanceLabel(350.0, "Metric"))
        assertEquals("10.0 mi", com.example.ui.screens.formatStraightLineDistanceLabel(16_093.44, "Imperial"))
    }

    @Test
    fun `detailed bangla voice formatting strips plus codes translates places and includes speed direction and engine`() {
        val cleanedDemra = com.example.data.FleetMonitorCoordinator.cleanBanglaPlaceName("PF9R+MPJ, Demra, Dhaka")
        assertFalse(cleanedDemra.contains("PF9R"))
        assertEquals("ডেমরা, ঢাকা", cleanedDemra)

        val cleanedNabinagar = com.example.data.FleetMonitorCoordinator.cleanBanglaPlaceName(
            "R203, Nabinagar, Nabinagar Upazila, Brahmanbaria District, Chattogram Division, 3410, Bangladesh"
        )
        assertTrue(cleanedNabinagar.contains("নবীনগর উপজেলা"))
        assertTrue(cleanedNabinagar.contains("ব্রাহ্মণবাড়িয়া জেলা"))
        assertTrue(cleanedNabinagar.contains("চট্টগ্রাম বিভাগ"))
        assertFalse(cleanedNabinagar.contains("3410"))

        val placeFull = com.example.data.FleetMonitorCoordinator.formatNaturalBanglaPlace(
            address = "R203, Nabinagar, Nabinagar Upazila, Brahmanbaria District",
            latitude = 23.88,
            longitude = 90.97
        )
        assertTrue(placeFull.startsWith("গাড়িটি এখন অবস্থান করছে,"))
        assertTrue(placeFull.endsWith("এলাকায়।"))

        // Coordinate-only address falls back to spoken GPS coordinates rather than empty location
        val placeCoordsFallback = com.example.data.FleetMonitorCoordinator.formatNaturalBanglaPlace(
            address = "23.72000, 90.49000",
            latitude = 23.72,
            longitude = 90.49
        )
        assertTrue(placeCoordsFallback.contains("23.7200"))
        assertTrue(placeCoordsFallback.contains("90.4900"))

        val movingClause = com.example.data.FleetMonitorCoordinator.buildMotionAndEngineClause(
            speedKmh = 38,
            directionBangla = "পূর্ব",
            ignitionOn = true,
            status = VehicleMotionStatus.Moving,
            engineLocked = false
        )
        assertTrue(movingClause.contains("পূর্ব দিকে"))
        assertTrue(movingClause.contains("৩৮") || movingClause.contains("38"))
        assertTrue(movingClause.contains("কিলোমিটার গতিতে চলছে"))
        assertTrue(movingClause.contains("ইঞ্জিন চালু আছে"))

        val stoppedLockedClause = com.example.data.FleetMonitorCoordinator.buildMotionAndEngineClause(
            speedKmh = 0,
            directionBangla = "উত্তর",
            ignitionOn = false,
            status = VehicleMotionStatus.Stopped,
            engineLocked = true
        )
        assertTrue(stoppedLockedClause.contains("দাঁড়িয়ে আছে"))
        assertTrue(stoppedLockedClause.contains("গতি ঘণ্টায় ০ কিলোমিটার"))
        assertTrue(stoppedLockedClause.contains("ইঞ্জিন বন্ধ আছে"))
        assertTrue(stoppedLockedClause.contains("ইঞ্জিন লক করা আছে"))

        assertEquals(true, com.example.data.FleetMonitorCoordinator.inferIgnitionFromAlertMessage("Ignition on"))
        assertEquals(false, com.example.data.FleetMonitorCoordinator.inferIgnitionFromAlertMessage("Engine off alert"))

        assertEquals(50, com.example.data.FleetMonitorCoordinator.DEFAULT_OVERSPEED_LIMIT_KMH)

        val orderedNormal = com.example.data.FleetMonitorCoordinator.buildOrderedBanglaVoiceReport(
            vehicleName = "অটো১৪",
            plateNumber = "DM-14",
            speedKmh = 38,
            directionBangla = "পূর্ব",
            ignitionOn = true,
            status = VehicleMotionStatus.Moving,
            engineLocked = false,
            address = "PF9R+MPJ, Demra, Dhaka",
            latitude = 23.72,
            longitude = 90.49
        )
        val idxNum = orderedNormal.indexOf("গাড়ি নম্বর")
        val idxOn = orderedNormal.indexOf("গাড়িটির ইঞ্জিন এখন চালু আছে")
        val idxSpeed = orderedNormal.indexOf("গাড়িটি ঘণ্টায় 38 কিলোমিটার গতিতে চলছে")
        val idxPlace = orderedNormal.indexOf("বর্তমানে অবস্থান করছে, ডেমরা, ঢাকা এলাকায়")
        val idxDir = orderedNormal.indexOf("গাড়িটি চলমান রয়েছে এবং পূর্ব দিকে যাচ্ছে")
        val idxDate = orderedNormal.indexOf("তারিখ ও সময়:")
        assertTrue(idxNum in 0 until idxOn)
        assertTrue(idxOn < idxSpeed)
        assertTrue(idxSpeed < idxPlace)
        assertTrue(idxPlace < idxDir)
        assertTrue(idxDir < idxDate)
        assertFalse(orderedNormal.contains("অতিরিক্ত গতির অ্যালার্ট"))

        val orderedOverspeed = com.example.data.FleetMonitorCoordinator.buildOrderedBanglaVoiceReport(
            vehicleName = "01709697201",
            speedKmh = 62,
            directionBangla = "উত্তর-পূর্ব",
            ignitionOn = true,
            status = VehicleMotionStatus.Moving,
            address = "Banani, Dhaka",
            latitude = 23.79,
            longitude = 90.40
        )
        assertTrue(orderedOverspeed.startsWith("সতর্কতা! অতিরিক্ত গতির অ্যালার্ট।"))
        assertTrue(orderedOverspeed.contains("নির্ধারিত 50 কিলোমিটারের বেশি, ঘণ্টায় 62 কিলোমিটার গতিতে চলছে"))
        assertTrue(orderedOverspeed.contains("উত্তর-পূর্ব দিকে যাচ্ছে"))
        assertTrue(orderedOverspeed.contains("গতি কমান"))
        assertTrue(orderedOverspeed.contains("তারিখ ও সময়:"))
    }

    @Test
    fun `ordered english voice report covers all 7 fields and triggers warning above 50 kmh`() {
        val normalEn = com.example.data.FleetMonitorCoordinator.buildVoiceAlertReport(
            preferBangla = false,
            vehicleName = "Toyota Axio",
            plateNumber = "DM-GA-11-4878",
            speedKmh = 36,
            directionLabel = "North-East",
            ignitionOn = true,
            status = VehicleMotionStatus.Moving,
            engineLocked = false,
            address = "Banani, Dhaka",
            latitude = 23.7937,
            longitude = 90.4066,
            speedLimitKmh = 50,
            eventPrefix = "Engine turned ON.",
            eventDateTime = "Date and time: 05 Dec 2026, 09:30 AM"
        )
        assertFalse(normalEn.contains("Overspeed alert"))
        val idxReg = normalEn.indexOf("Vehicle registration number Toyota Axio, plate number DM-GA-11-4878.")
        val idxEngine = normalEn.indexOf("Engine is ON.")
        val idxMotion = normalEn.indexOf("Vehicle is currently moving heading North-East.")
        val idxSpeed = normalEn.indexOf("Current speed is 36 kilometres per hour.")
        val idxAddr = normalEn.indexOf("Current location is Banani, Dhaka.")
        val idxTime = normalEn.indexOf("Date and time: 05 Dec 2026, 09:30 AM.")
        assertTrue(idxReg in 0 until idxEngine)
        assertTrue(idxEngine < idxMotion)
        assertTrue(idxMotion < idxSpeed)
        assertTrue(idxSpeed < idxAddr)
        assertTrue(idxAddr < idxTime)

        val overspeedEn = com.example.data.FleetMonitorCoordinator.buildVoiceAlertReport(
            preferBangla = false,
            vehicleName = "VIP-99",
            speedKmh = 68,
            directionLabel = "West",
            ignitionOn = true,
            status = VehicleMotionStatus.Moving,
            address = "Mirpur, Dhaka",
            speedLimitKmh = 50
        )
        assertTrue(overspeedEn.startsWith("Warning! Overspeed alert."))
        assertTrue(overspeedEn.contains("exceeding the 50 kilometres per hour limit"))
        assertTrue(overspeedEn.contains("Please slow down to stay safe."))
    }

    @Test
    fun `event classifier geofence point check and fcm boolean parser work accurately`() {
        assertEquals(
            com.example.data.AlertEventType.EngineOn,
            com.example.data.FleetMonitorCoordinator.inferEventTypeFromAlertMessage("Ignition ON")
        )
        assertEquals(
            com.example.data.AlertEventType.EngineOff,
            com.example.data.FleetMonitorCoordinator.inferEventTypeFromAlertMessage("Engine off alert")
        )
        assertEquals(
            com.example.data.AlertEventType.Overspeed,
            com.example.data.FleetMonitorCoordinator.inferEventTypeFromAlertMessage("Overspeed 65 km/h")
        )
        assertEquals(
            com.example.data.AlertEventType.GeofenceEnter,
            com.example.data.FleetMonitorCoordinator.inferEventTypeFromAlertMessage("Entered geofence Dhaka")
        )
        assertEquals(
            com.example.data.AlertEventType.GeofenceExit,
            com.example.data.FleetMonitorCoordinator.inferEventTypeFromAlertMessage("Exited zone Dhaka")
        )
        assertEquals(
            com.example.data.AlertEventType.GpsLost,
            com.example.data.FleetMonitorCoordinator.inferEventTypeFromAlertMessage("GPS signal lost")
        )
        assertEquals(
            com.example.data.AlertEventType.GpsRestored,
            com.example.data.FleetMonitorCoordinator.inferEventTypeFromAlertMessage("GPS restored")
        )
        assertEquals(
            com.example.data.AlertEventType.VehicleOffline,
            com.example.data.FleetMonitorCoordinator.inferEventTypeFromAlertMessage("Device offline")
        )
        assertEquals(
            com.example.data.AlertEventType.VehicleOnline,
            com.example.data.FleetMonitorCoordinator.inferEventTypeFromAlertMessage("Device back online")
        )

        val circleZone = com.example.data.FleetGeofence(
            id = 88L,
            name = "Banani Hub",
            active = true,
            colorHex = "#E52D27",
            centerLat = 23.7937,
            centerLng = 90.4066,
            type = "circle",
            radiusMeters = 500.0
        )
        assertEquals(
            setOf(88L),
            com.example.data.FleetMonitorCoordinator.findContainingGeofenceIds(23.7940, 90.4068, listOf(circleZone))
        )
        assertTrue(
            com.example.data.FleetMonitorCoordinator.findContainingGeofenceIds(23.9000, 90.5000, listOf(circleZone)).isEmpty()
        )

        assertEquals(true, com.example.data.MoveOnFirebaseMessagingService.parseOptionalBoolean("true"))
        assertEquals(true, com.example.data.MoveOnFirebaseMessagingService.parseOptionalBoolean("ON"))
        assertEquals(true, com.example.data.MoveOnFirebaseMessagingService.parseOptionalBoolean("1"))
        assertEquals(false, com.example.data.MoveOnFirebaseMessagingService.parseOptionalBoolean("false"))
        assertEquals(false, com.example.data.MoveOnFirebaseMessagingService.parseOptionalBoolean("off"))
        assertEquals(false, com.example.data.MoveOnFirebaseMessagingService.parseOptionalBoolean("0"))
        assertNull(com.example.data.MoveOnFirebaseMessagingService.parseOptionalBoolean("unknown"))
        assertNull(com.example.data.MoveOnFirebaseMessagingService.parseOptionalBoolean(null))
    }

    @Test
    fun `effectiveCategory assigns mutually exclusive status priority across all vehicle states`() {
        val moving = testVehicle(1L, "Moving-1", onlineStatus = "online")
            .copy(status = VehicleMotionStatus.Moving, speedKmh = 42, ignitionOn = true)
        assertEquals(com.example.data.VehicleFilter.Moving, moving.effectiveCategory)

        val idle = testVehicle(2L, "Idle-1", onlineStatus = "ack")
            .copy(status = VehicleMotionStatus.Idle, speedKmh = 0, ignitionOn = true)
        assertEquals(com.example.data.VehicleFilter.Idle, idle.effectiveCategory)

        val stopped = testVehicle(3L, "Stopped-1", onlineStatus = "ack")
            .copy(status = VehicleMotionStatus.Stopped, speedKmh = 0, ignitionOn = false)
        assertEquals(com.example.data.VehicleFilter.Stopped, stopped.effectiveCategory)

        val offlineOverridesMoving = moving.copy(onlineStatus = "offline")
        assertEquals(com.example.data.VehicleFilter.Offline, offlineOverridesMoving.effectiveCategory)

        val inactiveOverridesOffline = offlineOverridesMoving.copy(isActive = false)
        assertEquals(com.example.data.VehicleFilter.Inactive, inactiveOverridesOffline.effectiveCategory)

        val expiredOverridesAll = inactiveOverridesOffline.copy(isExpired = true)
        assertEquals(com.example.data.VehicleFilter.Expired, expiredOverridesAll.effectiveCategory)
    }

    @Test
    fun `support contact normalization and custom WhatsApp URL routing work cleanly`() {
        assertEquals("01721197074" to "8801721197074", com.example.data.normalizeSupportContactNumber("01721197074"))
        assertEquals("01815751071" to "8801815751071", com.example.data.normalizeSupportContactNumber("+880 1815-751071"))
        assertEquals("01911223344" to "8801911223344", com.example.data.normalizeSupportContactNumber("8801911223344"))
        assertNull(com.example.data.normalizeSupportContactNumber(""))
        assertNull(com.example.data.normalizeSupportContactNumber("1234"))

        val customWaUrl = com.example.ui.screens.buildWhatsAppSupportUrl(
            message = "Need support",
            supportPhone = "+8801815751071"
        )
        assertTrue(customWaUrl.startsWith("https://wa.me/8801815751071?text="))

        val customSchemeUrl = com.example.ui.screens.buildWhatsAppDirectSchemeUrl(
            message = "Need support",
            supportPhone = "01815751071"
        )
        assertTrue(customSchemeUrl.startsWith("whatsapp://send?phone=8801815751071&text="))
    }

    @Test
    fun `admin PIN salted SHA-256 hashing verifies correct PIN and rejects invalid PIN`() {
        val salt = com.example.data.PortalPreferencesRepository.generateAdminPinSalt()
        assertTrue(salt.length >= 16)

        val hash = com.example.data.PortalPreferencesRepository.hashAdminPin("2580", salt)
        assertEquals(64, hash.length)
        assertTrue(com.example.data.PortalPreferencesRepository.verifyAdminPin("2580", salt, hash))
        assertFalse(com.example.data.PortalPreferencesRepository.verifyAdminPin("9999", salt, hash))
        assertFalse(com.example.data.PortalPreferencesRepository.verifyAdminPin("", salt, hash))
        assertFalse(com.example.data.PortalPreferencesRepository.verifyAdminPin("2580", "", hash))
    }

    @Test
    fun `report accuracy fixes avoid fake 10s durations, honor explicit vs missing ACC, and compute fallbacks`() {
        val client = GpswoxApiClient()
        assertEquals("0m", client.formatDurationCompact(0L, pointCount = 5, allowPointEstimate = false))
        assertEquals("30s", client.formatDurationCompact(0L, pointCount = 3, allowPointEstimate = true))

        val v = testVehicle(99L, "Accuracy-Test", onlineStatus = "online")
        val baseSummary = com.example.data.VehiclePlaybackSummary(
            deviceId = v.id,
            deviceName = v.name,
            distanceLabel = "12.5 km",
            topSpeedKmh = 48,
            moveDuration = "5m",
            stopDuration = "0m",
            points = emptyList(),
            idleDuration = "4m"
        )

        // Missing hardware ACC signal with a brief 30s 0 km/h pause should debounce into a single ON session
        val noAccPoints = listOf(
            com.example.data.PlaybackPoint(23.8000, 90.4000, 30, "2026-12-08 11:00:00", engineOn = null),
            com.example.data.PlaybackPoint(23.8010, 90.4000, 0, "2026-12-08 11:01:00", engineOn = null),
            com.example.data.PlaybackPoint(23.8020, 90.4000, 28, "2026-12-08 11:01:30", engineOn = null)
        )
        val debouncedReport = client.buildEngineOnOffReport(
            vehicle = v,
            summary = baseSummary.copy(points = noAccPoints),
            fromDate = "2026-12-08",
            toDate = "2026-12-08"
        )
        assertEquals(1, debouncedReport.totalOnCount)
        assertEquals(0, debouncedReport.totalOffCount)

        // Explicit hardware ACC=false must NOT be debounced away even if short
        val explicitAccPoints = listOf(
            com.example.data.PlaybackPoint(23.8000, 90.4000, 30, "2026-12-08 11:00:00", engineOn = true),
            com.example.data.PlaybackPoint(23.8010, 90.4000, 0, "2026-12-08 11:01:00", engineOn = false),
            com.example.data.PlaybackPoint(23.8020, 90.4000, 28, "2026-12-08 11:01:30", engineOn = true)
        )
        val strictAccReport = client.buildEngineOnOffReport(
            vehicle = v,
            summary = baseSummary.copy(points = explicitAccPoints),
            fromDate = "2026-12-08",
            toDate = "2026-12-08"
        )
        assertEquals(2, strictAccReport.totalOnCount)
        assertEquals(1, strictAccReport.totalOffCount)

        // Multi-day fallback distributes totalDistanceKm cleanly if point geometry is sparse
        val sparseTwoDayReport = client.buildMileageReport(
            vehicle = v,
            summary = baseSummary.copy(distanceLabel = "20.0 km", points = emptyList()),
            fromDate = "2026-12-07",
            toDate = "2026-12-08"
        )
        assertEquals(20.0, sparseTwoDayReport.dailyBreakdown.sumOf { it.distanceKm }, 0.05)
    }

    @Test
    fun `sanitizeAddressForDisplay rejects coordinate and plus codes and preserves detailed road and area names`() {
        assertNull(GpswoxApiClient.sanitizeAddressForDisplay("22.75338, 91.73801"))
        assertNull(GpswoxApiClient.sanitizeAddressForDisplay("25.95998, 89.69438"))
        assertNull(GpswoxApiClient.sanitizeAddressForDisplay("Lat: 22.75338, Lng: 91.73801"))
        assertNull(GpswoxApiClient.sanitizeAddressForDisplay("P4X7+2G"))
        assertNull(GpswoxApiClient.sanitizeAddressForDisplay("Location unavailable"))
        assertEquals(
            "Demra, Dhaka",
            GpswoxApiClient.sanitizeAddressForDisplay("PF9R+MPJ, Demra, Dhaka")
        )
        assertEquals(
            "Dhaka",
            GpswoxApiClient.sanitizeAddressForDisplay("QX3R+M4 Dhaka")
        )
        assertEquals(
            "Hospital Road, Ulipur, Kurigram",
            GpswoxApiClient.sanitizeAddressForDisplay("Hospital Road, Ulipur, Kurigram")
        )
    }

    @Test
    fun `login video backdrop keeps only green tea garden video and configures Bangla welcome voice`() {
        assertEquals(1, com.example.ui.components.LOGIN_VIDEO_PLAYLIST.size)
        assertEquals(R.raw.login_tea_garden, com.example.ui.components.LOGIN_VIDEO_PLAYLIST[0])

        val speech = com.example.ui.components.LOGIN_WELCOME_BANGLA_SPEECH
        assertTrue(speech.contains("VIP GPS"))
        assertTrue(speech.contains("স্বাগতম"))
        assertTrue(speech.contains("Global Track Security"))
        assertTrue(speech.contains("ধন্যবাদ"))
    }

    @Test
    fun `map HTML scales vehicles proportionally with zoom and pauses animations when hidden`() {
        val html = com.example.ui.screens.buildCarFleetLeafletHtml()
        assertTrue(html.contains("function calcVehicleZoomScale(z)"))
        assertTrue(html.contains("Math.min(2.55, 1.0 + (z - 14) * 0.26)"))
        assertTrue(html.contains("--label-shift"))
        assertTrue(html.contains("map.on('zoomanim'"))
        assertTrue(html.contains("body.map-paused"))
        assertTrue(html.contains("catalogKeys.length > 80"))

        val updateStart = html.indexOf("window.updateVehicles = function")
        assertTrue(updateStart >= 0)
        val updateBody = html.substring(updateStart)
        assertFalse(updateBody.contains("safeInvalidateSize()"))
    }

    @Test
    fun `map HTML configures 3D highway chase tilt, road-aligned heading rotation, and tilted pan math`() {
        val html = com.example.ui.screens.buildCarFleetLeafletHtml()
        assertTrue(html.contains("perspective: 1000px"))
        assertTrue(html.contains("id=\"map-tilt\""))
        assertTrue(html.contains("window.set3DChaseEnabled"))
        assertTrue(html.contains("window.registerChaseSpriteCatalog"))
        assertTrue(html.contains("function resolveMarkerChaseMode"))
        assertTrue(html.contains("Math.abs(netDeg) <= 40"))
        assertTrue(html.contains("var tiltFactor = isMapTilted()"))
        assertTrue(html.contains("car-stage.chase-mode"))
        assertTrue(html.contains("image-rendering: auto"))
        assertTrue(html.contains("st.rotEl.style.transform = 'rotate(' + cDeg.toFixed(1) + 'deg)'"))
        assertFalse(html.contains("computeRealisticPose"))
        assertFalse(html.contains("scaleX("))

        val suvMovingKey = com.example.ui.screens.VehicleSpriteRenderer.resolveChaseSpriteKey("suv", "moving")
        val suvIdleKey = com.example.ui.screens.VehicleSpriteRenderer.resolveChaseSpriteKey("suv", "idle")
        val presetPickupKey = com.example.ui.screens.VehicleSpriteRenderer.resolveChaseSpriteKey("car", "moving", "veh:pickup")
        assertEquals("ch7_suv_moving", suvMovingKey)
        assertEquals("ch7_suv_idle", suvIdleKey)
        assertEquals("ch7_pickup_moving", presetPickupKey)
    }

    @Test
    fun `map HTML enables fast 60fps animation cadence and buffered tiles without tile-pane filter`() {
        val html = com.example.ui.screens.buildCarFleetLeafletHtml()
        assertTrue(html.contains("keepBuffer: 4"))
        assertTrue(html.contains("updateWhenZooming: false"))
        assertTrue(html.contains(") ? 28 : 15;"))
        assertTrue(html.contains("window.setMapQualityMode"))
        assertTrue(html.contains("body.map-quality-low"))
        assertFalse(html.contains(".leaflet-tile-pane {"))
        assertFalse(html.contains("rgba(22, 163, 74, 0.10)"))
    }

    @Test
    fun `buildLoginGatewayCandidates builds origin and scheme fallbacks for any server URL`() {
        val client = com.example.data.GpswoxApiClient()
        val subpathCandidates = client.buildLoginGatewayCandidates(
            "https://track.company.com:8443/gps",
            allowHttpFallback = true
        )
        assertEquals(
            listOf(
                "https://track.company.com:8443/gps",
                "https://track.company.com:8443",
                "http://track.company.com:8443/gps",
                "http://track.company.com:8443"
            ),
            subpathCandidates
        )

        val lockedHttps = client.buildLoginGatewayCandidates(
            "https://secure.gps.example",
            allowHttpFallback = false
        )
        assertEquals(listOf("https://secure.gps.example"), lockedHttps)

        val plainIp = client.buildLoginGatewayCandidates("103.45.12.88:8082", allowHttpFallback = true)
        assertEquals(
            listOf(
                "https://103.45.12.88:8082",
                "http://103.45.12.88:8082"
            ),
            plainIp
        )

        assertFalse(
            com.example.ui.screens.shouldApplyPortalBranding(
                pageUrl = "https://other-gps.example.com/login",
                gatewayUrl = "https://other-gps.example.com"
            )
        )
    }

    @Test
    fun `normalizeUrl handles uppercase quotes ports ip subpaths and login suffixes`() {
        assertEquals(
            "https://track.example.com",
            com.example.data.PortalPreferencesRepository.normalizeUrl("  \"HTTPS://TRACK.Example.COM/login.php?ref=1\" ")
        )
        assertEquals(
            "http://103.45.12.88:8082",
            com.example.data.PortalPreferencesRepository.normalizeUrl("http://103.45.12.88:8082/#/login")
        )
        assertEquals(
            "https://panel.company.com/gps",
            com.example.data.PortalPreferencesRepository.normalizeUrl("panel.company.com/gps/authentication/create")
        )
        assertEquals(
            "https://fleet.io",
            com.example.data.PortalPreferencesRepository.normalizeUrl("https://fleet.io/users/sign_in")
        )
    }

    @Test
    fun `buildExpandedLoginCandidates handles www toggle subpaths http fallback and custom port HTTP preservation`() {
        val client = GpswoxApiClient()
        val domainCandidates = client.buildExpandedLoginCandidates("https://track.example.com/gps", allowHttpFallback = true)
        assertEquals(
            listOf(
                "https://track.example.com/gps",
                "https://track.example.com",
                "https://www.track.example.com/gps",
                "https://www.track.example.com",
                "http://track.example.com/gps",
                "http://track.example.com",
                "http://www.track.example.com/gps",
                "http://www.track.example.com"
            ),
            domainCandidates
        )

        val customHttpIp = client.buildExpandedLoginCandidates("http://103.45.12.88:8082", allowHttpFallback = true)
        assertEquals(listOf("http://103.45.12.88:8082"), customHttpIp)
    }

    @Test
    fun `billing params and form parser preserve multi-vehicle ids and 1-year duration`() {
        val v1 = testVehicle(id = 101L, name = "Car-01")
        val v2 = testVehicle(id = 202L, name = "Truck-02")
        val multiYearParams = com.example.data.BillingFormParser.buildPaymentParams(
            apiHash = "hash123",
            vehicles = listOf(v1, v2),
            periodMonths = 12,
            includePostArrayAliases = true
        )
        assertFalse("Multi-vehicle params must omit single device_id override", multiYearParams.any { it.first == "device_id" })
        assertTrue(multiYearParams.contains("device_ids" to "101,202"))
        assertEquals(listOf("101", "202"), multiYearParams.filter { it.first == "devices[]" }.map { it.second })
        assertEquals(listOf("101", "202"), multiYearParams.filter { it.first == "device_id[]" }.map { it.second })
        assertTrue(multiYearParams.contains("months" to "12"))
        assertTrue(multiYearParams.contains("duration" to "year"))
        assertTrue(multiYearParams.contains("billing_cycle" to "yearly"))

        val html = """
            <html>
              <head><meta name="csrf-token" content="meta-csrf-999"></head>
              <body>
                <form action="/payments/checkout" method="POST">
                  <input type="hidden" name="_token" value="form-csrf-777">
                  <input type="checkbox" name="devices[]" value="101" checked> Car-01
                  <input type="checkbox" name="devices[]" value="202"> Truck-02
                  <input type="radio" name="plan_id" value="plan_1m" data-months="1" checked> 1 Month Current Bill
                  <input type="radio" name="plan_id" value="plan_12m" data-months="12"> Whole Year (12 months - 20% off)
                </form>
              </body>
            </html>
        """.trimIndent()

        val submissions = com.example.data.BillingFormParser.extractBillingFormSubmissions(
            html = html,
            pageUrl = "https://moveongps.com/payments/subscriptions",
            baseGatewayUrl = "https://moveongps.com",
            vehicles = listOf(v1, v2),
            periodMonths = 12
        )
        assertEquals(1, submissions.size)
        val sub = submissions.first()
        assertEquals("https://moveongps.com/payments/checkout", sub.actionUrl)
        assertEquals("POST", sub.method)
        assertEquals("form-csrf-777", sub.csrfToken)
        assertTrue(sub.fields.contains("plan_id" to "plan_12m"))
        assertFalse(sub.fields.contains("plan_id" to "plan_1m"))
        assertEquals(listOf("101", "202"), sub.fields.filter { it.first == "devices[]" }.map { it.second })
        assertTrue(sub.fields.contains("months" to "12"))
    }

    @Test
    fun `appendPaymentParams replaces 1-month query with 12-month and strips stale device_id for multi-vehicle`() {
        val client = GpswoxApiClient()
        val v1 = testVehicle(id = 11L, name = "V1")
        val v2 = testVehicle(id = 22L, name = "V2")

        val updated = client.appendPaymentParams(
            url = "https://moveongps.com/payments/subscriptions?device_id=11&months=1&period=1",
            base = "https://moveongps.com",
            vehicles = listOf(v1, v2),
            periodMonths = 12
        )
        assertFalse(updated.contains("device_id="))
        assertTrue(updated.contains("device_ids=11%2C22") || updated.contains("device_ids=11,22"))
        assertTrue(updated.contains("devices%5B%5D=11") || updated.contains("devices[]=11"))
        assertTrue(updated.contains("devices%5B%5D=22") || updated.contains("devices[]=22"))
        assertTrue(updated.contains("months=12"))
        assertTrue(updated.contains("period=12"))
        assertFalse(updated.contains("months=1&") || updated.endsWith("months=1"))

        val external = "https://api.paystation.com.bd/checkout/TOKEN-123"
        assertEquals(
            external,
            client.appendPaymentParams(
                url = external,
                base = "https://moveongps.com",
                vehicles = listOf(v1, v2),
                periodMonths = 12
            )
        )
    }

    @Test
    fun `checkout helper JS targets portal host only and embeds selected vehicle ids and duration`() {
        assertTrue(
            com.example.ui.screens.isSamePortalHostForCheckout(
                pageUrl = "https://moveongps.com/payments/subscriptions",
                portalBaseUrl = "https://moveongps.com"
            )
        )
        assertFalse(
            com.example.ui.screens.isSamePortalHostForCheckout(
                pageUrl = "https://api.paystation.com.bd/checkout/ABC",
                portalBaseUrl = "https://moveongps.com"
            )
        )
        val js = com.example.ui.screens.buildBillingCheckoutHelperJs(
            vehicles = listOf(testVehicle(id = 301L, name = "A"), testVehicle(id = 302L, name = "B")),
            periodMonths = 12
        )
        assertTrue(js.contains("[\"301\",\"302\"]"))
        assertTrue(js.contains("targetMonths = 12"))
        assertTrue(js.contains("global track security"))
        assertTrue(js.contains("paystation"))
        assertTrue(js.contains("unblockBillingLoadingCurtain"))
        assertTrue(js.contains("#loading"))

        val gatewayHtml = """
            <html>
              <body>
                <form action="/payments/checkout" method="POST">
                  <input type="hidden" name="_token" value="tok-555">
                  <input type="checkbox" name="devices[]" value="301"> A
                  <input type="checkbox" name="devices[]" value="302"> B
                  <select name="payment_method">
                    <option value="bkash" selected>bKash</option>
                    <option value="global_track_security">Global Track Security</option>
                  </select>
                  <select name="months">
                    <option value="1" selected>1 Month</option>
                    <option value="12">12 Months</option>
                  </select>
                </form>
              </body>
            </html>
        """.trimIndent()
        val gwSubs = com.example.data.BillingFormParser.extractBillingFormSubmissions(
            html = gatewayHtml,
            pageUrl = "https://moveongps.com/payments/subscriptions",
            baseGatewayUrl = "https://moveongps.com",
            vehicles = listOf(testVehicle(id = 301L, name = "A"), testVehicle(id = 302L, name = "B")),
            periodMonths = 12
        )
        assertEquals(1, gwSubs.size)
        assertTrue(gwSubs.first().fields.contains("payment_method" to "global_track_security"))
        assertTrue(gwSubs.first().fields.contains("months" to "12"))

        val competingFormsHtml = """
            <html>
              <body>
                <form action="/payments/bkash/pay" method="POST">
                  <input type="hidden" name="gateway" value="bkash">
                  <button type="submit">Pay with bKash</button>
                </form>
                <form action="/payments/checkout" method="POST">
                  <input type="hidden" name="gateway" value="global_track_security">
                  <input type="checkbox" name="devices[]" value="301"> A
                  <select name="months"><option value="12">12 Months</option></select>
                  <button type="submit">Global Track Security</button>
                </form>
              </body>
            </html>
        """.trimIndent()
        val multiFormSubs = com.example.data.BillingFormParser.extractBillingFormSubmissions(
            html = competingFormsHtml,
            pageUrl = "https://moveongps.com/payments/subscriptions",
            baseGatewayUrl = "https://moveongps.com",
            vehicles = listOf(testVehicle(id = 301L, name = "A")),
            periodMonths = 12
        )
        assertTrue(multiFormSubs.isNotEmpty())
        assertEquals("https://moveongps.com/payments/checkout", multiFormSubs.first().actionUrl)

        val loginRedirectJs = com.example.ui.screens.buildPortalLoginRedirectJs(
            targetCheckoutUrl = "https://moveongps.com/payments/subscriptions?months=12",
            identifier = "global.t",
            password = "pass\"word"
        )
        assertTrue(loginRedirectJs.contains("https://moveongps.com/payments/subscriptions?months=12"))
        assertTrue(loginRedirectJs.contains("\"global.t\""))
        assertTrue(loginRedirectJs.contains("\"pass\\\"word\""))
        assertTrue(loginRedirectJs.contains("input[name=\"login\"]"))
        assertTrue(loginRedirectJs.contains("offsetParent"))
        assertTrue(loginRedirectJs.contains("__vipGpsCheckoutAttempts"))
        assertTrue(loginRedirectJs.contains("getModalContent"))
        assertTrue(loginRedirectJs.contains("unblockLoadingCurtain"))
        assertTrue(loginRedirectJs.contains("isAdminOrObjects"))
        assertTrue(js.contains("isAdminOrObjects"))
        assertTrue(js.contains("tryAutoAdvanceToGateway"))

        val base = "https://moveongps.com"
        assertTrue(GpswoxApiClient.isNonBillingPortalUrl("https://moveongps.com/", base))
        assertTrue(GpswoxApiClient.isNonBillingPortalUrl("https://moveongps.com/objects", base))
        assertTrue(GpswoxApiClient.isNonBillingPortalUrl("https://moveongps.com/objects?id=1", base))
        assertTrue(GpswoxApiClient.isNonBillingPortalUrl("https://moveongps.com/admin", base))
        assertTrue(GpswoxApiClient.isNonBillingPortalUrl("https://moveongps.com/admin/objects", base))
        assertFalse(GpswoxApiClient.isNonBillingPortalUrl("https://moveongps.com/payments/subscriptions", base))
        assertFalse(GpswoxApiClient.isNonBillingPortalUrl("https://moveongps.com/payments/checkout?plan_id=2", base))
        assertFalse(GpswoxApiClient.isNonBillingPortalUrl("https://api.paystation.com.bd/checkout/TOKEN-123", base))
        assertNull(GpswoxApiClient.normalizePaymentUrl("https://moveongps.com/objects", base))
        assertNull(GpswoxApiClient.normalizePaymentUrl("https://moveongps.com/admin/objects", base))

        val implicitGetHtml = """
            <html>
              <head><meta name="csrf-token" content="meta-tok-123"></head>
              <body>
                <form action="/payments/checkout">
                  <select name="gateway"><option value="paystation" selected>PayStation</option></select>
                  <select name="months"><option value="12" selected>12 Months</option></select>
                </form>
              </body>
            </html>
        """.trimIndent()
        val implicitGetSubs = com.example.data.BillingFormParser.extractBillingFormSubmissions(
            html = implicitGetHtml,
            pageUrl = "https://moveongps.com/payments/subscriptions",
            baseGatewayUrl = base,
            vehicles = listOf(testVehicle(id = 301L, name = "A")),
            periodMonths = 12
        )
        assertEquals(1, implicitGetSubs.size)
        assertEquals("GET", implicitGetSubs.first().method)

        val multiFormPlanHtml = """
            <html><body>
              <form action="/payments/checkout" method="GET">
                <input type="hidden" name="plan_id" value="1">
                <button type="submit">1 Month Monthly Plan</button>
              </form>
              <form action="/payments/checkout" method="GET">
                <input type="hidden" name="plan_id" value="12">
                <button type="submit">1 Year 12 Months Annual Plan</button>
              </form>
            </body></html>
        """.trimIndent()
        val yearFirstForms = com.example.data.BillingFormParser.extractBillingFormSubmissions(
            html = multiFormPlanHtml,
            pageUrl = "https://moveongps.com/payments/subscriptions",
            baseGatewayUrl = base,
            vehicles = listOf(testVehicle(id = 401L, name = "B")),
            periodMonths = 12
        )
        assertTrue(yearFirstForms.isNotEmpty())
        assertEquals("12", yearFirstForms.first().fields.firstOrNull { it.first == "plan_id" }?.second)
        assertTrue(js.contains("findActiveBillingModal"))

        val apiClient = GpswoxApiClient()
        val navHtml = """
            <html><body>
              <a href="javascript:;" data-url="https://moveongps.com/payments/subscriptions" data-modal="subscriptions">Subscriptions</a>
              <a href="/objects">Objects</a>
            </body></html>
        """.trimIndent()
        assertEquals(
            "https://moveongps.com/payments/subscriptions",
            apiClient.extractBestPortalCheckoutLinkFromHtml(navHtml, "https://moveongps.com/objects", base)
        )
        assertTrue(loginRedirectJs.contains("VipGpsCheckoutBridge"))
        assertTrue(loginRedirectJs.contains("findBestDomBillingTrigger"))
        assertTrue(loginRedirectJs.contains("probeBillingRoutesInWebView"))
    }

    @Test
    fun `buildCleanApiPaymentParams separates collision-free minimal, numeric, text period, duration value, array, csv, and json modes`() {
        val single = listOf(testVehicle(id = 458L, name = "A").copy(imei = "353612098765432"))
        val multi = listOf(testVehicle(id = 101L, name = "V1"), testVehicle(id = 102L, name = "V2"))

        val minimalYear = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.MINIMAL_MONTHS
        )
        assertTrue(minimalYear.contains("user_api_hash" to "hash123"))
        assertTrue(minimalYear.contains("device_id" to "458"))
        assertTrue(minimalYear.contains("months" to "12"))
        assertFalse(minimalYear.any { it.first == "period" || it.first == "duration" })

        val cleanSingleYear = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC
        )
        assertTrue(cleanSingleYear.contains("months" to "12"))
        assertTrue(cleanSingleYear.contains("period" to "12"))
        assertTrue(cleanSingleYear.contains("duration" to "12"))
        assertTrue(cleanSingleYear.contains("years" to "1"))
        assertTrue(cleanSingleYear.contains("yearly" to "1"))
        assertFalse(cleanSingleYear.any { it.second == "year" || it.second == "month" })

        val textYear = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.TEXT_PERIOD
        )
        assertTrue(textYear.contains("period" to "yearly"))
        assertTrue(textYear.contains("duration" to "year"))
        assertTrue(textYear.contains("billing_cycle" to "yearly"))
        assertTrue(textYear.contains("plan" to "yearly"))

        val durationTypeYear = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.DURATION_VALUE_TYPE
        )
        assertTrue(durationTypeYear.contains("duration_type" to "years"))
        assertTrue(durationTypeYear.contains("duration_value" to "1"))
        assertTrue(durationTypeYear.contains("plan_id" to "12"))

        // Multi-vehicle array mode must NOT mix scalar `device_ids` and array `device_ids[]`
        val cleanMulti = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = multi,
            periodMonths = 1,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC
        )
        assertFalse(cleanMulti.any { it.first == "device_id" || it.first == "device_ids" || it.first == "ids" })
        assertTrue(cleanMulti.contains("device_ids[]" to "101"))
        assertTrue(cleanMulti.contains("device_ids[]" to "102"))

        val devicesArrMulti = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = multi,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.MULTI_ARRAY_DEVICES
        )
        assertFalse(devicesArrMulti.any { it.first == "device_ids" || it.first == "device_ids[]" })
        assertTrue(devicesArrMulti.contains("devices[]" to "101"))
        assertTrue(devicesArrMulti.contains("devices[]" to "102"))

        val csvMulti = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = multi,
            periodMonths = 1,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.MULTI_CSV_DEVICE_IDS
        )
        assertFalse(csvMulti.any { it.first == "device_ids[]" || it.first == "devices[]" })
        assertTrue(csvMulti.contains("device_ids" to "101,102"))

        val commaMulti = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = multi,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.MULTI_DEVICE_COMMA
        )
        assertTrue(commaMulti.contains("device_id" to "101,102"))
        assertTrue(commaMulti.contains("ids" to "101,102"))
        assertTrue(commaMulti.contains("months" to "12"))

        val legacySingle = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 1,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.LEGACY_MINIMAL
        )
        assertEquals(3, legacySingle.size)
        assertFalse(legacySingle.any { it.first == "months" || it.first == "duration" })

        val jsonMultiYear = com.example.data.BillingFormParser.buildCleanApiPaymentJson(
            apiHash = "hash123",
            vehicles = multi,
            periodMonths = 12
        )
        assertTrue(jsonMultiYear.contains("\"device_ids\":[101,102]"))
        assertTrue(jsonMultiYear.contains("\"months\":12"))
        assertTrue(jsonMultiYear.contains("\"yearly\":1"))

        val fullCompatMonth = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 1,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.FULL_COMPAT,
            includePostArrayAliases = true
        )
        assertTrue(fullCompatMonth.contains("duration_months" to "1"))
        assertTrue(fullCompatMonth.contains("billing_cycle" to "monthly"))

        val gatewayPaystation = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 1,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION,
            serverPlanId = "plan_5"
        )
        assertTrue(gatewayPaystation.contains("gateway" to "paystation"))
        assertTrue(gatewayPaystation.contains("payment_gateway" to "paystation"))
        assertTrue(gatewayPaystation.contains("plan_id" to "plan_5"))

        val noImeiSingle = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 1,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.CLEAN_DEVICE_ID_ONLY
        )
        assertTrue(noImeiSingle.contains("device_id" to "458"))
        assertFalse(noImeiSingle.any { it.first == "imei" })
    }

    @Test
    fun `isActionableBillingHtml rejects portal map shell and objects redirects while accepting billing forms`() {
        val apiClient = GpswoxApiClient()
        val base = "https://moveongps.com"
        val mapShellHtml = """
            <html><body>
              <div id="map"></div>
              <a href="#objects">Objects</a><a href="#events">Events</a><a href="#history">History</a>
            </body></html>
        """.trimIndent()
        assertFalse(apiClient.isActionableBillingHtml(mapShellHtml, base))

        val jsRedirectToObjects = """
            <html><body><script>window.location.href = '/objects';</script></body></html>
        """.trimIndent()
        assertFalse(apiClient.isActionableBillingHtml(jsRedirectToObjects, base))

        val realBillingHtml = """
            <html><body>
              <form action="/payments/checkout" method="POST">
                <input type="hidden" name="gateway" value="paystation">
                <button type="submit">Pay with Global Track Security</button>
              </form>
            </body></html>
        """.trimIndent()
        assertTrue(apiClient.isActionableBillingHtml(realBillingHtml, base))
        assertNull(
            GpswoxApiClient.normalizePaymentUrl(
                "<script>window.location.href='https://api.paystation.com.bd/checkout/DBILL-702';</script>",
                base
            )
        )
    }

    @Test
    fun `large fleet all-vehicles billing uses compact query params, paystation multi modes, and collision-free form fields`() {
        val largeFleet = (1L..75L).map { id -> testVehicle(id = id, name = "Truck-$id") }

        val devicesPaystation = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash_all",
            vehicles = largeFleet,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.MULTI_DEVICES_PAYSTATION,
            serverPlanId = "annual_vip"
        )
        assertEquals(75, devicesPaystation.count { it.first == "devices[]" })
        assertFalse(devicesPaystation.any { it.first == "device_ids" || it.first == "device_ids[]" || it.first == "device_id[]" })
        assertTrue(devicesPaystation.contains("gateway" to "paystation"))
        assertTrue(devicesPaystation.contains("payment_gateway" to "paystation"))
        assertTrue(devicesPaystation.contains("payment_method" to "paystation"))
        assertTrue(devicesPaystation.contains("plan_id" to "annual_vip"))
        assertTrue(devicesPaystation.contains("months" to "12"))
        assertTrue(devicesPaystation.contains("yearly" to "1"))

        val singularDeviceIdArray = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash_all",
            vehicles = largeFleet,
            periodMonths = 1,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.MULTI_SINGULAR_DEVICE_ID_ARRAY
        )
        assertEquals(75, singularDeviceIdArray.count { it.first == "device_id[]" })
        assertFalse(singularDeviceIdArray.any { it.first == "device_ids" || it.first == "devices[]" || it.first == "device_ids[]" })
        assertTrue(singularDeviceIdArray.contains("months" to "1"))

        val compactSingle = com.example.data.BillingFormParser.buildCompactWebPaymentParams(
            apiHash = "hash_all",
            vehicles = listOf(largeFleet.first()),
            periodMonths = 1
        )
        assertTrue(compactSingle.contains("device_id" to "1"))
        assertTrue(compactSingle.contains("months" to "1"))
        assertTrue(compactSingle.contains("billing_cycle" to "monthly"))

        val compactAll = com.example.data.BillingFormParser.buildCompactWebPaymentParams(
            apiHash = "hash_all",
            vehicles = largeFleet,
            periodMonths = 12
        )
        val expectedCsv = (1L..75L).joinToString(",")
        assertTrue(compactAll.contains("device_ids" to expectedCsv))
        assertFalse(compactAll.any { it.first == "devices[]" || it.first == "device_id[]" })
        assertTrue(compactAll.contains("months" to "12"))
        assertTrue(compactAll.contains("billing_cycle" to "yearly"))

        val client = GpswoxApiClient()
        val appendedLargeUrl = client.appendPaymentParams(
            url = "https://moveongps.com/payments/checkout?gateway=paystation",
            base = "https://moveongps.com",
            vehicles = largeFleet,
            periodMonths = 12
        )
        assertTrue(appendedLargeUrl.contains("device_ids="))
        assertFalse(appendedLargeUrl.contains("devices%5B%5D=") || appendedLargeUrl.contains("devices[]="))
        assertTrue(appendedLargeUrl.contains("months=12"))

        // Fallback HTML form with >10 vehicles must never mix device_ids with device_ids[]
        val fallbackFormHtml = """
            <html><body>
              <form action="/payments/checkout" method="POST">
                <input type="hidden" name="gateway" value="paystation">
                <select name="months"><option value="12">12 Months</option></select>
              </form>
            </body></html>
        """.trimIndent()
        val fleet25 = largeFleet.take(25)
        val fallbackSubs = com.example.data.BillingFormParser.extractBillingFormSubmissions(
            html = fallbackFormHtml,
            pageUrl = "https://moveongps.com/payments/subscriptions",
            baseGatewayUrl = "https://moveongps.com",
            vehicles = fleet25,
            periodMonths = 12
        )
        assertEquals(1, fallbackSubs.size)
        val subFields = fallbackSubs.first().fields
        assertTrue(subFields.any { it.first == "device_ids" && it.second == (1L..25L).joinToString(",") })
        assertEquals(25, subFields.count { it.first == "devices[]" })
        assertFalse(subFields.any { it.first == "device_ids[]" })

        // <select multiple> without [] suffix still binds every selected vehicle
        val multiSelectHtml = """
            <html><body>
              <form action="/payments/checkout" method="POST">
                <input type="hidden" name="gateway" value="paystation">
                <select name="vehicles" multiple>
                  <option value="1">Car 1</option>
                  <option value="2">Car 2</option>
                </select>
                <select name="months"><option value="1">1 Month</option></select>
              </form>
            </body></html>
        """.trimIndent()
        val multiSelectSubs = com.example.data.BillingFormParser.extractBillingFormSubmissions(
            html = multiSelectHtml,
            pageUrl = "https://moveongps.com/payments/subscriptions",
            baseGatewayUrl = "https://moveongps.com",
            vehicles = fleet25,
            periodMonths = 1
        )
        assertEquals(1, multiSelectSubs.size)
        assertEquals(25, multiSelectSubs.first().fields.count { it.first == "vehicles" })
    }

    @Test
    fun `yearly explicit mode, hidden 1-month form overrides, preceding radio labels, and appendPaymentParams preserve 1-year duration`() {
        val single = listOf(testVehicle(id = 462L, name = "01339905052"))
        val yearlyParams = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT,
            serverPlanId = "plan_1y_2"
        )
        assertTrue(yearlyParams.contains("device_id" to "462"))
        assertTrue(yearlyParams.contains("months" to "12"))
        assertTrue(yearlyParams.contains("duration_months" to "12"))
        assertTrue(yearlyParams.contains("period" to "12"))
        assertTrue(yearlyParams.contains("years" to "1"))
        assertTrue(yearlyParams.contains("yearly" to "1"))
        assertTrue(yearlyParams.contains("is_yearly" to "1"))
        assertTrue(yearlyParams.contains("duration" to "year"))
        assertTrue(yearlyParams.contains("duration_type" to "years"))
        assertTrue(yearlyParams.contains("duration_value" to "1"))
        assertTrue(yearlyParams.contains("billing_cycle" to "yearly"))
        assertTrue(yearlyParams.contains("plan_id" to "plan_1y_2"))
        assertTrue(yearlyParams.contains("gateway" to "paystation"))

        // Form with 1-month hidden defaults + preceding label for 1-year radio must NOT retain 1-month defaults!
        val htmlWithHiddenDefaults = """
            <html><body>
              <form action="/payments/checkout" method="POST">
                <input type="hidden" name="duration" value="month">
                <input type="hidden" name="duration_type" value="months">
                <input type="hidden" name="duration_value" value="1">
                <input type="hidden" name="billing_cycle" value="monthly">
                <input type="hidden" name="plan_id" value="1">
                <label>1 Month (150 BDT) <input type="radio" name="plan_id" value="1" checked></label>
                <label>1 Year Whole Year (12 Months) <input type="radio" name="plan_id" value="2"></label>
              </form>
            </body></html>
        """.trimIndent()
        val yearSubs = com.example.data.BillingFormParser.extractBillingFormSubmissions(
            html = htmlWithHiddenDefaults,
            pageUrl = "https://moveongps.com/payments/subscriptions",
            baseGatewayUrl = "https://moveongps.com",
            vehicles = single,
            periodMonths = 12
        )
        assertEquals(1, yearSubs.size)
        val f = yearSubs.first().fields
        assertTrue(f.contains("plan_id" to "2"))
        assertFalse(f.contains("plan_id" to "1"))
        assertFalse(f.contains("duration" to "month"))
        assertFalse(f.contains("duration_type" to "months"))
        assertFalse(f.contains("billing_cycle" to "monthly"))
        assertTrue(f.contains("duration" to "year"))
        assertTrue(f.contains("duration_type" to "years"))
        assertTrue(f.contains("duration_value" to "1"))
        assertTrue(f.contains("billing_cycle" to "yearly"))
        assertTrue(f.contains("years" to "1"))
        assertTrue(f.contains("yearly" to "1"))

        val client = GpswoxApiClient()
        val appended = client.appendPaymentParams(
            url = "https://moveongps.com/payments/checkout?duration=month&duration_type=months&months=1",
            base = "https://moveongps.com",
            vehicles = single,
            periodMonths = 12
        )
        assertTrue(appended.contains("months=12"))
        assertTrue(appended.contains("duration=year"))
        assertTrue(appended.contains("duration_type=years"))
        assertTrue(appended.contains("duration_value=1"))
        assertTrue(appended.contains("billing_cycle=yearly"))
        assertTrue(appended.contains("yearly=1"))
    }

    @Test
    fun `yearly singular mode, json plan payload, checkout amount extraction, mismatch detector, and html radio plan capture work`() {
        val single = listOf(testVehicle(id = 462L, name = "01339905052"))
        val singularParams = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.YEARLY_SINGULAR_TEXT,
            serverPlanId = "plan_yr_9"
        )
        assertTrue(singularParams.contains("period" to "yearly"))
        assertTrue(singularParams.contains("duration_type" to "year"))
        assertTrue(singularParams.contains("duration" to "12"))
        assertTrue(singularParams.contains("duration_value" to "1"))
        assertTrue(singularParams.contains("billing_cycle" to "yearly"))
        assertTrue(singularParams.contains("plan_id" to "plan_yr_9"))
        assertTrue(singularParams.contains("device_plan_id" to "plan_yr_9"))
        assertTrue(singularParams.contains("billing_plan_id" to "plan_yr_9"))

        val jsonStr = com.example.data.BillingFormParser.buildCleanApiPaymentJson(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 12,
            gateway = "paystation",
            serverPlanId = "plan_yr_9"
        )
        assertTrue(jsonStr.contains("\"months\":12"))
        assertTrue(jsonStr.contains("\"billing_cycle\":\"yearly\""))
        assertTrue(jsonStr.contains("\"plan_id\":\"plan_yr_9\""))
        assertTrue(jsonStr.contains("\"device_plan_id\":\"plan_yr_9\""))
        assertTrue(jsonStr.contains("\"yearly\":1"))

        val client = GpswoxApiClient()
        assertEquals(
            150.0,
            client.extractAmountHintFromCheckoutBody(
                """<html><body><div>Invoice DBILL-123</div><div>Gateway Fee: BDT 0.00</div><div>TOTAL: BDT 150.00</div></body></html>"""
            ) ?: -1.0,
            0.01
        )
        assertEquals(
            1440.0,
            client.extractAmountHintFromCheckoutBody(
                """<html><body><div>Charge BDT 20.00</div><div>TOTAL: BDT 1,440.00</div></body></html>"""
            ) ?: -1.0,
            0.01
        )

        // Monthly mismatch rejection tests
        assertTrue(
            client.isLikelyMonthlyInvoiceMismatch(
                periodMonths = 12,
                expectedMonthlyTotal = 150.0,
                detectedAmount = 150.0
            )
        )
        assertTrue(
            client.isLikelyMonthlyInvoiceMismatch(
                periodMonths = 12,
                expectedMonthlyTotal = 150.0,
                detectedMonths = 1
            )
        )
        assertTrue(
            client.isLikelyMonthlyInvoiceMismatch(
                periodMonths = 12,
                expectedMonthlyTotal = 150.0,
                detectedPeriodText = "monthly"
            )
        )
        assertFalse(
            client.isLikelyMonthlyInvoiceMismatch(
                periodMonths = 12,
                expectedMonthlyTotal = 150.0,
                detectedAmount = 1440.0
            )
        )
        assertFalse(
            client.isLikelyMonthlyInvoiceMismatch(
                periodMonths = 1,
                expectedMonthlyTotal = 150.0,
                detectedAmount = 150.0
            )
        )

        // Extended HTML plan discovery (<input type="radio"> & <form> hidden & data-plan-id)
        client.capturePlanIdsFromBillingHtml(
            html = """
                <form action="/payments/checkout">
                  <input type="hidden" name="plan_id" value="hidden_1y_77">
                  <span>1 Year Annual Subscription (20% Off)</span>
                </form>
            """.trimIndent(),
            baseHost = "unit-plan-host.example"
        )
        val appendedWithPlan = client.appendPaymentParams(
            url = "https://unit-plan-host.example/payments/checkout",
            base = "https://unit-plan-host.example",
            vehicles = single,
            periodMonths = 12
        )
        assertTrue(appendedWithPlan.contains("plan_id=hidden_1y_77"))
        assertTrue(appendedWithPlan.contains("device_plan_id=hidden_1y_77"))

        // Clean month-based & days-based yearly modes must NOT emit duration_value=1
        val cleanMonthsParams = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS
        )
        assertTrue(cleanMonthsParams.contains("months" to "12"))
        assertTrue(cleanMonthsParams.contains("month" to "12"))
        assertTrue(cleanMonthsParams.contains("period_months" to "12"))
        assertTrue(cleanMonthsParams.contains("total_months" to "12"))
        assertTrue(cleanMonthsParams.contains("duration_type" to "months"))
        assertTrue(cleanMonthsParams.contains("duration_value" to "12"))
        assertTrue(cleanMonthsParams.contains("type" to "yearly"))
        assertTrue(cleanMonthsParams.contains("plan_type" to "yearly"))
        assertTrue(cleanMonthsParams.contains("billing_type" to "yearly"))
        assertFalse(cleanMonthsParams.contains("duration_value" to "1"))
        assertFalse(cleanMonthsParams.any { it.first == "plan" })

        val multiPair = listOf(testVehicle(id = 101L, name = "V1"), testVehicle(id = 102L, name = "V2"))
        val multiArrayIds = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = multiPair,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.MULTI_ARRAY_IDS
        )
        assertEquals(2, multiArrayIds.count { it.first == "ids[]" })
        assertTrue(multiArrayIds.contains("ids[]" to "101"))
        assertTrue(multiArrayIds.contains("ids[]" to "102"))
        assertTrue(multiArrayIds.contains("gateway" to "paystation"))

        val multiCsvDevices = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = multiPair,
            periodMonths = 1,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.MULTI_CSV_DEVICES
        )
        assertTrue(multiCsvDevices.contains("devices" to "101,102"))
        assertTrue(multiCsvDevices.contains("device" to "101,102"))

        val daysAndYearsParams = com.example.data.BillingFormParser.buildCleanApiPaymentParams(
            apiHash = "hash123",
            vehicles = single,
            periodMonths = 12,
            mode = com.example.data.BillingFormParser.ApiPayParamMode.YEARLY_DAYS_AND_YEARS
        )
        assertTrue(daysAndYearsParams.contains("days" to "365"))
        assertTrue(daysAndYearsParams.contains("years" to "1"))
        assertTrue(daysAndYearsParams.contains("yearly" to "1"))

        assertEquals(
            150.0,
            client.extractAmountHintFromCheckoutBody(
                "<html><body><div>Payable Amount</div><div>Tk. 150.00</div></body></html>"
            ) ?: -1.0,
            0.01
        )
        val guardNoRate = com.example.ui.screens.buildPayStationAmountCheckJs(null)
        assertTrue(guardNoRate.contains("var threshold = 0.0;"))
        assertTrue(guardNoRate.contains("MutationObserver"))
        assertTrue(guardNoRate.contains("hasMonthOnlyText"))
        assertTrue(guardNoRate.contains("[\\s\\S]{0,48}"))
    }
}


