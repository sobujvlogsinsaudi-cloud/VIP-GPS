package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.example.R
import com.example.data.DailyFleetMileage
import com.example.data.FleetVehicle
import com.example.data.GpswoxApiClient
import com.example.data.PortalPreferences
import com.example.data.VehicleFilter
import com.example.data.VehicleMotionStatus
import com.example.data.VehiclePlaybackSummary
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.components.rememberCustomBannerImageBitmap
import com.example.ui.theme.AppIcons
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private val HomeLightBg = Color(0xFFF4F7FC)
private val HomeCardWhite = Color(0xFFFFFFFF)
private val HomeCardBorder = Color(0xFFE7ECF4)
private val HomeTextPrimary = Color(0xFF111827)
private val HomeTextMuted = Color(0xFF5A6577)
private val HomeCrimson = Color(0xFFD91E2A)
private val HomeCoralBar = Color(0xFFE47B81)
private val StatusMovingGreen = Color(0xFF1F8E3D)
private val StatusIdleAmber = Color(0xFFD9820B)
private val StatusStoppedRed = Color(0xFFDC2626)
private val StatusOfflineSlate = Color(0xFF737F8D)
private val StatusExpiredPurple = Color(0xFF7C3AED)
private val StatusInactiveSteel = Color(0xFF5A6F80)

private data class HomeFleetSummary(
    val moving: Int,
    val idle: Int,
    val stopped: Int,
    val offline: Int,
    val expired: Int,
    val inactive: Int,
    val todayFleetKm: Double,
    val maxSpeedKmh: Int,
    val isDemoOnly: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeTabScreen(
    vehicles: List<FleetVehicle>,
    weeklyMileage: List<DailyFleetMileage>,
    alertsCount: Int,
    preferences: PortalPreferences,
    isLoadingFleet: Boolean,
    selectedDashboardVehicleId: Long?,
    dashboardTodaySummary: VehiclePlaybackSummary?,
    isLoadingTodaySummary: Boolean,
    onSelectDashboardVehicle: (Long) -> Unit,
    onRefreshFleet: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenAlertTopic: (AlertReportTopic) -> Unit,
    onOpenVehicles: () -> Unit,
    onOpenVehiclesWithFilter: (VehicleFilter) -> Unit,
    onOpenPlaybackForVehicle: (FleetVehicle) -> Unit,
    onOpenFleetMap: () -> Unit,
    onOpenWebPortal: () -> Unit,
    onPayVehicle: (FleetVehicle) -> Unit = {},
    onOpenPayBill: () -> Unit = onOpenWebPortal,
    onPayVehicleWithPlan: (FleetVehicle, Int?) -> Unit = { v, _ -> onPayVehicle(v) },
    onPayVehicles: (List<FleetVehicle>) -> Unit = { selected ->
        selected.firstOrNull()?.let(onPayVehicle) ?: onOpenPayBill()
    },
    onPayVehiclesWithPlan: (List<FleetVehicle>, Int?) -> Unit = { selected, _ ->
        onPayVehicles(selected)
    },
    deviceMonthlyRates: Map<Long, Double> = emptyMap(),
    defaultMonthlyRate: Double? = null,
    onRefreshMonthlyRates: () -> Unit = {},
    onOpenMileageReports: (FleetVehicle?) -> Unit = {},
    onOpenReportsHub: (FleetVehicle?) -> Unit = onOpenMileageReports,
    onOpenEngineOnOffReport: (FleetVehicle?) -> Unit = {},
    onOpenEngineHoursReport: (FleetVehicle?) -> Unit = { onOpenReportsHub(it) },
    onOpenGeofences: () -> Unit = {},
    onOpenAlertRules: () -> Unit = {},
    onOpenDeviceGps: () -> Unit,
    onNavigateBack: () -> Unit,
    selectedVehicleWeeklyMileage: List<DailyFleetMileage> = emptyList(),
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)

    var vehicleMenuExpanded by remember { mutableStateOf(false) }

    val isImperial = preferences.distanceUnit.equals("Imperial", ignoreCase = true)
    val unitSuffix = if (isImperial) "mi" else "km"
    val speedUnit = if (isImperial) "mph" else "km/h"
    val factor = if (isImperial) 0.621371 else 1.0

    val fleetSummary = remember(vehicles) {
        var mv = 0
        var idl = 0
        var stp = 0
        var off = 0
        var exp = 0
        var ina = 0
        var totalKm = 0.0
        var maxSpd = 0
        var demoOnly = vehicles.isNotEmpty()
        for (v in vehicles) {
            when (v.effectiveCategory) {
                VehicleFilter.Moving -> mv++
                VehicleFilter.Idle -> idl++
                VehicleFilter.Stopped -> stp++
                VehicleFilter.Offline -> off++
                VehicleFilter.Expired -> exp++
                VehicleFilter.Inactive -> ina++
                VehicleFilter.All -> Unit
            }
            totalKm += (v.todayMileageKm ?: 0.0)
            if (v.speedKmh > maxSpd) maxSpd = v.speedKmh
            if (demoOnly && v.groupName != "Demo Fleet") demoOnly = false
        }
        HomeFleetSummary(mv, idl, stp, off, exp, ina, totalKm, maxSpd, demoOnly)
    }
    val moving = fleetSummary.moving
    val idle = fleetSummary.idle
    val stopped = fleetSummary.stopped
    val offline = fleetSummary.offline
    val expired = fleetSummary.expired
    val inactive = fleetSummary.inactive

    val selectedVehicle = remember(vehicles, selectedDashboardVehicleId) {
        when {
            vehicles.isEmpty() -> null
            selectedDashboardVehicleId == -1L -> null
            selectedDashboardVehicleId != null -> vehicles.firstOrNull { it.id == selectedDashboardVehicleId }
                ?: vehicles.firstOrNull {
                    it.status == VehicleMotionStatus.Moving && !it.isOffline && !it.isExpired && !it.isInactive
                }
                ?: vehicles.maxByOrNull { it.todayMileageKm ?: -1.0 }
                ?: vehicles.firstOrNull()
            else -> vehicles.firstOrNull {
                it.status == VehicleMotionStatus.Moving && !it.isOffline && !it.isExpired && !it.isInactive
            } ?: vehicles.maxByOrNull { it.todayMileageKm ?: -1.0 }
                ?: vehicles.firstOrNull()
        }
    }

    val todayFleetKm = fleetSummary.todayFleetKm
    val activeSummary = if (selectedVehicle != null && dashboardTodaySummary?.deviceId == selectedVehicle.id) {
        dashboardTodaySummary
    } else {
        null
    }

    val todaySelectedKm = when {
        selectedVehicle == null -> todayFleetKm
        activeSummary != null -> {
            GpswoxApiClient.parseDistanceStringKm(activeSummary.distanceLabel)
                ?: (selectedVehicle.todayMileageKm ?: 0.0)
        }
        else -> selectedVehicle.todayMileageKm ?: 0.0
    }
    val todayTopSpeedKmh = when {
        selectedVehicle == null -> fleetSummary.maxSpeedKmh
        activeSummary != null -> maxOf(activeSummary.topSpeedKmh, selectedVehicle.speedKmh)
        else -> selectedVehicle.speedKmh
    }
    val isBangla = preferences.appLanguage.contains("বাংলা")
    val todayEngineRanLabel = when {
        selectedVehicle == null -> {
            val activeCount = moving + idle
            if (isBangla) "$activeCount টি চালু" else "$activeCount active"
        }
        activeSummary != null -> {
            val moveMs = GpswoxApiClient.parseDurationLabelToMillis(activeSummary.moveDuration)
            val idleMs = GpswoxApiClient.parseDurationLabelToMillis(activeSummary.idleDuration)
            GpswoxApiClient.formatDurationHourMin(moveMs + idleMs)
        }
        isLoadingTodaySummary -> "..."
        else -> "0m"
    }

    val greetingText = remember(preferences.appLanguage) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> if (isBangla) "শুভ সকাল" else "Good morning"
            hour < 17 -> if (isBangla) "শুভ অপরাহ্ন" else "Good afternoon"
            else -> if (isBangla) "শুভ সন্ধ্যা" else "Good evening"
        }
    }

    val isDemoFleet = fleetSummary.isDemoOnly
    val accountTitle = if (isDemoFleet) {
        if (isBangla) "ডেমো ফ্লিট" else "Demo Fleet"
    } else {
        remember(preferences.savedEmail) {
            preferences.savedEmail.trim().ifBlank { "VIP GPS Fleet" }
        }
    }

    val currencySymbol = remember(preferences.billingCurrency) {
        when (preferences.billingCurrency.uppercase(Locale.US)) {
            "USD" -> "$"
            "INR" -> "₹"
            "SAR" -> "﷼"
            else -> "৳"
        }
    }
    val defaultCurrencyCostPerKm = remember(preferences.billingCurrency) {
        when (preferences.billingCurrency.uppercase(Locale.US)) {
            "USD" -> 0.11
            "INR" -> 8.5
            "SAR" -> 0.35
            else -> 11.0
        }
    }
    val selectedOverride = selectedVehicle?.let { preferences.vehicleOverrides[it.id] }
    val effectiveFuelPrice = selectedOverride?.fuelPricePerLitre ?: preferences.defaultFuelPrice
    val effectiveKmPerLitre = selectedOverride?.kmPerLitre ?: preferences.defaultKmPerLitre
    val costPerKm = if (effectiveFuelPrice != null && effectiveFuelPrice > 0.0 &&
        effectiveKmPerLitre != null && effectiveKmPerLitre > 0.0
    ) {
        effectiveFuelPrice / effectiveKmPerLitre
    } else {
        defaultCurrencyCostPerKm
    }
    val estimatedTodayFuelCost = (todaySelectedKm * costPerKm).roundToInt()

    val selectedVehicleId = selectedVehicle?.id
    val baseChartDays = if (selectedVehicleId != null && selectedVehicleWeeklyMileage.isNotEmpty()) {
        selectedVehicleWeeklyMileage
    } else if (selectedVehicleId == null) {
        weeklyMileage
    } else {
        emptyList()
    }
    val effectiveSevenDays = remember(baseChartDays, weeklyMileage, selectedVehicleId, todaySelectedKm, todayFleetKm) {
        val targetTodayKm = if (selectedVehicleId == null) todayFleetKm else todaySelectedKm
        if (baseChartDays.isNotEmpty()) {
            baseChartDays.map { day ->
                if (day.isToday) day.copy(totalKm = targetTodayKm) else day
            }
        } else {
            val cal = Calendar.getInstance()
            val isoFmt = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd")
            val dayFmt = GpswoxApiClient.getThreadLocalDateFormat("EEE")
            (-6..0).map { offset ->
                val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
                DailyFleetMileage(
                    dateIso = isoFmt.format(c.time),
                    dayLabel = dayFmt.format(c.time),
                    totalKm = if (offset == 0) targetTodayKm else 0.0,
                    isToday = offset == 0
                )
            }
        }
    }
    val todayItem = effectiveSevenDays.lastOrNull() ?: DailyFleetMileage("", "Today", todaySelectedKm, true)
    val todayDisplayDist = (if (selectedVehicle == null) todayFleetKm else todaySelectedKm) * factor
    val totalSevenDaysDisplay = effectiveSevenDays.sumOf { it.totalKm } * factor

    val todayDriveMs = remember(activeSummary) {
        activeSummary?.let { GpswoxApiClient.parseDurationLabelToMillis(it.moveDuration) } ?: 0L
    }
    val todayIdleMs = remember(activeSummary) {
        activeSummary?.let { GpswoxApiClient.parseDurationLabelToMillis(it.idleDuration) } ?: 0L
    }
    val engineOnOffCounts = remember(activeSummary) {
        activeSummary?.let { GpswoxApiClient.summarizeEngineOnOffCounts(it) }
    }
    val compactMileageValue = String.format(Locale.US, "%.1f %s", todaySelectedKm * factor, unitSuffix)
    val compactMileageSub = when {
        selectedVehicle == null -> if (isBangla) "$moving টি চলছে" else "$moving moving"
        activeSummary != null -> {
            val moveFmt = GpswoxApiClient.formatDurationHourMin(todayDriveMs)
            if (isBangla) "চলেছে $moveFmt" else "Move $moveFmt"
        }
        else -> if (isBangla) "গতি ${(todayTopSpeedKmh * factor).roundToInt()} $speedUnit" else "Top ${(todayTopSpeedKmh * factor).roundToInt()} $speedUnit"
    }
    val compactEngineOnOffValue = when {
        selectedVehicle == null -> {
            val onNow = moving + idle
            val offNow = (vehicles.size - onNow - expired - inactive).coerceAtLeast(0)
            if (isBangla) "$onNow চালু / $offNow বন্ধ" else "$onNow ON / $offNow OFF"
        }
        engineOnOffCounts != null -> {
            val (onCnt, offCnt) = engineOnOffCounts
            if (isBangla) "$onCnt চালু / $offCnt বন্ধ" else "$onCnt ON / $offCnt OFF"
        }
        isLoadingTodaySummary -> "..."
        selectedVehicle.ignitionOn == true -> if (isBangla) "চালু আছে" else "Engine ON"
        else -> if (isBangla) "বন্ধ আছে" else "Engine OFF"
    }
    val compactEngineOnOffSub = when {
        selectedVehicle == null -> if (isBangla) "লাইভ ফ্লিট" else "Fleet live"
        selectedVehicle.ignitionOn == true -> if (isBangla) "এখন: চালু" else "Now: ON"
        else -> if (isBangla) "এখন: বন্ধ" else "Now: OFF"
    }
    val compactEngineHoursValue = when {
        selectedVehicle == null -> if (isBangla) "${moving + idle} চালু" else "${moving + idle} active"
        else -> todayEngineRanLabel
    }
    val compactEngineHoursSub = when {
        selectedVehicle == null -> if (isBangla) "$moving ড্রাইভ • $idle আইডল" else "$moving run • $idle idle"
        activeSummary != null -> {
            val drv = GpswoxApiClient.formatDurationHourMin(todayDriveMs)
            val idl = GpswoxApiClient.formatDurationHourMin(todayIdleMs)
            if (isBangla) "ড্রাইভ $drv • আইডল $idl" else "Run $drv • Idle $idl"
        }
        else -> if (isBangla) "আজকের মোট" else "Today total"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(HomeLightBg),
        contentAlignment = Alignment.TopCenter
    ) {
        AppPullToRefreshBox(
            isRefreshing = isLoadingFleet || isLoadingTodaySummary,
            onRefresh = {
                onRefreshFleet()
                onRefreshMonthlyRates()
            },
            contentAlignment = Alignment.TopCenter,
            testTag = "home_pull_refresh",
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            // Greeting + Account Header at the very top
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Column(
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                            .testTag("dashboard_brand_header")
                    ) {
                        Text(
                            text = stringResource(R.string.login_brand_title),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            letterSpacing = 0.8.sp,
                            color = HomeCrimson
                        )
                        Text(
                            text = stringResource(R.string.brand_scrutiny_subtitle),
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.4.sp,
                            color = HomeTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("dashboard_brand_scrutiny")
                        )
                    }
                    Text(
                        text = greetingText,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 15.sp,
                        color = HomeTextMuted
                    )
                    Text(
                        text = accountTitle,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 27.sp,
                        color = HomeTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenDeviceGps,
                        modifier = Modifier.testTag("dashboard_device_gps_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.MyLocation,
                            contentDescription = "Device GPS",
                            tint = Color(0xFF1B9E4B)
                        )
                    }
                    IconButton(
                        onClick = onRefreshFleet,
                        enabled = !isLoadingFleet,
                        modifier = Modifier.testTag("dashboard_refresh_button")
                    ) {
                        if (isLoadingFleet) {
                            CircularProgressIndicator(
                                color = HomeCrimson,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh Fleet",
                                tint = HomeTextPrimary
                            )
                        }
                    }
                }
            }

            // Live Admin Headline Notice directly above the slider (only shown when active)
            preferences.activeAdminHeadline?.let { headline ->
                DashboardHeadlineBanner(
                    headlineText = headline,
                    isBangla = isBangla,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_headline_banner")
                )
            }

            // Auto-Sliding GPS Tracker Carousel right below the top header & headline
            GpsTrackerBannerSlider(
                isBangla = isBangla,
                customSliderImages = preferences.customSliderImages,
                onSlideAction = { slideIndex ->
                    when (slideIndex) {
                        0 -> onOpenFleetMap()
                        1 -> onOpenVehicles()
                        else -> onOpenReportsHub(selectedVehicle)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            // 3x2 Slim Colored Fleet Status Grid
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    FleetStatusCountTile(
                        count = moving,
                        label = if (isBangla) "চলছে" else "Moving",
                        containerColor = StatusMovingGreen,
                        onClick = { onOpenVehiclesWithFilter(VehicleFilter.Moving) },
                        testTag = "dashboard_status_moving",
                        modifier = Modifier.weight(1f)
                    )
                    FleetStatusCountTile(
                        count = idle,
                        label = if (isBangla) "আইডল" else "Idle",
                        containerColor = StatusIdleAmber,
                        onClick = { onOpenVehiclesWithFilter(VehicleFilter.Idle) },
                        testTag = "dashboard_status_idle",
                        modifier = Modifier.weight(1f)
                    )
                    FleetStatusCountTile(
                        count = stopped,
                        label = if (isBangla) "বন্ধ" else "Stopped",
                        containerColor = StatusStoppedRed,
                        onClick = { onOpenVehiclesWithFilter(VehicleFilter.Stopped) },
                        testTag = "dashboard_status_stopped",
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    FleetStatusCountTile(
                        count = offline,
                        label = if (isBangla) "অফলাইন" else "Offline",
                        containerColor = StatusOfflineSlate,
                        onClick = { onOpenVehiclesWithFilter(VehicleFilter.Offline) },
                        testTag = "dashboard_status_offline",
                        modifier = Modifier.weight(1f)
                    )
                    FleetStatusCountTile(
                        count = expired,
                        label = if (isBangla) "মেয়াদ শেষ" else "Expired",
                        containerColor = StatusExpiredPurple,
                        onClick = { onOpenVehiclesWithFilter(VehicleFilter.Expired) },
                        testTag = "dashboard_status_expired",
                        modifier = Modifier.weight(1f)
                    )
                    FleetStatusCountTile(
                        count = inactive,
                        label = if (isBangla) "নিষ্ক্রিয়" else "Inactive",
                        containerColor = StatusInactiveSteel,
                        onClick = { onOpenVehiclesWithFilter(VehicleFilter.Inactive) },
                        testTag = "dashboard_status_inactive",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Today Summary Card (matches unified top card with vehicle selector + Distance + Top speed / Fuel cost / Engine ran)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = HomeCardWhite,
                border = BorderStroke(1.dp, Color(0xFFD8E2EF)),
                shadowElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_today_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            if (size.width <= 1f || size.height <= 1f) return@drawBehind
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFFDCE8FA),
                                        Color(0xFFEDF3FC),
                                        Color.White
                                    ),
                                    center = Offset(size.width * 0.92f, size.height * 0.12f),
                                    radius = (size.width * 0.85f).coerceAtLeast(1f)
                                )
                            )
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isBangla) "আজকে" else "Today",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = HomeTextPrimary
                            )
                            if (isLoadingTodaySummary) {
                                CircularProgressIndicator(
                                    color = HomeCrimson,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        Box {
                            Surface(
                                onClick = { vehicleMenuExpanded = true },
                                shape = RoundedCornerShape(12.dp),
                                color = HomeCardWhite,
                                border = BorderStroke(1.dp, Color(0xFFD3DCE8)),
                                modifier = Modifier.testTag("dashboard_vehicle_selector")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = selectedVehicle?.name ?: if (isBangla) "সব গাড়ি" else "All Vehicles",
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = HomeTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 165.dp)
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = "Select vehicle",
                                        tint = Color(0xFF475569),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = vehicleMenuExpanded,
                                onDismissRequest = { vehicleMenuExpanded = false },
                                modifier = Modifier.heightIn(max = 360.dp)
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isBangla) "সব গাড়ি (${vehicles.size})" else "All Vehicles (${vehicles.size})",
                                            fontWeight = if (selectedVehicle == null) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    onClick = {
                                        vehicleMenuExpanded = false
                                        onSelectDashboardVehicle(-1L)
                                    }
                                )
                                vehicles.forEach { vehicle ->
                                    val dotColor = when (vehicle.effectiveCategory) {
                                        VehicleFilter.Expired -> StatusExpiredPurple
                                        VehicleFilter.Inactive -> StatusInactiveSteel
                                        VehicleFilter.Offline -> StatusOfflineSlate
                                        VehicleFilter.Moving -> StatusMovingGreen
                                        VehicleFilter.Idle -> StatusIdleAmber
                                        else -> StatusStoppedRed
                                    }
                                    val isSelected = selectedVehicle?.id == vehicle.id
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(dotColor)
                                                )
                                                Text(
                                                    text = vehicle.name,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        },
                                        onClick = {
                                            vehicleMenuExpanded = false
                                            onSelectDashboardVehicle(vehicle.id)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Primary distance headline inside Today card
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = String.format(Locale.US, "%.1f %s", todaySelectedKm * factor, unitSuffix),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 25.sp,
                            color = HomeTextPrimary,
                            modifier = Modifier.testTag("today_metric_distance")
                        )
                        Text(
                            text = if (isBangla) "আজকের অতিক্রান্ত দূরত্ব" else "Distance driven today",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 12.sp,
                            color = HomeTextMuted
                        )
                    }

                    // 6 compact options grid (3 metrics + 3 quick reports) inside Today card
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            TodayMetricTile(
                                label = if (isBangla) "সর্বোচ্চ গতি" else "Top speed",
                                value = "${(todayTopSpeedKmh * factor).roundToInt()} $speedUnit",
                                testTag = "today_metric_top_speed",
                                modifier = Modifier.weight(1f)
                            )
                            TodayMetricTile(
                                label = if (isBangla) "জ্বালানি খরচ" else "Fuel cost",
                                value = "$currencySymbol$estimatedTodayFuelCost",
                                testTag = "today_metric_fuel_cost",
                                modifier = Modifier.weight(1f)
                            )
                            TodayMetricTile(
                                label = if (isBangla) "ইঞ্জিন চলেছে" else "Engine ran",
                                value = todayEngineRanLabel,
                                testTag = "today_metric_engine_ran",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            TodayReportTile(
                                icon = AppIcons.ShowChart,
                                accentColor = Color(0xFF1A73E8),
                                label = if (isBangla) "মাইলেজ রিপোর্ট" else "Mileage Report",
                                value = compactMileageValue,
                                detail = compactMileageSub,
                                onClick = { onOpenMileageReports(selectedVehicle) },
                                testTag = "dashboard_report_mileage",
                                modifier = Modifier.weight(1f)
                            )
                            TodayReportTile(
                                icon = AppIcons.PowerSettingsNew,
                                accentColor = HomeCrimson,
                                label = if (isBangla) "ইঞ্জিন অন/অফ" else "Engine ON/OFF",
                                value = compactEngineOnOffValue,
                                detail = compactEngineOnOffSub,
                                onClick = { onOpenEngineOnOffReport(selectedVehicle) },
                                testTag = "dashboard_report_engine_on_off",
                                modifier = Modifier.weight(1f)
                            )
                            TodayReportTile(
                                icon = AppIcons.HourglassEmpty,
                                accentColor = Color(0xFF0F766E),
                                label = if (isBangla) "ইঞ্জিন আওয়ার্স" else "Engine Hours",
                                value = compactEngineHoursValue,
                                detail = compactEngineHoursSub,
                                onClick = { onOpenEngineHoursReport(selectedVehicle) },
                                testTag = "dashboard_report_engine_hours",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Last 7 Days Bar Chart Section (placed cleanly toward bottom)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isBangla) "গত ৭ দিন" else "Last 7 days",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        color = HomeTextMuted
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%s: %.1f %s",
                            todayItem.dayLabel,
                            todayDisplayDist,
                            unitSuffix
                        ),
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = HomeTextPrimary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = HomeCardWhite,
                    border = BorderStroke(1.dp, HomeCardBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_seven_day_chart")
                ) {
                    SevenDayBarChart(
                        days = effectiveSevenDays,
                        factor = factor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 18.dp)
                    )
                }

                Text(
                    text = String.format(
                        Locale.US,
                        if (isBangla) "গত ৭ দিনে মোট %.1f %s" else "%.1f %s in the last 7 days",
                        totalSevenDaysDisplay,
                        unitSuffix
                    ),
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 14.5.sp,
                    color = HomeTextMuted
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
        }
    }
}

@Composable
private fun FleetStatusCountTile(
    count: Int,
    label: String,
    containerColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = count.toString(),
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 19.sp,
                color = Color.White,
                maxLines = 1
            )
            Text(
                text = label,
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.5.sp,
                lineHeight = 13.sp,
                color = Color.White.copy(alpha = 0.96f),
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun TodayMetricTile(
    label: String,
    value: String,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = Color(0xFFEAEEF4),
        modifier = modifier.testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                color = HomeTextMuted,
                maxLines = 2,
                overflow = TextOverflow.Clip
            )
            Text(
                text = value,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                lineHeight = 16.sp,
                color = HomeTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TodayReportTile(
    icon: ImageVector,
    accentColor: Color,
    label: String,
    value: String,
    detail: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFEEF3FA),
        border = BorderStroke(1.dp, Color(0xFFD6E0EE)),
        modifier = modifier
            .heightIn(min = 68.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 7.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accentColor,
                    modifier = Modifier.size(14.dp)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = HomeTextMuted.copy(alpha = 0.75f),
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 9.5.sp,
                lineHeight = 11.5.sp,
                color = HomeTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                lineHeight = 15.sp,
                color = HomeTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detail,
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 8.5.sp,
                lineHeight = 10.5.sp,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class GpsBannerSlide(
    val imageRes: Int,
    val badge: String,
    val title: String,
    val subtitle: String,
    val actionLabel: String,
    val accentColor: Color,
    val customImageSource: String = ""
)

@Composable
private fun GpsTrackerBannerSlider(
    isBangla: Boolean,
    customSliderImages: List<String> = emptyList(),
    onSlideAction: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val slides = remember(isBangla, customSliderImages) {
        val baseSlides = listOf(
            GpsBannerSlide(
                imageRes = R.drawable.img_gps_banner_live_tracking,
                badge = if (isBangla) "লাইভ ১ সেকেন্ড আপডেট" else "1s LIVE TRACKING",
                title = if (isBangla) "রিয়েল-টাইম জিপিএস ট্র্যাকিং" else "Real-Time GPS Tracking",
                subtitle = if (isBangla) {
                    "প্রতি সেকেন্ডে গাড়ির অবস্থান, গতি ও রুট দেখুন"
                } else {
                    "Watch vehicle movement, speed & street route every second"
                },
                actionLabel = if (isBangla) "লাইভ ম্যাপ" else "Live Map",
                accentColor = Color(0xFF10B981),
                customImageSource = customSliderImages.getOrNull(0)?.trim().orEmpty()
            ),
            GpsBannerSlide(
                imageRes = R.drawable.img_gps_banner_engine_lock,
                badge = if (isBangla) "অ্যান্টি-থেফট সুরক্ষা" else "ANTI-THEFT SHIELD",
                title = if (isBangla) "স্মার্ট ইঞ্জিন লক সিস্টেম" else "Remote Engine Cut-Off",
                subtitle = if (isBangla) {
                    "দূর থেকে ইঞ্জিন লক করুন ও সাথে সাথে বাংলা ভয়েস অ্যালার্ট পান"
                } else {
                    "Lock engine remotely & get instant voice security alerts"
                },
                actionLabel = if (isBangla) "গাড়ি নিয়ন্ত্রণ" else "Control",
                accentColor = Color(0xFFEF4444),
                customImageSource = customSliderImages.getOrNull(1)?.trim().orEmpty()
            ),
            GpsBannerSlide(
                imageRes = R.drawable.img_gps_banner_fleet_analytics,
                badge = if (isBangla) "স্মার্ট ফ্লিট রিপোর্ট" else "FLEET INTELLIGENCE",
                title = if (isBangla) "মাইলেজ, জ্বালানি ও ইঞ্জিন আওয়ার্স" else "Mileage & Geofence Reports",
                subtitle = if (isBangla) {
                    "১০০% সঠিক দৈনিক দূরত্ব, তেল খরচ ও জিওফেন্স রিপোর্ট"
                } else {
                    "Accurate daily mileage, fuel estimate & zone breach logs"
                },
                actionLabel = if (isBangla) "রিপোর্ট দেখুন" else "Reports",
                accentColor = Color(0xFF38BDF8),
                customImageSource = customSliderImages.getOrNull(2)?.trim().orEmpty()
            )
        )
        val extraFourth = customSliderImages.getOrNull(3)?.trim().orEmpty()
        if (extraFourth.isNotEmpty()) {
            baseSlides + GpsBannerSlide(
                imageRes = R.drawable.img_gps_banner_live_tracking,
                badge = if (isBangla) "ভিআইপি জিপিএস" else "VIP GPS",
                title = if (isBangla) "বিশেষ ব্যানার" else "Featured Banner",
                subtitle = "",
                actionLabel = if (isBangla) "দেখুন" else "View",
                accentColor = HomeCrimson,
                customImageSource = extraFourth
            )
        } else {
            baseSlides
        }
    }

    val pagerState = rememberPagerState(pageCount = { slides.size })
    LaunchedEffect(pagerState, slides.size) {
        while (true) {
            delay(4_200L)
            if (!pagerState.isScrollInProgress && slides.size > 1) {
                val next = (pagerState.currentPage + 1) % slides.size
                pagerState.animateScrollToPage(next)
            }
        }
    }

    Column(
        modifier = modifier.testTag("dashboard_banner_slider"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val slide = slides[page]
            val customBitmap = rememberCustomBannerImageBitmap(slide.customImageSource)
            val hasCustomSource = slide.customImageSource.isNotBlank()
            Surface(
                onClick = { onSlideAction(page) },
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF0B1324),
                border = BorderStroke(1.dp, slide.accentColor.copy(alpha = 0.42f)),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(204.dp)
                    .testTag("dashboard_banner_slide_$page")
            ) {
                if (customBitmap != null) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            bitmap = customBitmap,
                            contentDescription = if (isBangla) "কাস্টম ব্যানার ${page + 1}" else "Custom Banner ${page + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("dashboard_banner_custom_image_$page")
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = slide.imageRes),
                            contentDescription = slide.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (!hasCustomSource) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            0.0f to Color(0xF208101F),
                                            0.58f to Color(0xD80A162B),
                                            0.85f to Color(0x550A162B),
                                            1.0f to Color(0x220A162B)
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(0.68f)
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                        Surface(
                            shape = CircleShape,
                            color = slide.accentColor.copy(alpha = 0.22f),
                            border = BorderStroke(0.8.dp, slide.accentColor.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = slide.badge,
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.5.sp,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = slide.title,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.5.sp,
                                lineHeight = 20.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = slide.subtitle,
                                fontFamily = PlusJakartaSansFontFamily,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                color = Color(0xFFE2E8F0),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = slide.actionLabel,
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = slide.accentColor
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = slide.accentColor,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(slides.size) { index ->
                val isCurrent = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .height(6.dp)
                        .width(if (isCurrent) 20.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCurrent) HomeCrimson else Color(0xFFCBD5E1)
                        )
                )
            }
        }
    }
}

@Composable
private fun SevenDayBarChart(
    days: List<DailyFleetMileage>,
    factor: Double,
    modifier: Modifier = Modifier
) {
    val maxKm = days.maxOfOrNull { it.totalKm * factor }.orZeroIfZero().coerceAtLeast(1.0)
    val maxBarHeight = 104.dp

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            days.forEach { day ->
                val displayVal = day.totalKm * factor
                val fraction = if (displayVal <= 0.0) {
                    0.06f
                } else {
                    (displayVal / maxKm).toFloat().coerceIn(0.14f, 1f)
                }
                val barColor = if (day.isToday) HomeCrimson else HomeCoralBar

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1f", displayVal),
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 11.5.sp,
                        color = if (day.isToday) HomeTextPrimary else HomeTextMuted,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(maxBarHeight),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .width(24.dp)
                                .fillMaxHeight(fraction)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = HomeCardBorder, thickness = 1.dp)
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            days.forEach { day ->
                Text(
                    text = day.dayLabel,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 13.sp,
                    color = if (day.isToday) HomeTextPrimary else HomeTextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DashboardHeadlineBanner(
    headlineText: String,
    isBangla: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFFFF1F2),
        border = BorderStroke(1.dp, Color(0xFFFECDD3)),
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = HomeCrimson
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.NotificationsActive,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isBangla) "নোটিশ" else "NOTICE",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.4.sp,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = headlineText,
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                color = Color(0xFF881337),
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .basicMarquee(
                        iterations = Int.MAX_VALUE,
                        velocity = 44.dp
                    )
                    .testTag("dashboard_headline_text")
            )
        }
    }
}

private fun Double?.orZeroIfZero(): Double = this ?: 0.0
