package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.theme.AppIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.FleetAlert
import com.example.data.FleetGeofence
import com.example.data.FleetVehicle
import com.example.data.GpswoxApiClient
import com.example.data.NotificationHistoryItem
import com.example.data.VehicleMotionStatus
import com.example.ui.PlaybackUiState
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import kotlin.math.abs

private data class ReportPalette(
    val isDark: Boolean,
    val bg: Color,
    val headerBg: Color,
    val cardBg: Color,
    val border: Color,
    val divider: Color,
    val textPrimary: Color,
    val muted: Color,
    val summaryText: Color
)

private val DarkReportPalette = ReportPalette(
    isDark = true,
    bg = Color(0xFF131418),
    headerBg = Color(0xFF1B1619),
    cardBg = Color(0xFF1E222B),
    border = Color(0xFF2B313F),
    divider = Color(0xFF292F3C),
    textPrimary = Color(0xFFFFFFFF),
    muted = Color(0xFF8E97A8),
    summaryText = Color(0xFFD1D5DB)
)

private val LightReportPalette = ReportPalette(
    isDark = false,
    bg = Color(0xFFF4F7FC),
    headerBg = Color(0xFFFFFFFF),
    cardBg = Color(0xFFFFFFFF),
    border = Color(0xFFE2E8F0),
    divider = Color(0xFFEFF3F8),
    textPrimary = Color(0xFF0F172A),
    muted = Color(0xFF5A6577),
    summaryText = Color(0xFF334155)
)

private val LocalReportPalette = compositionLocalOf { DarkReportPalette }

enum class AlertReportTopic(
    val title: String,
    val subtitle: String,
    val banglaTitle: String,
    val banglaSubtitle: String
) {
    Travel("Travel", "Distance traveled and active vehicle routes", "ভ্রমণ (Travel)", "অতিক্রান্ত দূরত্ব ও সক্রিয় গাড়ির রুট"),
    Trip("Trip", "Start-to-stop trip history and playback", "ট্রিপ হিস্ট্রি", "শুরু থেকে থামা পর্যন্ত ট্রিপ ও প্লেব্যাক"),
    TimeBasedTravel("Time Based Travel", "Hourly movement intervals and mileage", "সময়ভিত্তিক ভ্রমণ", "ঘণ্টাভিত্তিক চলাচল ও মাইলেজ"),
    WorkHour("Work Hour", "Engine ignition ON runtime and work shifts", "ইঞ্জিন ওয়ার্ক আওয়ার", "ইঞ্জিন চালু থাকার সময় ও কাজের হিসাব"),
    Stoppage("Stoppage", "Vehicle stop duration and stationary locations", "স্টপেজ (Stoppage)", "গাড়ি থেমে থাকার সময় ও স্থান"),
    Idle("Idle", "Engine ON while stationary idle duration", "আইডল (Idle)", "দাঁড়িয়ে ইঞ্জিন চালু থাকার সময়"),
    Inactive("Inactive", "Offline units or missing telemetry signals", "নিষ্ক্রিয় ও অফলাইন", "অফলাইন বা সিগন্যালবিহীন গাড়ি"),
    FuelRefillDrain("Fuel Refill-Drain", "Fuel tank level changes and refill logs", "জ্বালানি রিফিল ও ড্রেন", "ট্যাংকের জ্বালানি পরিবর্তন ও লগ"),
    Fuel("Fuel", "Fuel sensor readings and consumption telemetry", "জ্বালানি (Fuel)", "জ্বালানি সেন্সর ও খরচ রিপোর্ট"),
    FuelActivityChart("Fuel Activity Chart", "Fuel usage vs active vehicle travel", "জ্বালানি চার্ট", "জ্বালানি ব্যবহার বনাম গাড়ির চলাচল"),
    AC("AC", "Air conditioning sensor status across fleet", "এসি (AC)", "গাড়ির এসি সেন্সরের অবস্থা"),
    Places("Places", "Current addresses and visited coordinate points", "স্থান ও ঠিকানা", "বর্তমান ঠিকানা ও লোকেশন পয়েন্ট"),
    Parked("Parked", "Vehicles parked with ignition off", "পার্ক করা গাড়ি", "ইঞ্জিন বন্ধ অবস্থায় পার্ক করা গাড়ি"),
    DeviceAlert("Device Alert", "Live server notifications, speeding and ignition events", "ডিভাইস অ্যালার্ট", "লাইভ সার্ভার নোটিফিকেশন, গতি ও ইঞ্জিন অ্যালার্ট"),
    SafeGeofence("Safe Geofence", "Vehicles inside authorized safe zones", "নিরাপদ জিওফেন্স", "অনুমোদিত এলাকার ভেতরে থাকা গাড়ি"),
    RestrictedGeofence("Restricted Geofence", "Restricted area monitoring and zone alerts", "নিষিদ্ধ জিওফেন্স", "নিষিদ্ধ এলাকা পর্যবেক্ষণ ও সতর্কতা"),
    WhoWasThere("Who Was There", "Vehicles detected at tracked coordinates", "কে সেখানে ছিল", "নির্দিষ্ট লোকেশনে শনাক্তকৃত গাড়ি"),
    WhoWasWhere("Who Was Where", "Fleet location snapshot across all zones", "কে কোথায় ছিল", "সকল জোনের গাড়ির অবস্থান"),
    DeviceExpenses("Device Expenses", "Billing, subscription expiry and vehicle costs", "ডিভাইস খরচ ও বিল", "বিলিং, মেয়াদ ও গাড়ির খরচ"),
    DrivingBehaviour("Driving Behaviour", "Speeding, harsh braking and safety alerts", "ড্রাইভিং আচরণ", "অতিরিক্ত গতি ও নিরাপদ ড্রাইভিং অ্যালার্ট");

    fun localizedTitle(isBangla: Boolean): String = if (isBangla) banglaTitle else title
    fun localizedSubtitle(isBangla: Boolean): String = if (isBangla) banglaSubtitle else subtitle
}

@Composable
fun AlertsTabScreen(
    alerts: List<FleetAlert>,
    vehicles: List<FleetVehicle>,
    geofences: List<FleetGeofence> = emptyList(),
    notificationHistory: List<NotificationHistoryItem> = emptyList(),
    selectedTopicName: String? = null,
    onSelectTopicName: (String?) -> Unit = {},
    distanceUnit: String = "Metric",
    themeMode: String = "Dark",
    appLanguage: String = "English",
    use24HourFormat: Boolean = false,
    playbackState: PlaybackUiState,
    onRefresh: () -> Unit,
    onFocusVehicleOnMap: (FleetVehicle) -> Unit,
    onRequestPlayback: (FleetVehicle) -> Unit,
    onDismissPlayback: () -> Unit,
    onOpenWebPortal: () -> Unit,
    onPayBill: (FleetVehicle) -> Unit = { onOpenWebPortal() },
    onReplayHistoryItem: (NotificationHistoryItem) -> Unit = {},
    onRetryPendingNotifications: () -> Unit = {},
    onClearNotificationHistory: () -> Unit = {},
    onNavigateBack: () -> Unit,
    isRefreshing: Boolean = false,
    modifier: Modifier = Modifier
) {
    val openHistoryDirectly = selectedTopicName == "NotificationHistory"
    val selectedTopic = selectedTopicName?.let { name ->
        AlertReportTopic.entries.firstOrNull { it.name == name }
    }
    val palette = if (themeMode.equals("Light", ignoreCase = true)) LightReportPalette else DarkReportPalette
    val isBangla = appLanguage.contains("বাংলা")

    BackHandler {
        if (selectedTopic != null || openHistoryDirectly) {
            onSelectTopicName(null)
            onNavigateBack()
        } else {
            onNavigateBack()
        }
    }

    CompositionLocalProvider(LocalReportPalette provides palette) {
        if (selectedTopic == null || selectedTopic == AlertReportTopic.DeviceAlert) {
            DeviceAlertFeedView(
                alerts = alerts,
                vehicles = vehicles,
                notificationHistory = notificationHistory,
                isBangla = isBangla,
                use24HourFormat = use24HourFormat,
                initialShowHistory = openHistoryDirectly,
                showBack = selectedTopic == AlertReportTopic.DeviceAlert || openHistoryDirectly,
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                onFocusVehicleOnMap = onFocusVehicleOnMap,
                onReplayHistoryItem = onReplayHistoryItem,
                onRetryPendingNotifications = onRetryPendingNotifications,
                onClearNotificationHistory = onClearNotificationHistory,
                onBack = {
                    onSelectTopicName(null)
                    onNavigateBack()
                },
                modifier = modifier
            )
        } else {
            ReportTopicDetailView(
                topic = selectedTopic,
                vehicles = vehicles,
                alerts = alerts,
                geofences = geofences,
                distanceUnit = distanceUnit,
                isBangla = isBangla,
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                onFocusVehicleOnMap = onFocusVehicleOnMap,
                onRequestPlayback = onRequestPlayback,
                onOpenWebPortal = onOpenWebPortal,
                onPayBill = onPayBill,
                onBack = {
                    onSelectTopicName(null)
                    onNavigateBack()
                },
                modifier = modifier
            )
        }
    }
}

@Composable
private fun DeviceAlertFeedView(
    alerts: List<FleetAlert>,
    vehicles: List<FleetVehicle> = emptyList(),
    notificationHistory: List<NotificationHistoryItem> = emptyList(),
    isBangla: Boolean = false,
    use24HourFormat: Boolean = false,
    initialShowHistory: Boolean = false,
    showBack: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit,
    onFocusVehicleOnMap: (FleetVehicle) -> Unit = {},
    onReplayHistoryItem: (NotificationHistoryItem) -> Unit = {},
    onRetryPendingNotifications: () -> Unit = {},
    onClearNotificationHistory: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalReportPalette.current
    var showHistoryTab by rememberSaveable { mutableStateOf(initialShowHistory) }
    LaunchedEffect(initialShowHistory) {
        if (initialShowHistory) {
            showHistoryTab = true
        }
    }
    val pendingRetryCount = notificationHistory.count { it.needsRetry }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        Surface(
            color = palette.headerBg,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (showBack) 8.dp else 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (showBack) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (isBangla) "পেছনে যান" else "Back",
                                    tint = palette.textPrimary
                                )
                            }
                        }
                        Column {
                            Text(
                                text = if (isBangla) "অ্যালার্ট ও নোটিফিকেশন" else stringResource(R.string.alerts_title),
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp,
                                color = palette.textPrimary
                            )
                            Text(
                                text = if (showHistoryTab) {
                                    if (isBangla) {
                                        "${notificationHistory.size}টি হিস্ট্রি রেকর্ড • $pendingRetryCount টি পেন্ডিং"
                                    } else {
                                        "${notificationHistory.size} recorded alerts • $pendingRetryCount pending retry"
                                    }
                                } else {
                                    if (isBangla) {
                                        if (alerts.isEmpty()) "লাইভ গাড়ির নোটিফিকেশন"
                                        else "লাইভ গাড়ির নোটিফিকেশন (${alerts.size}টি)"
                                    } else {
                                        if (alerts.isEmpty()) stringResource(R.string.alerts_subtitle)
                                        else "${alerts.size} live notifications"
                                    }
                                },
                                fontFamily = PlusJakartaSansFontFamily,
                                fontSize = 12.sp,
                                color = palette.muted
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("alerts_feed_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = if (isBangla) "রিফ্রেশ" else stringResource(R.string.vehicles_refresh),
                            tint = palette.textPrimary
                        )
                    }
                }

                // Segmented Sub-Tab: Live Alerts vs Delivery & Voice History
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { showHistoryTab = false },
                        shape = RoundedCornerShape(10.dp),
                        color = if (!showHistoryTab) Color(0xFFD91E2A) else palette.cardBg,
                        border = BorderStroke(
                            1.dp,
                            if (!showHistoryTab) Color(0xFFD91E2A) else palette.border
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("alerts_tab_live")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                            Text(
                                text = if (isBangla) "লাইভ অ্যালার্ট (${alerts.size})" else "Live Alerts (${alerts.size})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (!showHistoryTab) Color.White else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        onClick = { showHistoryTab = true },
                        shape = RoundedCornerShape(10.dp),
                        color = if (showHistoryTab) Color(0xFFD91E2A) else palette.cardBg,
                        border = BorderStroke(
                            1.dp,
                            if (showHistoryTab) Color(0xFFD91E2A) else palette.border
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("alerts_tab_history")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = if (isBangla) {
                                    "ভয়েস হিস্ট্রি (${notificationHistory.size})"
                                } else {
                                    "Alert History (${notificationHistory.size})"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (showHistoryTab) Color.White else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (pendingRetryCount > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (showHistoryTab) Color.White else Color(0xFFF59E0B)
                                ) {
                                    Text(
                                        text = "$pendingRetryCount",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (showHistoryTab) Color(0xFFD91E2A) else Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        AppPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            contentAlignment = Alignment.TopCenter,
            testTag = "alerts_pull_refresh",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (showHistoryTab) {
                NotificationHistoryPane(
                    history = notificationHistory,
                    vehicles = vehicles,
                    isBangla = isBangla,
                    use24HourFormat = use24HourFormat,
                    pendingRetryCount = pendingRetryCount,
                    onReplay = onReplayHistoryItem,
                    onRetryPending = onRetryPendingNotifications,
                    onClearHistory = onClearNotificationHistory,
                    onFocusVehicleOnMap = onFocusVehicleOnMap
                )
            } else if (alerts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.widthIn(max = 420.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = AppIcons.NotificationsActive,
                                contentDescription = null,
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (isBangla) "এখনো কোনো নোটিফিকেশন আসেনি" else stringResource(R.string.alerts_empty_title),
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = palette.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isBangla) {
                                    "গাড়ির ইঞ্জিন চালু, বন্ধ, ওভারস্পিড বা জিওফেন্স অ্যালার্ট এলে এখানে দেখা যাবে এবং ভয়েসে শোনা যাবে।"
                                } else {
                                    stringResource(R.string.alerts_empty_subtitle)
                                },
                                fontSize = 13.sp,
                                color = palette.muted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                val vehiclesByKey = remember(vehicles) {
                    buildMap<String, FleetVehicle>(vehicles.size * 2) {
                        vehicles.forEach { v ->
                            if (v.name.isNotBlank()) putIfAbsent(v.name.lowercase(Locale.US), v)
                            if (v.plateNumber.isNotBlank()) putIfAbsent(v.plateNumber.lowercase(Locale.US), v)
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(alerts, key = { "${it.id}_${it.time}" }) { alert ->
                        val matchedVehicle = vehiclesByKey[alert.deviceName.lowercase(Locale.US)]
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, if (palette.isDark) Color(0xFF4F2429) else Color(0xFFFCA5A5)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (matchedVehicle != null) {
                                        Modifier.clickable { onFocusVehicleOnMap(matchedVehicle) }
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (palette.isDark) Color(0xFF3C1C20) else Color(0xFFFEE2E2)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.NotificationsActive,
                                        contentDescription = null,
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = alert.deviceName,
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = palette.textPrimary,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = alert.time,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = palette.muted
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = alert.message,
                                        fontSize = 13.5.sp,
                                        color = if (palette.isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                                        fontWeight = FontWeight.Medium
                                    )
                                    val safeAlertAddress = GpswoxApiClient.sanitizeAddressForDisplay(alert.address)
                                    if (!safeAlertAddress.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Filled.LocationOn,
                                                contentDescription = null,
                                                tint = Color(0xFF4E9AF1),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = safeAlertAddress,
                                                fontSize = 12.sp,
                                                color = palette.muted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationHistoryPane(
    history: List<NotificationHistoryItem>,
    vehicles: List<FleetVehicle>,
    isBangla: Boolean,
    use24HourFormat: Boolean,
    pendingRetryCount: Int,
    onReplay: (NotificationHistoryItem) -> Unit,
    onRetryPending: () -> Unit,
    onClearHistory: () -> Unit,
    onFocusVehicleOnMap: (FleetVehicle) -> Unit
) {
    val palette = LocalReportPalette.current
    val timeFmt = SimpleDateFormat(
        if (use24HourFormat) "dd MMM, HH:mm:ss" else "dd MMM, hh:mm:ss a",
        Locale.ENGLISH
    )

    if (history.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = AppIcons.History,
                        contentDescription = null,
                        tint = Color(0xFF2563EB),
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (isBangla) "নোটিফিকেশন হিস্ট্রি খালি" else "No Notification History Yet",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isBangla) {
                            "ইঞ্জিন অন/অফ, গাড়ির গতিবিধি, ওভারস্পিড, জিওফেন্স বা জিপিএস অ্যালার্ট পাঠানো হলে এখানে সংরক্ষিত থাকবে।"
                        } else {
                            "Delivered push notifications, spoken female voice alerts, and retry attempts will appear here automatically."
                        },
                        fontSize = 13.sp,
                        color = palette.muted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        return
    }

    val vehiclesById = remember(vehicles) { vehicles.associateBy { it.id } }
    val vehiclesByKey = remember(vehicles) {
        buildMap<String, FleetVehicle>(vehicles.size * 2) {
            vehicles.forEach { v ->
                if (v.name.isNotBlank()) putIfAbsent(v.name.lowercase(Locale.US), v)
                if (v.plateNumber.isNotBlank()) putIfAbsent(v.plateNumber.lowercase(Locale.US), v)
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "history_actions_bar") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (pendingRetryCount > 0) {
                        Button(
                            onClick = onRetryPending,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("history_retry_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isBangla) "পুনঃচেষ্টা ($pendingRetryCount)" else "Retry Failed ($pendingRetryCount)",
                                fontSize = 12.5.sp,
                                color = Color.White
                            )
                        }
                    } else {
                        Text(
                            text = if (isBangla) "সব ডেলিভারি সফল বা সিঙ্কড" else "All recorded alerts synced",
                            fontSize = 12.5.sp,
                            color = palette.muted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = onClearHistory,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("history_clear_button")
                    ) {
                        Text(
                            text = if (isBangla) "হিস্ট্রি মুছুন" else "Clear",
                            color = Color(0xFFEF4444),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        items(history, key = { it.id }) { item ->
            val matchedVehicle = vehiclesById[item.vehicleId]
                ?: vehiclesByKey[item.vehicleName.lowercase(Locale.US)]
                ?: if (item.plateNumber.isNotBlank()) vehiclesByKey[item.plateNumber.lowercase(Locale.US)] else null
            val eventLabel = if (isBangla) item.eventType.banglaTitle else item.eventType.englishTitle
            val timeLabel = item.formattedDateTime.ifBlank { timeFmt.format(Date(item.timestampMillis)) }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.cardBg,
                border = BorderStroke(
                    1.dp,
                    if (item.needsRetry) Color(0xFFF59E0B) else palette.border
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (palette.isDark) Color(0xFF281D26) else Color(0xFFFEE2E2)
                        ) {
                            Text(
                                text = eventLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (palette.isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = timeLabel,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = palette.muted
                        )
                    }

                    Text(
                        text = item.title,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = palette.textPrimary
                    )
                    Text(
                        text = item.message,
                        fontSize = 13.sp,
                        color = palette.summaryText
                    )

                    if (item.spokenText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.bg,
                            border = BorderStroke(1.dp, palette.divider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = item.spokenText,
                                fontSize = 12.sp,
                                color = palette.muted,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DeliveryChip(
                            label = when {
                                item.pushDelivered -> if (isBangla) "পুশ সফল" else "Push Sent"
                                item.needsRetry -> if (isBangla) "পুশ বাকি" else "Push Pending"
                                else -> if (isBangla) "পুশ লগ" else "Push Off"
                            },
                            isSuccess = item.pushDelivered,
                            isPending = item.needsRetry && !item.pushDelivered
                        )
                        DeliveryChip(
                            label = when {
                                item.voiceDelivered -> if (isBangla) "ভয়েস শোনানো হয়েছে" else "Voice Spoken"
                                item.needsRetry -> if (isBangla) "ভয়েস বাকি" else "Voice Pending"
                                else -> if (isBangla) "ভয়েস অফ" else "Voice Off"
                            },
                            isSuccess = item.voiceDelivered,
                            isPending = item.needsRetry && !item.voiceDelivered
                        )
                        if (item.retryCount > 0) {
                            Text(
                                text = if (isBangla) "রিট্রাই: ${item.retryCount}" else "Retries: ${item.retryCount}",
                                fontSize = 11.sp,
                                color = palette.muted
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onReplay(item) },
                            border = BorderStroke(1.dp, Color(0xFF2563EB)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("history_replay_${item.id}")
                        ) {
                            Icon(
                                imageVector = AppIcons.VolumeUp,
                                contentDescription = null,
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isBangla) "ভয়েস শুনুন" else "Speak Voice",
                                color = Color(0xFF2563EB),
                                fontSize = 12.5.sp
                            )
                        }

                        if (matchedVehicle != null) {
                            OutlinedButton(
                                onClick = { onFocusVehicleOnMap(matchedVehicle) },
                                border = BorderStroke(1.dp, Color(0xFF16A34A)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.MyLocation,
                                    contentDescription = null,
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isBangla) "লাইভ ম্যাপ" else "Live Map",
                                    color = Color(0xFF16A34A),
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeliveryChip(
    label: String,
    isSuccess: Boolean,
    isPending: Boolean
) {
    val palette = LocalReportPalette.current
    val bg = when {
        isSuccess -> if (palette.isDark) Color(0xFF132D21) else Color(0xFFDCFCE7)
        isPending -> if (palette.isDark) Color(0xFF332712) else Color(0xFFFEF3C7)
        else -> if (palette.isDark) Color(0xFF262A34) else Color(0xFFF1F5F9)
    }
    val fg = when {
        isSuccess -> Color(0xFF16A34A)
        isPending -> Color(0xFFD97706)
        else -> palette.muted
    }
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun ReportTopicDetailView(
    topic: AlertReportTopic,
    vehicles: List<FleetVehicle>,
    alerts: List<FleetAlert>,
    geofences: List<FleetGeofence>,
    distanceUnit: String,
    isBangla: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit,
    onFocusVehicleOnMap: (FleetVehicle) -> Unit,
    onRequestPlayback: (FleetVehicle) -> Unit,
    onOpenWebPortal: () -> Unit,
    onPayBill: (FleetVehicle) -> Unit = { onOpenWebPortal() },
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalReportPalette.current
    val isImperial = distanceUnit.equals("Imperial", ignoreCase = true)
    val distUnit = if (isImperial) "mi" else "km"
    val speedUnit = if (isImperial) "mph" else "km/h"
    val factor = if (isImperial) 0.621371 else 1.0
    val matchingVehicles = when (topic) {
        AlertReportTopic.Travel,
        AlertReportTopic.Trip,
        AlertReportTopic.TimeBasedTravel -> vehicles.sortedByDescending {
            it.todayMileageKm ?: it.speedKmh.toDouble()
        }
        AlertReportTopic.WorkHour -> vehicles.filter {
            it.ignitionOn == true || it.status != VehicleMotionStatus.Stopped
        }
        AlertReportTopic.Stoppage,
        AlertReportTopic.Parked -> vehicles.filter { it.status == VehicleMotionStatus.Stopped }
        AlertReportTopic.Idle -> vehicles.filter { it.status == VehicleMotionStatus.Idle }
        AlertReportTopic.Inactive -> vehicles.filter {
            it.isInactive || it.isOffline
        }
        AlertReportTopic.FuelRefillDrain,
        AlertReportTopic.Fuel,
        AlertReportTopic.FuelActivityChart -> vehicles.filter { v ->
            v.sensors.any {
                it.type.contains("fuel", ignoreCase = true) ||
                    it.name.contains("fuel", ignoreCase = true)
            }
        }
        AlertReportTopic.AC -> vehicles.filter { v ->
            v.sensors.any {
                it.type.contains("ac", ignoreCase = true) ||
                    it.name.contains("ac", ignoreCase = true) ||
                    it.name.contains("air", ignoreCase = true)
            }
        }
        else -> vehicles
    }

    val matchingAlerts = when (topic) {
        AlertReportTopic.SafeGeofence,
        AlertReportTopic.RestrictedGeofence,
        AlertReportTopic.WhoWasThere -> alerts.filter {
            it.type.contains("zone", ignoreCase = true) ||
                it.type.contains("geo", ignoreCase = true) ||
                it.message.contains("zone", ignoreCase = true) ||
                it.message.contains("geofence", ignoreCase = true)
        }
        AlertReportTopic.DrivingBehaviour -> alerts.filter {
            it.type.contains("speed", ignoreCase = true) ||
                it.message.contains("speed", ignoreCase = true) ||
                it.message.contains("harsh", ignoreCase = true)
        }
        else -> emptyList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        Surface(
            color = palette.headerBg,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = palette.textPrimary
                        )
                    }
                    Column {
                        Text(
                            text = topic.localizedTitle(isBangla),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = palette.textPrimary
                        )
                        Text(
                            text = topic.localizedSubtitle(isBangla),
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 12.sp,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = if (isBangla) "রিফ্রেশ" else stringResource(R.string.vehicles_refresh),
                        tint = palette.textPrimary
                    )
                }
            }
        }

        AppPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            contentAlignment = Alignment.TopCenter,
            testTag = "alert_topic_pull_refresh",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isBangla) "ভিআইপি জিপিএস লাইভ সার্ভার ডেটা" else "VIP GPS Live Server Data",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                color = palette.textPrimary
                            )
                            Text(
                                text = if (isBangla) {
                                    "${matchingVehicles.size}টি গাড়ি • ${matchingAlerts.size}টি ইভেন্ট"
                                } else {
                                    "${matchingVehicles.size} matching vehicles • ${matchingAlerts.size} matching events"
                                },
                                fontSize = 12.sp,
                                color = palette.muted
                            )
                        }
                        Button(
                            onClick = onOpenWebPortal,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE52D27)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(AppIcons.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isBangla) "পূর্ণ রিপোর্ট" else "Full Report", fontSize = 12.5.sp)
                        }
                    }
                }
            }

            if ((topic == AlertReportTopic.SafeGeofence || topic == AlertReportTopic.RestrictedGeofence) &&
                geofences.isNotEmpty()
            ) {
                items(geofences, key = { "zone_${it.id}" }) { zone ->
                    val nearestVehicle = if (zone.centerLat != null && zone.centerLng != null) {
                        vehicles.filter { it.latitude != 0.0 || it.longitude != 0.0 }
                            .minByOrNull { abs(it.latitude - zone.centerLat) + abs(it.longitude - zone.centerLng) }
                    } else null

                    Surface(
                        onClick = {
                            if (nearestVehicle != null) {
                                onFocusVehicleOnMap(nearestVehicle)
                            } else {
                                onOpenWebPortal()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, if (zone.active) Color(0xFF1F5137) else palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = zone.name,
                                    color = palette.textPrimary,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = if (zone.centerLat != null && zone.centerLng != null) {
                                        String.format(Locale.US, "%.4f, %.4f", zone.centerLat, zone.centerLng)
                                    } else {
                                        "Server Geofence Zone #${zone.id}"
                                    },
                                    color = palette.muted,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.5.sp
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (zone.active) {
                                        if (palette.isDark) Color(0xFF173524) else Color(0xFFE7F7ED)
                                    } else {
                                        if (palette.isDark) Color(0xFF2B2F3A) else Color(0xFFF1F5F9)
                                    }
                                ) {
                                    Text(
                                        text = if (zone.active) {
                                            if (isBangla) "সক্রিয়" else "ACTIVE"
                                        } else {
                                            if (isBangla) "বন্ধ" else "PAUSED"
                                        },
                                        color = if (zone.active) Color(0xFF16A34A) else palette.muted,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = if (isBangla) "ম্যাপে দেখুন" else "View on map",
                                    tint = palette.muted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (matchingAlerts.isNotEmpty()) {
                items(matchingAlerts, key = { "alert_${it.id}_${it.time}" }) { alert ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, if (palette.isDark) Color(0xFF4F2429) else Color(0xFFFCA5A5)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(alert.deviceName, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                                Text(alert.time, color = palette.muted, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = alert.message,
                                color = if (palette.isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            if (matchingVehicles.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (isBangla) {
                                    "${topic.localizedTitle(true)} এর কোনো লাইভ রেকর্ড পাওয়া যায়নি"
                                } else {
                                    "No matching live records for ${topic.title}"
                                },
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = palette.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isBangla) {
                                    "বিস্তারিত ${topic.localizedTitle(true)} রিপোর্ট দেখতে উপরের পূর্ণ রিপোর্ট বাটনে ট্যাপ করুন।"
                                } else {
                                    "Tap Full Report above to view historical ${topic.title} tables directly on your VIP GPS portal."
                                },
                                fontSize = 12.5.sp,
                                color = palette.muted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(matchingVehicles, key = { "veh_${it.id}" }) { vehicle ->
                    val safeVehicleAddress = GpswoxApiClient.sanitizeAddressForDisplay(vehicle.address)
                        ?: if (vehicle.latitude != 0.0 || vehicle.longitude != 0.0) {
                            if (isBangla) "রোড ও এলাকার নাম খোঁজা হচ্ছে…" else "Finding road & area name…"
                        } else {
                            if (isBangla) "লোকেশন পাওয়া যায়নি" else "Location unavailable"
                        }
                    val metricSummary = when (topic) {
                        AlertReportTopic.Travel,
                        AlertReportTopic.Trip,
                        AlertReportTopic.TimeBasedTravel -> {
                            val todayVal = (vehicle.todayMileageKm ?: 0.0) * factor
                            val spdVal = (vehicle.speedKmh * factor).toInt()
                            val today = if (isBangla) {
                                String.format(Locale.US, "আজ %.1f %s", todayVal, distUnit)
                            } else {
                                String.format(Locale.US, "%.1f %s today", todayVal, distUnit)
                            }
                            "$today • $spdVal $speedUnit"
                        }
                        AlertReportTopic.WorkHour -> {
                            val ignState = if (isBangla) {
                                if (vehicle.ignitionOn == true) "ইঞ্জিন চালু" else "ইঞ্জিন বন্ধ"
                            } else {
                                if (vehicle.ignitionOn == true) "Ignition ON" else "Ignition OFF"
                            }
                            val spdVal = (vehicle.speedKmh * factor).toInt()
                            "$ignState • $spdVal $speedUnit • $safeVehicleAddress"
                        }
                        AlertReportTopic.Stoppage,
                        AlertReportTopic.Parked -> if (isBangla) {
                            "থেমে আছে ${vehicle.stopDuration} • $safeVehicleAddress"
                        } else {
                            "Stopped ${vehicle.stopDuration} • $safeVehicleAddress"
                        }
                        AlertReportTopic.Idle -> if (isBangla) {
                            "আইডল ${vehicle.stopDuration} • ইঞ্জিন: ${if (vehicle.ignitionOn == true) "চালু" else "দেখুন"}"
                        } else {
                            "Idling ${vehicle.stopDuration} • Ignition: ${if (vehicle.ignitionOn == true) "On" else "Check"}"
                        }
                        AlertReportTopic.Inactive -> if (isBangla) {
                            "সর্বশেষ আপডেট ${vehicle.lastTime} • $safeVehicleAddress"
                        } else {
                            "Last seen ${vehicle.lastTime} • $safeVehicleAddress"
                        }
                        AlertReportTopic.DeviceExpenses -> {
                            val totalVal = ((vehicle.totalKm ?: 0.0) * factor).toInt()
                            if (isBangla) {
                                "মেয়াদ: ${vehicle.expirationDate ?: "সক্রিয়"} • মোট $totalVal $distUnit"
                            } else {
                                "Expires: ${vehicle.expirationDate ?: "Active"} • Total $totalVal $distUnit"
                            }
                        }
                        AlertReportTopic.Fuel,
                        AlertReportTopic.FuelRefillDrain,
                        AlertReportTopic.FuelActivityChart -> {
                            vehicle.sensors.firstOrNull {
                                it.type.contains("fuel", ignoreCase = true) || it.name.contains("fuel", ignoreCase = true)
                            }?.let { "${it.name}: ${it.formattedValue}" }
                                ?: if (isBangla) "জ্বালানি সেন্সর সক্রিয়" else "Fuel sensor active"
                        }
                        AlertReportTopic.AC -> {
                            vehicle.sensors.firstOrNull {
                                it.type.contains("ac", ignoreCase = true) ||
                                    it.name.contains("ac", ignoreCase = true) ||
                                    it.name.contains("air", ignoreCase = true)
                            }?.let { "${it.name}: ${it.formattedValue}" }
                                ?: if (isBangla) "এসি সেন্সর সক্রিয়" else "AC sensor active"
                        }
                        AlertReportTopic.Places,
                        AlertReportTopic.WhoWasThere,
                        AlertReportTopic.WhoWasWhere -> safeVehicleAddress
                        AlertReportTopic.DrivingBehaviour -> {
                            val spdVal = (vehicle.speedKmh * factor).toInt()
                            val vAlerts = alerts.count { it.deviceName.equals(vehicle.name, ignoreCase = true) }
                            val motionText = if (isBangla) {
                                when (vehicle.status) {
                                    VehicleMotionStatus.Moving -> "চলছে $spdVal $speedUnit"
                                    VehicleMotionStatus.Idle -> "আইডল"
                                    VehicleMotionStatus.Stopped -> "থেমে আছে"
                                }
                            } else {
                                if (vehicle.status == VehicleMotionStatus.Moving) "Running $spdVal $speedUnit" else vehicle.status.name
                            }
                            if (isBangla) "$motionText • ${vAlerts}টি অ্যালার্ট" else "$motionText • $vAlerts alerts recorded"
                        }
                        else -> "${vehicle.status.name} • $safeVehicleAddress"
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = vehicle.name,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = palette.textPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = vehicle.lastTime,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = palette.muted
                                )
                            }

                            Text(
                                text = metricSummary,
                                fontSize = 13.sp,
                                color = palette.summaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onFocusVehicleOnMap(vehicle) },
                                    border = BorderStroke(1.dp, Color(0xFF3B82F6)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(AppIcons.MyLocation, contentDescription = null, tint = Color(0xFF3B82F6), modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isBangla) "লাইভ ম্যাপ" else "Live Map", color = Color(0xFF3B82F6), fontSize = 12.sp)
                                }

                                if (topic == AlertReportTopic.Travel ||
                                    topic == AlertReportTopic.Trip ||
                                    topic == AlertReportTopic.TimeBasedTravel
                                ) {
                                    OutlinedButton(
                                        onClick = { onRequestPlayback(vehicle) },
                                        border = BorderStroke(1.dp, Color(0xFF10B981)),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(AppIcons.Route, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isBangla) "প্লেব্যাক" else "Playback", color = Color(0xFF10B981), fontSize = 12.sp)
                                    }
                                }

                                if (topic == AlertReportTopic.DeviceExpenses) {
                                    OutlinedButton(
                                        onClick = { onPayBill(vehicle) },
                                        border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(AppIcons.AccountBalanceWallet, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isBangla) "বিল দিন" else "Renew / Pay", color = Color(0xFFEF4444), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
