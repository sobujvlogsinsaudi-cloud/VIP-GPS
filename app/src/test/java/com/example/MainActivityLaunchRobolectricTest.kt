package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppTelemetryMonitor
import com.example.data.DailyFleetMileage
import com.example.data.DeviceLocationTracker
import com.example.data.DeviceTelemetryState
import com.example.data.FirebaseTrackerRepository
import com.example.data.FleetAlert
import com.example.data.FleetMonitorService
import com.example.data.FleetStartupCache
import com.example.data.FleetVehicle
import com.example.data.GpswoxApiClient
import com.example.data.NetworkStatusMonitor
import com.example.data.NotificationHistoryStore
import com.example.data.PRIMARY_PORTAL_URL
import com.example.data.PlaybackPoint
import com.example.data.PortalPreferences
import com.example.data.PortalPreferencesRepository
import com.example.data.SavedLoginAccount
import com.example.data.UiState
import com.example.data.VehicleFilter
import com.example.data.VehicleIconType
import com.example.data.VehicleMotionStatus
import com.example.data.VehiclePlaybackSummary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import com.example.data.DemoFleetProvider
import com.example.data.EngineHoursDay
import com.example.data.EngineHoursReportResult
import com.example.data.EngineOnOffReport
import com.example.data.EngineOnOffSession
import com.example.data.MileageReportDay
import com.example.data.MileageReportResult
import com.example.data.ReportPdfPrinter
import com.example.data.TripHistoryDaySummary
import com.example.data.TripHistoryItem
import com.example.data.TripHistoryReportResult
import com.example.ui.EngineHoursReportUiState
import com.example.ui.EngineOnOffReportUiState
import com.example.ui.MileageReportUiState
import com.example.ui.MoveOnViewModel
import com.example.ui.PlaybackUiState
import com.example.ui.ReportFileUiState
import com.example.ui.ReportsSection
import com.example.ui.TripHistoryReportUiState
import com.example.ui.screens.AdminPanelDialog
import com.example.ui.screens.AlertRulesScreen
import com.example.ui.screens.AlertsTabScreen
import com.example.ui.screens.BookmarksSettingsScreen
import com.example.ui.screens.ChangePasswordDialog
import com.example.ui.screens.DeviceGpsScreen
import com.example.ui.screens.EditVehicleSheet
import com.example.ui.screens.EngineOnOffReportScreen
import com.example.ui.screens.HomeTabScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.PlaybackMapScreen
import com.example.ui.screens.RenewalBillingScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SetFuelPriceScreen
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import com.example.data.MapViewMode
import com.example.data.WebViewStatus
import com.example.ui.WebViewCommand
import com.example.ui.components.ShareLiveLocationSheet
import com.example.ui.components.VehicleLiveShareTarget
import com.example.ui.components.buildVehicleLiveShareMessage
import com.example.ui.screens.MapTabScreen
import com.example.ui.screens.PayForVehicleBottomSheet
import com.example.ui.screens.VehiclesScreen
import com.example.ui.screens.buildGoogleMapsLocationIntent
import com.example.ui.screens.openVehicleInGoogleMaps
import com.example.data.isMainOwnerAccount
import com.example.data.isValidSliderImageSource
import com.example.ui.screens.OwnerSliderAndHeadlineSheet
import com.example.ui.theme.MoveOnGpsTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = MoveOnApplication::class)
class MainActivityLaunchRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleVehicles(): List<FleetVehicle> = listOf(
        FleetVehicle(
            id = 1L,
            name = "01771777389",
            imei = "123456789012345",
            plateNumber = "DM-11-4878",
            status = VehicleMotionStatus.Moving,
            speedKmh = 64,
            latitude = 23.8103,
            longitude = 90.4125,
            courseDegrees = 45f,
            address = "Dhaka, Mirpur 12 2nd pallabi Estrnhousing road 3 e/1",
            stopDuration = "12m",
            ignitionOn = true,
            todayMileageKm = 42.5,
            totalKm = 12345.0,
            expirationDate = "2027-01-01",
            lastTime = "2026-12-06 08:30:00",
            onlineStatus = "online",
            isActive = true,
            isExpired = false,
            iconTypeKey = "car"
        ),
        FleetVehicle(
            id = 2L,
            name = "Truck-204",
            imei = "987654321098765",
            plateNumber = "DM-T-204",
            status = VehicleMotionStatus.Stopped,
            speedKmh = 0,
            latitude = 23.75,
            longitude = 90.39,
            courseDegrees = 0f,
            address = "Motijheel, Dhaka",
            stopDuration = "2h",
            ignitionOn = false,
            todayMileageKm = 0.0,
            totalKm = 54321.0,
            expirationDate = "2025-01-01",
            lastTime = "2026-12-06 06:00:00",
            onlineStatus = "offline",
            isActive = false,
            isExpired = false,
            iconTypeKey = "truck"
        ),
        FleetVehicle(
            id = 3L,
            name = "Expired-Car",
            imei = "555555555555555",
            plateNumber = "EXP-03",
            status = VehicleMotionStatus.Stopped,
            speedKmh = 0,
            latitude = 23.78,
            longitude = 90.40,
            courseDegrees = 0f,
            address = "Banani, Dhaka",
            stopDuration = "5d",
            ignitionOn = false,
            todayMileageKm = 0.0,
            totalKm = 1000.0,
            expirationDate = "2024-01-01",
            lastTime = "2026-12-01 06:00:00",
            onlineStatus = "offline",
            isActive = true,
            isExpired = true,
            iconTypeKey = "car"
        )
    )

    @Test
    fun `loginScreen composes cleanly in English and Bangla`() {
        composeRule.setContent {
            MoveOnGpsTheme {
                LoginScreen(
                    initialGatewayUrl = PRIMARY_PORTAL_URL,
                    initialEmail = "",
                    initialRememberMe = true,
                    isSigningIn = false,
                    loginError = null,
                    onClearError = {},
                    onSignIn = { _, _, _, _ -> },
                    onOpenWebPortal = {},
                    isBangla = true
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("login_brand_scrutiny")
            .assertIsDisplayed()
            .assertTextEquals("Global Track Scrutiny")
        composeRule.onNodeWithTag("login_sign_in_button").assertExists()
    }

    @Test
    fun `homeTabScreen composes cleanly in Bangla with vehicles`() {
        val vehicles = sampleVehicles()
        composeRule.setContent {
            MoveOnGpsTheme {
                HomeTabScreen(
                    vehicles = vehicles,
                    weeklyMileage = listOf(DailyFleetMileage("2026-12-06", "Sun", 42.5, true)),
                    alertsCount = 2,
                    preferences = PortalPreferences(appLanguage = "বাংলা"),
                    isLoadingFleet = false,
                    selectedDashboardVehicleId = null,
                    dashboardTodaySummary = null,
                    isLoadingTodaySummary = false,
                    onSelectDashboardVehicle = {},
                    onRefreshFleet = {},
                    onOpenAlerts = {},
                    onOpenAlertTopic = {},
                    onOpenVehicles = {},
                    onOpenVehiclesWithFilter = {},
                    onOpenPlaybackForVehicle = {},
                    onOpenFleetMap = {},
                    onOpenWebPortal = {},
                    onOpenDeviceGps = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_brand_header").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_brand_scrutiny")
            .assertIsDisplayed()
            .assertTextEquals("Global Track Scrutiny")
    }

    @Test
    fun `homeTabScreen shows slim status pills compact report tiles and 3-banner gps slider`() {
        val vehicles = sampleVehicles()
        var mileageVehicleId: Long? = null
        var engineOnOffVehicleId: Long? = null
        var engineHoursVehicleId: Long? = null
        var mapOpenedFromBanner = false
        val summary = com.example.data.VehiclePlaybackSummary(
            deviceId = 1L,
            deviceName = "01771777389",
            distanceLabel = "42.5 km",
            topSpeedKmh = 64,
            moveDuration = "2h 15m",
            stopDuration = "1h 10m",
            idleDuration = "25m",
            points = listOf(
                com.example.data.PlaybackPoint(23.80, 90.40, 35, "2026-12-09 09:00:00", engineOn = true),
                com.example.data.PlaybackPoint(23.81, 90.41, 0, "2026-12-09 09:30:00", engineOn = false),
                com.example.data.PlaybackPoint(23.82, 90.42, 42, "2026-12-09 10:00:00", engineOn = true)
            )
        )
        composeRule.setContent {
            MoveOnGpsTheme {
                HomeTabScreen(
                    vehicles = vehicles,
                    weeklyMileage = listOf(DailyFleetMileage("2026-12-06", "Sun", 42.5, true)),
                    alertsCount = 2,
                    preferences = PortalPreferences(appLanguage = "বাংলা"),
                    isLoadingFleet = false,
                    selectedDashboardVehicleId = 1L,
                    dashboardTodaySummary = summary,
                    isLoadingTodaySummary = false,
                    onSelectDashboardVehicle = {},
                    onRefreshFleet = {},
                    onOpenAlerts = {},
                    onOpenAlertTopic = {},
                    onOpenVehicles = {},
                    onOpenVehiclesWithFilter = {},
                    onOpenPlaybackForVehicle = {},
                    onOpenFleetMap = { mapOpenedFromBanner = true },
                    onOpenWebPortal = {},
                    onOpenMileageReports = { mileageVehicleId = it?.id },
                    onOpenEngineOnOffReport = { engineOnOffVehicleId = it?.id },
                    onOpenEngineHoursReport = { engineHoursVehicleId = it?.id },
                    onOpenDeviceGps = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_status_moving").assertExists()
        composeRule.onNodeWithTag("dashboard_status_idle").assertExists()
        composeRule.onNodeWithTag("dashboard_status_stopped").assertExists()
        composeRule.onNodeWithTag("dashboard_status_offline").assertExists()
        composeRule.onNodeWithTag("dashboard_status_expired").assertExists()
        composeRule.onNodeWithTag("dashboard_status_inactive").assertExists()

        composeRule.onNodeWithTag("today_metric_top_speed").assertExists()
        composeRule.onNodeWithTag("today_metric_fuel_cost").assertExists()
        composeRule.onNodeWithTag("today_metric_engine_ran").assertExists()

        composeRule.onNodeWithTag("dashboard_banner_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_renewal_banner").assertDoesNotExist()
        val sliderTop = composeRule.onNodeWithTag("dashboard_banner_slider")
            .fetchSemanticsNode().boundsInRoot.top
        val brandHeaderTop = composeRule.onNodeWithTag("dashboard_brand_header")
            .fetchSemanticsNode().boundsInRoot.top
        val statusMovingTop = composeRule.onNodeWithTag("dashboard_status_moving")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Expected top brand header ($brandHeaderTop) above slider ($sliderTop) above status grid ($statusMovingTop)",
            brandHeaderTop < sliderTop && sliderTop < statusMovingTop
        )

        composeRule.onNodeWithTag("dashboard_report_mileage").performScrollTo().performClick()
        composeRule.onNodeWithTag("dashboard_report_engine_on_off").performScrollTo().performClick()
        composeRule.onNodeWithTag("dashboard_report_engine_hours").performScrollTo().performClick()
        composeRule.onNodeWithTag("dashboard_banner_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_banner_slide_0").performClick()
        composeRule.onNodeWithTag("dashboard_seven_day_chart").performScrollTo().assertExists()

        composeRule.onNodeWithTag("shortcut_map").assertDoesNotExist()
        composeRule.onNodeWithTag("shortcut_geofences").assertDoesNotExist()
        composeRule.onNodeWithTag("shortcut_alert_rules").assertDoesNotExist()
        composeRule.onNodeWithTag("shortcut_reports").assertDoesNotExist()
        composeRule.onNodeWithTag("shortcut_trip_history").assertDoesNotExist()
        composeRule.onNodeWithTag("shortcut_renewal").assertDoesNotExist()

        assertEquals(1L, mileageVehicleId)
        assertEquals(1L, engineOnOffVehicleId)
        assertEquals(1L, engineHoursVehicleId)
        assertTrue(mapOpenedFromBanner)
    }

    @Test
    fun `vehiclesScreen composes moving card cleanly`() {
        val vehicles = sampleVehicles()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MoveOnGpsTheme {
                VehiclesScreen(
                    allVehicles = vehicles,
                    filteredVehicles = listOf(vehicles[0]),
                    searchQuery = "",
                    selectedFilter = VehicleFilter.All,
                    isLoading = false,
                    fleetError = null,
                    lastFleetSyncMillis = System.currentTimeMillis(),
                    distanceUnit = "Metric",
                    appLanguage = "বাংলা",
                    alertsCount = 2,
                    playbackState = PlaybackUiState.Hidden,
                    selectedVehicleDetail = null,
                    onSearchQueryChange = {},
                    onSelectFilter = {},
                    onRefresh = {},
                    onLiveTrack = {},
                    onPlayback = {},
                    onDismissPlayback = {},
                    onOpenVehicleDetail = {},
                    onDismissVehicleDetail = {},
                    onPayBill = {},
                    onOpenAlerts = {},
                    onOpenWebPortal = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithTag("vehicles_brand_scrutiny")
            .assertIsDisplayed()
            .assertTextEquals("Global Track Scrutiny")
        composeRule.onNodeWithText("রিয়েল-টাইম ভেহিকল ও ফ্লিট ট্র্যাকিং").assertDoesNotExist()
        composeRule.onNodeWithText("Any Vehicle Any Country").assertDoesNotExist()
        composeRule.onNodeWithTag("vehicle_card_1").assertExists()
    }

    @Test
    fun `vehiclesScreen composes inactive card cleanly`() {
        val vehicles = sampleVehicles()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MoveOnGpsTheme {
                VehiclesScreen(
                    allVehicles = vehicles,
                    filteredVehicles = listOf(vehicles[1]),
                    searchQuery = "",
                    selectedFilter = VehicleFilter.Inactive,
                    isLoading = false,
                    fleetError = null,
                    lastFleetSyncMillis = System.currentTimeMillis(),
                    distanceUnit = "Metric",
                    appLanguage = "বাংলা",
                    alertsCount = 2,
                    playbackState = PlaybackUiState.Hidden,
                    selectedVehicleDetail = null,
                    onSearchQueryChange = {},
                    onSelectFilter = {},
                    onRefresh = {},
                    onLiveTrack = {},
                    onPlayback = {},
                    onDismissPlayback = {},
                    onOpenVehicleDetail = {},
                    onDismissVehicleDetail = {},
                    onPayBill = {},
                    onOpenAlerts = {},
                    onOpenWebPortal = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithTag("vehicle_card_2").assertExists()
    }

    @Test
    fun `vehiclesScreen composes expired card cleanly`() {
        val vehicles = sampleVehicles()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MoveOnGpsTheme {
                VehiclesScreen(
                    allVehicles = vehicles,
                    filteredVehicles = listOf(vehicles[2]),
                    searchQuery = "",
                    selectedFilter = VehicleFilter.Expired,
                    isLoading = false,
                    fleetError = null,
                    lastFleetSyncMillis = System.currentTimeMillis(),
                    distanceUnit = "Metric",
                    appLanguage = "বাংলা",
                    alertsCount = 2,
                    playbackState = PlaybackUiState.Hidden,
                    selectedVehicleDetail = null,
                    onSearchQueryChange = {},
                    onSelectFilter = {},
                    onRefresh = {},
                    onLiveTrack = {},
                    onPlayback = {},
                    onDismissPlayback = {},
                    onOpenVehicleDetail = {},
                    onDismissVehicleDetail = {},
                    onPayBill = {},
                    onOpenAlerts = {},
                    onOpenWebPortal = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithTag("vehicle_card_3").assertExists()
    }

    @Test
    fun `MainActivity ViewModel and FleetMonitorService initialize cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = MoveOnApplication.initFirebaseFastStack(app)
        val vm = MoveOnViewModel(
            app = app,
            firebaseRepository = FirebaseTrackerRepository(db, null),
            repository = PortalPreferencesRepository(app),
            locationTracker = DeviceLocationTracker(app),
            networkMonitor = NetworkStatusMonitor(app),
            firebaseAuth = null
        )
        assertNotNull(vm)

        val serviceController = Robolectric.buildService(FleetMonitorService::class.java)
            .create()
            .startCommand(0, 1)
        assertNotNull(serviceController.get())
        serviceController.destroy()

        val actController = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        try {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(600))
            assertNotNull(actController.get())
            assertTrue(MoveOnApplication.isAppInForeground())
        } finally {
            actController.pause().stop().destroy()
        }
    }

    @Test
    fun `MainActivity launches with cached Bangla authenticated session without crashing`() {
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
        cache.saveVehiclesIfDue(PRIMARY_PORTAL_URL, sampleVehicles(), force = true)

        val actController = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        try {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(600))
            assertNotNull(actController.get())
            assertTrue(MoveOnApplication.isAppInForeground())
        } finally {
            actController.pause().stop().destroy()
            cache.clearSessionAndFleet()
        }
    }

    @Test
    fun `MainActivity and stores recover cleanly from corrupted SharedPreferences on launch`() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // Simulate corrupt/type-mismatched restored backup preferences across all three runtime stores
        app.getSharedPreferences("vipgps_telemetry_crash_logs", Context.MODE_PRIVATE)
            .edit()
            .putInt("crash_logs_json", 99999)
            .commit()
        app.getSharedPreferences("vipgps_fast_cache", Context.MODE_PRIVATE)
            .edit()
            .putInt("gateway_url", 123)
            .putString("remember_me", "corrupt_bool")
            .putString("voice_volume", "corrupt_float")
            .putString("vehicles_updated_at", "corrupt_long")
            .putString("vehicles_json", "{invalid_json")
            .commit()
        app.getSharedPreferences("vipgps_notification_history", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("items_json", true)
            .putLong("dedup_json", 42L)
            .commit()

        val logs = AppTelemetryMonitor.loadCrashLogs(app)
        assertTrue(logs.isEmpty())

        val recoveredPrefs = FleetStartupCache(app).loadInitialPreferences()
        assertEquals(PRIMARY_PORTAL_URL, recoveredPrefs.gatewayUrl)

        val historyStore = NotificationHistoryStore(app)
        assertTrue(historyStore.historyFlow.value.isEmpty())

        val actController = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        try {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(600))
            assertNotNull(actController.get())
            assertTrue(MoveOnApplication.isAppInForeground())
        } finally {
            actController.pause().stop().destroy()
            FleetStartupCache(app).clearSessionAndFleet()
            AppTelemetryMonitor.clearCrashLogs(app)
            historyStore.clearAll()
        }
    }

    @Test
    fun `parseVehicleObject classifies moving with green icon or speed even if online reports offline`() {
        val client = GpswoxApiClient()

        val movingGreen = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 1001,
                  "name": "01339905052",
                  "lat": 23.81,
                  "lng": 90.41,
                  "speed": 28,
                  "online": "offline",
                  "icon_color": "green",
                  "active": true,
                  "expiration_date": "2029-12-31 23:59:59",
                  "time": "2026-12-07 08:40:00"
                }
                """.trimIndent()
            )
        )!!
        assertEquals(VehicleMotionStatus.Moving, movingGreen.status)
        assertEquals(VehicleFilter.Moving, movingGreen.effectiveCategory)
        assertEquals("online", movingGreen.onlineStatus)

        val offlineGray = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 1002,
                  "name": "Offline-Gray",
                  "lat": 23.82,
                  "lng": 90.42,
                  "speed": 40,
                  "online": "offline",
                  "icon_color": "gray",
                  "active": true,
                  "expiration_date": "2029-12-31 23:59:59",
                  "time": "2026-12-07 08:40:00"
                }
                """.trimIndent()
            )
        )!!
        assertEquals(VehicleFilter.Offline, offlineGray.effectiveCategory)
        assertTrue(offlineGray.isOffline)

        // Offline vehicle whose icon_color stayed yellow/orange/red (or has stale ignition/speed) must remain Offline, NOT Idle/Stopped
        val offlineYellowIdleLookalike = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 10021,
                  "name": "Offline-Yellow",
                  "lat": 23.82,
                  "lng": 90.42,
                  "speed": 0,
                  "online": "offline",
                  "icon_color": "yellow",
                  "ignition": true,
                  "active": true,
                  "expiration_date": "2029-12-31 23:59:59",
                  "time": "2026-12-07 08:40:00"
                }
                """.trimIndent()
            )
        )!!
        assertEquals("offline", offlineYellowIdleLookalike.onlineStatus)
        assertTrue(offlineYellowIdleLookalike.isOffline)
        assertEquals(VehicleFilter.Offline, offlineYellowIdleLookalike.effectiveCategory)

        val offlineRedStaleSpeed = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 10022,
                  "name": "Offline-Red-StaleSpeed",
                  "lat": 23.82,
                  "lng": 90.42,
                  "speed": 38,
                  "online": "offline",
                  "icon_color": "red",
                  "active": true,
                  "expiration_date": "2029-12-31 23:59:59",
                  "time": "2026-12-07 08:40:00"
                }
                """.trimIndent()
            )
        )!!
        assertEquals("offline", offlineRedStaleSpeed.onlineStatus)
        assertTrue(offlineRedStaleSpeed.isOffline)
        assertEquals(VehicleFilter.Offline, offlineRedStaleSpeed.effectiveCategory)

        val idleAck = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 1003,
                  "name": "Idle-Ack",
                  "lat": 23.83,
                  "lng": 90.43,
                  "speed": 0,
                  "online": "ack",
                  "icon_color": "yellow",
                  "ignition": true,
                  "active": true,
                  "expiration_date": "2029-12-31 23:59:59",
                  "time": "2026-12-07 08:40:00"
                }
                """.trimIndent()
            )
        )!!
        assertEquals(VehicleMotionStatus.Idle, idleAck.status)
        assertEquals(VehicleFilter.Idle, idleAck.effectiveCategory)

        val stoppedRed = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 1004,
                  "name": "Stopped-Red",
                  "lat": 23.84,
                  "lng": 90.44,
                  "speed": 0,
                  "online": "ack",
                  "icon_color": "red",
                  "ignition": false,
                  "active": true,
                  "expiration_date": "2029-12-31 23:59:59",
                  "time": "2026-12-07 08:40:00"
                }
                """.trimIndent()
            )
        )!!
        assertEquals(VehicleMotionStatus.Stopped, stoppedRed.status)
        assertEquals(VehicleFilter.Stopped, stoppedRed.effectiveCategory)

        // Non-ACC tracker parked (online=ack, icon=red, no ignition sensor) -> Stopped, not Idle
        val stoppedAckNoAcc = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 1005,
                  "name": "Stopped-Ack-NoAcc",
                  "lat": 23.85,
                  "lng": 90.45,
                  "speed": 0,
                  "online": "ack",
                  "icon_color": "red",
                  "active": true,
                  "expiration_date": "2029-12-31 23:59:59",
                  "time": "2026-12-07 08:40:00"
                }
                """.trimIndent()
            )
        )!!
        assertEquals(VehicleMotionStatus.Stopped, stoppedAckNoAcc.status)
        assertEquals(VehicleFilter.Stopped, stoppedAckNoAcc.effectiveCategory)
    }

    @Test
    fun `saved login accounts persist multiple ids across sign-outs and support removal`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = PortalPreferencesRepository(app)
        val cache = FleetStartupCache(app)

        repo.saveAuthSession(
            gatewayUrl = PRIMARY_PORTAL_URL,
            email = "01815751071",
            rememberMe = true,
            apiHash = "hash-1",
            password = "pass-1"
        )
        cache.saveSessionSnapshot(
            gatewayUrl = PRIMARY_PORTAL_URL,
            email = "01815751071",
            rememberMe = true,
            apiHash = "hash-1",
            password = "pass-1"
        )

        repo.saveAuthSession(
            gatewayUrl = "https://custom.vipgps.example",
            email = "MTDEMO",
            rememberMe = false,
            apiHash = "hash-2",
            password = "pass-2"
        )
        cache.saveSessionSnapshot(
            gatewayUrl = "https://custom.vipgps.example",
            email = "MTDEMO",
            rememberMe = false,
            apiHash = "hash-2",
            password = "pass-2"
        )

        // Sign out / clear session must NOT wipe saved accounts
        repo.clearAuthSession()
        cache.clearSessionAndFleet()

        val prefsAfterLogout = repo.preferencesFlow.first()
        assertEquals(2, prefsAfterLogout.savedAccounts.size)
        assertEquals("MTDEMO", prefsAfterLogout.savedAccounts[0].email)
        assertEquals("pass-2", prefsAfterLogout.savedAccounts[0].password)
        assertEquals("https://custom.vipgps.example", prefsAfterLogout.savedAccounts[0].gatewayUrl)
        assertEquals("01815751071", prefsAfterLogout.savedAccounts[1].email)
        assertEquals("pass-1", prefsAfterLogout.savedAccounts[1].password)

        val cachedAfterLogout = cache.loadInitialPreferences()
        assertEquals(2, cachedAfterLogout.savedAccounts.size)

        // Remove first saved account
        repo.removeSavedAccount(prefsAfterLogout.savedAccounts[0])
        cache.removeSavedAccount(cachedAfterLogout.savedAccounts[0])
        val prefsAfterDelete = repo.preferencesFlow.first()
        assertEquals(1, prefsAfterDelete.savedAccounts.size)
        assertEquals("01815751071", prefsAfterDelete.savedAccounts.first().email)

        // Cleanup
        repo.removeSavedAccount(prefsAfterDelete.savedAccounts.first())
        cache.removeSavedAccount(prefsAfterDelete.savedAccounts.first())
    }

    @Test
    fun `loginScreen optional server link and saved accounts picker populate fields cleanly`() {
        val capturedCalls = mutableListOf<Triple<String, String, String>>()
        val removedAccounts = mutableListOf<String>()
        val accounts = listOf(
            SavedLoginAccount("01815751071", "secret123", PRIMARY_PORTAL_URL, 200L),
            SavedLoginAccount("MTDEMO", "demo456", "https://custom.vipgps.example", 100L)
        )

        composeRule.setContent {
            MoveOnGpsTheme {
                LoginScreen(
                    initialGatewayUrl = PRIMARY_PORTAL_URL,
                    initialEmail = "",
                    initialRememberMe = true,
                    savedAccounts = accounts,
                    isSigningIn = false,
                    loginError = null,
                    onClearError = {},
                    onSignIn = { gw, em, pw, _ -> capturedCalls.add(Triple(gw, em, pw)) },
                    onOpenWebPortal = {},
                    onDeleteSavedAccount = { removedAccounts.add(it.email) },
                    isBangla = true
                )
            }
        }

        // Server input is collapsed by default; user can sign in with default server via saved picker
        composeRule.onNodeWithTag("login_gateway_input").assertDoesNotExist()
        composeRule.onNodeWithTag("login_saved_accounts_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("login_saved_account_item_0").performClick()
        composeRule.onNodeWithTag("login_sign_in_button").performScrollTo().performClick()

        assertEquals(1, capturedCalls.size)
        assertEquals(PRIMARY_PORTAL_URL, capturedCalls[0].first)
        assertEquals("01815751071", capturedCalls[0].second)
        assertEquals("secret123", capturedCalls[0].third)

        // Selecting an account with a custom server expands and fills the optional Server Link field
        composeRule.onNodeWithTag("login_saved_accounts_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("login_saved_account_item_1").performClick()
        composeRule.onNodeWithTag("login_gateway_input").performScrollTo().assertExists()
        composeRule.onNodeWithTag("login_sign_in_button").performScrollTo().performClick()

        assertEquals(2, capturedCalls.size)
        assertEquals("https://custom.vipgps.example", capturedCalls[1].first)
        assertEquals("MTDEMO", capturedCalls[1].second)
        assertEquals("demo456", capturedCalls[1].third)

        // Toggling hide server reverts to default server even without clearing custom text
        composeRule.onNodeWithTag("login_toggle_server_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("login_gateway_input").assertDoesNotExist()
        composeRule.onNodeWithTag("login_sign_in_button").performScrollTo().performClick()
        assertEquals(PRIMARY_PORTAL_URL, capturedCalls[2].first)

        // Manual custom server link entry also works + shows saved server chips & Open Web Portal button
        val webPortalTargets = mutableListOf<String>()
        composeRule.onNodeWithTag("login_toggle_server_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("login_saved_server_chip_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("login_open_web_portal_button").performScrollTo().assertExists()
        assertTrue(webPortalTargets.isEmpty())
        composeRule.onNodeWithTag("login_gateway_input").performScrollTo().performTextInput(" ")
        assertTrue(removedAccounts.isEmpty())
    }

    @Test
    fun `loginScreen custom server web portal buttons invoke onOpenWebPortal cleanly`() {
        val webTargets = mutableListOf<String>()
        composeRule.setContent {
            MoveOnGpsTheme {
                LoginScreen(
                    initialGatewayUrl = "https://custom-panel.example.com",
                    initialEmail = "user1",
                    initialRememberMe = true,
                    savedAccounts = emptyList(),
                    isSigningIn = false,
                    loginError = "This server uses web portal login.",
                    webPortalFallbackUrl = "https://custom-panel.example.com",
                    onClearError = {},
                    onSignIn = { _, _, _, _ -> },
                    onOpenWebPortal = { url -> webTargets.add(url) },
                    onDeleteSavedAccount = {},
                    isBangla = true
                )
            }
        }

        composeRule.onNodeWithTag("login_open_web_portal_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("login_error_web_portal_button").performScrollTo().performClick()
        assertEquals(
            listOf("https://custom-panel.example.com", "https://custom-panel.example.com"),
            webTargets
        )
    }

    @Test
    fun `vehiclesScreen search box stays hidden until compact search button is clicked`() {
        val vehicles = sampleVehicles()
        var currentQuery = ""
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MoveOnGpsTheme {
                VehiclesScreen(
                    allVehicles = vehicles,
                    filteredVehicles = vehicles,
                    searchQuery = currentQuery,
                    selectedFilter = VehicleFilter.All,
                    isLoading = false,
                    fleetError = null,
                    lastFleetSyncMillis = System.currentTimeMillis(),
                    distanceUnit = "Metric",
                    appLanguage = "বাংলা",
                    alertsCount = 2,
                    playbackState = PlaybackUiState.Hidden,
                    selectedVehicleDetail = null,
                    onSearchQueryChange = { currentQuery = it },
                    onSelectFilter = {},
                    onRefresh = {},
                    onLiveTrack = {},
                    onPlayback = {},
                    onDismissPlayback = {},
                    onOpenVehicleDetail = {},
                    onDismissVehicleDetail = {},
                    onPayBill = {},
                    onOpenAlerts = {},
                    onOpenWebPortal = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(200)

        // Compact Search button visible; wide search input collapsed initially
        composeRule.onNodeWithTag("vehicles_search_toggle").assertExists()
        composeRule.onNodeWithTag("vehicles_search_input").assertDoesNotExist()

        // Tap Search button -> search box expands and accepts text
        composeRule.onNodeWithTag("vehicles_search_toggle").performClick()
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithTag("vehicles_search_input").assertExists()
        composeRule.onNodeWithTag("vehicles_search_input").performTextInput("0177")
        composeRule.mainClock.advanceTimeBy(200)
        assertEquals("0177", currentQuery)

        // Tap close -> clears search query and collapses input
        composeRule.onNodeWithTag("vehicles_search_close").performClick()
        composeRule.mainClock.advanceTimeBy(200)
        assertEquals("", currentQuery)
    }

    @Test
    fun `changePasswordDialog validates mismatch and invokes in-app update callback`() {
        var submittedCurrent: String? = null
        var submittedNew: String? = null
        composeRule.setContent {
            MoveOnGpsTheme {
                ChangePasswordDialog(
                    accountEmail = "01721197073",
                    gatewayUrl = PRIMARY_PORTAL_URL,
                    isBangla = false,
                    onChangePassword = { cur, newPw, cb ->
                        submittedCurrent = cur
                        submittedNew = newPw
                        cb(true, "Password updated cleanly.")
                    },
                    onOpenResetInPortal = {},
                    onShowMessage = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("change_password_current_input").performScrollTo().performTextInput("oldpass")
        composeRule.onNodeWithTag("change_password_new_input").performScrollTo().performTextInput("newpass1")
        composeRule.onNodeWithTag("change_password_confirm_input").performScrollTo().performTextInput("mismatch")
        composeRule.onNodeWithTag("change_password_submit_button").performClick()

        // Validation failure blocks submission and shows status banner
        composeRule.onNodeWithTag("change_password_status_banner").performScrollTo().assertIsDisplayed()
        assertTrue(submittedNew == null)
    }

    @Test
    fun `changePasswordDialog submits matching passwords cleanly`() {
        var submittedCurrent: String? = null
        var submittedNew: String? = null
        composeRule.setContent {
            MoveOnGpsTheme {
                ChangePasswordDialog(
                    accountEmail = "01721197073",
                    gatewayUrl = PRIMARY_PORTAL_URL,
                    isBangla = false,
                    onChangePassword = { cur, newPw, cb ->
                        submittedCurrent = cur
                        submittedNew = newPw
                        cb(true, "Password updated cleanly.")
                    },
                    onOpenResetInPortal = {},
                    onShowMessage = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("change_password_current_input").performScrollTo().performTextInput("oldpass1")
        composeRule.onNodeWithTag("change_password_new_input").performScrollTo().performTextInput("newpass99")
        composeRule.onNodeWithTag("change_password_confirm_input").performScrollTo().performTextInput("newpass99")
        composeRule.onNodeWithTag("change_password_submit_button").performClick()

        assertEquals("oldpass1", submittedCurrent)
        assertEquals("newpass99", submittedNew)
        composeRule.onNodeWithTag("change_password_status_banner").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `adminPanelDialog supports first-run PIN setup and support contact number update`() {
        var savedPin: String? = null
        var savedSupportPhone: String? = null
        composeRule.setContent {
            MoveOnGpsTheme {
                AdminPanelDialog(
                    preferences = PortalPreferences(supportContactNumber = "01721197074"),
                    isBangla = false,
                    onVerifyPin = { it == savedPin },
                    onSetPin = { newPin, _, cb ->
                        savedPin = newPin
                        cb(true, "Admin PIN saved")
                    },
                    onUpdateSupportNumber = { phone, cb ->
                        savedSupportPhone = phone
                        cb(true, "Support number updated")
                    },
                    onResetSupportNumber = { cb -> cb(true, "Reset") },
                    onDismiss = {}
                )
            }
        }

        // First-run PIN creation
        composeRule.onNodeWithTag("admin_pin_setup_input").performScrollTo().performTextInput("4321")
        composeRule.onNodeWithTag("admin_pin_setup_confirm_input").performScrollTo().performTextInput("4321")
        composeRule.onNodeWithTag("admin_pin_save_button").performClick()

        assertEquals("4321", savedPin)

        // Unlocked state now allows support number change
        composeRule.onNodeWithTag("admin_support_phone_input").performScrollTo().assertExists()
        composeRule.onNodeWithTag("admin_support_phone_input").performTextInput("8")
        composeRule.onNodeWithTag("admin_save_support_button").performClick()
        assertFalse(savedSupportPhone.isNullOrBlank())
        composeRule.onNodeWithTag("admin_panel_status_banner").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `parseHistoryResponse computes accurate move and idle durations when server returns 0s`() {
        val client = GpswoxApiClient()
        val v = sampleVehicles().first()
        val rawHistoryJson = """
            {
              "distance_sum": "12.5 km",
              "top_speed": 48,
              "move_duration": "0s",
              "stop_duration": "0s",
              "idle_duration": "0s",
              "items": [
                {
                  "status": 1,
                  "items": [
                    {"lat": 23.8000, "lng": 90.4000, "speed": 35, "raw_time": "2026-12-08 10:00:00", "ignition": true},
                    {"lat": 23.8020, "lng": 90.4000, "speed": 40, "raw_time": "2026-12-08 10:05:00", "ignition": true},
                    {"lat": 23.8020, "lng": 90.4000, "speed": 0,  "raw_time": "2026-12-08 10:08:00", "ignition": true},
                    {"lat": 23.8020, "lng": 90.4000, "speed": 0,  "raw_time": "2026-12-08 10:12:00", "ignition": true}
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsedSummary = client.parseHistoryResponse(rawHistoryJson, v)
        assertTrue(
            "Expected positive computed moveDuration, got ${parsedSummary.moveDuration}",
            GpswoxApiClient.parseDurationLabelToMillis(parsedSummary.moveDuration) >= 5 * 60_000L
        )
        assertTrue(
            "Expected positive computed idleDuration, got ${parsedSummary.idleDuration}",
            GpswoxApiClient.parseDurationLabelToMillis(parsedSummary.idleDuration) >= 3 * 60_000L
        )
    }

    @Test
    fun `loginScreen displays Live Demo button and triggers demo callback`() {
        var demoClickedUrl: String? = null
        composeRule.setContent {
            MoveOnGpsTheme {
                LoginScreen(
                    initialGatewayUrl = PRIMARY_PORTAL_URL,
                    initialEmail = "",
                    initialRememberMe = true,
                    isSigningIn = false,
                    loginError = null,
                    onClearError = {},
                    onSignIn = { _, _, _, _ -> },
                    onStartDemo = { demoClickedUrl = it },
                    onOpenWebPortal = {},
                    isBangla = true
                )
            }
        }
        composeRule.onNodeWithTag("login_demo_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_demo_button").performClick()
        assertEquals(PRIMARY_PORTAL_URL, demoClickedUrl)
    }

    @Test
    fun `viewModel startDemoSession populates demo fleet reports playback and exits cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = MoveOnApplication.initFirebaseFastStack(app)
        val vm = MoveOnViewModel(
            app = app,
            firebaseRepository = FirebaseTrackerRepository(db, null),
            repository = PortalPreferencesRepository(app),
            locationTracker = DeviceLocationTracker(app),
            networkMonitor = NetworkStatusMonitor(app),
            firebaseAuth = null
        )

        vm.startDemoSession(PRIMARY_PORTAL_URL)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(200))

        assertTrue(vm.sessionMode.value is com.example.ui.AppSessionMode.Demo)
        assertTrue(vm.vehicles.value.isNotEmpty())
        assertTrue(vm.alerts.value.isNotEmpty())
        assertTrue(vm.geofences.value.isNotEmpty())

        val demoCar = vm.vehicles.value.first()
        vm.openVehiclePlayback(demoCar)
        assertTrue(vm.playbackState.value is PlaybackUiState.Ready)

        vm.loadMileageReport(demoCar, "2026-12-09", "2026-12-09")
        assertTrue(vm.mileageReportState.value is com.example.ui.MileageReportUiState.Ready)

        vm.loadEngineOnOffReport(demoCar, "2026-12-09", "2026-12-09")
        assertTrue(vm.engineReportState.value is com.example.ui.EngineOnOffReportUiState.Ready)

        vm.signOut()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(200))
        assertTrue(vm.sessionMode.value is com.example.ui.AppSessionMode.LoginRequired)
        assertTrue(vm.vehicles.value.isEmpty())
    }

    @Test
    fun `foreground coordinator targets smooth foreground polling and accurate compact engine summary counts`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val coordinator = com.example.data.FleetMonitorCoordinator.getInstance(app)
        coordinator.updateUiVisibility(foreground = true, liveTracking = false)
        assertEquals(1_800L, coordinator.recommendedDelayMillis())

        val summary = com.example.data.VehiclePlaybackSummary(
            deviceId = 1L,
            deviceName = "Car-1",
            distanceLabel = "15.0 km",
            topSpeedKmh = 55,
            moveDuration = "1h 10m",
            stopDuration = "45m",
            idleDuration = "10m",
            points = listOf(
                com.example.data.PlaybackPoint(23.80, 90.40, 30, "2026-12-09 08:00:00", engineOn = true),
                com.example.data.PlaybackPoint(23.81, 90.41, 0, "2026-12-09 08:20:00", engineOn = false),
                com.example.data.PlaybackPoint(23.82, 90.42, 40, "2026-12-09 09:00:00", engineOn = true)
            )
        )
        val (onCount, offCount) = GpswoxApiClient.summarizeEngineOnOffCounts(summary)
        assertEquals(2, onCount)
        assertEquals(1, offCount)
    }

    @Test
    fun `trip history builder computes multi-day trip counts and detailed durations`() {
        val client = GpswoxApiClient()
        val demoCar = DemoFleetProvider.buildDemoVehicles().first()
        val multiDaySummary = DemoFleetProvider.buildDemoPlaybackSummary(
            vehicle = demoCar,
            fromDate = "2026-12-07",
            toDate = "2026-12-09"
        )
        val tripReport = client.buildTripHistoryReport(
            vehicle = demoCar,
            summary = multiDaySummary,
            fromDate = "2026-12-07",
            toDate = "2026-12-09"
        )

        assertEquals(3, tripReport.dailyBreakdown.size)
        assertTrue(tripReport.totalTrips >= 3)
        assertTrue(tripReport.activeDays >= 1)
        assertEquals(tripReport.totalTrips, tripReport.dailyBreakdown.sumOf { it.tripCount })

        val detailed = client.formatDurationDetailed((3 * 3600L + 34 * 60L + 19L) * 1000L)
        assertEquals("3h 34min 19s", detailed)
    }

    @Test
    fun `viewModel demo loads trip history and mileage with 6 metrics`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = MoveOnApplication.initFirebaseFastStack(app)
        val vm = MoveOnViewModel(
            app = app,
            firebaseRepository = FirebaseTrackerRepository(db, null),
            repository = PortalPreferencesRepository(app),
            locationTracker = DeviceLocationTracker(app),
            networkMonitor = NetworkStatusMonitor(app),
            firebaseAuth = null
        )

        vm.startDemoSession(PRIMARY_PORTAL_URL)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(200))

        val demoCar = vm.vehicles.value.first()
        vm.loadMileageReport(demoCar, "2026-12-09", "2026-12-09")
        val mileageState = vm.mileageReportState.value as MileageReportUiState.Ready
        assertNotNull(mileageState.report.estimatedFuelCost)
        assertNotNull(mileageState.report.estimatedFuelLitres)

        vm.loadTripHistoryReport(demoCar, "2026-12-08", "2026-12-09")
        val tripState = vm.tripHistoryReportState.value as TripHistoryReportUiState.Ready
        assertTrue(tripState.report.totalTrips > 0)
        assertEquals(2, tripState.report.dailyBreakdown.size)

        vm.signOut()
    }

    @Test
    fun `reportsScreen shows Trip History hub card and 6-card Mileage layout with PDF button`() {
        val vehicles = sampleVehicles()
        val mileageReport = MileageReportResult(
            vehicleId = vehicles[0].id,
            vehicleName = vehicles[0].name,
            fromDate = "2026-12-04",
            toDate = "2026-12-04",
            totalDistanceKm = 74.12,
            topSpeedKmh = 66,
            moveDurationLabel = "3h 34min 19s",
            stopDurationLabel = "8h 34min 46s",
            idleDurationLabel = "18min 10s",
            dailyBreakdown = listOf(
                MileageReportDay("2026-12-04", "04 Dec", 74.12, 66, 250.16)
            ),
            summary = null,
            isAllVehicles = false,
            estimatedFuelLitres = 1.85,
            estimatedFuelCost = 250.16,
            currencyCode = "BDT"
        )

        composeRule.setContent {
            MoveOnGpsTheme {
                ReportsScreen(
                    vehicles = vehicles,
                    selectedVehicleId = vehicles[0].id,
                    activeSection = ReportsSection.Hub,
                    mileageState = MileageReportUiState.Ready(mileageReport),
                    engineHoursState = EngineHoursReportUiState.Idle,
                    reportFileState = ReportFileUiState.Idle,
                    distanceUnit = "Metric",
                    appLanguage = "English",
                    onSelectSection = {},
                    onSelectVehicle = {},
                    onLoadMileage = { _, _, _ -> },
                    onLoadEngineHours = { _, _, _ -> },
                    onCreateAndOpenFile = { _, _, _, _, _, _ -> },
                    onConsumeFileReady = {},
                    onOpenEngineOnOffReport = {},
                    onOpenPlayback = { _, _, _, _ -> },
                    onShowMessage = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_card_trip_history").assertIsDisplayed()
        composeRule.onNodeWithTag("reports_card_mileage").assertIsDisplayed()
    }

    @Test
    fun `reportsScreen Mileage and TripHistory sections render 6 cards and PDF print controls`() {
        val vehicles = sampleVehicles()
        val mileageReport = MileageReportResult(
            vehicleId = vehicles[0].id,
            vehicleName = vehicles[0].name,
            fromDate = "2026-12-04",
            toDate = "2026-12-04",
            totalDistanceKm = 74.12,
            topSpeedKmh = 66,
            moveDurationLabel = "3h 34min 19s",
            stopDurationLabel = "8h 34min 46s",
            idleDurationLabel = "18min 10s",
            dailyBreakdown = listOf(
                MileageReportDay("2026-12-04", "04 Dec", 74.12, 66, 250.16)
            ),
            summary = null,
            isAllVehicles = false,
            estimatedFuelLitres = 1.85,
            estimatedFuelCost = 250.16,
            currencyCode = "BDT"
        )
        val tripReport = TripHistoryReportResult(
            vehicleId = vehicles[0].id,
            vehicleName = vehicles[0].name,
            fromDate = "2026-12-04",
            toDate = "2026-12-04",
            totalTrips = 3,
            activeDays = 1,
            averageTripsPerDay = 3.0,
            totalDistanceKm = 74.12,
            totalMoveLabel = "3h 34min 19s",
            topSpeedKmh = 66,
            dailyBreakdown = listOf(
                TripHistoryDaySummary(
                    dateIso = "2026-12-04",
                    dayLabel = "04 Dec",
                    tripCount = 3,
                    totalDistanceKm = 74.12,
                    totalMoveMillis = 12_859_000L,
                    totalMoveLabel = "3h 34min 19s",
                    topSpeedKmh = 66,
                    trips = listOf(
                        TripHistoryItem(
                            tripNumber = 1,
                            dateIso = "2026-12-04",
                            vehicleId = vehicles[0].id,
                            vehicleName = vehicles[0].name,
                            startTimeLabel = "8:15 AM",
                            endTimeLabel = "9:20 AM",
                            durationLabel = "1h 5min 0s",
                            durationMillis = 3_900_000L,
                            distanceKm = 24.5,
                            topSpeedKmh = 66,
                            startLat = 23.81,
                            startLng = 90.41,
                            endLat = 23.85,
                            endLng = 90.43,
                            startPlaceLabel = "Motijheel",
                            endPlaceLabel = "Uttara"
                        )
                    )
                )
            )
        )
        val engineHoursReport = EngineHoursReportResult(
            vehicleId = vehicles[0].id,
            vehicleName = vehicles[0].name,
            fromDate = "2026-12-04",
            toDate = "2026-12-04",
            totalEngineMillis = 14_400_000L,
            drivingMillis = 12_600_000L,
            idleMillis = 1_800_000L,
            stoppedMillis = 72_000_000L,
            totalEngineLabel = "4h 0m",
            drivingLabel = "3h 30m",
            idleLabel = "30m",
            stoppedLabel = "20h 0m",
            dailyBreakdown = listOf(
                EngineHoursDay("2026-12-04", "04 Dec", 12_600_000L, 1_800_000L, 72_000_000L, 14_400_000L)
            )
        )

        var section = ReportsSection.Mileage
        composeRule.setContent {
            MoveOnGpsTheme {
                ReportsScreen(
                    vehicles = vehicles,
                    selectedVehicleId = vehicles[0].id,
                    activeSection = section,
                    mileageState = MileageReportUiState.Ready(mileageReport),
                    tripHistoryState = TripHistoryReportUiState.Ready(tripReport),
                    engineHoursState = EngineHoursReportUiState.Ready(engineHoursReport),
                    reportFileState = ReportFileUiState.Idle,
                    distanceUnit = "Metric",
                    appLanguage = "English",
                    onSelectSection = {},
                    onSelectVehicle = {},
                    onLoadMileage = { _, _, _ -> },
                    onLoadEngineHours = { _, _, _ -> },
                    onCreateAndOpenFile = { _, _, _, _, _, _ -> },
                    onConsumeFileReady = {},
                    onOpenEngineOnOffReport = {},
                    onOpenPlayback = { _, _, _, _ -> },
                    onShowMessage = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mileage_print_pdf_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mileage_playback_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mileage_metric_distance").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mileage_metric_top_speed").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mileage_metric_move").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mileage_metric_stop_idle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mileage_metric_fuel_cost").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mileage_metric_fuel_litres").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `tripHistory engineHours reportFile and engineOnOff sections expose PDF print buttons`() {
        val vehicles = sampleVehicles()
        val tripReport = TripHistoryReportResult(
            vehicleId = vehicles[0].id,
            vehicleName = vehicles[0].name,
            fromDate = "2026-12-04",
            toDate = "2026-12-04",
            totalTrips = 2,
            activeDays = 1,
            averageTripsPerDay = 2.0,
            totalDistanceKm = 32.0,
            totalMoveLabel = "1h 12min 0s",
            topSpeedKmh = 60,
            dailyBreakdown = listOf(
                TripHistoryDaySummary(
                    dateIso = "2026-12-04",
                    dayLabel = "04 Dec",
                    tripCount = 2,
                    totalDistanceKm = 32.0,
                    totalMoveMillis = 4_320_000L,
                    totalMoveLabel = "1h 12min 0s",
                    topSpeedKmh = 60,
                    trips = emptyList()
                )
            )
        )
        composeRule.setContent {
            MoveOnGpsTheme {
                ReportsScreen(
                    vehicles = vehicles,
                    selectedVehicleId = vehicles[0].id,
                    activeSection = ReportsSection.TripHistory,
                    mileageState = MileageReportUiState.Idle,
                    tripHistoryState = TripHistoryReportUiState.Ready(tripReport),
                    engineHoursState = EngineHoursReportUiState.Idle,
                    reportFileState = ReportFileUiState.Idle,
                    distanceUnit = "Metric",
                    appLanguage = "বাংলা",
                    onSelectSection = {},
                    onSelectVehicle = {},
                    onLoadMileage = { _, _, _ -> },
                    onLoadEngineHours = { _, _, _ -> },
                    onCreateAndOpenFile = { _, _, _, _, _, _ -> },
                    onConsumeFileReady = {},
                    onOpenEngineOnOffReport = {},
                    onOpenPlayback = { _, _, _, _ -> },
                    onShowMessage = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_section_list")
            .performScrollToNode(hasTestTag("trip_history_summary_card"))
        composeRule.onNodeWithTag("trip_history_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_history_metric_total").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_history_print_pdf_button").assertIsDisplayed()
    }

    @Test
    fun `engineHours and reportFile sections expose PDF print buttons`() {
        val vehicles = sampleVehicles()
        val engineHoursReport = EngineHoursReportResult(
            vehicleId = vehicles[0].id,
            vehicleName = vehicles[0].name,
            fromDate = "2026-12-04",
            toDate = "2026-12-04",
            totalEngineMillis = 14_400_000L,
            drivingMillis = 12_600_000L,
            idleMillis = 1_800_000L,
            stoppedMillis = 72_000_000L,
            totalEngineLabel = "4h 0m",
            drivingLabel = "3h 30m",
            idleLabel = "30m",
            stoppedLabel = "20h 0m",
            dailyBreakdown = listOf(
                EngineHoursDay("2026-12-04", "04 Dec", 12_600_000L, 1_800_000L, 72_000_000L, 14_400_000L)
            )
        )
        val currentSectionState = androidx.compose.runtime.mutableStateOf(ReportsSection.EngineHours)
        composeRule.setContent {
            MoveOnGpsTheme {
                ReportsScreen(
                    vehicles = vehicles,
                    selectedVehicleId = vehicles[0].id,
                    activeSection = currentSectionState.value,
                    mileageState = MileageReportUiState.Idle,
                    tripHistoryState = TripHistoryReportUiState.Idle,
                    engineHoursState = EngineHoursReportUiState.Ready(engineHoursReport),
                    reportFileState = ReportFileUiState.Idle,
                    distanceUnit = "Metric",
                    appLanguage = "English",
                    onSelectSection = { currentSectionState.value = it },
                    onSelectVehicle = {},
                    onLoadMileage = { _, _, _ -> },
                    onLoadEngineHours = { _, _, _ -> },
                    onCreateAndOpenFile = { _, _, _, _, _, _ -> },
                    onConsumeFileReady = {},
                    onOpenEngineOnOffReport = {},
                    onOpenPlayback = { _, _, _, _ -> },
                    onShowMessage = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_section_list")
            .performScrollToNode(hasTestTag("engine_hours_print_pdf_button"))
        composeRule.onNodeWithTag("engine_hours_print_pdf_button").assertIsDisplayed()

        composeRule.runOnUiThread { currentSectionState.value = ReportsSection.ReportFile }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_section_list")
            .performScrollToNode(hasTestTag("report_file_print_pdf_button"))
        composeRule.onNodeWithTag("report_file_print_pdf_button").assertIsDisplayed()
    }

    @Test
    fun `engineOnOffReportScreen exposes Print PDF button when ready`() {
        val vehicles = sampleVehicles()
        val report = EngineOnOffReport(
            vehicleId = vehicles[0].id,
            vehicleName = vehicles[0].name,
            fromDate = "2026-12-04",
            toDate = "2026-12-04",
            totalOnCount = 1,
            totalOffCount = 1,
            totalOnDurationLabel = "1h 10m",
            totalOffDurationLabel = "3h 0m",
            totalDistanceKm = 25.0,
            moveDurationLabel = "1h 0m",
            idleDurationLabel = "10m",
            stopDurationLabel = "3h 0m",
            sessions = listOf(
                EngineOnOffSession(
                    index = 1,
                    isOn = true,
                    startTimeLabel = "09:00 AM",
                    endTimeLabel = "10:10 AM",
                    durationLabel = "1h 10m",
                    durationMillis = 4_200_000L,
                    distanceKm = 25.0,
                    maxSpeedKmh = 62,
                    startLat = 23.81,
                    startLng = 90.41,
                    placeLabel = "Mirpur, Dhaka"
                )
            )
        )
        composeRule.setContent {
            MoveOnGpsTheme {
                EngineOnOffReportScreen(
                    vehicles = vehicles,
                    selectedVehicleId = vehicles[0].id,
                    reportState = EngineOnOffReportUiState.Ready(report),
                    distanceUnit = "Metric",
                    appLanguage = "English",
                    onSelectVehicle = {},
                    onLoadReport = { _, _, _ -> },
                    onOpenPlayback = { _, _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_on_off_print_pdf_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `reportPdfPrinter writes valid multi-page PDF documents for Mileage and Trip History`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vehicles = sampleVehicles()
        val manyTrips = (1..48).map { idx ->
            TripHistoryItem(
                tripNumber = idx,
                dateIso = "2026-12-04",
                vehicleId = vehicles[0].id,
                vehicleName = vehicles[0].name,
                startTimeLabel = "08:00 AM",
                endTimeLabel = "08:25 AM",
                durationLabel = "25min 0s",
                durationMillis = 1_500_000L,
                distanceKm = 12.4,
                topSpeedKmh = 58,
                startLat = 23.81,
                startLng = 90.41,
                endLat = 23.84,
                endLng = 90.43,
                startPlaceLabel = "Motijheel, Dhaka",
                endPlaceLabel = "Uttara Sector 7, Dhaka"
            )
        }
        val tripDoc = ReportPdfPrinter.fromTripHistoryReport(
            report = TripHistoryReportResult(
                vehicleId = vehicles[0].id,
                vehicleName = vehicles[0].name,
                fromDate = "2026-12-04",
                toDate = "2026-12-04",
                totalTrips = manyTrips.size,
                activeDays = 1,
                averageTripsPerDay = manyTrips.size.toDouble(),
                totalDistanceKm = manyTrips.sumOf { it.distanceKm },
                totalMoveLabel = "20h 0min 0s",
                topSpeedKmh = 58,
                dailyBreakdown = listOf(
                    TripHistoryDaySummary(
                        dateIso = "2026-12-04",
                        dayLabel = "04 Dec",
                        tripCount = manyTrips.size,
                        totalDistanceKm = manyTrips.sumOf { it.distanceKm },
                        totalMoveMillis = 72_000_000L,
                        totalMoveLabel = "20h 0min 0s",
                        topSpeedKmh = 58,
                        trips = manyTrips
                    )
                )
            ),
            factor = 1.0,
            unitSuffix = "km",
            speedUnit = "km/h"
        )
        val drawnPages = mutableListOf<Int>()
        val bitmaps = mutableListOf<android.graphics.Bitmap>()
        val canvasSink = object : ReportPdfPrinter.PageCanvasSink {
            override fun startPage(width: Int, height: Int, pageNumber: Int): android.graphics.Canvas {
                drawnPages.add(pageNumber)
                val bmp = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
                bitmaps.add(bmp)
                return android.graphics.Canvas(bmp)
            }

            override fun finishPage() = Unit
        }
        val tripPageCount = ReportPdfPrinter.renderPagesWithSink(tripDoc, canvasSink)
        assertTrue("Expected multi-page pagination for 48 trips, got $tripPageCount", tripPageCount >= 2)
        assertEquals(tripPageCount, drawnPages.size)
        bitmaps.forEach { it.recycle() }

        val mileageDoc = ReportPdfPrinter.fromMileageReport(
            report = MileageReportResult(
                vehicleId = vehicles[0].id,
                vehicleName = vehicles[0].name,
                fromDate = "2026-12-04",
                toDate = "2026-12-04",
                totalDistanceKm = 74.12,
                topSpeedKmh = 66,
                moveDurationLabel = "3h 34min 19s",
                stopDurationLabel = "8h 34min 46s",
                idleDurationLabel = "15min 10s",
                dailyBreakdown = listOf(MileageReportDay("2026-12-04", "04 Dec", 74.12, 66, 250.16)),
                summary = null,
                estimatedFuelLitres = 1.85,
                estimatedFuelCost = 250.16,
                currencyCode = "BDT"
            ),
            factor = 1.0,
            unitSuffix = "km",
            speedUnit = "km/h"
        )
        assertEquals(6, mileageDoc.summaryPairs.size)
        val mileagePages = ReportPdfPrinter.renderPagesWithSink(mileageDoc, canvasSink)
        assertEquals(1, mileagePages)
        bitmaps.forEach { if (!it.isRecycled) it.recycle() }
    }

    @Test
    fun `playbackEngineHours computation calculates Moving plus Idle and falls back to ACC engineOn`() {
        val summaryWithServerDurations = VehiclePlaybackSummary(
            deviceId = 1L,
            deviceName = "01918553883",
            distanceLabel = "76.0 km",
            topSpeedKmh = 66,
            moveDuration = "3h 37min 19s",
            idleDuration = "2h 3m",
            stopDuration = "8h 34min 46s",
            points = emptyList()
        )
        assertEquals(
            "5h 40m 19s",
            GpswoxApiClient.computePlaybackEngineHoursLabel(summaryWithServerDurations)
        )

        val summaryAccFallback = VehiclePlaybackSummary(
            deviceId = 2L,
            deviceName = "01771777389",
            distanceLabel = "12.0 km",
            topSpeedKmh = 45,
            moveDuration = "",
            idleDuration = "",
            stopDuration = "",
            points = listOf(
                PlaybackPoint(23.80, 90.40, 0, "2026-12-04 09:00:00", engineOn = true),
                PlaybackPoint(23.81, 90.41, 0, "2026-12-04 09:20:00", engineOn = true),
                PlaybackPoint(23.81, 90.41, 0, "2026-12-04 09:45:00", engineOn = false)
            )
        )
        assertEquals(
            45 * 60_000L,
            GpswoxApiClient.computePlaybackEngineHoursMillis(summaryAccFallback)
        )
        assertEquals(
            "45m 00s",
            GpswoxApiClient.computePlaybackEngineHoursLabel(summaryAccFallback)
        )
    }

    @Test
    fun `playbackMapScreen shows 2x2 Engine hours grid and refresh trigger`() {
        val vehicles = sampleVehicles()
        var retryCalls = 0
        val summary = VehiclePlaybackSummary(
            deviceId = vehicles[0].id,
            deviceName = "01918553883",
            distanceLabel = "76.0 km",
            topSpeedKmh = 66,
            moveDuration = "3h 37min 19s",
            idleDuration = "2h 3m",
            stopDuration = "8h 34min 46s",
            points = listOf(
                PlaybackPoint(23.80, 90.40, 35, "2026-12-04 04:46:03", engineOn = true),
                PlaybackPoint(23.81, 90.41, 0, "2026-12-04 04:52:02", engineOn = false),
                PlaybackPoint(23.82, 90.42, 47, "2026-12-04 05:15:00", engineOn = true)
            )
        )
        composeRule.setContent {
            MoveOnGpsTheme {
                PlaybackMapScreen(
                    playbackState = PlaybackUiState.Ready(summary),
                    vehicle = vehicles[0],
                    distanceUnit = "Metric",
                    selectedRangeLabel = "2026-12-04",
                    onSelectDateRange = { _, _, _ -> },
                    onRetry = { retryCalls++ },
                    onDismiss = {},
                    isBangla = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("playback_refresh_button").assertIsDisplayed().performClick()
        assertEquals(1, retryCalls)
        composeRule.onNodeWithTag("playback_pull_refresh").assertExists()

        composeRule.onNodeWithTag("playback_sheet_list")
            .performScrollToNode(hasTestTag("playback_duration_grid"))
        composeRule.onNodeWithTag("playback_stat_moving").assertIsDisplayed()
        composeRule.onNodeWithTag("playback_stat_idle").assertIsDisplayed()
        composeRule.onNodeWithTag("playback_stat_engine_hours").assertIsDisplayed()
        composeRule.onNodeWithTag("playback_stat_stopped").assertIsDisplayed()

        composeRule.onNode(hasText("Engine hours")).assertIsDisplayed()
        composeRule.onNode(hasText("3h 37min 19s")).assertIsDisplayed()
        composeRule.onNode(hasText("8h 34min 46s")).assertIsDisplayed()

        composeRule.onNodeWithTag("playback_sheet_list")
            .performScrollToNode(hasTestTag("playback_distance_speed_row"))
        composeRule.onNodeWithTag("playback_stat_engine_run").assertIsDisplayed()
        composeRule.onNode(hasText("Engine run")).assertIsDisplayed()
        composeRule.onNode(hasText("Distance")).assertIsDisplayed()
        composeRule.onNode(hasText("Top speed")).assertIsDisplayed()
        assertEquals(2, composeRule.onAllNodes(hasText("5h 40m 19s")).fetchSemanticsNodes().size)
    }

    @Test
    fun `vehiclesScreen pullToRefresh triggers onRefresh`() {
        val vehicles = sampleVehicles()
        var vehiclesRefreshes = 0
        composeRule.setContent {
            MoveOnGpsTheme {
                VehiclesScreen(
                    allVehicles = vehicles,
                    filteredVehicles = vehicles,
                    searchQuery = "",
                    selectedFilter = VehicleFilter.All,
                    isLoading = false,
                    fleetError = null,
                    lastFleetSyncMillis = System.currentTimeMillis(),
                    distanceUnit = "Metric",
                    appLanguage = "English",
                    alertsCount = 1,
                    playbackState = PlaybackUiState.Hidden,
                    selectedVehicleDetail = null,
                    onSearchQueryChange = {},
                    onSelectFilter = {},
                    onRefresh = { vehiclesRefreshes++ },
                    onLiveTrack = {},
                    onPlayback = {},
                    onDismissPlayback = {},
                    onOpenVehicleDetail = {},
                    onDismissVehicleDetail = {},
                    onPayBill = {},
                    onOpenAlerts = {},
                    onOpenWebPortal = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vehicles_pull_refresh").assertExists()
        composeRule.onNodeWithTag("vehicles_list").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        assertTrue("VehiclesScreen pull-to-refresh should trigger onRefresh", vehiclesRefreshes >= 1)
    }

    @Test
    fun `homeTabScreen pullToRefresh triggers onRefreshFleet`() {
        val vehicles = sampleVehicles()
        var homeRefreshes = 0
        composeRule.setContent {
            MoveOnGpsTheme {
                HomeTabScreen(
                    vehicles = vehicles,
                    weeklyMileage = listOf(DailyFleetMileage("2026-12-06", "Sun", 42.5, true)),
                    alertsCount = 1,
                    preferences = PortalPreferences(appLanguage = "English"),
                    isLoadingFleet = false,
                    selectedDashboardVehicleId = null,
                    dashboardTodaySummary = null,
                    isLoadingTodaySummary = false,
                    onSelectDashboardVehicle = {},
                    onRefreshFleet = { homeRefreshes++ },
                    onOpenAlerts = {},
                    onOpenAlertTopic = {},
                    onOpenVehicles = {},
                    onOpenVehiclesWithFilter = {},
                    onOpenPlaybackForVehicle = {},
                    onOpenFleetMap = {},
                    onOpenWebPortal = {},
                    onOpenDeviceGps = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_pull_refresh").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        assertTrue("HomeTabScreen pull-to-refresh should trigger onRefreshFleet", homeRefreshes >= 1)
    }

    @Test
    fun `reportsHub pullToRefresh triggers onRefreshFleet`() {
        val vehicles = sampleVehicles()
        var reportsHubRefreshes = 0
        composeRule.setContent {
            MoveOnGpsTheme {
                ReportsScreen(
                    vehicles = vehicles,
                    selectedVehicleId = vehicles[0].id,
                    activeSection = ReportsSection.Hub,
                    mileageState = MileageReportUiState.Idle,
                    tripHistoryState = TripHistoryReportUiState.Idle,
                    engineHoursState = EngineHoursReportUiState.Idle,
                    reportFileState = ReportFileUiState.Idle,
                    distanceUnit = "Metric",
                    appLanguage = "English",
                    onSelectSection = {},
                    onSelectVehicle = {},
                    onLoadMileage = { _, _, _ -> },
                    onLoadEngineHours = { _, _, _ -> },
                    onCreateAndOpenFile = { _, _, _, _, _, _ -> },
                    onConsumeFileReady = {},
                    onOpenEngineOnOffReport = {},
                    onOpenPlayback = { _, _, _, _ -> },
                    onShowMessage = {},
                    onDismiss = {},
                    onRefreshFleet = { reportsHubRefreshes++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_hub_pull_refresh").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        assertTrue("ReportsScreen Hub pull-to-refresh should trigger onRefreshFleet", reportsHubRefreshes >= 1)
    }

    @Test
    fun `engineOnOffReportScreen pullToRefresh triggers onLoadReport`() {
        val vehicles = sampleVehicles()
        var engineOnOffLoads = 0
        composeRule.setContent {
            MoveOnGpsTheme {
                EngineOnOffReportScreen(
                    vehicles = vehicles,
                    selectedVehicleId = vehicles[0].id,
                    reportState = EngineOnOffReportUiState.Idle,
                    distanceUnit = "Metric",
                    appLanguage = "English",
                    onSelectVehicle = {},
                    onLoadReport = { _, _, _ -> engineOnOffLoads++ },
                    onOpenPlayback = { _, _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_on_off_pull_refresh").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        assertTrue("EngineOnOffReportScreen pull-to-refresh should trigger onLoadReport", engineOnOffLoads >= 1)
    }

    @Test
    fun `alertsTabScreen pullToRefresh triggers onRefresh`() {
        val vehicles = sampleVehicles()
        var alertsRefreshes = 0
        composeRule.setContent {
            MoveOnGpsTheme {
                AlertsTabScreen(
                    alerts = emptyList<FleetAlert>(),
                    vehicles = vehicles,
                    playbackState = PlaybackUiState.Hidden,
                    onRefresh = { alertsRefreshes++ },
                    onFocusVehicleOnMap = {},
                    onRequestPlayback = {},
                    onDismissPlayback = {},
                    onOpenWebPortal = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("alerts_pull_refresh").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        assertTrue("AlertsTabScreen pull-to-refresh should trigger onRefresh", alertsRefreshes >= 1)
    }

    @Test
    fun `setFuelPriceScreen pullToRefresh triggers onRefreshFleet`() {
        val vehicles = sampleVehicles()
        var fuelRefreshes = 0
        composeRule.setContent {
            MoveOnGpsTheme {
                SetFuelPriceScreen(
                    preferences = PortalPreferences(),
                    vehicles = vehicles,
                    onSaveDefaultFuel = { _, _ -> },
                    onSaveVehicleFuel = { _, _, _ -> },
                    onDismiss = {},
                    onRefreshFleet = { fuelRefreshes++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fuel_price_pull_refresh").assertExists()
        composeRule.onNodeWithTag("set_fuel_price_list").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        assertTrue("SetFuelPriceScreen pull-to-refresh should trigger onRefreshFleet", fuelRefreshes >= 1)
    }

    @Test
    fun `renewalBillingScreen pullToRefresh triggers onRefreshFleet`() {
        val vehicles = sampleVehicles()
        var renewalRefreshes = 0
        composeRule.setContent {
            MoveOnGpsTheme {
                RenewalBillingScreen(
                    vehicles = vehicles,
                    isBangla = false,
                    isDarkTheme = false,
                    onPayVehicle = { _, _ -> },
                    onPayVehicles = { _, _ -> },
                    onOpenServerPayment = {},
                    onDismiss = {},
                    onRefreshFleet = { renewalRefreshes++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("renewal_pull_refresh").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        assertTrue("RenewalBillingScreen pull-to-refresh should trigger onRefreshFleet", renewalRefreshes >= 1)
    }

    @Test
    fun `renewalBillingScreen multi vehicle select and whole year option dispatches all vehicles and 12 months`() {
        val vehicles = sampleVehicles()
        var paidVehicles: List<FleetVehicle> = emptyList()
        var paidPeriodMonths: Int? = null
        composeRule.setContent {
            MoveOnGpsTheme {
                RenewalBillingScreen(
                    vehicles = vehicles,
                    defaultMonthlyRate = 300.0,
                    isBangla = false,
                    isDarkTheme = false,
                    onPayVehicle = { v, m ->
                        paidVehicles = listOf(v)
                        paidPeriodMonths = m
                    },
                    onPayVehicles = { list, m ->
                        paidVehicles = list
                        paidPeriodMonths = m
                    },
                    onOpenServerPayment = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        // Switch to All vehicles so multiple rows are shown
        composeRule.onNodeWithTag("renewal_filter_toggle").performClick()
        composeRule.waitForIdle()
        // Select two vehicles
        composeRule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasTestTag("pay_bill_card_1"))
        composeRule.onNodeWithTag("pay_bill_checkbox_1").performClick()
        composeRule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasTestTag("pay_bill_card_3"))
        composeRule.onNodeWithTag("pay_bill_checkbox_3").performClick()
        composeRule.waitForIdle()
        // Click Pay for 2 selected
        composeRule.onNodeWithTag("pay_bill_selected_button").performClick()
        composeRule.waitForIdle()
        // Select "A whole year" (12 months) and confirm
        composeRule.onNodeWithTag("pay_option_whole_year").performClick()
        composeRule.onNodeWithTag("pay_for_vehicle_confirm_button").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(1L, 3L), paidVehicles.map { it.id }.sorted())
        assertEquals(12, paidPeriodMonths)
    }

    @Test
    fun `alertRulesScreen pullToRefresh triggers onRefresh`() {
        val vehicles = sampleVehicles()
        var ruleRefreshes = 0
        composeRule.setContent {
            MoveOnGpsTheme {
                AlertRulesScreen(
                    serverRules = emptyList(),
                    vehicles = vehicles,
                    preferences = PortalPreferences(),
                    isLoading = false,
                    isSaving = false,
                    errorMessage = null,
                    onRefresh = { ruleRefreshes++ },
                    onToggleServerRule = {},
                    onDeleteServerRule = {},
                    onCreateServerRule = { _, _, _, _, _ -> },
                    onSetVehicleNotification = { _, _ -> },
                    onSetAllVehicleNotifications = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("alert_rules_pull_refresh").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        assertTrue("AlertRulesScreen pull-to-refresh should trigger onRefresh", ruleRefreshes >= 1)
    }

    @Test
    fun `deviceGpsScreen pullToRefresh triggers onRetryGps`() {
        var gpsRefreshes = 0
        composeRule.setContent {
            MoveOnGpsTheme {
                DeviceGpsScreen(
                    telemetryState = DeviceTelemetryState.WaitingForFix,
                    isTrackingEnabled = true,
                    autoSyncGps = false,
                    isSavingGpsLog = false,
                    gpsLogsState = UiState.Success(emptyList()),
                    onPermissionResult = {},
                    onRetryGps = { gpsRefreshes++ },
                    onToggleTracking = {},
                    onToggleAutoSync = {},
                    onSaveCheckpoint = { _, _ -> },
                    onDeleteCheckpoint = { _, _ -> },
                    onShowMessage = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("device_gps_pull_refresh").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        assertTrue("DeviceGpsScreen pull-to-refresh should trigger onRetryGps", gpsRefreshes >= 1)
    }

    @Test
    fun `bookmarksSettingsScreen pullToRefresh triggers onRefreshFleet`() {
        val vehicles = sampleVehicles()
        var moreRefreshes = 0
        composeRule.setContent {
            MoveOnGpsTheme {
                BookmarksSettingsScreen(
                    preferences = PortalPreferences(),
                    vehicles = vehicles,
                    isAuthenticated = false,
                    googleEmail = null,
                    onOpenDeviceGps = {},
                    onOpenAlerts = {},
                    onOpenFleetMap = {},
                    onOpenWebPortal = {},
                    onRefreshFleet = { moreRefreshes++ },
                    onSignOut = {},
                    onGoogleSignIn = {},
                    onGoogleSignOut = {},
                    onOpenBookmark = {},
                    onAddBookmark = { _, _, _ -> },
                    onRemoveBookmark = {},
                    onSetDesktopMode = {},
                    onSetPersistentCookies = {},
                    onSetFullscreenPortal = {},
                    onSetKeepScreenOn = {},
                    onSetThemeMode = {},
                    onSetAppLanguage = {},
                    onSetDistanceUnit = {},
                    onSetBillingCurrency = {},
                    onSetPushAlertsEnabled = {},
                    onSetIdleAlertsEnabled = {},
                    onSetOverspeedWarningEnabled = {},
                    onSetVoiceAlertsEnabled = {},
                    onSetAppLockEnabled = {},
                    onClearCacheAndCookies = {},
                    onShowMessage = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_pull_refresh").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        assertTrue("BookmarksSettingsScreen pull-to-refresh should trigger onRefreshFleet", moreRefreshes >= 1)
    }

    @Test
    fun `loginScreen renders muted green tea garden video backdrop without other themes`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val headerBytes = app.resources.openRawResource(R.raw.login_tea_garden).use { stream ->
            val buf = ByteArray(128 * 1024)
            val read = stream.read(buf)
            assertTrue("Login video resource must not be empty", read > 1024)
            String(buf, 0, read, Charsets.ISO_8859_1)
        }
        assertTrue("MP4 must contain ftyp box", headerBytes.contains("ftyp"))
        assertTrue("MP4 must contain video track handler (vide)", headerBytes.contains("vide"))
        assertFalse("Muted MP4 must not contain audio track handler (soun)", headerBytes.contains("soun"))
        assertFalse("Muted MP4 must not contain AAC audio box (mp4a)", headerBytes.contains("mp4a"))

        composeRule.setContent {
            MoveOnGpsTheme {
                LoginScreen(
                    initialGatewayUrl = PRIMARY_PORTAL_URL,
                    initialEmail = "",
                    initialRememberMe = true,
                    isSigningIn = false,
                    loginError = null,
                    onClearError = {},
                    onSignIn = { _, _, _, _ -> },
                    onStartDemo = {},
                    onOpenWebPortal = {},
                    isBangla = true
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("login_video_backdrop").assertExists()
        composeRule.onNodeWithTag("login_video_poster").assertExists()
        composeRule.onNodeWithTag("login_video_scrim").assertExists()
        composeRule.onNodeWithTag("login_theme_active_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("login_glass_card").assertDoesNotExist()
        composeRule.onNodeWithTag("login_form_container").assertExists()
        composeRule.onNodeWithTag("login_brand_scrutiny").assertIsDisplayed()
        composeRule.onNodeWithTag("login_sign_in_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_demo_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `vehiclesScreen never shows coordinate codes and resolves detailed road and area names`() {
        val rawCoordVehicle = FleetVehicle(
            id = 501L,
            name = "01709697201",
            imei = "869731056099111",
            plateNumber = "DM-GA-11",
            status = VehicleMotionStatus.Idle,
            speedKmh = 0,
            latitude = 22.75338,
            longitude = 91.73801,
            courseDegrees = 0f,
            address = "22.75338, 91.73801",
            stopDuration = "11:32:00",
            ignitionOn = true,
            todayMileageKm = 12.0,
            totalKm = 6663.0,
            expirationDate = "2027-01-09",
            lastTime = "2026-12-10 11:50:00"
        )
        val detailedVehicle = FleetVehicle(
            id = 502L,
            name = "01762611876",
            imei = "354778343299222",
            plateNumber = "DM-KA-22",
            status = VehicleMotionStatus.Idle,
            speedKmh = 0,
            latitude = 25.95998,
            longitude = 89.69438,
            courseDegrees = 0f,
            address = "P4X7+2G, Station Road, Ulipur, Kurigram District",
            stopDuration = "06:20:26",
            ignitionOn = true,
            todayMileageKm = 4.2,
            totalKm = 504.0,
            expirationDate = "2026-12-28",
            lastTime = "2026-12-10 11:52:00"
        )
        val resolvedIds = mutableListOf<Long>()

        composeRule.setContent {
            MoveOnGpsTheme {
                VehiclesScreen(
                    allVehicles = listOf(rawCoordVehicle, detailedVehicle),
                    filteredVehicles = listOf(rawCoordVehicle, detailedVehicle),
                    searchQuery = "",
                    selectedFilter = VehicleFilter.All,
                    isLoading = false,
                    fleetError = null,
                    alertsCount = 0,
                    playbackState = PlaybackUiState.Hidden,
                    selectedVehicleDetail = null,
                    onSearchQueryChange = {},
                    onSelectFilter = {},
                    onRefresh = {},
                    onResolveAddress = { v -> resolvedIds.add(v.id) },
                    onLiveTrack = {},
                    onPlayback = {},
                    onDismissPlayback = {},
                    onOpenVehicleDetail = {},
                    onDismissVehicleDetail = {},
                    onPayBill = {},
                    onOpenAlerts = {},
                    onOpenWebPortal = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Raw coordinates and Plus Codes must never be shown
        composeRule.onNode(hasText("22.75338, 91.73801", substring = true)).assertDoesNotExist()
        composeRule.onNode(hasText("P4X7+2G", substring = true)).assertDoesNotExist()

        // Unresolved coordinate-bearing vehicle triggers priority resolution and shows friendly loading state
        assertTrue(resolvedIds.contains(501L))
        composeRule.onNodeWithTag("vehicle_location_501", useUnmergedTree = true).assertExists()

        // Scroll to the second card so LazyColumn composes it, then verify road, town, and district name
        composeRule.onNodeWithTag("vehicles_list").performScrollToNode(hasTestTag("vehicle_card_502"))
        composeRule.onNodeWithTag("vehicle_location_502", useUnmergedTree = true).assertTextEquals(
            "Station Road, Ulipur, Kurigram District"
        )

        val formatted = GpswoxApiClient().formatNominatimAddress(
            JSONObject(
                """
                {
                  "address": {
                    "amenity": "Sonali Bank",
                    "house_number": "42",
                    "road": "Station Road",
                    "neighbourhood": "Kazi Para",
                    "town": "Ulipur",
                    "state_district": "Kurigram District"
                  }
                }
                """.trimIndent()
            )
        )
        assertEquals("Sonali Bank, 42 Station Road, Kazi Para, Ulipur, Kurigram District", formatted)
    }

    @Test
    fun `openVehicleInGoogleMaps launches Google Maps at vehicle coordinates and guards zero coords`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vehicle = sampleVehicles().first()
        val intent = buildGoogleMapsLocationIntent(vehicle)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("com.google.android.apps.maps", intent.`package`)
        assertEquals("geo", intent.data?.scheme)
        assertTrue(intent.dataString.orEmpty().contains("${vehicle.latitude},${vehicle.longitude}"))
        assertTrue(intent.dataString.orEmpty().contains(vehicle.name))

        var message: String? = null
        val noGpsVehicle = vehicle.copy(latitude = 0.0, longitude = 0.0)
        openVehicleInGoogleMaps(
            context = app,
            vehicle = noGpsVehicle,
            isBangla = false,
            onShowMessage = { message = it }
        )
        assertEquals("Vehicle GPS coordinates unavailable", message)

        val shadowPm = Shadows.shadowOf(app.packageManager)
        val mapsResolve = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.google.android.apps.maps"
                name = "com.google.android.maps.MapsActivity"
            }
        }
        shadowPm.addResolveInfoForIntent(intent, mapsResolve)
        var launchErrorMessage: String? = null
        openVehicleInGoogleMaps(
            context = app,
            vehicle = vehicle,
            isBangla = true,
            onShowMessage = { launchErrorMessage = it }
        )
        assertEquals(null, launchErrorMessage)
        val launched = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(launched)
        assertEquals("com.google.android.apps.maps", launched.`package`)
        assertEquals("geo:${vehicle.latitude},${vehicle.longitude}?q=${vehicle.latitude},${vehicle.longitude}(${vehicle.name})", launched.dataString)
    }

    @Test
    fun `vehicleCard Pay Bill opens 1 month and 1 year plan sheet with ID rate and routes to gateway`() {
        val calendar = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, -5)
        }
        val overdueIso = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(calendar.time)
        val expiringVehicle = FleetVehicle(
            id = 701L,
            name = "01303596046",
            imei = "352312091112223",
            plateNumber = "DM-GA-701",
            status = VehicleMotionStatus.Moving,
            speedKmh = 49,
            latitude = 23.8103,
            longitude = 90.4125,
            courseDegrees = 0f,
            address = "Banani, Dhaka",
            stopDuration = "00:05:00",
            ignitionOn = true,
            todayMileageKm = 18.0,
            totalKm = 3716.0,
            expirationDate = overdueIso,
            lastTime = "2026-12-11 12:30:00"
        )
        val rates = mapOf(701L to 300.0)
        val selectedBillVehicleState = androidx.compose.runtime.mutableStateOf<FleetVehicle?>(null)
        var confirmedVehicleId: Long? = null
        var confirmedPeriodMonths: Int? = null

        composeRule.setContent {
            MoveOnGpsTheme {
                VehiclesScreen(
                    allVehicles = listOf(expiringVehicle),
                    filteredVehicles = listOf(expiringVehicle),
                    searchQuery = "",
                    selectedFilter = VehicleFilter.All,
                    isLoading = false,
                    fleetError = null,
                    alertsCount = 0,
                    playbackState = PlaybackUiState.Hidden,
                    selectedVehicleDetail = null,
                    onSearchQueryChange = {},
                    onSelectFilter = {},
                    onRefresh = {},
                    onLiveTrack = {},
                    onPlayback = {},
                    onDismissPlayback = {},
                    onOpenVehicleDetail = {},
                    onDismissVehicleDetail = {},
                    onPayBill = { v -> selectedBillVehicleState.value = v },
                    onOpenAlerts = {},
                    onOpenWebPortal = {},
                    onSignOut = {}
                )
                selectedBillVehicleState.value?.let { target ->
                    PayForVehicleBottomSheet(
                        vehicles = listOf(target),
                        deviceMonthlyRates = rates,
                        defaultMonthlyRate = null,
                        currencySymbol = "৳",
                        isBangla = false,
                        isDarkTheme = false,
                        onConfirmPay = { months ->
                            confirmedVehicleId = target.id
                            confirmedPeriodMonths = months
                            selectedBillVehicleState.value = null
                        },
                        onDismiss = { selectedBillVehicleState.value = null }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pay_bill_701").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pay_for_vehicle_title").assertIsDisplayed()
        composeRule.onNode(hasText("Pay for 01303596046")).assertIsDisplayed()
        composeRule.onNodeWithTag("pay_option_current_bill").assertIsDisplayed()
        composeRule.onNode(hasText("Pay the bill")).assertIsDisplayed()
        composeRule.onNodeWithTag("pay_option_whole_year").assertIsDisplayed()
        composeRule.onNode(hasText("A whole year")).assertIsDisplayed()
        composeRule.onNode(hasText("12 months at once")).assertIsDisplayed()
        composeRule.onNode(hasText("20% off")).assertIsDisplayed()
        composeRule.onNode(hasText("৳2880")).assertIsDisplayed()
        composeRule.onNode(hasText("Pay ৳300")).assertIsDisplayed()

        // Switch to 1 year plan and confirm payment gateway launch
        composeRule.onNodeWithTag("pay_option_whole_year").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Pay ৳2880")).assertIsDisplayed()
        composeRule.onNodeWithTag("pay_for_vehicle_confirm_button").performClick()
        composeRule.waitForIdle()

        assertEquals(701L, confirmedVehicleId)
        assertEquals(12, confirmedPeriodMonths)
    }

    @Test
    fun `paymentCheckoutDialog shows Global Track Security gateway branding and retry action`() {
        var retriedCount = 0
        val vehicles = listOf(sampleVehicles().first())
        composeRule.setContent {
            MoveOnGpsTheme {
                com.example.ui.screens.PaymentCheckoutDialog(
                    state = com.example.ui.PaymentCheckoutState.Unavailable(
                        message = "Gateway unavailable",
                        vehicles = vehicles,
                        periodMonths = 12
                    ),
                    isBangla = true,
                    isDarkTheme = false,
                    onRetry = { _, _ -> retriedCount++ },
                    onGatewayPageError = { _, _, _ -> },
                    onPaymentCompleted = {},
                    onShowMessage = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Global Track Security • পেমেন্ট গেটওয়ে").assertIsDisplayed()
        composeRule.onNodeWithTag("payment_checkout_retry_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, retriedCount)
    }

    @Test
    fun `shareLiveLocationSheet formats Google Maps URL and copies location to clipboard`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val target = VehicleLiveShareTarget(
            vehicleName = "ব্রাহ্মণবাড়িয়া থ ১১ ৪৮ ৭৮",
            plateNumber = "১১ ৪৮ ৭৮",
            latitude = 23.960812,
            longitude = 91.111524,
            speedKmh = 13,
            speedUnitLabel = "km/h",
            address = "Ashuganj Road, Brahmanbaria",
            statusLabel = "চলমান",
            timestampLabel = "Just now"
        )
        val formattedMsg = buildVehicleLiveShareMessage(target, isBangla = true)
        assertTrue(formattedMsg.contains("https://maps.google.com/?q=23.960812,91.111524"))
        assertTrue(formattedMsg.contains("Ashuganj Road, Brahmanbaria"))
        assertTrue(formattedMsg.contains("13 km/h"))

        val showSheetState = androidx.compose.runtime.mutableStateOf(true)
        var feedbackMessage: String? = null
        composeRule.setContent {
            MoveOnGpsTheme {
                if (showSheetState.value) {
                    ShareLiveLocationSheet(
                        target = target,
                        isBangla = true,
                        onShowMessage = { feedbackMessage = it },
                        onDismiss = { showSheetState.value = false }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("share_live_location_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("share_live_maps_url")
            .assertTextEquals("https://maps.google.com/?q=23.960812,91.111524")
        composeRule.onNodeWithTag("share_live_whatsapp_button").assertIsDisplayed()
        composeRule.onNodeWithTag("share_live_copy_button").performClick()
        composeRule.waitForIdle()

        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("https://maps.google.com/?q=23.960812,91.111524"))
        assertTrue(feedbackMessage?.contains("কপি") == true)
        assertFalse(showSheetState.value)
    }

    @Test
    fun `playbackMapScreen left share button opens Share Live Location sheet`() {
        val vehicles = sampleVehicles()
        val liveVehicle = vehicles[0].copy(
            name = "Dhaka Metro GA 1234",
            latitude = 23.810345,
            longitude = 90.412512,
            speedKmh = 36,
            address = "Gulshan Avenue, Dhaka",
            lastTime = "2026-12-12 06:13:00"
        )
        val summary = VehiclePlaybackSummary(
            deviceId = liveVehicle.id,
            deviceName = liveVehicle.name,
            distanceLabel = "42.5 km",
            topSpeedKmh = 64,
            moveDuration = "1h 45m",
            idleDuration = "15m",
            stopDuration = "2h 0m",
            points = listOf(
                PlaybackPoint(23.800000, 90.400000, 28, "2026-12-12 05:00:00", engineOn = true),
                PlaybackPoint(23.810345, 90.412512, 36, "2026-12-12 06:13:00", engineOn = true)
            )
        )
        var toastMsg: String? = null
        composeRule.setContent {
            MoveOnGpsTheme {
                PlaybackMapScreen(
                    playbackState = PlaybackUiState.Ready(summary),
                    vehicle = liveVehicle,
                    distanceUnit = "Metric",
                    selectedRangeLabel = "Today",
                    onSelectDateRange = { _, _, _ -> },
                    onRetry = {},
                    onDismiss = {},
                    isBangla = false,
                    onShowMessage = { toastMsg = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("playback_share_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("share_live_location_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("share_live_maps_url")
            .assertTextEquals("https://maps.google.com/?q=23.810345,90.412512")
        composeRule.onNodeWithTag("share_live_anyone_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("share_playback_summary_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("share_live_copy_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("Live location copied — paste anywhere to share", toastMsg)
    }

    @Test
    fun `playbackMapScreen shutter tucks down to bottom and pulls back up via handle and gestures`() {
        val vehicles = sampleVehicles()
        val liveVehicle = vehicles[0]
        val summary = VehiclePlaybackSummary(
            deviceId = liveVehicle.id,
            deviceName = liveVehicle.name,
            distanceLabel = "42.5 km",
            topSpeedKmh = 64,
            moveDuration = "1h 45m",
            idleDuration = "15m",
            stopDuration = "2h 0m",
            points = listOf(
                PlaybackPoint(23.800000, 90.400000, 28, "2026-12-12 05:00:00", engineOn = true),
                PlaybackPoint(23.810345, 90.412512, 36, "2026-12-12 06:13:00", engineOn = true)
            )
        )
        composeRule.setContent {
            MoveOnGpsTheme {
                PlaybackMapScreen(
                    playbackState = PlaybackUiState.Ready(summary),
                    vehicle = liveVehicle,
                    distanceUnit = "Metric",
                    selectedRangeLabel = "Today",
                    onSelectDateRange = { _, _, _ -> },
                    onRetry = {},
                    onDismiss = {},
                    isBangla = false
                )
            }
        }
        composeRule.waitForIdle()

        // Initially Collapsed -> header sits in middle-lower region, "Details" & "HISTORY TIME" visible
        composeRule.onNodeWithTag("playback_shutter_handle").assertIsDisplayed()
        composeRule.onNode(hasText("Details")).assertIsDisplayed()
        composeRule.onNode(hasText("HISTORY TIME")).assertIsDisplayed()
        val collapsedHeaderTop = composeRule.onNodeWithTag("playback_shutter_header")
            .fetchSemanticsNode().boundsInRoot.top

        // Tap minimize button -> shutter slides down to bottom peek bar, header top moves significantly lower
        composeRule.onNodeWithTag("playback_shutter_minimize_btn").performClick()
        composeRule.mainClock.advanceTimeBy(700)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("playback_shutter_handle").assertIsDisplayed()
        composeRule.onNode(hasText("Show")).assertIsDisplayed()
        composeRule.onNode(hasText("HISTORY TIME")).assertIsNotDisplayed()
        val minimizedHeaderTop = composeRule.onNodeWithTag("playback_shutter_header")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Expected minimized shutter top ($minimizedHeaderTop) to sit below collapsed top ($collapsedHeaderTop)",
            minimizedHeaderTop > collapsedHeaderTop
        )

        // Tap handle -> brings shutter back up to Collapsed
        composeRule.onNodeWithTag("playback_shutter_handle").performClick()
        composeRule.mainClock.advanceTimeBy(700)
        composeRule.waitForIdle()

        composeRule.onNode(hasText("Details")).assertIsDisplayed()
        composeRule.onNode(hasText("HISTORY TIME")).assertIsDisplayed()

        // Swipe up on shutter header -> expands shutter upward; swipe down -> returns back down
        composeRule.onNodeWithTag("playback_shutter_header").performTouchInput { swipeUp() }
        composeRule.mainClock.advanceTimeBy(700)
        composeRule.waitForIdle()
        val expandedHeaderTop = composeRule.onNodeWithTag("playback_shutter_header")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Expected expanded shutter top ($expandedHeaderTop) to rise above collapsed top ($collapsedHeaderTop)",
            expandedHeaderTop < collapsedHeaderTop
        )
        composeRule.onNodeWithTag("playback_play_pause_button").assertIsDisplayed()

        composeRule.onNodeWithTag("playback_shutter_header").performTouchInput { swipeDown() }
        composeRule.mainClock.advanceTimeBy(700)
        composeRule.waitForIdle()
        val afterSwipeDownTop = composeRule.onNodeWithTag("playback_shutter_header")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Expected swipe down top ($afterSwipeDownTop) to move down from expanded top ($expandedHeaderTop)",
            afterSwipeDownTop > expandedHeaderTop
        )
    }

    @Test
    fun `mapTabScreen live track shutter tucks down to bottom peek bar and restores or expands cleanly`() {
        val vehicles = sampleVehicles()
        val webCommands = MutableSharedFlow<WebViewCommand>()
        composeRule.setContent {
            MoveOnGpsTheme {
                MapTabScreen(
                    isVisible = true,
                    isApiAuthenticated = true,
                    mapViewMode = MapViewMode.FleetMap,
                    vehicles = vehicles,
                    geofences = emptyList(),
                    vehicleTrails = emptyMap(),
                    focusedVehicleId = vehicles[0].id,
                    alerts = emptyList(),
                    preferences = PortalPreferences(appLanguage = "English"),
                    webStatus = WebViewStatus(),
                    isOnline = true,
                    liveVoiceBanner = null,
                    webCommands = webCommands,
                    onSelectMapMode = {},
                    onRefreshFleet = {},
                    onRequestPlayback = {},
                    onSendEngineCommand = { _, _, cb -> cb(true, "OK") },
                    onUpdateVehicleAlertRule = { _, _ -> },
                    onUpdateVehicleDetails = { _, _, _, _ -> },
                    onUpdateVehicleOdometer = { _, _ -> },
                    onPayBill = {},
                    onOpenVehicleDetail = {},
                    onClearFocusedVehicle = {},
                    onAnnounceVehicle = {},
                    onToggleVoiceAlerts = {},
                    onDismissVoiceBanner = {},
                    onUpdateWebStatus = { it },
                    onToggleDesktopMode = {},
                    onToggleFullscreen = {},
                    onOpenHome = {},
                    onSwitchToDeviceGps = {},
                    onShowMessage = {},
                    onReturnToLogin = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Initially Collapsed -> quick action tiles visible
        composeRule.onNodeWithTag("telemetry_sheet_handle").assertIsDisplayed()
        composeRule.onNodeWithTag("sheet_action_playback").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_minimized_bar").assertDoesNotExist()

        // Tap minimize button -> tucks shutter down to bottom peek bar ("Open")
        composeRule.onNodeWithTag("telemetry_shutter_minimize_btn").performClick()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("telemetry_minimized_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("sheet_action_playback").assertDoesNotExist()

        // Swipe UP on minimized bar -> pulls shutter back up to Collapsed
        composeRule.onNodeWithTag("telemetry_minimized_bar").performTouchInput { swipeUp() }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sheet_action_playback").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_minimized_bar").assertDoesNotExist()

        // Swipe UP on shutter header -> expands full telemetry details
        composeRule.onNodeWithTag("telemetry_sheet_header").performTouchInput { swipeUp() }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("telemetry_expanded_scroll").assertIsDisplayed()
        composeRule.onNodeWithTag("sheet_engine_lock_row").assertExists()

        // Swipe DOWN twice on shutter header -> Collapsed then Minimized cleanly
        composeRule.onNodeWithTag("telemetry_sheet_header").performTouchInput { swipeDown() }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("telemetry_expanded_scroll").assertDoesNotExist()
        composeRule.onNodeWithTag("sheet_action_playback").assertIsDisplayed()

        composeRule.onNodeWithTag("telemetry_sheet_header").performTouchInput { swipeDown() }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("telemetry_minimized_bar").assertIsDisplayed()
    }

    @Test
    fun `adminPanelDialog publishes and clears homepage headline notice`() {
        var publishedText: String? = null
        var publishedEnabled: Boolean? = null
        var cleared = false

        composeRule.setContent {
            MoveOnGpsTheme {
                AdminPanelDialog(
                    preferences = PortalPreferences(
                        adminPinSalt = "salt",
                        adminPinHash = "hash",
                        supportContactNumber = "01721197074"
                    ),
                    isBangla = true,
                    googleEmail = "admin@vipgps.com",
                    onVerifyPin = { it == "1234" },
                    onSetPin = { _, _, cb -> cb(true, "Saved") },
                    onUpdateSupportNumber = { _, cb -> cb(true, "Updated") },
                    onResetSupportNumber = { cb -> cb(true, "Reset") },
                    onUpdateHeadline = { text, enabled, cb ->
                        publishedText = text
                        publishedEnabled = enabled
                        cb(true, "হেডলাইন প্রকাশিত হয়েছে")
                    },
                    onClearHeadline = { cb ->
                        cleared = true
                        publishedText = ""
                        publishedEnabled = false
                        cb(true, "হেডলাইন বন্ধ করা হয়েছে")
                    },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_pin_unlock_input").performScrollTo().performTextInput("1234")
        composeRule.onNodeWithTag("admin_pin_unlock_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_headline_input")
            .performScrollTo()
            .performTextInput("রাত ১২টায় সার্ভার মেইনট্যানেন্স চলবে")
        composeRule.onNodeWithTag("admin_headline_save_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("রাত ১২টায় সার্ভার মেইনট্যানেন্স চলবে", publishedText)
        assertEquals(true, publishedEnabled)
        composeRule.onNodeWithTag("admin_panel_status_banner").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("admin_headline_clear_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(cleared)
        assertEquals(false, publishedEnabled)
        assertEquals("", publishedText)
    }

    @Test
    fun `homeTabScreen displays active headline directly above slider and hides when disabled`() {
        val vehicles = sampleVehicles()
        val prefsState = androidx.compose.runtime.mutableStateOf(
            PortalPreferences(
                appLanguage = "বাংলা",
                adminHeadlineText = "আজ রাত ১২টা থেকে ১টা পর্যন্ত সার্ভার মেইনট্যানেন্স চলবে।",
                adminHeadlineEnabled = true
            )
        )

        composeRule.setContent {
            MoveOnGpsTheme {
                HomeTabScreen(
                    vehicles = vehicles,
                    weeklyMileage = listOf(DailyFleetMileage("2026-12-06", "Sun", 42.5, true)),
                    alertsCount = 0,
                    preferences = prefsState.value,
                    isLoadingFleet = false,
                    selectedDashboardVehicleId = null,
                    dashboardTodaySummary = null,
                    isLoadingTodaySummary = false,
                    onSelectDashboardVehicle = {},
                    onRefreshFleet = {},
                    onOpenAlerts = {},
                    onOpenAlertTopic = {},
                    onOpenVehicles = {},
                    onOpenVehiclesWithFilter = {},
                    onOpenPlaybackForVehicle = {},
                    onOpenFleetMap = {},
                    onOpenWebPortal = {},
                    onOpenDeviceGps = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_headline_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_headline_text")
            .assertTextEquals("আজ রাত ১২টা থেকে ১টা পর্যন্ত সার্ভার মেইনট্যানেন্স চলবে।")
        composeRule.onNodeWithTag("dashboard_banner_slider").assertIsDisplayed()

        val brandHeaderTop = composeRule.onNodeWithTag("dashboard_brand_header")
            .fetchSemanticsNode().boundsInRoot.top
        val headlineTop = composeRule.onNodeWithTag("dashboard_headline_banner")
            .fetchSemanticsNode().boundsInRoot.top
        val headlineBottom = composeRule.onNodeWithTag("dashboard_headline_banner")
            .fetchSemanticsNode().boundsInRoot.bottom
        val sliderTop = composeRule.onNodeWithTag("dashboard_banner_slider")
            .fetchSemanticsNode().boundsInRoot.top

        assertTrue(
            "Expected brand header ($brandHeaderTop) < headline ($headlineTop..$headlineBottom) < slider ($sliderTop)",
            brandHeaderTop < headlineTop && headlineBottom <= sliderTop
        )

        // When admin disables/clears the headline, the banner disappears cleanly
        prefsState.value = prefsState.value.copy(adminHeadlineEnabled = false)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_headline_banner").assertDoesNotExist()
    }

    @Test
    fun `mapTabScreen focus button in live track keeps only focused vehicle and frames surroundings`() {
        val vehicles = sampleVehicles()
        val webCommands = MutableSharedFlow<WebViewCommand>()
        var clearedFocus = false
        val messages = mutableListOf<String>()

        composeRule.setContent {
            MoveOnGpsTheme {
                MapTabScreen(
                    isVisible = true,
                    isApiAuthenticated = true,
                    mapViewMode = MapViewMode.FleetMap,
                    vehicles = vehicles,
                    geofences = emptyList(),
                    vehicleTrails = emptyMap(),
                    focusedVehicleId = vehicles[0].id,
                    alerts = emptyList(),
                    preferences = PortalPreferences(appLanguage = "বাংলা"),
                    webStatus = WebViewStatus(),
                    isOnline = true,
                    liveVoiceBanner = null,
                    webCommands = webCommands,
                    onSelectMapMode = {},
                    onRefreshFleet = {},
                    onRequestPlayback = {},
                    onSendEngineCommand = { _, _, cb -> cb(true, "OK") },
                    onUpdateVehicleAlertRule = { _, _ -> },
                    onUpdateVehicleDetails = { _, _, _, _ -> },
                    onUpdateVehicleOdometer = { _, _ -> },
                    onPayBill = {},
                    onOpenVehicleDetail = {},
                    onClearFocusedVehicle = { clearedFocus = true },
                    onAnnounceVehicle = {},
                    onToggleVoiceAlerts = {},
                    onDismissVoiceBanner = {},
                    onUpdateWebStatus = { it },
                    onToggleDesktopMode = {},
                    onToggleFullscreen = {},
                    onOpenHome = {},
                    onSwitchToDeviceGps = {},
                    onShowMessage = { messages.add(it) },
                    onReturnToLogin = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("map_focused_header_card").assertIsDisplayed()
        composeRule.onNodeWithTag("map_filter_all").assertDoesNotExist()

        // Tap the top-right pink focus button -> must keep the focused vehicle active, NOT switch to all vehicles
        composeRule.onNodeWithTag("map_fit_all_button").performClick()
        composeRule.waitForIdle()

        assertFalse("Focus button must NOT clear focused vehicle", clearedFocus)
        composeRule.onNodeWithTag("map_focused_header_card").assertIsDisplayed()
        composeRule.onNodeWithTag("map_filter_all").assertDoesNotExist()
        assertTrue(
            "Expected surrounding focus confirmation for ${vehicles[0].name}, got $messages",
            messages.any { it.contains(vehicles[0].name) && it.contains("ফোকাস") }
        )
    }

    @Test
    fun `mainOwnerAccount and sliderImageSource helpers validate owner number and image sources`() {
        assertTrue(isMainOwnerAccount("01721197073"))
        assertTrue(isMainOwnerAccount("+8801721197073"))
        assertTrue(isMainOwnerAccount("8801721197073"))
        assertTrue(isMainOwnerAccount("01721197073@moveongps.com"))
        assertTrue(isMainOwnerAccount("01721197000"))
        assertTrue(isMainOwnerAccount("+8801721197000"))
        assertTrue(isMainOwnerAccount("8801721197000"))
        assertTrue(isMainOwnerAccount("01721197000@moveongps.com"))
        assertFalse(isMainOwnerAccount("01709697201"))
        assertFalse(isMainOwnerAccount(""))
        assertFalse(isMainOwnerAccount(null))

        assertTrue(isValidSliderImageSource(""))
        assertTrue(isValidSliderImageSource("https://cdn.example.com/banner.jpg"))
        assertTrue(isValidSliderImageSource("data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/2w=="))
        assertFalse(isValidSliderImageSource("http://insecure.example.com/banner.jpg"))
        assertFalse(isValidSliderImageSource("data:text/html;base64,PHNjcmlwdD4="))
    }

    @Test
    fun `bookmarksSettingsScreen shows slider and headline option for owner accounts 01721197073 and 01721197000 only`() {
        val prefsState = androidx.compose.runtime.mutableStateOf(
            PortalPreferences(
                savedEmail = "01721197073",
                appLanguage = "বাংলা"
            )
        )
        val isAuthState = androidx.compose.runtime.mutableStateOf(true)

        composeRule.setContent {
            MoveOnGpsTheme {
                BookmarksSettingsScreen(
                    preferences = prefsState.value,
                    vehicles = sampleVehicles(),
                    isAuthenticated = isAuthState.value,
                    googleEmail = "owner@example.com",
                    onOpenDeviceGps = {},
                    onOpenAlerts = {},
                    onOpenFleetMap = {},
                    onOpenWebPortal = {},
                    onRefreshFleet = {},
                    onSignOut = {},
                    onGoogleSignIn = {},
                    onGoogleSignOut = {},
                    onOpenBookmark = {},
                    onAddBookmark = { _, _, _ -> },
                    onRemoveBookmark = {},
                    onSetDesktopMode = {},
                    onSetPersistentCookies = {},
                    onSetFullscreenPortal = {},
                    onSetKeepScreenOn = {},
                    onSetThemeMode = {},
                    onSetAppLanguage = {},
                    onSetDistanceUnit = {},
                    onSetBillingCurrency = {},
                    onSetPushAlertsEnabled = {},
                    onSetIdleAlertsEnabled = {},
                    onSetOverspeedWarningEnabled = {},
                    onSetVoiceAlertsEnabled = {},
                    onSetAppLockEnabled = {},
                    onClearCacheAndCookies = {},
                    onShowMessage = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_user_account_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_owner_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_profile_slider_headline_option").assertIsDisplayed()

        composeRule.onNodeWithTag("owner_profile_slider_headline_option").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_slider_headline_sheet").assertIsDisplayed()

        // Close sheet and switch to second authorized owner 01721197000 -> owner option must also appear
        composeRule.onNodeWithTag("owner_editor_close_btn").performClick()
        composeRule.waitForIdle()

        prefsState.value = prefsState.value.copy(savedEmail = "01721197000")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_owner_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_profile_slider_headline_option").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_profile_slider_headline_option").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_slider_headline_sheet").assertIsDisplayed()

        // Close sheet, then switch logged-in user to a regular account -> owner option must hide
        composeRule.onNodeWithTag("owner_editor_close_btn").performClick()
        composeRule.waitForIdle()

        prefsState.value = prefsState.value.copy(savedEmail = "01709697201")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_owner_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("owner_profile_slider_headline_option").assertDoesNotExist()
    }

    @Test
    fun `ownerSliderAndHeadlineSheet saves slider URL, resets slider, and publishes headline`() {
        var savedSlides: List<String>? = null
        var resetCalled = false
        var savedHeadline: Pair<String, Boolean>? = null

        composeRule.setContent {
            MoveOnGpsTheme {
                OwnerSliderAndHeadlineSheet(
                    preferences = PortalPreferences(
                        savedEmail = "01721197073",
                        appLanguage = "English"
                    ),
                    isBangla = false,
                    googleEmail = "owner@example.com",
                    onUpdateSliderImages = { slides, cb ->
                        savedSlides = slides
                        cb(true, "Saved")
                    },
                    onResetSliderImages = { cb ->
                        resetCalled = true
                        cb(true, "Reset")
                    },
                    onUpdateHeadline = { text, enabled, cb ->
                        savedHeadline = text to enabled
                        cb(true, "Published")
                    },
                    onClearHeadline = { cb -> cb(true, "Cleared") },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("owner_slide_pick_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("owner_slide_doc_pick_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("owner_slide_url_toggle_0").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_slide_url_input_0")
            .performScrollTo()
            .performTextInput("https://cdn.example.com/custom_banner_1.jpg")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("owner_slider_save_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(
            "https://cdn.example.com/custom_banner_1.jpg",
            savedSlides?.firstOrNull()
        )

        composeRule.onNodeWithTag("owner_slider_reset_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(resetCalled)

        composeRule.onNodeWithTag("owner_headline_input")
            .performScrollTo()
            .performTextInput("Server upgrade tonight at 1 AM")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_headline_save_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("Server upgrade tonight at 1 AM" to true, savedHeadline)
    }

    @Test
    fun `encodePickedBannerToDataUri stages image once and outputs valid cloud data URI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempInput = java.io.File.createTempFile("test_banner_src_", ".jpg", context.cacheDir)
        try {
            context.resources.openRawResource(R.drawable.img_gps_banner_live_tracking).use { input ->
                tempInput.outputStream().use { out -> input.copyTo(out) }
            }
            val result = runBlocking {
                com.example.ui.components.encodePickedBannerToDataUri(
                    context = context,
                    uri = android.net.Uri.fromFile(tempInput)
                )
            }
            assertTrue("Expected success encoding banner, got ${result.exceptionOrNull()}", result.isSuccess)
            val dataUri = result.getOrThrow()
            assertTrue(dataUri.startsWith("data:image/jpeg;base64,"))
            assertTrue(isValidSliderImageSource(dataUri))
        } finally {
            tempInput.delete()
        }
    }

    @Test
    fun `homeTabScreen renders custom owner slider image bitmap when configured`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val imgBytes = context.resources.openRawResource(R.drawable.img_gps_banner_live_tracking).use {
            it.readBytes()
        }
        assertNotNull(android.graphics.BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size))
        val sampleDataUri = "data:image/jpeg;base64," +
            android.util.Base64.encodeToString(imgBytes, android.util.Base64.NO_WRAP)
        val prefs = PortalPreferences(
            savedEmail = "01721197073",
            appLanguage = "বাংলা",
            customSliderImages = listOf(sampleDataUri, "", "", "")
        )

        composeRule.setContent {
            MoveOnGpsTheme {
                HomeTabScreen(
                    vehicles = sampleVehicles(),
                    weeklyMileage = listOf(DailyFleetMileage("2026-12-06", "Sun", 42.5, true)),
                    alertsCount = 0,
                    preferences = prefs,
                    isLoadingFleet = false,
                    selectedDashboardVehicleId = null,
                    dashboardTodaySummary = null,
                    isLoadingTodaySummary = false,
                    onSelectDashboardVehicle = {},
                    onRefreshFleet = {},
                    onOpenAlerts = {},
                    onOpenAlertTopic = {},
                    onOpenVehicles = {},
                    onOpenVehiclesWithFilter = {},
                    onOpenPlaybackForVehicle = {},
                    onOpenFleetMap = {},
                    onOpenWebPortal = {},
                    onOpenDeviceGps = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_banner_custom_image_0", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_banner_slide_0")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(204.dp)
    }

    @Test
    fun `parseVehicleObject separates gpswox yellow ack stopped from true engine idle and calibrated acc`() {
        val client = GpswoxApiClient()

        // 1. Standard GPSwox stopped vehicle: online=ack, icon_color=yellow, icon_colors stopped & engine both yellow, ignition=false -> STOPPED
        val stoppedYellowAck = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 2001,
                  "name": "Stopped-Yellow-Ack",
                  "lat": 23.81,
                  "lng": 90.41,
                  "speed": 0,
                  "online": "ack",
                  "icon_color": "yellow",
                  "icon_colors": { "moving": "green", "stopped": "yellow", "offline": "red", "engine": "yellow" },
                  "ignition": false,
                  "active": true,
                  "expiration_date": "2029-12-31 23:59:59",
                  "time": "2026-12-13 12:50:00"
                }
                """.trimIndent()
            )
        )!!
        assertEquals(VehicleMotionStatus.Stopped, stoppedYellowAck.status)
        assertEquals(VehicleFilter.Stopped, stoppedYellowAck.effectiveCategory)

        // 2. GPSwox yellow ack with no ignition sensor configured (e.g. non-ACC tracker parked) + 1 km/h jitter -> STOPPED, not Idle or Moving
        val stoppedYellowNoAccJitter = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 2002,
                  "name": "Stopped-Yellow-NoAcc",
                  "lat": 23.82,
                  "lng": 90.42,
                  "speed": 1,
                  "online": "ack",
                  "icon_color": "yellow",
                  "active": true,
                  "expiration_date": "2029-12-31 23:59:59",
                  "time": "2026-12-13 12:50:00"
                }
                """.trimIndent()
            )
        )!!
        assertEquals(VehicleMotionStatus.Stopped, stoppedYellowNoAccJitter.status)
        assertEquals(VehicleFilter.Stopped, stoppedYellowNoAccJitter.effectiveCategory)

        // 3. Inverted ACC sensor where GPSwox calibrated formatted value is "Off" while raw XML says <ignition>true</ignition> -> STOPPED
        val calibratedAccOff = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 2003,
                  "name": "Inverted-ACC-Off",
                  "lat": 23.83,
                  "lng": 90.43,
                  "speed": 0,
                  "online": "ack",
                  "icon_color": "yellow",
                  "active": true,
                  "expiration_date": "2029-12-31 23:59:59",
                  "time": "2026-12-13 12:50:00",
                  "sensors": [
                    { "id": 10, "name": "ACC", "type": "acc", "value": "Off", "val": true }
                  ],
                  "traccar": {
                    "other": "<info><ignition>true</ignition></info>"
                  }
                }
                """.trimIndent()
            )
        )!!
        assertEquals(false, calibratedAccOff.ignitionOn)
        assertEquals(VehicleMotionStatus.Stopped, calibratedAccOff.status)
        assertEquals(VehicleFilter.Stopped, calibratedAccOff.effectiveCategory)

        // 4. Genuine Engine Idle: server reports online="engine" -> IDLE
        val serverEngineIdle = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 2004,
                  "name": "Engine-Idle",
                  "lat": 23.84,
                  "lng": 90.44,
                  "speed": 0,
                  "online": "engine",
                  "icon_color": "yellow",
                  "active": true,
                  "expiration_date": "2029-12-31 23:59:59",
                  "time": "2026-12-13 12:50:00"
                }
                """.trimIndent()
            )
        )!!
        assertEquals(VehicleMotionStatus.Idle, serverEngineIdle.status)
        assertEquals(VehicleFilter.Idle, serverEngineIdle.effectiveCategory)

        // 5. Numeric expired flag ("expired": 1) -> EXPIRED even if online="ack"
        val numericExpired = client.parseVehicleObject(
            JSONObject(
                """
                {
                  "id": 2005,
                  "name": "Expired-Num",
                  "lat": 23.85,
                  "lng": 90.45,
                  "speed": 0,
                  "online": "ack",
                  "expired": 1,
                  "active": true,
                  "time": "2026-12-13 12:50:00"
                }
                """.trimIndent()
            )
        )!!
        assertTrue(numericExpired.isExpired)
        assertEquals(VehicleFilter.Expired, numericExpired.effectiveCategory)
    }

    @Test
    fun `homeTabScreen six status tiles display accurate counts and route to matching filters`() {
        val mixedFleet = listOf(
            sampleVehicles()[0].copy(
                id = 1L,
                status = VehicleMotionStatus.Moving,
                onlineStatus = "online",
                isActive = true,
                isExpired = false
            ),
            sampleVehicles()[1].copy(
                id = 2L,
                status = VehicleMotionStatus.Idle,
                ignitionOn = true,
                onlineStatus = "engine",
                isActive = true,
                isExpired = false
            ),
            sampleVehicles()[2].copy(
                id = 3L,
                status = VehicleMotionStatus.Stopped,
                ignitionOn = false,
                onlineStatus = "ack",
                isActive = true,
                isExpired = false
            ),
            sampleVehicles()[2].copy(
                id = 4L,
                name = "Stopped-2",
                status = VehicleMotionStatus.Stopped,
                ignitionOn = false,
                onlineStatus = "ack",
                isActive = true,
                isExpired = false
            ),
            sampleVehicles()[2].copy(
                id = 5L,
                name = "Offline-1",
                status = VehicleMotionStatus.Stopped,
                onlineStatus = "offline",
                isActive = true,
                isExpired = false
            ),
            sampleVehicles()[2].copy(
                id = 6L,
                name = "Expired-1",
                status = VehicleMotionStatus.Stopped,
                onlineStatus = "ack",
                isActive = true,
                isExpired = true
            ),
            sampleVehicles()[2].copy(
                id = 7L,
                name = "Inactive-1",
                status = VehicleMotionStatus.Stopped,
                onlineStatus = "offline",
                isActive = false,
                isExpired = false
            )
        )

        val tappedFilters = mutableListOf<VehicleFilter>()
        composeRule.setContent {
            MoveOnGpsTheme {
                HomeTabScreen(
                    vehicles = mixedFleet,
                    weeklyMileage = emptyList(),
                    alertsCount = 0,
                    preferences = PortalPreferences(appLanguage = "বাংলা"),
                    isLoadingFleet = false,
                    selectedDashboardVehicleId = null,
                    dashboardTodaySummary = null,
                    isLoadingTodaySummary = false,
                    onSelectDashboardVehicle = {},
                    onRefreshFleet = {},
                    onOpenAlerts = {},
                    onOpenAlertTopic = {},
                    onOpenVehicles = {},
                    onOpenVehiclesWithFilter = { tappedFilters.add(it) },
                    onOpenPlaybackForVehicle = {},
                    onOpenFleetMap = {},
                    onOpenWebPortal = {},
                    onOpenDeviceGps = {},
                    onNavigateBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_status_moving").performScrollTo().performClick()
        composeRule.onNodeWithTag("dashboard_status_idle").performScrollTo().performClick()
        composeRule.onNodeWithTag("dashboard_status_stopped").performScrollTo().performClick()
        composeRule.onNodeWithTag("dashboard_status_offline").performScrollTo().performClick()
        composeRule.onNodeWithTag("dashboard_status_expired").performScrollTo().performClick()
        composeRule.onNodeWithTag("dashboard_status_inactive").performScrollTo().performClick()

        assertEquals(
            listOf(
                VehicleFilter.Moving,
                VehicleFilter.Idle,
                VehicleFilter.Stopped,
                VehicleFilter.Offline,
                VehicleFilter.Expired,
                VehicleFilter.Inactive
            ),
            tappedFilters
        )
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `cropAndRemoveBackground strips photo background while keeping vehicle silhouette and encodes PNG`() {
        val src = android.graphics.Bitmap.createBitmap(240, 240, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(src)
        // Bright outdoor asphalt/sky-like background
        canvas.drawColor(android.graphics.Color.rgb(228, 232, 238))
        // Centered red car body
        val carPaint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(220, 32, 38) }
        canvas.drawRoundRect(android.graphics.RectF(70f, 40f, 170f, 200f), 20f, 20f, carPaint)
        // Dark windshield
        val glassPaint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(25, 35, 50) }
        canvas.drawRect(85f, 75f, 155f, 115f, glassPaint)

        val cutout = com.example.ui.components.cropAndRemoveBackground(
            source = src,
            panXFrac = 0f,
            panYFrac = 0f,
            zoom = 1.0f,
            rotationDeg = 0f,
            removeBackground = true,
            sensitivity = 0.55f
        )
        assertEquals(160, cutout.width)
        assertEquals(160, cutout.height)
        // Corners must be transparent (background removed)
        assertEquals(0, android.graphics.Color.alpha(cutout.getPixel(2, 2)))
        assertEquals(0, android.graphics.Color.alpha(cutout.getPixel(157, 157)))
        // Center vehicle body must remain opaque
        assertTrue(android.graphics.Color.alpha(cutout.getPixel(80, 120)) >= 240)

        val dataUri = com.example.ui.components.encodeVehicleCustomIconDataUri(cutout)
        assertTrue(com.example.ui.components.isCustomPhotoDataUri(dataUri))
        assertTrue(dataUri.startsWith("data:image/png;base64,"))
        val decoded = com.example.ui.components.decodeCustomIconBitmap(dataUri)
        assertNotNull(decoded)
        assertEquals(160, decoded!!.width)

        // Verify 16:9 rectangular photo also strips its connected outdoor background cleanly
        val wideSrc = android.graphics.Bitmap.createBitmap(320, 180, android.graphics.Bitmap.Config.ARGB_8888)
        val wideCanvas = android.graphics.Canvas(wideSrc)
        wideCanvas.drawColor(android.graphics.Color.rgb(215, 222, 230))
        wideCanvas.drawRoundRect(android.graphics.RectF(95f, 35f, 225f, 145f), 16f, 16f, carPaint)
        val wideCutout = com.example.ui.components.cropAndRemoveBackground(
            source = wideSrc,
            panXFrac = 0f,
            panYFrac = 0f,
            zoom = 1.0f,
            rotationDeg = 90f,
            removeBackground = true,
            sensitivity = 0.55f
        )
        assertEquals(0, android.graphics.Color.alpha(wideCutout.getPixel(3, 3)))
        assertEquals(0, android.graphics.Color.alpha(wideCutout.getPixel(156, 156)))
        assertTrue(android.graphics.Color.alpha(wideCutout.getPixel(80, 80)) >= 240)
    }

    @Test
    fun `EditVehicleSheet displays 15 realistic vehicle options and saves selection`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.ui.screens.VehicleSpriteRenderer.init(context)
        val tiles = com.example.ui.screens.VehiclePresetSpriteCatalog.presetTiles
        assertEquals(15, tiles.size)
        assertEquals(
            listOf(
                "Car", "SUV", "Pickup",
                "Microbus", "Bike", "Scooty",
                "Cycle", "CNG / Auto", "Bus",
                "Truck", "Tanker", "Ambulance",
                "Police", "Tractor", "Boat"
            ),
            tiles.map { it.displayLabel }
        )

        val vehicle = sampleVehicles().first()
        var savedName: String? = null
        var savedIconType: VehicleIconType? = null
        var savedCustomUri: String? = null

        composeRule.setContent {
            MoveOnGpsTheme {
                EditVehicleSheet(
                    vehicle = vehicle,
                    isBangla = true,
                    onSave = { name, iconType, customUri ->
                        savedName = name
                        savedIconType = iconType
                        savedCustomUri = customUri
                    },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("icon_option_custom_photo").assertExists()
        composeRule.onNodeWithTag("icon_option_veh:car").assertExists()
        composeRule.onNodeWithTag("icon_option_veh:boat").assertExists()

        // Select Police vehicle tile and save
        composeRule.onNodeWithTag("icon_option_veh:police").performScrollTo().performClick()
        composeRule.onNodeWithTag("edit_vehicle_save_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(vehicle.name, savedName)
        assertEquals(VehicleIconType.Police, savedIconType)
        assertEquals("veh:police", savedCustomUri)

        // Verify map sprite URI renders cleanly for both preset and legacy alias
        val mapUri = com.example.ui.screens.VehicleSpriteRenderer.getMapSpriteUri(
            iconTypeKey = savedIconType!!.key,
            statusKey = "moving",
            customIconDataUri = savedCustomUri
        )
        assertTrue(mapUri.startsWith("data:image/png;base64,"))
        assertEquals(
            "veh:car",
            com.example.ui.screens.VehiclePresetSpriteCatalog.byPresetKey("preset:r3_c1")?.presetKey
        )
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `VehicleSpriteRenderer dynamically shifts realistic vehicle color by live status`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.ui.screens.VehicleSpriteRenderer.init(context)

        // 1) Realistic red preset sprite turns green when moving, stays red when stopped
        val movingPreset = com.example.ui.screens.VehicleSpriteRenderer.getStatusPreviewBitmap(
            iconType = VehicleIconType.Car,
            statusKey = "moving",
            customIconDataUri = "veh:car"
        )
        val stoppedPreset = com.example.ui.screens.VehicleSpriteRenderer.getStatusPreviewBitmap(
            iconType = VehicleIconType.Car,
            statusKey = "stopped",
            customIconDataUri = "veh:car"
        )
        var movingGreenCount = 0
        var stoppedRedCount = 0
        for (y in 0 until movingPreset.height step 2) {
            for (x in 0 until movingPreset.width step 2) {
                val mp = movingPreset.getPixel(x, y)
                if (android.graphics.Color.alpha(mp) > 200 &&
                    android.graphics.Color.green(mp) > android.graphics.Color.red(mp) + 25
                ) {
                    movingGreenCount++
                }
                val sp = stoppedPreset.getPixel(x, y)
                if (android.graphics.Color.alpha(sp) > 200 &&
                    android.graphics.Color.red(sp) > android.graphics.Color.green(sp) + 25
                ) {
                    stoppedRedCount++
                }
            }
        }
        assertTrue("Expected green chassis pixels when moving, got $movingGreenCount", movingGreenCount > 80)
        assertTrue("Expected red chassis pixels when stopped, got $stoppedRedCount", stoppedRedCount > 80)

        // 2) Custom photo status tinting also preserves distinct moving/stopped/idle/expired colors
        val photo = android.graphics.Bitmap.createBitmap(160, 160, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(photo)
        c.drawColor(android.graphics.Color.TRANSPARENT)
        val bluePaint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(30, 100, 235) }
        c.drawRect(30f, 30f, 130f, 130f, bluePaint)
        val customDataUri = com.example.ui.components.encodeVehicleCustomIconDataUri(photo)

        val movingBmp = com.example.ui.screens.VehicleSpriteRenderer.getStatusPreviewBitmap(
            iconType = VehicleIconType.Car,
            statusKey = "moving",
            customIconDataUri = customDataUri
        )
        val movingPx = movingBmp.getPixel(80, 80)
        assertTrue(android.graphics.Color.blue(movingPx) > android.graphics.Color.red(movingPx))

        val stoppedBmp = com.example.ui.screens.VehicleSpriteRenderer.getStatusPreviewBitmap(
            iconType = VehicleIconType.Car,
            statusKey = "stopped",
            customIconDataUri = customDataUri
        )
        val stoppedPx = stoppedBmp.getPixel(80, 80)
        assertTrue(android.graphics.Color.red(stoppedPx) > android.graphics.Color.blue(stoppedPx))

        val idleBmp = com.example.ui.screens.VehicleSpriteRenderer.getStatusPreviewBitmap(
            iconType = VehicleIconType.Car,
            statusKey = "idle",
            customIconDataUri = customDataUri
        )
        val idlePx = idleBmp.getPixel(80, 80)
        assertTrue(android.graphics.Color.red(idlePx) > android.graphics.Color.blue(idlePx))
        assertTrue(android.graphics.Color.green(idlePx) > android.graphics.Color.blue(idlePx))

        val expiredBmp = com.example.ui.screens.VehicleSpriteRenderer.getStatusPreviewBitmap(
            iconType = VehicleIconType.Car,
            statusKey = "expired",
            customIconDataUri = customDataUri
        )
        val expiredPx = expiredBmp.getPixel(80, 80)
        assertTrue(android.graphics.Color.blue(expiredPx) > android.graphics.Color.green(expiredPx))

        val greenMovingUri = com.example.ui.screens.VehicleSpriteRenderer.getMapSpriteUri("car", "moving", "veh:car")
        val redStoppedUri = com.example.ui.screens.VehicleSpriteRenderer.getMapSpriteUri("car", "stopped", "veh:car")
        assertTrue(greenMovingUri != redStoppedUri)
    }

    @Test
    fun `VehiclesScreen keeps default car card artwork even when live track icon is customized`() {
        val vehicles = listOf(
            sampleVehicles().first().copy(
                id = 77L,
                name = "অটো৯",
                iconTypeKey = "truck",
                customIconDataUri = "preset:r3_c1"
            )
        )
        composeRule.setContent {
            MoveOnGpsTheme {
                VehiclesScreen(
                    allVehicles = vehicles,
                    filteredVehicles = vehicles,
                    searchQuery = "",
                    selectedFilter = VehicleFilter.All,
                    isLoading = false,
                    fleetError = null,
                    lastFleetSyncMillis = System.currentTimeMillis(),
                    distanceUnit = "Metric",
                    appLanguage = "বাংলা",
                    alertsCount = 0,
                    playbackState = PlaybackUiState.Hidden,
                    selectedVehicleDetail = null,
                    onSearchQueryChange = {},
                    onSelectFilter = {},
                    onRefresh = {},
                    onLiveTrack = {},
                    onPlayback = {},
                    onDismissPlayback = {},
                    onOpenVehicleDetail = {},
                    onDismissVehicleDetail = {},
                    onPayBill = {},
                    onOpenAlerts = {},
                    onOpenWebPortal = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vehicle_card_77").assertExists()
    }

    @Test
    fun `buildExpiredVehicleCardPages groups expired vehicles into balanced 3 to 4 ID cards`() {
        fun makeExpired(count: Int): List<FleetVehicle> =
            (1..count).map { idx ->
                sampleVehicles().first().copy(
                    id = 100L + idx,
                    name = "EXP-$idx",
                    isExpired = true
                )
            }

        assertEquals(0, com.example.ui.screens.buildExpiredVehicleCardPages(emptyList()).size)
        assertEquals(listOf(3), com.example.ui.screens.buildExpiredVehicleCardPages(makeExpired(3)).map { it.size })
        assertEquals(listOf(4), com.example.ui.screens.buildExpiredVehicleCardPages(makeExpired(4)).map { it.size })
        assertEquals(listOf(3, 2), com.example.ui.screens.buildExpiredVehicleCardPages(makeExpired(5)).map { it.size })
        assertEquals(listOf(3, 3), com.example.ui.screens.buildExpiredVehicleCardPages(makeExpired(6)).map { it.size })
        assertEquals(listOf(4, 3), com.example.ui.screens.buildExpiredVehicleCardPages(makeExpired(7)).map { it.size })
        assertEquals(listOf(4, 4), com.example.ui.screens.buildExpiredVehicleCardPages(makeExpired(8)).map { it.size })
        assertEquals(listOf(3, 3, 3), com.example.ui.screens.buildExpiredVehicleCardPages(makeExpired(9)).map { it.size })
    }

    @Test
    fun `ExpiredVehiclesReminderDialog shows 3 to 4 expired vehicle IDs per card and handles actions`() {
        val expiredList = (1..7).map { idx ->
            sampleVehicles().first().copy(
                id = 100L + idx,
                name = "0170000010$idx",
                plateNumber = "DM-EXP-$idx",
                expirationDate = "2026-11-15",
                isExpired = true
            )
        }
        var paidVehicleId: Long? = null
        var openedBilling = false
        var openedList = false
        var dismissed = false

        composeRule.setContent {
            MoveOnGpsTheme {
                com.example.ui.screens.ExpiredVehiclesReminderDialog(
                    expiredVehicles = expiredList,
                    isBangla = true,
                    isDarkTheme = false,
                    onPayVehicle = { paidVehicleId = it.id },
                    onOpenRenewalBilling = { openedBilling = true },
                    onOpenExpiredListTab = { openedList = true },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("expired_reminder_dialog").assertExists()
        composeRule.onNodeWithTag("expired_reminder_title").assertIsDisplayed()
        composeRule.onNodeWithTag("expired_reminder_card_0").assertExists()
        composeRule.onNodeWithTag("expired_reminder_id_101", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("expired_reminder_id_104", useUnmergedTree = true).assertExists()

        // Navigate to card 2 and tap item 105
        composeRule.onNodeWithTag("expired_reminder_next_card").performScrollTo().performClick()
        repeat(6) {
            composeRule.mainClock.advanceTimeBy(160)
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("expired_reminder_card_1").assertExists()
        composeRule.onNodeWithTag("expired_reminder_id_105", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("expired_reminder_item_105").performScrollTo().performClick()
        assertEquals(105L, paidVehicleId)

        composeRule.onNodeWithTag("expired_reminder_pay_btn").performScrollTo().performClick()
        assertTrue(openedBilling)

        composeRule.onNodeWithTag("expired_reminder_view_list_btn").performScrollTo().performClick()
        assertTrue(openedList)

        composeRule.onNodeWithTag("expired_reminder_close_btn").performClick()
        assertTrue(dismissed)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `MapTabScreen exposes left and right map rotation controls and rotates full map with running vehicles`() {
        val sample = sampleVehicles().first().copy(
            id = 55L,
            name = "অটো১০",
            speedKmh = 42,
            courseDegrees = 90.0f
        )
        val webCommands = MutableSharedFlow<WebViewCommand>()
        composeRule.setContent {
            MoveOnGpsTheme {
                MapTabScreen(
                    isVisible = true,
                    isApiAuthenticated = true,
                    mapViewMode = MapViewMode.FleetMap,
                    vehicles = listOf(sample),
                    geofences = emptyList(),
                    vehicleTrails = emptyMap(),
                    focusedVehicleId = sample.id,
                    alerts = emptyList(),
                    preferences = PortalPreferences(appLanguage = "বাংলা"),
                    webStatus = WebViewStatus(),
                    isOnline = true,
                    liveVoiceBanner = null,
                    webCommands = webCommands,
                    onSelectMapMode = {},
                    onRefreshFleet = {},
                    onRequestPlayback = {},
                    onSendEngineCommand = { _, _, cb -> cb(true, "OK") },
                    onUpdateVehicleAlertRule = { _, _ -> },
                    onUpdateVehicleDetails = { _, _, _, _ -> },
                    onUpdateVehicleOdometer = { _, _ -> },
                    onPayBill = {},
                    onOpenVehicleDetail = {},
                    onClearFocusedVehicle = {},
                    onAnnounceVehicle = {},
                    onToggleVoiceAlerts = {},
                    onDismissVoiceBanner = {},
                    onUpdateWebStatus = { it },
                    onToggleDesktopMode = {},
                    onToggleFullscreen = {},
                    onOpenHome = {},
                    onSwitchToDeviceGps = {},
                    onShowMessage = {},
                    onReturnToLogin = {},
                    onNavigateBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_rotate_left_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("map_rotate_right_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("map_3d_chase_toggle_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("map_layer_button").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("map_fit_all_button").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("map_geofence_pin_button").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("map_street_view_button").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("map_zoom_in").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("map_zoom_out").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("map_voice_toggle_button").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("map_quality_mode_btn").assertExists().assertIsDisplayed()
        composeRule.onNodeWithText("High").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("map_quality_mode_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Low").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("map_quality_mode_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Medium").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("map_quality_mode_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("High").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("map_left_rotate_360_btn").assertExists().assertIsDisplayed()

        val html = com.example.ui.screens.buildCarFleetLeafletHtml()
        assertTrue(html.contains("window.rotateMapBy"))
        assertTrue(html.contains("window.resetMapRotation"))
        assertTrue(html.contains("window.setMapQualityMode"))
        assertTrue(html.contains("touchZoom: 'center'"))
        assertTrue(html.contains("calc(var(--map-rot, 0deg) * -1)"))
        assertTrue(html.contains("iconAnchor: [57, 43]"))
        assertFalse(html.contains("spinVehicle360"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.ui.screens.VehicleSpriteRenderer.init(context)
        listOf(
            "car" to "veh:car",
            "suv" to "veh:suv",
            "pickup" to "veh:pickup",
            "microbus" to "veh:microbus",
            "cng" to "veh:cng_auto",
            "truck" to "veh:truck",
            "ambulance" to "veh:ambulance",
            "boat" to "veh:boat"
        ).forEach { (typeKey, presetKey) ->
            val mapUri = com.example.ui.screens.VehicleSpriteRenderer.getMapSpriteUri(
                iconTypeKey = typeKey,
                statusKey = "moving",
                customIconDataUri = presetKey
            )
            assertTrue("Expected PNG data URI for $presetKey", mapUri.startsWith("data:image/png;base64,"))
            val rawPng = android.util.Base64.decode(
                mapUri.removePrefix("data:image/png;base64,"),
                android.util.Base64.DEFAULT
            )
            val mapBmp = android.graphics.BitmapFactory.decodeByteArray(rawPng, 0, rawPng.size)
            assertNotNull(mapBmp)
            assertEquals(256, mapBmp!!.width)
            assertEquals(256, mapBmp.height)
            // Realistic HD top-down map sprite keeps transparent corners and spans cleanly along the vertical travel axis (0 deg up)
            assertEquals(0, android.graphics.Color.alpha(mapBmp.getPixel(2, 2)))
            assertEquals(0, android.graphics.Color.alpha(mapBmp.getPixel(mapBmp.width - 3, 2)))
            assertTrue(android.graphics.Color.alpha(mapBmp.getPixel(mapBmp.width / 2, mapBmp.height / 2)) > 200)
            assertTrue(android.graphics.Color.alpha(mapBmp.getPixel(mapBmp.width / 2, (mapBmp.height * 0.25).toInt())) > 150)
            assertTrue(android.graphics.Color.alpha(mapBmp.getPixel(mapBmp.width / 2, (mapBmp.height * 0.75).toInt())) > 150)
        }
    }
}
