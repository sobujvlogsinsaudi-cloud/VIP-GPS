package com.example.ui.screens

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CloudSyncHealth
import com.example.data.CloudSyncStatus
import com.example.data.CrashLogEntry
import com.example.data.FleetVehicle
import com.example.data.PerformanceSnapshot
import com.example.data.PortalBookmark
import com.example.data.PortalPreferences
import com.example.data.VehicleAlertRule
import com.example.data.VehicleIconType
import com.example.data.isMainOwnerAccount
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.theme.AppIcons
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlin.math.roundToInt

private enum class VehiclePickPurpose {
    SpeedLimit,
    EngineLock,
    Support,
    FuelPrice,
    VehicleIcon
}

@Composable
fun BookmarksSettingsScreen(
    preferences: PortalPreferences,
    vehicles: List<FleetVehicle>,
    isAuthenticated: Boolean,
    googleEmail: String?,
    cloudSyncStatus: CloudSyncStatus = CloudSyncStatus(),
    onSyncCloudNow: () -> Unit = {},
    onOpenDeviceGps: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenAlertRules: () -> Unit = onOpenAlerts,
    onOpenMileageReports: () -> Unit = onOpenAlerts,
    onOpenEngineReports: () -> Unit = onOpenAlerts,
    onOpenGeofences: () -> Unit = onOpenAlerts,
    onOpenFleetMap: () -> Unit,
    onLiveTrackVehicle: (FleetVehicle) -> Unit = { onOpenFleetMap() },
    onOpenVehicleSpeedLimit: (FleetVehicle) -> Unit = onLiveTrackVehicle,
    onSyncSpeedLimits: () -> Unit = {},
    onOpenVehicleEngineLock: (FleetVehicle) -> Unit = { onOpenFleetMap() },
    onOpenWebPortal: () -> Unit,
    onOpenPayBill: () -> Unit = onOpenWebPortal,
    onPayVehicle: (FleetVehicle) -> Unit = { onOpenPayBill() },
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
    onOpenSupportForVehicle: (FleetVehicle) -> Unit = { onOpenWebPortal() },
    onUpdateVehicleDetails: (FleetVehicle, String, VehicleIconType, String?) -> Unit = { _, _, _, _ -> },
    onSendCommand: (FleetVehicle, String, (Boolean, String) -> Unit) -> Unit = { _, _, cb -> cb(false, "Portal required") },
    onUpdateVehicleAlertRule: (FleetVehicle, VehicleAlertRule) -> Unit = { _, _ -> },
    onRefreshFleet: () -> Unit,
    onSignOut: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onGoogleSignOut: () -> Unit,
    onOpenBookmark: (PortalBookmark) -> Unit,
    onAddBookmark: (String, String, (Boolean) -> Unit) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onSetDesktopMode: (Boolean) -> Unit,
    onSetPersistentCookies: (Boolean) -> Unit,
    onSetFullscreenPortal: (Boolean) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetThemeMode: (String) -> Unit,
    onSetAppLanguage: (String) -> Unit,
    onSetDistanceUnit: (String) -> Unit,
    onSetBillingCurrency: (String) -> Unit,
    onSetPushAlertsEnabled: (Boolean) -> Unit,
    onSetIdleAlertsEnabled: (Boolean) -> Unit,
    onSetOverspeedWarningEnabled: (Boolean) -> Unit,
    onSetVoiceAlertsEnabled: (Boolean) -> Unit,
    onSetVoiceVolume: (Float) -> Unit = {},
    onSetVoiceLanguage: (String) -> Unit = {},
    onTestVoiceAlert: () -> Unit = {},
    onOpenNotificationHistory: () -> Unit = onOpenAlerts,
    onSetAlarmSoundEnabled: (Boolean) -> Unit = onSetOverspeedWarningEnabled,
    onSetVibrateOnTapEnabled: (Boolean) -> Unit = {},
    onSetUse24HourFormat: (Boolean) -> Unit = {},
    onSetDefaultFuelPrice: (Double?) -> Unit = {},
    onSetDefaultKmPerLitre: (Double?) -> Unit = {},
    onOpenSetFuelPrice: () -> Unit = {},
    onSetVehicleFuelSettings: (FleetVehicle, Double?, Double?) -> Unit = { _, _, _ -> },
    onSetAppLockEnabled: (Boolean) -> Unit,
    onClearCacheAndCookies: (String) -> Unit,
    performanceSnapshot: PerformanceSnapshot = PerformanceSnapshot(),
    crashLogs: List<CrashLogEntry> = emptyList(),
    onRefreshDiagnostics: () -> Unit = {},
    onClearCrashLogs: () -> Unit = {},
    onBuildDiagnosticsReport: () -> String = { "" },
    onChangeAccountPassword: (currentPassword: String, newPassword: String, onResult: (Boolean, String) -> Unit) -> Unit = { _, _, cb ->
        cb(false, "Portal required")
    },
    onVerifyAdminPin: (String) -> Boolean = { false },
    onSetAdminPin: (newPin: String, currentPin: String?, onResult: (Boolean, String) -> Unit) -> Unit = { _, _, cb ->
        cb(false, "Unavailable")
    },
    onUpdateSupportContactNumber: (String, (Boolean, String) -> Unit) -> Unit = { _, cb -> cb(false, "Unavailable") },
    onResetSupportContactNumber: ((Boolean, String) -> Unit) -> Unit = { cb -> cb(false, "Unavailable") },
    onUpdateAdminHeadline: (String, Boolean, (Boolean, String) -> Unit) -> Unit = { _, _, cb -> cb(false, "Unavailable") },
    onClearAdminHeadline: ((Boolean, String) -> Unit) -> Unit = { cb -> cb(false, "Unavailable") },
    onUpdateOwnerSliderImages: (List<String>, (Boolean, String) -> Unit) -> Unit = { _, cb -> cb(false, "Unavailable") },
    onResetOwnerSliderImages: ((Boolean, String) -> Unit) -> Unit = { cb -> cb(false, "Unavailable") },
    onShowMessage: (String) -> Unit,
    onNavigateBack: () -> Unit,
    isRefreshing: Boolean = false,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    val isDark = !preferences.themeMode.equals("Light", ignoreCase = true)
    val palette = if (isDark) DarkSettingsPalette else LightSettingsPalette
    val isBangla = preferences.appLanguage.contains("বাংলা")
    val currencySymbol = currencySymbolForCode(preferences.billingCurrency)

    fun checkIgnoringBatteryOptimizations(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(true)
    }

    fun checkPostNotificationGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    var isBatteryUnrestricted by remember { mutableStateOf(checkIgnoringBatteryOptimizations()) }
    var hasPostNotifPermission by remember { mutableStateOf(checkPostNotificationGranted()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryUnrestricted = checkIgnoringBatteryOptimizations()
                hasPostNotifPermission = checkPostNotificationGranted()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPostNotifPermission = granted
        if (!granted) {
            onShowMessage(
                if (isBangla) "নোটিফিকেশন দেখাতে অনুমতি প্রয়োজন"
                else "Please allow notification permission in Android Settings"
            )
        }
    }

    fun ensureNotificationPermissionPrompted() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !checkPostNotificationGranted()) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun tapHaptic() {
        if (preferences.vibrateOnTapEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    var showPayBillVehiclesSheet by remember { mutableStateOf(false) }
    var showSpeedLimitVehiclesSheet by remember { mutableStateOf(false) }
    var vehiclePickPurpose by remember { mutableStateOf<VehiclePickPurpose?>(null) }
    var activeAlertRuleVehicle by remember { mutableStateOf<FleetVehicle?>(null) }
    var activeFuelVehicle by remember { mutableStateOf<FleetVehicle?>(null) }
    var activeEditIconVehicle by remember { mutableStateOf<FleetVehicle?>(null) }
    var showDefaultFuelPriceDialog by remember { mutableStateOf(false) }
    var showDefaultKmPerLitreDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showVoiceLanguageDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showAdminPanelDialog by remember { mutableStateOf(false) }
    var showOwnerSliderHeadlineSheet by remember { mutableStateOf(false) }
    var showPerformanceDiagnosticsSheet by remember { mutableStateOf(false) }
    val isMainOwner = remember(isAuthenticated, preferences.savedEmail) {
        isAuthenticated && isMainOwnerAccount(preferences.savedEmail)
    }

    val gatewayHost = remember(preferences.gatewayUrl) {
        runCatching {
            val host = Uri.parse(preferences.gatewayUrl).host
            val port = Uri.parse(preferences.gatewayUrl).port
            if (!host.isNullOrBlank()) {
                if (port > 0) "$host:$port" else "$host:443"
            } else {
                "moveongps.com:443"
            }
        }.getOrDefault("moveongps.com:443")
    }

    val customizedFuelCount = remember(preferences.vehicleOverrides) {
        preferences.vehicleOverrides.values.count { it.fuelPricePerLitre != null || it.kmPerLitre != null }
    }
    val speedLimitCount = remember(preferences.vehicleAlertRules) {
        preferences.vehicleAlertRules.values.count { it.speedLimitKmh > 0 }
    }
    val expiredVehicles = remember(vehicles) {
        vehicles.filter { it.isExpired }
    }

    fun launchVehicleAction(purpose: VehiclePickPurpose) {
        tapHaptic()
        when {
            vehicles.isEmpty() -> {
                if (purpose == VehiclePickPurpose.Support) {
                    onOpenWebPortal()
                } else {
                    onShowMessage(if (isBangla) "কোনো গাড়ি পাওয়া যায়নি" else "No vehicles loaded yet")
                }
            }
            vehicles.size == 1 -> {
                val single = vehicles.first()
                when (purpose) {
                    VehiclePickPurpose.SpeedLimit -> onOpenVehicleSpeedLimit(single)
                    VehiclePickPurpose.EngineLock -> onOpenVehicleEngineLock(single)
                    VehiclePickPurpose.Support -> onOpenSupportForVehicle(single)
                    VehiclePickPurpose.FuelPrice -> onOpenSetFuelPrice()
                    VehiclePickPurpose.VehicleIcon -> activeEditIconVehicle = single
                }
            }
            else -> vehiclePickPurpose = purpose
        }
    }

    CompositionLocalProvider(LocalSettingsPalette provides palette) {
        AppPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                onRefreshFleet()
                onRefreshMonthlyRates()
                onRefreshDiagnostics()
            },
            contentAlignment = Alignment.TopCenter,
            testTag = "more_pull_refresh",
            modifier = modifier
                .fillMaxSize()
                .background(palette.bg)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                // Brand Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(palette.headerBg, palette.bg)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = SettingsCrimson,
                            shadowElevation = 2.dp,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_stat_vip_gps),
                                    contentDescription = "VIP GPS",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = SettingsCrimson, fontWeight = FontWeight.ExtraBold)) {
                                        append("VIP ")
                                    }
                                    withStyle(SpanStyle(color = palette.textPrimary, fontWeight = FontWeight.ExtraBold)) {
                                        append("GPS")
                                    }
                                },
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 21.sp,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = stringResource(R.string.brand_scrutiny_subtitle),
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                letterSpacing = 0.4.sp,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("more_brand_scrutiny")
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            tapHaptic()
                            onOpenDeviceGps()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = palette.pillBg,
                        border = BorderStroke(1.dp, palette.pillBorder),
                        modifier = Modifier.testTag("more_device_gps_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.MyLocation,
                                contentDescription = "Device GPS",
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isBangla) "ডিভাইস GPS" else "Device GPS",
                                color = palette.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    val accountDisplayName = remember(preferences.savedEmail, googleEmail, isAuthenticated, gatewayHost) {
                        preferences.savedEmail.trim().takeIf { it.isNotBlank() }
                            ?: googleEmail?.trim()?.takeIf { it.isNotBlank() }
                            ?: if (isAuthenticated) gatewayHost else if (isBangla) "অতিথি অ্যাকাউন্ট" else "Not signed in"
                    }
                    val accountInitial = remember(accountDisplayName) {
                        accountDisplayName.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "U"
                    }
                    val vehicleCountLabel = remember(vehicles.size, isBangla) {
                        if (isBangla) "${vehicles.size}টি গাড়ি"
                        else "${vehicles.size} ${if (vehicles.size == 1) "vehicle" else "vehicles"}"
                    }
                    val accountStatusLabel = if (isAuthenticated) {
                        if (isBangla) "সক্রিয় অ্যাকাউন্ট" else "Active"
                    } else {
                        if (isBangla) "প্রিভিউ" else "Preview"
                    }

                    SettingsCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("settings_user_account_card"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (isDark) Color(0xFF3A1E24) else Color(0xFFF6D9DC)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = accountInitial,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = if (isDark) Color(0xFFFCA5A5) else Color(0xFF9F1D24)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = accountDisplayName,
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .testTag("settings_user_id_text")
                                    )
                                    if (isMainOwner) {
                                        Surface(
                                            shape = CircleShape,
                                            color = SettingsCrimson.copy(alpha = 0.14f),
                                            border = BorderStroke(1.dp, SettingsCrimson.copy(alpha = 0.35f)),
                                            modifier = Modifier.testTag("settings_owner_badge")
                                        ) {
                                            Text(
                                                text = if (isBangla) "মালিক" else "OWNER",
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                color = SettingsCrimson,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "$vehicleCountLabel • $accountStatusLabel",
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 13.5.sp,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (isMainOwner) {
                            val activeCustomSlides = remember(preferences.customSliderImages) {
                                preferences.customSliderImages.count { it.isNotBlank() }
                            }
                            HorizontalDivider(color = palette.divider)
                            SettingsNavRow(
                                icon = AppIcons.Edit,
                                iconTint = SettingsCrimson,
                                iconBg = if (isDark) Color(0xFF3A1E24) else Color(0xFFFFE4E6),
                                title = if (isBangla) "স্লাইডার ও হেডলাইন সেট করুন" else "Slider & Headline Settings",
                                subtitle = if (isBangla) {
                                    val sliderSummary = if (activeCustomSlides > 0) "$activeCustomSlides টি কাস্টম ছবি" else "ডিফল্ট স্লাইডার"
                                    val headlineSummary = if (preferences.activeAdminHeadline != null) "হেডলাইন চালু" else "হেডলাইন বন্ধ"
                                    "$sliderSummary • $headlineSummary"
                                } else {
                                    val sliderSummary = if (activeCustomSlides > 0) "$activeCustomSlides custom slides" else "Default slider"
                                    val headlineSummary = if (preferences.activeAdminHeadline != null) "Headline LIVE" else "Headline OFF"
                                    "$sliderSummary • $headlineSummary"
                                },
                                onClick = {
                                    tapHaptic()
                                    showOwnerSliderHeadlineSheet = true
                                },
                                testTag = "owner_profile_slider_headline_option"
                            )
                        }
                    }

                    // 2x2 Quick Action Grid
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            QuickActionGridCard(
                                icon = AppIcons.Description,
                                iconTint = Color(0xFFD97706),
                                circleBg = if (isDark) Color(0xFF362B14) else Color(0xFFFEF3C7),
                                label = if (isBangla) "রিপোর্টস" else "Reports",
                                onClick = {
                                    tapHaptic()
                                    onOpenMileageReports()
                                },
                                testTag = "settings_quick_reports",
                                modifier = Modifier.weight(1f)
                            )
                            QuickActionGridCard(
                                icon = AppIcons.TrackChanges,
                                iconTint = Color(0xFF2563EB),
                                circleBg = if (isDark) Color(0xFF1A2B45) else Color(0xFFDBEAFE),
                                label = if (isBangla) "জিওফেন্স" else "Geofences",
                                onClick = {
                                    tapHaptic()
                                    onOpenGeofences()
                                },
                                testTag = "settings_quick_geofences",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            QuickActionGridCard(
                                icon = AppIcons.SupportAgent,
                                iconTint = Color(0xFFDB2777),
                                circleBg = if (isDark) Color(0xFF3A1E2C) else Color(0xFFFCE7F3),
                                label = if (isBangla) "লাইভ সাপোর্ট" else "Live support",
                                onClick = {
                                    tapHaptic()
                                    launchDirectWhatsAppSupport(
                                        context = context,
                                        accountIdentifier = preferences.savedEmail,
                                        vehicles = vehicles,
                                        supportPhone = preferences.supportContactNumber,
                                        onShowMessage = onShowMessage
                                    )
                                },
                                testTag = "settings_quick_support",
                                modifier = Modifier.weight(1f)
                            )
                            QuickActionGridCard(
                                icon = AppIcons.CreditCard,
                                iconTint = Color(0xFF16A34A),
                                circleBg = if (isDark) Color(0xFF173324) else Color(0xFFDCFCE7),
                                label = if (isBangla) "বিল পরিশোধ" else "Bill pay",
                                badgeCount = expiredVehicles.size,
                                onClick = {
                                    tapHaptic()
                                    onRefreshMonthlyRates()
                                    showPayBillVehiclesSheet = true
                                },
                                testTag = "settings_quick_bill_pay",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // VEHICLE CONTROLS
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsGroupHeader(
                            title = if (isBangla) "গাড়ির নিয়ন্ত্রণ" else "VEHICLE CONTROLS"
                        )
                        SettingsCard {
                            SettingsNavRow(
                                icon = AppIcons.Speed,
                                iconTint = Color(0xFFEA580C),
                                iconBg = if (isDark) Color(0xFF3A2418) else Color(0xFFFDECE2),
                                title = if (isBangla) "গতির সীমা (Speed limit)" else "Speed limit",
                                subtitle = if (speedLimitCount > 0) {
                                    if (isBangla) "${speedLimitCount}টি গাড়িতে সেট করা" else "$speedLimitCount vehicles configured"
                                } else null,
                                onClick = {
                                    tapHaptic()
                                    if (vehicles.isEmpty()) {
                                        onShowMessage(if (isBangla) "কোনো গাড়ি পাওয়া যায়নি" else "No vehicles loaded yet")
                                    } else {
                                        onSyncSpeedLimits()
                                        showSpeedLimitVehiclesSheet = true
                                    }
                                },
                                testTag = "settings_speed_limit"
                            )
                            HorizontalDivider(color = palette.divider)
                            SettingsNavRow(
                                icon = AppIcons.NotificationsOutlined,
                                iconTint = Color(0xFFD97706),
                                iconBg = if (isDark) Color(0xFF362B14) else Color(0xFFFEF3C7),
                                title = if (isBangla) "অ্যালার্ট রুলস (Alert rules)" else "Alert rules",
                                subtitle = null,
                                onClick = {
                                    tapHaptic()
                                    onOpenAlertRules()
                                },
                                testTag = "settings_notification_alerts"
                            )
                            HorizontalDivider(color = palette.divider)
                            SettingsNavRow(
                                icon = AppIcons.Lock,
                                iconTint = Color(0xFF0D9488),
                                iconBg = if (isDark) Color(0xFF153330) else Color(0xFFCCFBF1),
                                title = if (isBangla) "ইঞ্জিন লক (Engine lock)" else "Engine lock",
                                subtitle = null,
                                onClick = { launchVehicleAction(VehiclePickPurpose.EngineLock) },
                                testTag = "settings_engine_lock"
                            )
                            HorizontalDivider(color = palette.divider)
                            SettingsNavRow(
                                icon = AppIcons.DirectionsCar,
                                iconTint = Color(0xFF2563EB),
                                iconBg = if (isDark) Color(0xFF1A2B45) else Color(0xFFDBEAFE),
                                title = if (isBangla) "গাড়ির আইকন ও নাম" else "Change vehicle icon",
                                subtitle = if (isBangla) "১৫টি রিয়েলিস্টিক গাড়ির লিস্ট" else "15 realistic vehicles",
                                onClick = { launchVehicleAction(VehiclePickPurpose.VehicleIcon) },
                                testTag = "settings_change_vehicle_icon"
                            )
                        }
                    }

                    // FUEL
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsGroupHeader(title = if (isBangla) "জ্বালানি ও মাইলেজ" else "FUEL")
                        SettingsCard {
                            SettingsNavRow(
                                icon = AppIcons.LocalGasStation,
                                iconTint = Color(0xFFE11D48),
                                iconBg = if (isDark) Color(0xFF3A1E24) else Color(0xFFFFE4E6),
                                title = if (isBangla) "গাড়ির জ্বালানি মূল্য" else "Set fuel price",
                                subtitle = when {
                                    customizedFuelCount > 0 -> {
                                        if (isBangla) "${customizedFuelCount}টি গাড়িতে কাস্টম সেট করা"
                                        else "$customizedFuelCount vehicle(s) configured"
                                    }
                                    preferences.defaultFuelPrice != null && preferences.defaultKmPerLitre != null -> {
                                        val cost = preferences.defaultFuelPrice / preferences.defaultKmPerLitre
                                        val defLabel = if (isBangla) "ডিফল্ট" else "Default"
                                        "$defLabel: $currencySymbol ${formatFuelValue(preferences.defaultFuelPrice)}/L • $currencySymbol ${"%.2f".format(cost)}/km"
                                    }
                                    else -> {
                                        if (isBangla) "একটি গাড়ির জ্বালানি দাম ও মাইলেজ সেট করুন"
                                        else "Price and mileage for a vehicle"
                                    }
                                },
                                onClick = {
                                    tapHaptic()
                                    onOpenSetFuelPrice()
                                },
                                testTag = "settings_set_fuel_price"
                            )
                            HorizontalDivider(color = palette.divider)
                            SettingsNavRow(
                                icon = AppIcons.LocalGasStation,
                                iconTint = Color(0xFFEA580C),
                                iconBg = if (isDark) Color(0xFF3A2418) else Color(0xFFFFEDD5),
                                title = if (isBangla) "ডিফল্ট জ্বালানি মূল্য" else "Default fuel price",
                                subtitle = preferences.defaultFuelPrice?.let {
                                    "$currencySymbol ${formatFuelValue(it)} / L"
                                } ?: if (isBangla) "সেট করা নেই" else "Not set",
                                onClick = {
                                    tapHaptic()
                                    showDefaultFuelPriceDialog = true
                                },
                                testTag = "settings_default_fuel_price"
                            )
                            HorizontalDivider(color = palette.divider)
                            SettingsNavRow(
                                icon = AppIcons.Speed,
                                iconTint = Color(0xFFD97706),
                                iconBg = if (isDark) Color(0xFF362B14) else Color(0xFFFEF3C7),
                                title = if (isBangla) "প্রতি লিটারে কিলোমিটার" else "Kilometres per litre",
                                subtitle = preferences.defaultKmPerLitre?.let {
                                    "${formatFuelValue(it)} km/L"
                                } ?: if (isBangla) "সেট করা নেই" else "Not set",
                                onClick = {
                                    tapHaptic()
                                    showDefaultKmPerLitreDialog = true
                                },
                                testTag = "settings_km_per_litre"
                            )
                        }
                    }

                    // NOTIFICATIONS AND SOUND
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsGroupHeader(
                            title = if (isBangla) "নোটিফিকেশন ও সাউন্ড" else "NOTIFICATIONS AND SOUND"
                        )
                        SettingsCard {
                            SettingsSwitchRow(
                                icon = AppIcons.NotificationsOutlined,
                                iconTint = Color(0xFFD97706),
                                iconBg = if (isDark) Color(0xFF362B14) else Color(0xFFFEF3C7),
                                title = if (isBangla) "পুশ নোটিফিকেশন" else "Push notifications",
                                checked = preferences.pushAlertsEnabled,
                                onCheckedChange = { enabled ->
                                    tapHaptic()
                                    if (enabled) ensureNotificationPermissionPrompted()
                                    onSetPushAlertsEnabled(enabled)
                                },
                                testTag = "settings_push_alerts_switch"
                            )
                            HorizontalDivider(color = palette.divider)
                            SettingsSwitchRow(
                                icon = AppIcons.VolumeUp,
                                iconTint = Color(0xFF2563EB),
                                iconBg = if (isDark) Color(0xFF1A2B45) else Color(0xFFDBEAFE),
                                title = if (isBangla) "ফিমেল ভয়েস অ্যালার্ট (মেয়েদের)" else "Voice alerts (Female voice)",
                                checked = preferences.voiceAlertsEnabled,
                                onCheckedChange = { enabled ->
                                    tapHaptic()
                                    if (enabled) ensureNotificationPermissionPrompted()
                                    onSetVoiceAlertsEnabled(enabled)
                                },
                                testTag = "settings_voice_alerts_switch"
                            )
                            if (preferences.voiceAlertsEnabled) {
                                HorizontalDivider(color = palette.divider)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconSquareBadge(
                                            icon = AppIcons.VolumeUp,
                                            tint = Color(0xFF0284C7),
                                            bg = if (isDark) Color(0xFF172B42) else Color(0xFFE0F2FE)
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Text(
                                            text = if (isBangla) "ভয়েস ভলিউম" else "Voice volume",
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 15.5.sp,
                                            color = palette.textPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = palette.pillBg,
                                            border = BorderStroke(1.dp, palette.pillBorder)
                                        ) {
                                            Text(
                                                text = "${(preferences.voiceVolume * 100).roundToInt()}%",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = SettingsCrimson,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Slider(
                                        value = preferences.voiceVolume.coerceIn(0f, 1f),
                                        onValueChange = onSetVoiceVolume,
                                        valueRange = 0f..1f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = SettingsCrimson,
                                            activeTrackColor = SettingsCrimson,
                                            inactiveTrackColor = palette.switchUncheckedTrack
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_voice_volume_slider")
                                    )
                                }
                                HorizontalDivider(color = palette.divider)
                                val voiceLangDisplay = when {
                                    preferences.voiceLanguage.equals("English", ignoreCase = true) -> "English"
                                    preferences.voiceLanguage.contains("বাংলা") -> "বাংলা"
                                    else -> if (isBangla) "অটো (অ্যাপের ভাষা)" else "Auto (App)"
                                }
                                SettingsNavRow(
                                    icon = AppIcons.Language,
                                    iconTint = Color(0xFF9333EA),
                                    iconBg = if (isDark) Color(0xFF2D1E3E) else Color(0xFFF3E8FF),
                                    title = if (isBangla) "ভয়েস ভাষা (ফিমেল)" else "Voice language (Female)",
                                    trailingText = voiceLangDisplay,
                                    onClick = {
                                        tapHaptic()
                                        showVoiceLanguageDialog = true
                                    },
                                    testTag = "settings_voice_language"
                                )
                                HorizontalDivider(color = palette.divider)
                                SettingsNavRow(
                                    icon = AppIcons.VolumeUp,
                                    iconTint = Color(0xFF2563EB),
                                    iconBg = if (isDark) Color(0xFF1A2B45) else Color(0xFFDBEAFE),
                                    title = if (isBangla) "মেয়েদের মিষ্টি ভয়েস টেস্ট করুন" else "Test female voice",
                                    subtitle = if (isBangla) {
                                        "ট্যাপ করলে মেয়েদের মিষ্টি কণ্ঠে পূর্ণ গাড়ির রিপোর্ট শোনাবে"
                                    } else {
                                        "Tap to hear a sample sweet female voice alert"
                                    },
                                    onClick = {
                                        tapHaptic()
                                        onTestVoiceAlert()
                                    },
                                    testTag = "settings_test_female_voice"
                                )
                            }
                            HorizontalDivider(color = palette.divider)
                            SettingsNavRow(
                                icon = AppIcons.History,
                                iconTint = Color(0xFFD97706),
                                iconBg = if (isDark) Color(0xFF362B14) else Color(0xFFFEF3C7),
                                title = if (isBangla) "নোটিফিকেশন ও ভয়েস হিস্ট্রি" else "Notification & voice history",
                                subtitle = if (isBangla) {
                                    "সব অ্যালার্ট লগ দেখুন ও ব্যর্থ হলে পুনঃচেষ্টা করুন"
                                } else {
                                    "View alert history & retry pending deliveries"
                                },
                                onClick = {
                                    tapHaptic()
                                    onOpenNotificationHistory()
                                },
                                testTag = "settings_notification_history"
                            )
                            HorizontalDivider(color = palette.divider)
                            SettingsSwitchRow(
                                icon = AppIcons.WarningAmber,
                                iconTint = Color(0xFFDC2626),
                                iconBg = if (isDark) Color(0xFF3A1E24) else Color(0xFFFFE4E6),
                                title = if (isBangla) "ওভারস্পিড ও পার্কিং অ্যালার্ম সাউন্ড" else "Alarm sound for overspeed and parking",
                                checked = preferences.alarmSoundEnabled,
                                onCheckedChange = {
                                    tapHaptic()
                                    onSetAlarmSoundEnabled(it)
                                },
                                testTag = "settings_alarm_sound_switch"
                            )
                            HorizontalDivider(color = palette.divider)
                            SettingsSwitchRow(
                                icon = AppIcons.Vibration,
                                iconTint = Color(0xFF16A34A),
                                iconBg = if (isDark) Color(0xFF173324) else Color(0xFFDCFCE7),
                                title = if (isBangla) "ট্যাপ করলে ভাইব্রেট" else "Vibrate on tap",
                                checked = preferences.vibrateOnTapEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    onSetVibrateOnTapEnabled(enable)
                                },
                                testTag = "settings_vibrate_tap_switch"
                            )
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && (!isBatteryUnrestricted || !hasPostNotifPermission)) {
                                HorizontalDivider(color = palette.divider)
                                SettingsNavRow(
                                    icon = AppIcons.TrackChanges,
                                    iconTint = Color(0xFF0D9488),
                                    iconBg = if (isDark) Color(0xFF132E2C) else Color(0xFFCCFBF1),
                                    title = if (isBangla) "অ্যাপের বাইরে অ্যালার্ট অনুমতি" else "Background alerts permission",
                                    subtitle = when {
                                        !hasPostNotifPermission ->
                                            if (isBangla) "নোটিফিকেশন পারমিশন চালু করতে ট্যাপ করুন"
                                            else "Tap to allow notification permission"
                                        else ->
                                            if (isBangla) "ব্যাটারি অপটিমাইজেশন বন্ধ করতে ট্যাপ করুন (অ্যাপের বাইরে ভয়েস ও পুশ সচল রাখতে)"
                                            else "Tap to disable battery optimization for reliable background alerts"
                                    },
                                    onClick = {
                                        tapHaptic()
                                        if (!hasPostNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                )
                                            }.onFailure {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                            data = Uri.fromParts("package", context.packageName, null)
                                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    testTag = "settings_background_alerts_permission"
                                )
                            }
                        }
                        Text(
                            text = if (isBangla) {
                                "পুশ ও মেয়েদের মিষ্টি ভয়েস নোটিফিকেশন অ্যাপের ভেতরে ও বাইরে সবসময় কাজ করবে।"
                            } else {
                                "Push and sweet female voice alerts stay active both inside and outside the app."
                            },
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }

                    // APP SETTINGS
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsGroupHeader(
                            title = if (isBangla) "অ্যাপ সেটিংস" else "APP SETTINGS"
                        )
                        SettingsCard {
                            SettingsNavRow(
                                icon = AppIcons.Language,
                                iconTint = Color(0xFF2563EB),
                                iconBg = if (isDark) Color(0xFF1A2B45) else Color(0xFFDBEAFE),
                                title = if (isBangla) "ভাষা (Language)" else "Language",
                                trailingText = preferences.appLanguage,
                                onClick = {
                                    tapHaptic()
                                    showLanguageDialog = true
                                },
                                testTag = "settings_language"
                            )
                            HorizontalDivider(color = palette.divider)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconSquareBadge(
                                    icon = AppIcons.Schedule,
                                    tint = Color(0xFF0D9488),
                                    bg = if (isDark) Color(0xFF153330) else Color(0xFFCCFBF1)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isBangla) "সময়ের ফরম্যাট" else "Time format",
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 15.5.sp,
                                        color = palette.textPrimary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isBangla) {
                                            if (preferences.use24HourFormat) "অ্যাপের সময় এমন দেখাবে: ১৪:৫১"
                                            else "অ্যাপের সময় এমন দেখাবে: ২:৫১ PM"
                                        } else {
                                            if (preferences.use24HourFormat) "Times in the app look like 14:51."
                                            else "Times in the app look like 2:51 PM."
                                        },
                                        fontSize = 12.5.sp,
                                        color = palette.textSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                SegmentedPillToggle(
                                    leftLabel = "12",
                                    rightLabel = "24",
                                    isRightSelected = preferences.use24HourFormat,
                                    onSelectLeft = {
                                        tapHaptic()
                                        onSetUse24HourFormat(false)
                                    },
                                    onSelectRight = {
                                        tapHaptic()
                                        onSetUse24HourFormat(true)
                                    },
                                    leftTestTag = "settings_time_format_12",
                                    rightTestTag = "settings_time_format_24"
                                )
                            }
                            HorizontalDivider(color = palette.divider)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconSquareBadge(
                                    icon = AppIcons.Visibility,
                                    tint = Color(0xFF9333EA),
                                    bg = if (isDark) Color(0xFF2D1E3E) else Color(0xFFF3E8FF)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = if (isBangla) "থিম ও লুক" else "Appearance",
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 15.5.sp,
                                    color = palette.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                SegmentedPillToggle(
                                    leftLabel = if (isBangla) "ডার্ক" else "Dark",
                                    rightLabel = if (isBangla) "লাইট" else "Light",
                                    isRightSelected = !isDark,
                                    onSelectLeft = {
                                        tapHaptic()
                                        onSetThemeMode("Dark")
                                    },
                                    onSelectRight = {
                                        tapHaptic()
                                        onSetThemeMode("Light")
                                    },
                                    leftTestTag = "settings_appearance_dark",
                                    rightTestTag = "settings_appearance_light"
                                )
                            }
                        }
                    }

                    // ACCOUNT AND SECURITY
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsGroupHeader(
                            title = if (isBangla) "অ্যাকাউন্ট ও নিরাপত্তা" else "ACCOUNT AND SECURITY"
                        )
                        SettingsCard {
                            SettingsNavRow(
                                icon = AppIcons.Key,
                                iconTint = Color(0xFF9333EA),
                                iconBg = if (isDark) Color(0xFF2D1E3E) else Color(0xFFF3E8FF),
                                title = if (isBangla) "পাসওয়ার্ড পরিবর্তন করুন" else "Change password",
                                subtitle = preferences.savedEmail.takeIf { it.isNotBlank() },
                                onClick = {
                                    tapHaptic()
                                    showChangePasswordDialog = true
                                },
                                testTag = "settings_change_password"
                            )
                            HorizontalDivider(color = palette.divider)
                            SettingsSwitchRow(
                                icon = AppIcons.Fingerprint,
                                iconTint = SettingsCrimson,
                                iconBg = if (isDark) Color(0xFF3A1E24) else Color(0xFFFFE4E6),
                                title = if (isBangla) "বায়োমেট্রিক অ্যাপ লক" else "Biometric App Lock",
                                checked = preferences.appLockEnabled,
                                onCheckedChange = { enable ->
                                    tapHaptic()
                                    if (enable) {
                                        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                                        onSetAppLockEnabled(true)
                                        onShowMessage(
                                            if (isBangla) "ভিআইপি জিপিএস অ্যাপ লক চালু হয়েছে"
                                            else if (km?.isDeviceSecure == true) "VIP GPS App Lock enabled"
                                            else "App Lock enabled"
                                        )
                                    } else {
                                        onSetAppLockEnabled(false)
                                    }
                                },
                                testTag = "settings_app_lock_switch"
                            )
                            HorizontalDivider(color = palette.divider)
                            GoogleCloudSyncRow(
                                googleEmail = googleEmail,
                                cloudSyncStatus = cloudSyncStatus,
                                isBangla = isBangla,
                                isDark = isDark,
                                onGoogleSignIn = {
                                    tapHaptic()
                                    onGoogleSignIn()
                                },
                                onGoogleSignOut = {
                                    tapHaptic()
                                    onGoogleSignOut()
                                },
                                onSyncCloudNow = {
                                    tapHaptic()
                                    onSyncCloudNow()
                                }
                            )
                        }
                    }

                    // SYSTEM AND PORTAL
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsGroupHeader(
                            title = if (isBangla) "সিস্টেম ও পোর্টাল" else "SYSTEM AND PORTAL"
                        )
                        SettingsCard {
                            val diagSubtitle = remember(performanceSnapshot, crashLogs.size, isBangla) {
                                val ramPart = "${performanceSnapshot.heapUsedMb} MB RAM"
                                val apiPart = "${performanceSnapshot.avgApiLatencyMs} ms API"
                                val logPart = if (crashLogs.isNotEmpty()) {
                                    if (isBangla) " • ${crashLogs.size} লগ" else " • ${crashLogs.size} logs"
                                } else {
                                    if (isBangla) " • স্থিতিশীল" else " • Healthy"
                                }
                                "$ramPart • $apiPart$logPart"
                            }
                            SettingsNavRow(
                                icon = AppIcons.Speed,
                                iconTint = Color(0xFF0D9488),
                                iconBg = if (isDark) Color(0xFF132E2C) else Color(0xFFCCFBF1),
                                title = if (isBangla) "পারফরম্যান্স ও ক্র্যাশ ডায়াগনস্টিকস" else "Performance & Crash Diagnostics",
                                subtitle = diagSubtitle,
                                onClick = {
                                    tapHaptic()
                                    onRefreshDiagnostics()
                                    showPerformanceDiagnosticsSheet = true
                                },
                                testTag = "settings_performance_diagnostics"
                            )
                            HorizontalDivider(color = palette.divider)
                            SettingsNavRow(
                                icon = AppIcons.Shield,
                                iconTint = SettingsCrimson,
                                iconBg = if (isDark) Color(0xFF3A1E24) else Color(0xFFFFE4E6),
                                title = if (isBangla) "অ্যাডমিন প্যানেল (হেডলাইন ও সাপোর্ট)" else "Admin Panel (Headline & Support)",
                                subtitle = if (isBangla) {
                                    if (preferences.activeAdminHeadline != null) {
                                        "হেডলাইন চালু • সাপোর্ট: ${preferences.supportContactNumber}"
                                    } else {
                                        "হেডলাইন নোটিশ ও সাপোর্ট: ${preferences.supportContactNumber}"
                                    }
                                } else {
                                    if (preferences.activeAdminHeadline != null) {
                                        "Headline LIVE • Support: ${preferences.supportContactNumber}"
                                    } else {
                                        "Headline notice & Support: ${preferences.supportContactNumber}"
                                    }
                                },
                                onClick = {
                                    tapHaptic()
                                    showAdminPanelDialog = true
                                },
                                testTag = "settings_admin_panel"
                            )
                            HorizontalDivider(color = palette.divider)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        tapHaptic()
                                        onRefreshFleet()
                                        onShowMessage(
                                            if (isBangla) "ভিআইপি জিপিএস সার্ভারের সাথে সিঙ্ক হচ্ছে..."
                                            else "Syncing with VIP GPS server..."
                                        )
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .testTag("settings_server_connection"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconSquareBadge(
                                    icon = AppIcons.Dns,
                                    tint = Color(0xFF16A34A),
                                    bg = if (isDark) Color(0xFF173324) else Color(0xFFDCFCE7)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isBangla) "ভিআইপি জিপিএস সার্ভার" else "VIP GPS Server",
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 15.5.sp,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = if (isBangla) {
                                            "$gatewayHost • লাইভ সিঙ্ক সক্রিয়"
                                        } else {
                                            "$gatewayHost • Live 1s Sync"
                                        },
                                        fontSize = 12.5.sp,
                                        color = palette.textSecondary
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (isAuthenticated) Color(0xFF16A34A) else SettingsAmberGold)
                                )
                            }
                        }
                    }

                    // Bottom Outlined Red Log Out Button
                    OutlinedButton(
                        onClick = {
                            tapHaptic()
                            onSignOut()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.2.dp, SettingsCrimson),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isDark) Color(0xFF191316) else Color(0xFFFEF2F2),
                            contentColor = SettingsCrimson
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.Logout,
                            contentDescription = null,
                            tint = SettingsCrimson,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isAuthenticated) {
                                if (isBangla) "অ্যাকাউন্ট থেকে লগ আউট" else "Log Out of Account"
                            } else {
                                if (isBangla) "সাইন ইন করুন" else stringResource(R.string.login_sign_in)
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = SettingsCrimson
                        )
                    }

                    // Centered Version Footer
                    Text(
                        text = if (isBangla) "ভার্সন ১.০" else "Version 1.0",
                        fontSize = 14.sp,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 18.dp)
                    )
                }
            }
        }

        if (showPerformanceDiagnosticsSheet) {
            PerformanceDiagnosticsSheet(
                snapshot = performanceSnapshot,
                crashLogs = crashLogs,
                isBangla = isBangla,
                onRefresh = onRefreshDiagnostics,
                onClearLogs = onClearCrashLogs,
                onBuildReportText = onBuildDiagnosticsReport,
                onShowMessage = onShowMessage,
                onDismiss = { showPerformanceDiagnosticsSheet = false }
            )
        }

        if (showPayBillVehiclesSheet) {
            RenewalBillingDialog(
                vehicles = vehicles,
                deviceMonthlyRates = deviceMonthlyRates,
                defaultMonthlyRate = defaultMonthlyRate,
                currencyCode = preferences.billingCurrency,
                isBangla = isBangla,
                isDarkTheme = isDark,
                isRefreshingFleet = isRefreshing,
                onRefreshFleet = {
                    onRefreshFleet()
                    onRefreshMonthlyRates()
                },
                onRefreshMonthlyRates = onRefreshMonthlyRates,
                onPayVehicle = { vehicle, periodMonths ->
                    showPayBillVehiclesSheet = false
                    onPayVehicleWithPlan(vehicle, periodMonths)
                },
                onPayVehicles = { selected, periodMonths ->
                    showPayBillVehiclesSheet = false
                    onPayVehiclesWithPlan(selected, periodMonths)
                },
                onOpenServerPayment = {
                    showPayBillVehiclesSheet = false
                    onOpenPayBill()
                },
                onDismiss = { showPayBillVehiclesSheet = false }
            )
        }

        if (showSpeedLimitVehiclesSheet) {
            val speedLimitsByVehicle = remember(preferences.vehicleAlertRules) {
                preferences.vehicleAlertRules.mapValues { it.value.speedLimitKmh }
            }
            SpeedLimitVehiclesSheet(
                vehicles = vehicles,
                speedLimitsByVehicle = speedLimitsByVehicle,
                isBangla = isBangla,
                onSelect = { selected ->
                    showSpeedLimitVehiclesSheet = false
                    onOpenVehicleSpeedLimit(selected)
                },
                onDismiss = { showSpeedLimitVehiclesSheet = false }
            )
        }

        vehiclePickPurpose?.let { purpose ->
            val (sheetTitle, sheetSubtitle) = when (purpose) {
                VehiclePickPurpose.SpeedLimit ->
                    if (isBangla) "গতির সীমা" to "ওভারস্পিড অ্যালার্ট সেট করতে গাড়ি বেছে নিন"
                    else "Speed limit" to "Select a vehicle to configure overspeed alerts"
                VehiclePickPurpose.EngineLock ->
                    if (isBangla) "ইঞ্জিন লক" to "ইঞ্জিন লক বা আনলক করতে গাড়ি বেছে নিন"
                    else "Engine lock" to "Select a vehicle to lock or unlock its engine"
                VehiclePickPurpose.Support ->
                    if (isBangla) "লাইভ সাপোর্ট" to "ডায়াগনস্টিকস ও সাপোর্ট দেখতে গাড়ি বেছে নিন"
                    else "Live support" to "Select a vehicle to view diagnostics & support"
                VehiclePickPurpose.FuelPrice ->
                    if (isBangla) "জ্বালানি মূল্য সেট করুন" to "জ্বালানি মূল্য ও মাইলেজ সেট করতে গাড়ি বেছে নিন"
                    else "Set fuel price" to "Select a vehicle to customize fuel price & mileage"
                VehiclePickPurpose.VehicleIcon ->
                    if (isBangla) "গাড়ির আইকন পরিবর্তন" to "আইকন ও নাম পরিবর্তন করতে গাড়ি বেছে নিন"
                    else "Change vehicle icon" to "Select a vehicle to customize its icon and name"
            }
            SettingsVehiclePickerSheet(
                title = sheetTitle,
                subtitle = sheetSubtitle,
                vehicles = vehicles,
                isBangla = isBangla,
                trailingForVehicle = { v ->
                    when (purpose) {
                        VehiclePickPurpose.SpeedLimit -> {
                            val limit = preferences.vehicleAlertRules[v.id]?.speedLimitKmh ?: 0
                            if (limit > 0) "$limit km/h" else if (isBangla) "বন্ধ" else "Off"
                        }
                        VehiclePickPurpose.EngineLock -> {
                            val locked = preferences.vehicleOverrides[v.id]?.engineLocked ?: v.engineLocked
                            when (locked) {
                                true -> if (isBangla) "লকড" else "Locked"
                                false -> if (isBangla) "আনলকড" else "Unlocked"
                                null -> null
                            }
                        }
                        VehiclePickPurpose.Support -> v.plateNumber.takeIf { it.isNotBlank() }
                        VehiclePickPurpose.FuelPrice -> {
                            val ov = preferences.vehicleOverrides[v.id]
                            if (ov?.fuelPricePerLitre != null) "$currencySymbol ${formatFuelValue(ov.fuelPricePerLitre)}"
                            else null
                        }
                        VehiclePickPurpose.VehicleIcon -> {
                            val tile = VehiclePresetSpriteCatalog.byPresetKey(v.customIconDataUri)
                            tile?.displayLabel ?: VehicleIconType.fromKey(v.iconTypeKey).label
                        }
                    }
                },
                onSelect = { selected ->
                    vehiclePickPurpose = null
                    when (purpose) {
                        VehiclePickPurpose.SpeedLimit -> onOpenVehicleSpeedLimit(selected)
                        VehiclePickPurpose.EngineLock -> onOpenVehicleEngineLock(selected)
                        VehiclePickPurpose.Support -> onOpenSupportForVehicle(selected)
                        VehiclePickPurpose.FuelPrice -> activeFuelVehicle = selected
                        VehiclePickPurpose.VehicleIcon -> activeEditIconVehicle = selected
                    }
                },
                onDismiss = { vehiclePickPurpose = null }
            )
        }

        activeEditIconVehicle?.let { vehicle ->
            EditVehicleSheet(
                vehicle = vehicle,
                isBangla = isBangla,
                onSave = { newName, iconType, customIconUri ->
                    onUpdateVehicleDetails(vehicle, newName, iconType, customIconUri)
                    activeEditIconVehicle = null
                },
                onDismiss = { activeEditIconVehicle = null }
            )
        }

        activeAlertRuleVehicle?.let { vehicle ->
            val rule = preferences.vehicleAlertRules[vehicle.id] ?: VehicleAlertRule()
            AlertsForVehicleSheet(
                vehicle = vehicle,
                currentRule = rule,
                isBangla = isBangla,
                onUpdateRule = { updated -> onUpdateVehicleAlertRule(vehicle, updated) },
                onDismiss = { activeAlertRuleVehicle = null }
            )
        }

        activeFuelVehicle?.let { vehicle ->
            val ov = preferences.vehicleOverrides[vehicle.id]
            VehicleFuelSettingsDialog(
                vehicle = vehicle,
                currencySymbol = currencySymbol,
                initialPrice = ov?.fuelPricePerLitre,
                initialKmPerLitre = ov?.kmPerLitre,
                isBangla = isBangla,
                onSave = { price, kmPerL ->
                    onSetVehicleFuelSettings(vehicle, price, kmPerL)
                    activeFuelVehicle = null
                },
                onDismiss = { activeFuelVehicle = null }
            )
        }

        if (showDefaultFuelPriceDialog) {
            FuelNumberInputDialog(
                title = if (isBangla) "ডিফল্ট জ্বালানি মূল্য" else "Default fuel price",
                fieldLabel = if (isBangla) "প্রতি লিটার দাম ($currencySymbol)" else "Price per litre ($currencySymbol)",
                initialValue = preferences.defaultFuelPrice,
                helperText = if (isBangla) {
                    "কাস্টম মূল্য না থাকা গাড়িগুলোর জ্বালানি খরচ হিসাব করতে এটি ব্যবহৃত হয়।"
                } else {
                    "Used to estimate fuel cost for vehicles without a custom price."
                },
                isBangla = isBangla,
                onSave = { value ->
                    onSetDefaultFuelPrice(value)
                    showDefaultFuelPriceDialog = false
                },
                onDismiss = { showDefaultFuelPriceDialog = false }
            )
        }

        if (showDefaultKmPerLitreDialog) {
            FuelNumberInputDialog(
                title = if (isBangla) "প্রতি লিটারে কিলোমিটার" else "Kilometres per litre",
                fieldLabel = if (isBangla) "মাইলেজ (km/L)" else "Mileage (km/L)",
                initialValue = preferences.defaultKmPerLitre,
                helperText = if (isBangla) {
                    "আপনার ফ্লিটের ডিফল্ট জ্বালানি দক্ষতা হিসেবে ব্যবহৃত হয়।"
                } else {
                    "Used as the default fuel efficiency for your fleet."
                },
                isBangla = isBangla,
                onSave = { value ->
                    onSetDefaultKmPerLitre(value)
                    showDefaultKmPerLitreDialog = false
                },
                onDismiss = { showDefaultKmPerLitreDialog = false }
            )
        }

        if (showLanguageDialog) {
            SingleChoiceSettingsDialog(
                title = if (isBangla) "অ্যাপের ভাষা" else "App Language",
                options = listOf("English", "বাংলা"),
                selectedOption = preferences.appLanguage,
                labelForOption = { it },
                onSelect = { chosen ->
                    tapHaptic()
                    onSetAppLanguage(chosen)
                    showLanguageDialog = false
                },
                onDismiss = { showLanguageDialog = false },
                tagForOption = { opt -> if (opt == "বাংলা") "app_lang_bangla" else "app_lang_english" },
                cancelLabel = if (isBangla) "বাতিল" else "Cancel"
            )
        }

        if (showVoiceLanguageDialog) {
            SingleChoiceSettingsDialog(
                title = if (isBangla) "ভয়েস অ্যালার্টের ভাষা" else "Voice Alert Language",
                options = listOf("Auto", "English", "বাংলা"),
                selectedOption = preferences.voiceLanguage,
                labelForOption = { opt ->
                    when (opt) {
                        "Auto" -> if (isBangla) "অটো (অ্যাপের ভাষা অনুযায়ী)" else "Auto (Follow App Language)"
                        "English" -> "English (Female Voice)"
                        else -> "বাংলা (মেয়েদের মিষ্টি ভয়েস)"
                    }
                },
                onSelect = { chosen ->
                    tapHaptic()
                    onSetVoiceLanguage(chosen)
                    showVoiceLanguageDialog = false
                },
                onDismiss = { showVoiceLanguageDialog = false },
                tagForOption = { opt ->
                    when (opt) {
                        "Auto" -> "voice_lang_auto"
                        "English" -> "voice_lang_english"
                        else -> "voice_lang_bangla"
                    }
                },
                cancelLabel = if (isBangla) "বাতিল" else "Cancel"
            )
        }

        if (showChangePasswordDialog) {
            ChangePasswordDialog(
                accountEmail = preferences.savedEmail,
                gatewayUrl = preferences.gatewayUrl,
                isBangla = isBangla,
                onChangePassword = onChangeAccountPassword,
                onOpenResetInPortal = onOpenWebPortal,
                onShowMessage = onShowMessage,
                onDismiss = { showChangePasswordDialog = false }
            )
        }

        if (showAdminPanelDialog) {
            AdminPanelDialog(
                preferences = preferences,
                isBangla = isBangla,
                onVerifyPin = onVerifyAdminPin,
                onSetPin = onSetAdminPin,
                onUpdateSupportNumber = onUpdateSupportContactNumber,
                onResetSupportNumber = onResetSupportContactNumber,
                googleEmail = googleEmail,
                onGoogleSignIn = onGoogleSignIn,
                onUpdateHeadline = onUpdateAdminHeadline,
                onClearHeadline = onClearAdminHeadline,
                onDismiss = { showAdminPanelDialog = false }
            )
        }

        if (showOwnerSliderHeadlineSheet && isMainOwner) {
            OwnerSliderAndHeadlineSheet(
                preferences = preferences,
                isBangla = isBangla,
                googleEmail = googleEmail,
                onGoogleSignIn = onGoogleSignIn,
                onUpdateSliderImages = onUpdateOwnerSliderImages,
                onResetSliderImages = onResetOwnerSliderImages,
                onUpdateHeadline = onUpdateAdminHeadline,
                onClearHeadline = onClearAdminHeadline,
                onDismiss = { showOwnerSliderHeadlineSheet = false }
            )
        }
    }
}

@Composable
private fun QuickActionGridCard(
    icon: ImageVector,
    iconTint: Color,
    circleBg: Color,
    label: String,
    badgeCount: Int = 0,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalSettingsPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.cardBorder),
        shadowElevation = if (palette.isDark) 0.dp else 1.dp,
        modifier = modifier
            .defaultMinSize(minHeight = 116.dp)
            .testTag(testTag)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (badgeCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = SettingsCrimson,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = badgeCount.toString(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(circleBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = label,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.5.sp,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun SettingsGroupHeader(title: String) {
    val palette = LocalSettingsPalette.current
    Text(
        text = title,
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        letterSpacing = 0.8.sp,
        color = palette.sectionTitle,
        modifier = Modifier.padding(start = 2.dp)
    )
}

@Composable
internal fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalSettingsPalette.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.cardBorder),
        shadowElevation = if (palette.isDark) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun IconSquareBadge(
    icon: ImageVector,
    tint: Color,
    bg: Color
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalSettingsPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconSquareBadge(icon = icon, tint = iconTint, bg = iconBg)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.Medium,
                fontSize = 15.5.sp,
                color = palette.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!trailingText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingText,
                fontSize = 14.5.sp,
                color = palette.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val palette = LocalSettingsPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconSquareBadge(icon = icon, tint = iconTint, bg = iconBg)
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            fontWeight = FontWeight.Medium,
            fontSize = 15.5.sp,
            lineHeight = 20.sp,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SettingsCrimson,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = palette.switchUncheckedTrack,
                uncheckedBorderColor = Color.Transparent
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SegmentedPillToggle(
    leftLabel: String,
    rightLabel: String,
    isRightSelected: Boolean,
    onSelectLeft: () -> Unit,
    onSelectRight: () -> Unit,
    leftTestTag: String,
    rightTestTag: String
) {
    val palette = LocalSettingsPalette.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = palette.segmentBg
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onSelectLeft,
                shape = RoundedCornerShape(8.dp),
                color = if (!isRightSelected) SettingsCrimson else Color.Transparent,
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .testTag(leftTestTag)
            ) {
                Text(
                    text = leftLabel,
                    fontSize = 13.sp,
                    fontWeight = if (!isRightSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (!isRightSelected) Color.White else palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
                )
            }
            Surface(
                onClick = onSelectRight,
                shape = RoundedCornerShape(8.dp),
                color = if (isRightSelected) SettingsCrimson else Color.Transparent,
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .testTag(rightTestTag)
            ) {
                Text(
                    text = rightLabel,
                    fontSize = 13.sp,
                    fontWeight = if (isRightSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isRightSelected) Color.White else palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun GoogleCloudSyncRow(
    googleEmail: String?,
    cloudSyncStatus: CloudSyncStatus,
    isBangla: Boolean,
    isDark: Boolean,
    onGoogleSignIn: () -> Unit,
    onGoogleSignOut: () -> Unit,
    onSyncCloudNow: () -> Unit
) {
    val palette = LocalSettingsPalette.current
    val hasGoogle = !googleEmail.isNullOrBlank()
    val syncStatusSubtitle = remember(hasGoogle, cloudSyncStatus, isBangla) {
        if (!hasGoogle) {
            if (isBangla) "ক্লাউডে সেটিংস ও রুলস নিরাপদ রাখুন" else "Sync rules & preferences with Firebase"
        } else {
            when (cloudSyncStatus.health) {
                CloudSyncHealth.Syncing -> if (isBangla) "সিঙ্ক হচ্ছে..." else "Syncing with Firebase..."
                CloudSyncHealth.Error -> cloudSyncStatus.lastError?.take(44) ?: if (isBangla) "সিঙ্ক ত্রুটি" else "Sync error"
                CloudSyncHealth.OfflineCached -> if (isBangla) {
                    "অফলাইন ক্যাশ • ${cloudSyncStatus.syncedVehicleConfigsCount}টি রুলস"
                } else {
                    "Offline Cache • ${cloudSyncStatus.syncedVehicleConfigsCount} rules"
                }
                CloudSyncHealth.Synced, CloudSyncHealth.Disconnected -> if (isBangla) {
                    "সিঙ্কড • ${cloudSyncStatus.syncedVehicleConfigsCount}টি রুলস • ${cloudSyncStatus.syncedBookmarksCount}টি পোর্টাল"
                } else {
                    "Synced • ${cloudSyncStatus.syncedVehicleConfigsCount} rules • ${cloudSyncStatus.syncedBookmarksCount} portals"
                }
            }
        }
    }
    val syncTint = when {
        !hasGoogle -> Color(0xFF2563EB)
        cloudSyncStatus.health == CloudSyncHealth.Error -> SettingsCrimson
        cloudSyncStatus.health == CloudSyncHealth.Syncing -> SettingsAmberGold
        cloudSyncStatus.health == CloudSyncHealth.OfflineCached -> Color(0xFF0284C7)
        else -> SettingsEmeraldGreen
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .clickable { if (!hasGoogle) onGoogleSignIn() else onGoogleSignOut() }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(if (!hasGoogle) "google_connect_button" else "google_sign_out_button"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconSquareBadge(
            icon = AppIcons.CloudDone,
            tint = syncTint,
            bg = if (isDark) Color(0xFF1A2B45) else Color(0xFFDBEAFE)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (hasGoogle) {
                    if (isBangla) "ক্লাউড সিঙ্ক ($googleEmail)" else "Cloud Sync ($googleEmail)"
                } else {
                    if (isBangla) "গুগল ক্লাউড সিঙ্ক" else "Google Cloud Sync"
                },
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = syncStatusSubtitle,
                fontSize = 12.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (hasGoogle) {
            Surface(
                onClick = onSyncCloudNow,
                shape = RoundedCornerShape(8.dp),
                color = palette.pillBg,
                border = BorderStroke(1.dp, palette.pillBorder),
                modifier = Modifier.testTag("google_sync_now_button")
            ) {
                Text(
                    text = if (isBangla) "সিঙ্ক" else "Sync",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF2563EB),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = if (hasGoogle) {
                if (isBangla) "বিচ্ছিন্ন" else "Disconnect"
            } else {
                if (isBangla) "সংযুক্ত করুন" else "Connect"
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (hasGoogle) SettingsCrimson else Color(0xFF2563EB)
        )
    }
}

internal fun currencySymbolForCode(code: String): String = when (code.uppercase()) {
    "USD" -> "$"
    "INR" -> "₹"
    "SAR" -> "﷼"
    else -> "৳"
}

internal fun formatFuelValue(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)
