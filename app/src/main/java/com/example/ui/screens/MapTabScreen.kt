package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.DeviceLocationTracker
import com.example.data.DeviceTelemetryState
import com.example.data.FleetAlert
import com.example.data.FleetGeofence
import com.example.data.FleetVehicle
import com.example.data.GpswoxApiClient
import com.example.data.MapViewMode
import com.example.data.PerformanceUtils
import com.example.data.PortalPreferences
import com.example.data.VehicleAlertRule
import com.example.data.VehicleFilter
import com.example.data.VehicleIconType
import com.example.data.VehicleMotionStatus
import com.example.data.WebViewStatus
import com.example.ui.WebViewCommand
import com.example.ui.components.ShareLiveLocationSheet
import com.example.ui.components.VehicleLiveShareTarget
import com.example.ui.theme.AppIcons
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.flow.SharedFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private val MapNavy = Color(0xFF0E2546)
private val MapGreen = Color(0xFF1B9E4B)
private val MapAmber = Color(0xFFF29915)
private val MapRed = Color(0xFFD91E2A)
private val MapIndigo = Color(0xFF4F46E5)
private val MapPink = Color(0xFFEC4899)
private val MapOrange = Color(0xFFF97316)
private val MapBlue = Color(0xFF1976D2)
private val MapPurple = Color(0xFF8B5CF6)
private val MapTeal = Color(0xFF0891B2)
private val MapYellow = Color(0xFFEAB308)
private val MapSlate = Color(0xFF64748B)
private val CardSoftBg = Color(0xFFF3F5F8)
private val MutedText = Color(0xFF64748B)

private enum class TelemetryShutterState {
    Minimized,
    Collapsed,
    Expanded
}

@Composable
fun MapTabScreen(
    isVisible: Boolean,
    isApiAuthenticated: Boolean,
    mapViewMode: MapViewMode,
    vehicles: List<FleetVehicle>,
    geofences: List<FleetGeofence>,
    vehicleTrails: Map<Long, List<Pair<Double, Double>>>,
    focusedVehicleId: Long?,
    alerts: List<FleetAlert> = emptyList(),
    lastFleetSyncMillis: Long = 0L,
    distanceUnit: String = "Metric",
    preferences: PortalPreferences,
    webStatus: WebViewStatus,
    isOnline: Boolean,
    liveVoiceBanner: String?,
    webCommands: SharedFlow<WebViewCommand>,
    pendingPortalUrl: Pair<Long, String>? = null,
    onConsumePendingPortalUrl: () -> Unit = {},
    pendingAutoLogin: com.example.ui.PortalAutoLoginPayload? = null,
    onConsumePendingAutoLogin: () -> Unit = {},
    onPortalApiHashCaptured: (String, String, String?) -> Unit = { _, _, _ -> },
    onSyncWebUserAgent: (String) -> Unit = {},
    onPortalSignOut: (() -> Unit)? = null,
    pendingEngineLockVehicleId: Long? = null,
    onConsumePendingEngineLock: () -> Unit = {},
    pendingSpeedLimitVehicleId: Long? = null,
    onConsumePendingSpeedLimit: () -> Unit = {},
    onSelectMapMode: (MapViewMode) -> Unit,
    onRefreshFleet: () -> Unit,
    onRefreshGeofences: () -> Unit = {},
    onRequestPlayback: (FleetVehicle) -> Unit,
    onSendEngineCommand: (FleetVehicle, String, (Boolean, String) -> Unit) -> Unit,
    onUpdateVehicleAlertRule: (FleetVehicle, VehicleAlertRule) -> Unit,
    onSaveVehicleSpeedLimit: (FleetVehicle, Int, (Boolean, String) -> Unit) -> Unit = { v, kmh, cb ->
        onUpdateVehicleAlertRule(v, VehicleAlertRule(speedLimitKmh = kmh))
        cb(true, if (kmh > 0) "Speed limit saved ($kmh km/h)" else "Speed limit removed")
    },
    onUpdateVehicleDetails: (FleetVehicle, String, VehicleIconType, String?) -> Unit,
    onUpdateVehicleOdometer: (FleetVehicle, Double) -> Unit,
    onPayBill: (FleetVehicle) -> Unit,
    onOpenSupport: (FleetVehicle) -> Unit = {},
    onOpenReports: (FleetVehicle) -> Unit = {},
    onSendCustomCommand: (FleetVehicle, String, (Boolean, String) -> Unit) -> Unit = onSendEngineCommand,
    onUpdateVehicleSimNumber: (FleetVehicle, String) -> Unit = { _, _ -> },
    onOpenVehicleDetail: (FleetVehicle) -> Unit,
    onClearFocusedVehicle: () -> Unit,
    onAnnounceVehicle: (FleetVehicle) -> Unit,
    onToggleVoiceAlerts: (Boolean) -> Unit,
    onDismissVoiceBanner: () -> Unit,
    onUpdateWebStatus: ((WebViewStatus) -> WebViewStatus) -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onToggleFullscreen: (Boolean) -> Unit,
    onOpenHome: () -> Unit,
    onSwitchToDeviceGps: () -> Unit,
    onShowMessage: (String) -> Unit,
    onReturnToLogin: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBangla = preferences.appLanguage.contains("বাংলা")
    var mapFilter by remember { mutableStateOf(VehicleFilter.All) }
    var selectedVehicleId by remember(focusedVehicleId) { mutableStateOf(focusedVehicleId) }
    var telemetryShutterState by remember(focusedVehicleId) { mutableStateOf(TelemetryShutterState.Collapsed) }
    var layerIndex by remember { mutableIntStateOf(0) } // 0=Google Street, 1=Satellite, 2=Hybrid, 3=OSM
    var trafficEnabled by remember { mutableStateOf(false) }
    var showGeofences by remember { mutableStateOf(false) }
    var pendingFocusGeofences by remember { mutableStateOf(false) }
    var pendingFitAllVehicles by remember { mutableStateOf(false) }
    var showDeviceToVehicle by remember(focusedVehicleId) { mutableStateOf(false) }
    var userDeviceLatLng by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var deviceComparisonFitSeq by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var mapRotationDeg by remember { mutableIntStateOf(0) }
    var mapQualityMode by rememberSaveable { mutableStateOf(MapQualityMode.HIGH) }
    var streetViewFallbackUrl by remember { mutableStateOf<String?>(null) }

    // Sheet modals
    var showAlertsSheet by remember { mutableStateOf(false) }
    var showLockSheet by remember { mutableStateOf(false) }
    var showSpeedLimitSheet by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var showOdometerDialog by remember { mutableStateOf(false) }
    var showQuickSearchSheet by remember { mutableStateOf(false) }
    var showCommandsSheet by remember { mutableStateOf(false) }
    var showSimDialog by remember { mutableStateOf(false) }
    var shareLiveTarget by remember { mutableStateOf<VehicleLiveShareTarget?>(null) }

    val selectedVehicle = remember(vehicles, selectedVehicleId) {
        selectedVehicleId?.let { id -> vehicles.firstOrNull { it.id == id } }
    }

    LaunchedEffect(pendingEngineLockVehicleId, vehicles) {
        val targetId = pendingEngineLockVehicleId ?: return@LaunchedEffect
        if (vehicles.any { it.id == targetId }) {
            selectedVehicleId = targetId
            telemetryShutterState = TelemetryShutterState.Collapsed
            showLockSheet = true
            onConsumePendingEngineLock()
        }
    }

    LaunchedEffect(pendingSpeedLimitVehicleId, vehicles) {
        val targetId = pendingSpeedLimitVehicleId ?: return@LaunchedEffect
        if (vehicles.any { it.id == targetId }) {
            selectedVehicleId = targetId
            telemetryShutterState = TelemetryShutterState.Collapsed
            showSpeedLimitSheet = true
            onConsumePendingSpeedLimit()
        }
    }

    BackHandler(enabled = isVisible && (mapViewMode == MapViewMode.FleetMap || !webStatus.canGoBack)) {
        if (selectedVehicleId != null) {
            if (telemetryShutterState == TelemetryShutterState.Expanded) {
                telemetryShutterState = TelemetryShutterState.Collapsed
            } else {
                selectedVehicleId = null
                onClearFocusedVehicle()
            }
        } else {
            onNavigateBack()
        }
    }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val vibrateAction = remember(context, haptic) {
        { triggerMapActionVibration(context, haptic) }
    }
    val deviceTracker = remember(context) { DeviceLocationTracker(context.applicationContext) }
    var hasDeviceLocationPermission by remember(context) {
        mutableStateOf(deviceTracker.hasLocationPermission())
    }
    var deviceGpsEnabled by remember(context) {
        mutableStateOf(deviceTracker.isLocationEnabled())
    }
    val deviceLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (result[Manifest.permission.ACCESS_COARSE_LOCATION] == true) ||
            deviceTracker.hasLocationPermission()
        hasDeviceLocationPermission = granted
        deviceGpsEnabled = deviceTracker.isLocationEnabled()
        if (granted) {
            showDeviceToVehicle = true
            deviceComparisonFitSeq++
            if (!deviceGpsEnabled) {
                onShowMessage(
                    if (isBangla) "আপনার ডিভাইসের লোকেশন দেখতে ফোনের জিপিএস চালু করুন"
                    else "Turn on phone GPS to show your device location"
                )
            }
        } else {
            onShowMessage(
                if (isBangla) "আপনার ডিভাইস ও গাড়ির লোকেশন চিহ্নিত করতে লোকেশন পারমিশন দিন"
                else "Allow location permission to mark your device and vehicle"
            )
        }
    }

    LaunchedEffect(selectedVehicle?.id) {
        if (selectedVehicle == null) {
            showDeviceToVehicle = false
        }
    }

    LaunchedEffect(isVisible, showDeviceToVehicle, selectedVehicle?.id, hasDeviceLocationPermission) {
        if (!isVisible || !showDeviceToVehicle || selectedVehicle == null || !hasDeviceLocationPermission) {
            return@LaunchedEffect
        }
        deviceGpsEnabled = deviceTracker.isLocationEnabled()
        deviceTracker.locationUpdates().collect { state ->
            when (state) {
                is DeviceTelemetryState.Active -> {
                    deviceGpsEnabled = true
                    val prev = userDeviceLatLng
                    userDeviceLatLng = state.latitude to state.longitude
                    if (prev == null) {
                        deviceComparisonFitSeq++
                    }
                }
                DeviceTelemetryState.GpsDisabled -> {
                    deviceGpsEnabled = false
                }
                DeviceTelemetryState.PermissionRequired,
                DeviceTelemetryState.PermissionDenied -> {
                    hasDeviceLocationPermission = false
                }
                else -> Unit
            }
        }
    }

    val mapNotifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            onShowMessage(
                if (isBangla) "অ্যাপের বাইরে ভয়েস অ্যালার্ট শুনতে নোটিফিকেশন পারমিশন দিন"
                else "Allow notifications to hear voice alerts outside the app"
            )
        }
    }

    val movingCount = remember(vehicles) { vehicles.count { it.effectiveCategory == VehicleFilter.Moving } }
    val idleCount = remember(vehicles) { vehicles.count { it.effectiveCategory == VehicleFilter.Idle } }
    val stoppedCount = remember(vehicles) { vehicles.count { it.effectiveCategory == VehicleFilter.Stopped } }
    val offlineCount = remember(vehicles) { vehicles.count { it.effectiveCategory == VehicleFilter.Offline } }
    val expiredCount = remember(vehicles) { vehicles.count { it.effectiveCategory == VehicleFilter.Expired } }
    val inactiveCount = remember(vehicles) { vehicles.count { it.effectiveCategory == VehicleFilter.Inactive } }

    val filteredMapVehicles = remember(vehicles, mapFilter) {
        when (mapFilter) {
            VehicleFilter.All -> vehicles
            else -> vehicles.filter { it.effectiveCategory == mapFilter }
        }
    }

    val displayedMapVehicles = remember(filteredMapVehicles, selectedVehicle) {
        if (selectedVehicle != null) listOf(selectedVehicle) else filteredMapVehicles
    }
    val displayedVehicleTrails = remember(vehicleTrails, selectedVehicle) {
        if (selectedVehicle != null) {
            vehicleTrails[selectedVehicle.id]?.let { mapOf(selectedVehicle.id to it) } ?: emptyMap()
        } else {
            vehicleTrails
        }
    }

    val isImperial = distanceUnit.equals("Imperial", ignoreCase = true)
    val speedFactor = if (isImperial) 0.621371 else 1.0
    val speedUnitLabel = if (isImperial) "mph" else "km/h"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF3F6FA))
    ) {
        if (mapViewMode == MapViewMode.WebPortal || !isApiAuthenticated) {
            if (!preferences.fullscreenPortal || !isApiAuthenticated) {
                Surface(
                    color = Color.White,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (isApiAuthenticated) {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = mapViewMode == MapViewMode.FleetMap,
                                    onClick = {
                                        vibrateAction()
                                        onSelectMapMode(MapViewMode.FleetMap)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                    icon = { Icon(AppIcons.Map, contentDescription = null) },
                                    modifier = Modifier.testTag("map_mode_fleet")
                                ) {
                                    Text(if (isBangla) "লাইভ ম্যাপ" else stringResource(R.string.map_mode_fleet))
                                }
                                SegmentedButton(
                                    selected = mapViewMode == MapViewMode.WebPortal,
                                    onClick = {
                                        vibrateAction()
                                        onSelectMapMode(MapViewMode.WebPortal)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                    icon = { Icon(AppIcons.Public, contentDescription = null) },
                                    modifier = Modifier.testTag("map_mode_portal")
                                ) {
                                    Text(if (isBangla) "ওয়েব পোর্টাল" else stringResource(R.string.map_mode_portal))
                                }
                            }
                        } else {
                            Text(
                                text = if (isBangla) "ওয়েব পোর্টাল" else stringResource(R.string.portal_default_title),
                                color = MapNavy,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = onReturnToLogin,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color(0xFFFCECEC),
                                    contentColor = MapRed
                                ),
                                modifier = Modifier.testTag("portal_back_to_login_button")
                            ) {
                                Icon(AppIcons.Login, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isBangla) "সাইন ইন" else stringResource(R.string.login_sign_in))
                            }
                        }
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val maxExpandedSheetBodyHeight = (maxHeight * 0.56f).coerceIn(240.dp, 500.dp)
            val sideButtonSpacing = if (maxHeight < 660.dp) 6.dp else 9.dp
            if (isApiAuthenticated && mapViewMode == MapViewMode.FleetMap) {
                FleetCarMapWebView(
                    isVisible = isVisible,
                    vehicles = displayedMapVehicles,
                    geofences = geofences,
                    showGeofences = showGeofences,
                    focusGeofencesPending = pendingFocusGeofences,
                    onConsumeFocusGeofences = { pendingFocusGeofences = false },
                    fitAllPending = pendingFitAllVehicles,
                    onConsumeFitAll = { pendingFitAllVehicles = false },
                    hasBottomSheet = selectedVehicle != null && telemetryShutterState != TelemetryShutterState.Minimized,
                    trafficEnabled = trafficEnabled,
                    vehicleTrails = displayedVehicleTrails,
                    focusedVehicleId = selectedVehicle?.id,
                    userComparisonLocation = if (selectedVehicle != null && showDeviceToVehicle) userDeviceLatLng else null,
                    userComparisonFitSeq = deviceComparisonFitSeq,
                    chase3DEnabled = false,
                    qualityModeKey = mapQualityMode.jsKey,
                    layerIndex = layerIndex,
                    isBangla = isBangla,
                    onWebViewReady = { webViewRef = it },
                    onMapRotationChanged = { mapRotationDeg = it },
                    onVehicleTapped = { id ->
                        vibrateAction()
                        selectedVehicleId = id
                        telemetryShutterState = TelemetryShutterState.Collapsed
                    },
                    modifier = Modifier.fillMaxSize()
                )

                if (selectedVehicle != null) {
                    // Top-Left Single-Vehicle HUD + Left Floating Tool Stack arranged vertically so Info never overlaps Back
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 12.dp, top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Row(
                            modifier = Modifier.padding(end = 66.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MapActionCircleButton(
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isBangla) "সব গাড়িতে ফিরে যান" else "Back to all vehicles",
                                containerColor = MapRed,
                                onClick = {
                                    vibrateAction()
                                    selectedVehicleId = null
                                    onClearFocusedVehicle()
                                },
                                testTag = "map_focused_back_button"
                            )

                            Surface(
                                onClick = {
                                    vibrateAction()
                                    showQuickSearchSheet = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFAFFFFFF),
                                shadowElevation = 5.dp,
                                modifier = Modifier.testTag("map_focused_header_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = selectedVehicle.name,
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.5.sp,
                                            color = Color(0xFF111827),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (selectedVehicle.status == VehicleMotionStatus.Moving) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MapGreen.copy(alpha = 0.14f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    HudLivePulseDot(vehicleId = selectedVehicle.id)
                                                    Text(
                                                        text = if (isBangla) {
                                                            "লাইভ ${(selectedVehicle.speedKmh * speedFactor).roundToInt()} $speedUnitLabel"
                                                        } else {
                                                            "LIVE ${(selectedVehicle.speedKmh * speedFactor).roundToInt()} $speedUnitLabel"
                                                        },
                                                        fontFamily = PlusJakartaSansFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 10.5.sp,
                                                        color = MapGreen,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = selectedVehicle.groupName.ifBlank {
                                            if (isBangla) "গ্রুপবিহীন" else "Ungrouped"
                                        },
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 12.sp,
                                        color = MutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Left Floating Tool Stack:
                        // Info (Blue) | Share (Green) | Search (Purple) | Target (Teal) | Refresh (Orange) | Traffic (Green)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(sideButtonSpacing),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            MapActionCircleButton(
                                icon = Icons.Filled.Info,
                                contentDescription = if (isBangla) "গাড়ির বিস্তারিত" else "Vehicle details",
                                containerColor = Color(0xFF2563EB),
                                border = if (telemetryShutterState == TelemetryShutterState.Expanded) BorderStroke(2.5.dp, Color.White) else null,
                                onClick = {
                                    vibrateAction()
                                    telemetryShutterState = if (telemetryShutterState == TelemetryShutterState.Expanded) {
                                        TelemetryShutterState.Collapsed
                                    } else {
                                        TelemetryShutterState.Expanded
                                    }
                                },
                                testTag = "map_left_info_btn"
                            )
                            MapActionCircleButton(
                                icon = Icons.Filled.Share,
                                contentDescription = if (isBangla) "লাইভ লোকেশন শেয়ার করুন" else "Share live location",
                                containerColor = MapGreen,
                                onClick = {
                                    vibrateAction()
                                    if (selectedVehicle.latitude == 0.0 && selectedVehicle.longitude == 0.0) {
                                        onShowMessage(
                                            if (isBangla) "গাড়ির জিপিএস অবস্থান পাওয়া যায়নি"
                                            else "Vehicle GPS coordinates unavailable"
                                        )
                                    } else {
                                        val displaySpeed = (selectedVehicle.speedKmh * speedFactor).roundToInt()
                                        val statusLabel = when (selectedVehicle.status) {
                                            VehicleMotionStatus.Moving -> if (isBangla) "চলছে" else "Running"
                                            VehicleMotionStatus.Idle -> if (isBangla) "আইডল" else "Idle"
                                            VehicleMotionStatus.Stopped -> if (isBangla) "বন্ধ" else "Stopped"
                                        }
                                        shareLiveTarget = VehicleLiveShareTarget(
                                            vehicleName = selectedVehicle.name,
                                            plateNumber = selectedVehicle.plateNumber,
                                            latitude = selectedVehicle.latitude,
                                            longitude = selectedVehicle.longitude,
                                            speedKmh = displaySpeed,
                                            speedUnitLabel = speedUnitLabel,
                                            address = selectedVehicle.address,
                                            statusLabel = statusLabel,
                                            timestampLabel = selectedVehicle.lastTime.takeIf { it.isNotBlank() }
                                        )
                                    }
                                },
                                testTag = "map_left_share_btn"
                            )
                        MapActionCircleButton(
                            icon = Icons.Filled.Search,
                            contentDescription = if (isBangla) "গাড়ি খুঁজুন" else "Find vehicle",
                            containerColor = MapPurple,
                            onClick = {
                                vibrateAction()
                                showQuickSearchSheet = true
                            },
                            testTag = "map_left_search_btn"
                        )
                        MapActionCircleButton(
                            icon = AppIcons.MyLocation,
                            contentDescription = if (isBangla) "গাড়ি ও আমার ডিভাইসের লোকেশন চিহ্নিত করুন" else "Mark vehicle and my device location",
                            containerColor = MapTeal,
                            border = if (showDeviceToVehicle) BorderStroke(2.5.dp, Color.White) else null,
                            onClick = {
                                vibrateAction()
                                if (selectedVehicle.latitude == 0.0 && selectedVehicle.longitude == 0.0) {
                                    onShowMessage(
                                        if (isBangla) "গাড়ির জিপিএস অবস্থান পাওয়া যায়নি"
                                        else "Vehicle GPS coordinates unavailable"
                                    )
                                } else {
                                    if (mapFilter != VehicleFilter.All && filteredMapVehicles.none { it.id == selectedVehicle.id }) {
                                        mapFilter = VehicleFilter.All
                                    }
                                    val permNow = deviceTracker.hasLocationPermission()
                                    hasDeviceLocationPermission = permNow
                                    if (!permNow) {
                                        deviceLocationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    } else {
                                        deviceGpsEnabled = deviceTracker.isLocationEnabled()
                                        showDeviceToVehicle = true
                                        deviceComparisonFitSeq++
                                        if (!deviceGpsEnabled) {
                                            onShowMessage(
                                                if (isBangla) "আপনার ডিভাইসের লোকেশন চিহ্নিত করতে ফোনের জিপিএস চালু করুন"
                                                else "Turn on phone GPS to mark your device location"
                                            )
                                        } else if (userDeviceLatLng == null) {
                                            onShowMessage(
                                                if (isBangla) "আপনার ডিভাইসের লোকেশন খোঁজা হচ্ছে..."
                                                else "Locating your device..."
                                            )
                                        }
                                    }
                                }
                            },
                            testTag = "map_left_center_btn"
                        )
                        MapActionCircleButton(
                            icon = Icons.Filled.Refresh,
                            contentDescription = if (isBangla) "তথ্য রিফ্রেশ করুন" else "Refresh telemetry",
                            containerColor = MapOrange,
                            onClick = {
                                vibrateAction()
                                onRefreshFleet()
                                if (showGeofences) {
                                    onRefreshGeofences()
                                }
                                onShowMessage(
                                    if (isBangla) "${selectedVehicle.name} রিফ্রেশ হচ্ছে..."
                                    else "Refreshing ${selectedVehicle.name}..."
                                )
                            },
                            testTag = "map_left_refresh_btn"
                        )
                        MapActionCircleButton(
                            icon = AppIcons.Traffic,
                            contentDescription = if (isBangla) "লাইভ ট্র্যাফিক চালু বা বন্ধ করুন" else "Toggle live traffic",
                            containerColor = if (trafficEnabled) Color(0xFF16A34A) else Color(0xFF14532D),
                            border = if (trafficEnabled) BorderStroke(2.5.dp, Color.White) else BorderStroke(1.5.dp, Color(0xFF86EFAC)),
                            onClick = {
                                vibrateAction()
                                trafficEnabled = !trafficEnabled
                                onShowMessage(
                                    if (trafficEnabled) {
                                        if (isBangla) "লাইভ ট্র্যাফিক লেয়ার চালু হয়েছে" else "Live traffic layer ON"
                                    } else {
                                        if (isBangla) "লাইভ ট্র্যাফিক লেয়ার বন্ধ হয়েছে" else "Live traffic layer OFF"
                                    }
                                )
                            },
                            testTag = "map_left_traffic_btn"
                        )
                        Surface(
                            onClick = {
                                vibrateAction()
                                if (mapRotationDeg == 0) {
                                    webViewRef?.evaluateJavascript(
                                        "if (window.rotateMapBy) { window.rotateMapBy(45); }",
                                        null
                                    )
                                } else {
                                    webViewRef?.evaluateJavascript(
                                        "if (window.resetMapRotation) { window.resetMapRotation(); }",
                                        null
                                    )
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (mapRotationDeg != 0) Color(0xFF0C4A6E) else Color(0xFF0F172A),
                            border = BorderStroke(
                                width = if (mapRotationDeg != 0) 2.dp else 1.5.dp,
                                color = Color(0xFF38BDF8)
                            ),
                            shadowElevation = 5.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("map_left_rotate_360_btn")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (mapRotationDeg == 0) "360°" else "${mapRotationDeg}°",
                                    color = Color(0xFF38BDF8),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp,
                                    lineHeight = 11.sp
                                )
                                Text(
                                    text = if (mapRotationDeg == 0) {
                                        if (isBangla) "ঘোরান" else "Rotate"
                                    } else {
                                        if (isBangla) "সোজা" else "North"
                                    },
                                    color = Color.White,
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    lineHeight = 10.5.sp
                                )
                            }
                        }
                        }
                    }
                } else {
                    // Fleet Overview Mode: Top Filter Pills Row + LIVE Sync Badge
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MapFilterChip(
                            label = if (isBangla) "সব" else "All",
                            count = vehicles.size,
                            selected = mapFilter == VehicleFilter.All,
                            containerColor = MapNavy,
                            icon = null,
                            onClick = { vibrateAction(); mapFilter = VehicleFilter.All },
                            testTag = "map_filter_all"
                        )
                        MapFilterChip(
                            label = if (isBangla) "চলছে" else "Moving",
                            count = movingCount,
                            selected = mapFilter == VehicleFilter.Moving,
                            containerColor = MapGreen,
                            icon = AppIcons.DirectionsCar,
                            onClick = { vibrateAction(); mapFilter = VehicleFilter.Moving },
                            testTag = "map_filter_moving"
                        )
                        MapFilterChip(
                            label = if (isBangla) "আইডল" else "Idle",
                            count = idleCount,
                            selected = mapFilter == VehicleFilter.Idle,
                            containerColor = MapAmber,
                            icon = AppIcons.PauseCircle,
                            onClick = { vibrateAction(); mapFilter = VehicleFilter.Idle },
                            testTag = "map_filter_idle"
                        )
                        MapFilterChip(
                            label = if (isBangla) "বন্ধ" else "Stopped",
                            count = stoppedCount,
                            selected = mapFilter == VehicleFilter.Stopped,
                            containerColor = MapRed,
                            icon = AppIcons.StopCircle,
                            onClick = { vibrateAction(); mapFilter = VehicleFilter.Stopped },
                            testTag = "map_filter_stopped"
                        )
                        MapFilterChip(
                            label = if (isBangla) "অফলাইন" else "Offline",
                            count = offlineCount,
                            selected = mapFilter == VehicleFilter.Offline,
                            containerColor = Color(0xFF838F9E),
                            icon = null,
                            onClick = { vibrateAction(); mapFilter = VehicleFilter.Offline },
                            testTag = "map_filter_offline"
                        )
                        MapFilterChip(
                            label = if (isBangla) "মেয়াদ শেষ" else "Expired",
                            count = expiredCount,
                            selected = mapFilter == VehicleFilter.Expired,
                            containerColor = MapPurple,
                            icon = null,
                            onClick = { vibrateAction(); mapFilter = VehicleFilter.Expired },
                            testTag = "map_filter_expired"
                        )
                        MapFilterChip(
                            label = if (isBangla) "নিষ্ক্রিয়" else "Inactive",
                            count = inactiveCount,
                            selected = mapFilter == VehicleFilter.Inactive,
                            containerColor = Color(0xFF727F8F),
                            icon = null,
                            onClick = { vibrateAction(); mapFilter = VehicleFilter.Inactive },
                            testTag = "map_filter_inactive"
                        )
                        Surface(
                            onClick = {
                                vibrateAction()
                                onSelectMapMode(MapViewMode.WebPortal)
                            },
                            shape = CircleShape,
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFD0DAE8)),
                            shadowElevation = 3.dp,
                            modifier = Modifier.testTag("map_mode_portal")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Public,
                                    contentDescription = if (isBangla) "ওয়েব পোর্টাল" else "Web Portal",
                                    tint = MapNavy,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (isBangla) "পোর্টাল" else "Portal",
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    color = MapNavy
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                vibrateAction()
                                onRefreshFleet()
                                if (showGeofences) {
                                    onRefreshGeofences()
                                }
                                onShowMessage(
                                    if (isBangla) "ফ্লিট লোকেশন রিফ্রেশ হচ্ছে..."
                                    else "Refreshing fleet locations..."
                                )
                            },
                            shape = CircleShape,
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFD0DAE8)),
                            shadowElevation = 3.dp,
                            modifier = Modifier.testTag("map_overview_refresh_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = if (isBangla) "রিফ্রেশ" else "Refresh",
                                    tint = MapOrange,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (isBangla) "রিফ্রেশ" else "Refresh",
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    color = MapNavy
                                )
                            }
                        }
                    }

                    var liveSecondsAgo by remember(lastFleetSyncMillis) { mutableIntStateOf(0) }
                    LaunchedEffect(lastFleetSyncMillis, isVisible) {
                        if (!isVisible || lastFleetSyncMillis <= 0L) return@LaunchedEffect
                        while (true) {
                            liveSecondsAgo = ((System.currentTimeMillis() - lastFleetSyncMillis) / 1000L)
                                .coerceAtLeast(0L)
                                .toInt()
                            kotlinx.coroutines.delay(1_000L)
                        }
                    }
                    if (lastFleetSyncMillis > 0L) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xEA0E2546),
                            border = BorderStroke(1.dp, MapGreen.copy(alpha = 0.75f)),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 12.dp, top = 56.dp)
                                .testTag("map_live_sync_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (movingCount > 0) Color(0xFF22C55E) else Color(0xFF94A3B8))
                                )
                                Text(
                                    text = if (isBangla) "লাইভ • ${liveSecondsAgo}সে." else "LIVE • ${liveSecondsAgo}s",
                                    color = Color.White,
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                // Right Floating Controls Stack matching Screenshots 1 & 3:
                // Layers (Indigo) | Fit (Pink) | Geofence Pin (Red) | Street View (Yellow) | Zoom +/- (Blue) | Voice
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = if (selectedVehicle != null) 16.dp else 64.dp, end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(sideButtonSpacing),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    MapActionCircleButton(
                        icon = AppIcons.Layers,
                        contentDescription = if (isBangla) "ম্যাপ লেয়ার পরিবর্তন করুন" else "Switch map layer",
                        containerColor = MapIndigo,
                        onClick = {
                            vibrateAction()
                            val next = (layerIndex + 1) % 4
                            layerIndex = next
                            val layerLabel = when (next) {
                                0 -> if (isBangla) "গুগল স্ট্রিট ম্যাপ" else "Google Street Map"
                                1 -> if (isBangla) "স্যাটেলাইট ম্যাপ" else "Satellite Map"
                                2 -> if (isBangla) "হাইব্রিড ম্যাপ" else "Hybrid Map"
                                else -> "OpenStreetMap"
                            }
                            onShowMessage(
                                if (isBangla) "ম্যাপ ভিউ: $layerLabel" else "Map view: $layerLabel"
                            )
                        },
                        testTag = "map_layer_button"
                    )
                    MapActionCircleButton(
                        icon = AppIcons.CenterFocusStrong,
                        contentDescription = if (selectedVehicle != null) {
                            if (isBangla) "গাড়ি ও চারপাশের লোকেশন ফোকাস করুন" else "Focus vehicle and surrounding area"
                        } else {
                            if (isBangla) "সব গাড়ি ম্যাপে দেখুন" else "Fit all vehicles on map"
                        },
                        containerColor = MapPink,
                        onClick = {
                            vibrateAction()
                            if (selectedVehicle != null) {
                                showDeviceToVehicle = false
                                if (telemetryShutterState == TelemetryShutterState.Expanded) {
                                    telemetryShutterState = TelemetryShutterState.Collapsed
                                }
                                if (selectedVehicle.latitude == 0.0 && selectedVehicle.longitude == 0.0) {
                                    onShowMessage(
                                        if (isBangla) "গাড়ির কোনো জিপিএস অবস্থান পাওয়া যায়নি"
                                        else "No vehicle GPS coordinates available"
                                    )
                                } else {
                                    webViewRef?.evaluateJavascript(
                                        "if (window.focusVehicleSurroundings) { window.focusVehicleSurroundings(${selectedVehicle.id}, ${selectedVehicle.latitude}, ${selectedVehicle.longitude}); }",
                                        null
                                    )
                                    onShowMessage(
                                        if (isBangla) "${selectedVehicle.name} ও চারপাশের লোকেশন ফোকাস করা হয়েছে"
                                        else "Focused ${selectedVehicle.name} and surrounding area"
                                    )
                                }
                            } else {
                                val allWithGps = vehicles.filter { it.latitude != 0.0 || it.longitude != 0.0 }
                                val withGps = filteredMapVehicles.filter { it.latitude != 0.0 || it.longitude != 0.0 }
                                if (withGps.isEmpty() && mapFilter != VehicleFilter.All && allWithGps.isNotEmpty()) {
                                    mapFilter = VehicleFilter.All
                                    pendingFitAllVehicles = true
                                    onShowMessage(
                                        if (isBangla) "সব ${allWithGps.size}টি গাড়ি দেখানো হচ্ছে"
                                        else "Showing all ${allWithGps.size} vehicles"
                                    )
                                } else if (withGps.isEmpty()) {
                                    onShowMessage(
                                        if (isBangla) "গাড়ির কোনো জিপিএস অবস্থান পাওয়া যায়নি"
                                        else "No vehicle GPS coordinates available"
                                    )
                                } else {
                                    webViewRef?.evaluateJavascript(
                                        "if (window.fitAllVehicles) { window.fitAllVehicles(false); }",
                                        null
                                    )
                                    onShowMessage(
                                        if (isBangla) "সব ${withGps.size}টি গাড়ি দেখানো হচ্ছে"
                                        else "Showing all ${withGps.size} vehicles"
                                    )
                                }
                            }
                        },
                        testTag = "map_fit_all_button"
                    )
                    MapActionCircleButton(
                        icon = AppIcons.PinDrop,
                        contentDescription = if (selectedVehicle != null) {
                            if (isBangla) "গুগল ম্যাপে গাড়ির লোকেশন দেখুন" else "Open vehicle location in Google Maps"
                        } else {
                            if (isBangla) "জিওফেন্স পিন দেখুন বা লুকান" else "Toggle geofence pins"
                        },
                        containerColor = if (selectedVehicle != null || showGeofences) Color(0xFFEF4444) else Color(0xFFB91C1C),
                        border = if (selectedVehicle != null || showGeofences) BorderStroke(2.5.dp, Color.White) else null,
                        onClick = {
                            vibrateAction()
                            if (selectedVehicle != null) {
                                openVehicleInGoogleMaps(
                                    context = context,
                                    vehicle = selectedVehicle,
                                    isBangla = isBangla,
                                    onShowMessage = onShowMessage
                                )
                            } else {
                                val next = !showGeofences
                                showGeofences = next
                                if (next) {
                                    pendingFocusGeofences = true
                                    onRefreshGeofences()
                                    val countMsg = if (geofences.isEmpty()) {
                                        if (isBangla) "জিওফেন্স লোড হচ্ছে..." else "Loading geofences..."
                                    } else {
                                        if (isBangla) "${geofences.size}টি জিওফেন্স" else "${geofences.size} geofences"
                                    }
                                    onShowMessage(
                                        if (isBangla) "জিওফেন্স দেখানো হচ্ছে ($countMsg)"
                                        else "Geofences shown ($countMsg)"
                                    )
                                } else {
                                    pendingFocusGeofences = false
                                    onShowMessage(if (isBangla) "জিওফেন্স লুকানো হয়েছে" else "Geofences hidden")
                                }
                            }
                        },
                        testTag = "map_geofence_pin_button"
                    )

                    if (selectedVehicle != null) {
                        MapActionCircleButton(
                            icon = AppIcons.DirectionsWalk,
                            contentDescription = if (isBangla) "গুগল স্ট্রিট ভিউ খুলুন" else "Open Google Street View",
                            containerColor = MapYellow,
                            iconTint = Color(0xFF1E293B),
                            onClick = {
                                vibrateAction()
                                if (selectedVehicle.latitude == 0.0 && selectedVehicle.longitude == 0.0) {
                                    onShowMessage(
                                        if (isBangla) "গাড়ির জিপিএস অবস্থান পাওয়া যায়নি"
                                        else "Vehicle GPS coordinates unavailable"
                                    )
                                } else {
                                    val lat = selectedVehicle.latitude
                                    val lng = selectedVehicle.longitude
                                    val panoWebUrl = "https://www.google.com/maps/@?api=1&map_action=pano&viewpoint=$lat,$lng"
                                    val svUri = Uri.parse("google.streetview:cbll=$lat,$lng")
                                    val svIntent = Intent(Intent.ACTION_VIEW, svUri).apply {
                                        setPackage("com.google.android.apps.maps")
                                    }
                                    val openedMapsApp = runCatching {
                                        if (svIntent.resolveActivity(context.packageManager) != null) {
                                            context.startActivity(svIntent)
                                            true
                                        } else {
                                            false
                                        }
                                    }.getOrDefault(false)
                                    if (!openedMapsApp) {
                                        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(panoWebUrl))
                                        val openedBrowser = runCatching {
                                            if (webIntent.resolveActivity(context.packageManager) != null) {
                                                context.startActivity(webIntent)
                                                true
                                            } else {
                                                false
                                            }
                                        }.getOrDefault(false)
                                        if (!openedBrowser) {
                                            streetViewFallbackUrl = panoWebUrl
                                        }
                                    }
                                }
                            },
                            testTag = "map_street_view_button"
                        )
                    } else {
                        MapActionCircleButton(
                            icon = Icons.Filled.Search,
                            contentDescription = if (isBangla) "গাড়ি খুঁজুন" else "Search vehicle",
                            containerColor = MapPurple,
                            onClick = {
                                vibrateAction()
                                showQuickSearchSheet = true
                            },
                            testTag = "map_search_button"
                        )
                    }

                    // Zoom + / - Vertical Pill aligned directly in the right vertical column
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xFF2563EB),
                        shadowElevation = 5.dp,
                        modifier = Modifier.width(48.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = {
                                    vibrateAction()
                                    webViewRef?.evaluateJavascript("if (window.zoomMapIn) { window.zoomMapIn(); }", null)
                                },
                                modifier = Modifier.testTag("map_zoom_in")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = if (isBangla) "জুম ইন" else "Zoom in",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.25f),
                                modifier = Modifier.width(26.dp)
                            )
                            IconButton(
                                onClick = {
                                    vibrateAction()
                                    webViewRef?.evaluateJavascript("if (window.zoomMapOut) { window.zoomMapOut(); }", null)
                                },
                                modifier = Modifier.testTag("map_zoom_out")
                            ) {
                                Icon(
                                    imageVector = AppIcons.Remove,
                                    contentDescription = if (isBangla) "জুম আউট" else "Zoom out",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Voice Notification Toggle Button
                    MapActionCircleButton(
                        icon = if (preferences.voiceAlertsEnabled) AppIcons.RecordVoiceOver else AppIcons.VolumeOff,
                        contentDescription = if (isBangla) "ভয়েস নোটিফিকেশন চালু বা বন্ধ করুন" else "Toggle voice notifications",
                        containerColor = if (preferences.voiceAlertsEnabled) MapGreen else Color(0xFF475569),
                        onClick = {
                            vibrateAction()
                            val next = !preferences.voiceAlertsEnabled
                            if (next && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!hasPerm) {
                                    mapNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                            onToggleVoiceAlerts(next)
                            onShowMessage(
                                if (next) {
                                    if (isBangla) "ভয়েস নোটিফিকেশন চালু হয়েছে" else "Voice notifications ON"
                                } else {
                                    if (isBangla) "ভয়েস নোটিফিকেশন বন্ধ হয়েছে" else "Voice notifications muted"
                                }
                            )
                        },
                        testTag = "map_voice_toggle_button"
                    )

                    val qualityBg = when (mapQualityMode) {
                        MapQualityMode.LOW -> Color(0xFF1E293B)
                        MapQualityMode.MEDIUM -> Color(0xFF0F2942)
                        MapQualityMode.HIGH -> Color(0xFF064E3B)
                    }
                    val qualityBorder = when (mapQualityMode) {
                        MapQualityMode.LOW -> Color(0xFFF59E0B)
                        MapQualityMode.MEDIUM -> Color(0xFF38BDF8)
                        MapQualityMode.HIGH -> Color(0xFF34D399)
                    }
                    Surface(
                        onClick = {
                            vibrateAction()
                            val next = mapQualityMode.next()
                            mapQualityMode = next
                            webViewRef?.evaluateJavascript(
                                "if (window.setMapQualityMode) { window.setMapQualityMode('${next.jsKey}'); }",
                                null
                            )
                            onShowMessage(
                                if (isBangla) "ম্যাপ মোড: ${next.label}" else "Map mode: ${next.label}"
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = qualityBg,
                        border = BorderStroke(width = 1.6.dp, color = qualityBorder),
                        shadowElevation = 5.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("map_quality_mode_btn")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = mapQualityMode.label,
                                color = Color.White,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (mapQualityMode == MapQualityMode.MEDIUM) 10.sp else 12.sp,
                                lineHeight = 13.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = mapQualityMode.dots,
                                color = qualityBorder,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.5.sp,
                                lineHeight = 9.5.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Top Floating Overlay Stack (Distance From You card + Live Voice Alert Banner)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(
                            start = 66.dp,
                            end = 66.dp,
                            top = if (selectedVehicle != null) 74.dp else 90.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AnimatedVisibility(
                        visible = selectedVehicle != null && showDeviceToVehicle,
                        enter = slideInVertically { -it } + fadeIn(),
                        exit = slideOutVertically { -it } + fadeOut()
                    ) {
                        selectedVehicle?.let { vehicle ->
                            DistanceFromYouCard(
                                userLocation = userDeviceLatLng,
                                vehicleLocation = vehicle.latitude to vehicle.longitude,
                                distanceUnit = distanceUnit,
                                gpsEnabled = deviceGpsEnabled,
                                isBangla = isBangla,
                                onDirectionsClick = {
                                    vibrateAction()
                                    val dest = "${vehicle.latitude},${vehicle.longitude}"
                                    val dirUri = userDeviceLatLng?.let { (uLat, uLng) ->
                                        Uri.parse("https://www.google.com/maps/dir/?api=1&origin=$uLat,$uLng&destination=$dest&travelmode=driving")
                                    } ?: Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$dest&travelmode=driving")
                                    val mapsIntent = Intent(Intent.ACTION_VIEW, dirUri).apply {
                                        setPackage("com.google.android.apps.maps")
                                    }
                                    val opened = runCatching {
                                        if (mapsIntent.resolveActivity(context.packageManager) != null) {
                                            context.startActivity(mapsIntent)
                                            true
                                        } else {
                                            false
                                        }
                                    }.getOrDefault(false)
                                    if (!opened) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, dirUri))
                                        }.onFailure {
                                            onShowMessage(
                                                if (isBangla) "দিকনির্দেশনার জন্য কোনো ম্যাপস অ্যাপ নেই"
                                                else "No maps app installed for directions"
                                            )
                                        }
                                    }
                                },
                                onDismiss = {
                                    vibrateAction()
                                    showDeviceToVehicle = false
                                    webViewRef?.evaluateJavascript(
                                        "if (window.focusVehicleById) { window.focusVehicleById(${vehicle.id}, ${vehicle.latitude}, ${vehicle.longitude}); }",
                                        null
                                    )
                                }
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = !liveVoiceBanner.isNullOrBlank(),
                        enter = slideInVertically { -it } + fadeIn(),
                        exit = slideOutVertically { -it } + fadeOut()
                    ) {
                        Surface(
                            onClick = {
                                val target = selectedVehicle
                                if (target != null && preferences.voiceAlertsEnabled) {
                                    vibrateAction()
                                    onAnnounceVehicle(target)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xEE131418),
                            border = BorderStroke(1.dp, MapRed.copy(alpha = 0.65f)),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = MapRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = liveVoiceBanner.orEmpty(),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onDismissVoiceBanner,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = if (isBangla) "বন্ধ করুন" else "Dismiss",
                                        tint = Color(0xFF9CA3AF),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Sheet + Floating Speedometer Dial for Selected Vehicle
                MapBoxAnimatedOverlay(
                    visible = selectedVehicle != null,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    selectedVehicle?.let { vehicle ->
                        val vehicleAlertCount = remember(alerts, vehicle.name) {
                            alerts.count { it.deviceName.equals(vehicle.name, ignoreCase = true) }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.Start
                        ) {
                            // Floating Speedometer Dial above bottom sheet when not fully expanded
                            AnimatedVisibility(visible = telemetryShutterState != TelemetryShutterState.Expanded) {
                                SpeedometerGaugeDial(
                                    speedValue = (vehicle.speedKmh * speedFactor).roundToInt(),
                                    unitLabel = speedUnitLabel,
                                    isMoving = vehicle.effectiveCategory == VehicleFilter.Moving,
                                    modifier = Modifier.padding(start = 12.dp, bottom = 10.dp)
                                )
                            }

                            VehicleLiveTelemetrySheet(
                                vehicle = vehicle,
                                alertBadgeCount = vehicleAlertCount,
                                distanceUnit = distanceUnit,
                                lastFleetSyncMillis = lastFleetSyncMillis,
                                maxExpandedBodyHeight = maxExpandedSheetBodyHeight,
                                shutterState = telemetryShutterState,
                                isBangla = isBangla,
                                onSetShutterState = { next ->
                                    if (next != telemetryShutterState) {
                                        vibrateAction()
                                        telemetryShutterState = next
                                    }
                                },
                                onPlayback = { vibrateAction(); onRequestPlayback(vehicle) },
                                onOpenAlerts = { vibrateAction(); showAlertsSheet = true },
                                onOpenLock = { vibrateAction(); showLockSheet = true },
                                onOpenSetting = { vibrateAction(); showEditSheet = true },
                                onEditOdometer = { vibrateAction(); showOdometerDialog = true },
                                onPayBill = { vibrateAction(); onPayBill(vehicle) },
                                onOpenSupport = { vibrateAction(); onOpenSupport(vehicle) },
                                onOpenCommands = { vibrateAction(); showCommandsSheet = true },
                                onOpenReports = { vibrateAction(); onOpenReports(vehicle) },
                                onEditSim = { vibrateAction(); showSimDialog = true },
                                onShowMessage = { msg -> vibrateAction(); onShowMessage(msg) }
                            )
                        }
                    }
                }
            }

            val showPortal = !isApiAuthenticated || mapViewMode == MapViewMode.WebPortal
            if (showPortal) {
                Box(
                    modifier = if (isVisible) Modifier.fillMaxSize() else Modifier.size(0.dp)
                ) {
                    PortalScreen(
                        isVisible = isVisible && showPortal,
                        preferences = preferences,
                        status = webStatus,
                        isOnline = isOnline,
                        commands = webCommands,
                        isApiAuthenticated = isApiAuthenticated,
                        pendingPortalUrl = pendingPortalUrl,
                        onConsumePendingPortalUrl = onConsumePendingPortalUrl,
                        pendingAutoLogin = pendingAutoLogin,
                        onConsumePendingAutoLogin = onConsumePendingAutoLogin,
                        onPortalApiHashCaptured = onPortalApiHashCaptured,
                        onSyncWebUserAgent = onSyncWebUserAgent,
                        onSignOut = onPortalSignOut,
                        onUpdateStatus = onUpdateWebStatus,
                        onToggleDesktopMode = onToggleDesktopMode,
                        onToggleFullscreen = onToggleFullscreen,
                        onOpenHome = onOpenHome,
                        onSwitchToDeviceGps = onSwitchToDeviceGps,
                        onShowMessage = onShowMessage,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    // Bottom Sheets & Dialogs matching Screenshots 2, 5, 6
    if (showAlertsSheet && selectedVehicle != null) {
        val currentRule = preferences.vehicleAlertRules[selectedVehicle.id] ?: VehicleAlertRule()
        AlertsForVehicleSheet(
            vehicle = selectedVehicle,
            currentRule = currentRule,
            isBangla = isBangla,
            onUpdateRule = { updated -> onUpdateVehicleAlertRule(selectedVehicle, updated) },
            onDismiss = { showAlertsSheet = false }
        )
    }

    if (showLockSheet && selectedVehicle != null) {
        EngineLockSheet(
            vehicle = selectedVehicle,
            isBangla = isBangla,
            onSendEngineCommand = onSendEngineCommand,
            onDismiss = { showLockSheet = false }
        )
    }

    if (showSpeedLimitSheet && selectedVehicle != null) {
        val currentLimit = preferences.vehicleAlertRules[selectedVehicle.id]?.speedLimitKmh ?: 0
        SpeedLimitSheet(
            vehicle = selectedVehicle,
            currentLimitKmh = currentLimit,
            isBangla = isBangla,
            onSaveSpeedLimit = onSaveVehicleSpeedLimit,
            onDismiss = { showSpeedLimitSheet = false }
        )
    }

    if (showEditSheet && selectedVehicle != null) {
        EditVehicleSheet(
            vehicle = selectedVehicle,
            isBangla = isBangla,
            onSave = { newName, iconType, customIconUri ->
                onUpdateVehicleDetails(selectedVehicle, newName, iconType, customIconUri)
                showEditSheet = false
            },
            onDismiss = { showEditSheet = false }
        )
    }

    if (showOdometerDialog && selectedVehicle != null) {
        EditOdometerDialog(
            vehicle = selectedVehicle,
            isBangla = isBangla,
            onSave = { km -> onUpdateVehicleOdometer(selectedVehicle, km) },
            onDismiss = { showOdometerDialog = false }
        )
    }

    if (showQuickSearchSheet) {
        VehicleQuickSearchSheet(
            vehicles = vehicles,
            isBangla = isBangla,
            onSelectVehicle = { v ->
                if (mapFilter != VehicleFilter.All && filteredMapVehicles.none { it.id == v.id }) {
                    mapFilter = VehicleFilter.All
                }
                selectedVehicleId = v.id
                telemetryShutterState = TelemetryShutterState.Collapsed
                showQuickSearchSheet = false
                if (v.latitude != 0.0 || v.longitude != 0.0) {
                    webViewRef?.evaluateJavascript(
                        "if (window.focusVehicleById) { window.focusVehicleById(${v.id}, ${v.latitude}, ${v.longitude}); }",
                        null
                    )
                }
            },
            onDismiss = { showQuickSearchSheet = false }
        )
    }

    if (showCommandsSheet && selectedVehicle != null) {
        TrackerCommandsSheet(
            vehicle = selectedVehicle,
            isBangla = isBangla,
            onSendCommand = onSendCustomCommand,
            onDismiss = { showCommandsSheet = false }
        )
    }

    if (showSimDialog && selectedVehicle != null) {
        EditSimDialog(
            vehicle = selectedVehicle,
            initialSim = selectedVehicle.simNumber,
            isBangla = isBangla,
            onSave = { sim -> onUpdateVehicleSimNumber(selectedVehicle, sim) },
            onDismiss = { showSimDialog = false }
        )
    }

    streetViewFallbackUrl?.let { svUrl ->
        StreetViewWebViewDialog(
            url = svUrl,
            vehicleName = selectedVehicle?.name ?: if (isBangla) "স্ট্রিট ভিউ" else "Street View",
            isBangla = isBangla,
            onDismiss = { streetViewFallbackUrl = null }
        )
    }

    shareLiveTarget?.let { liveTarget ->
        ShareLiveLocationSheet(
            target = liveTarget,
            isBangla = isBangla,
            onShowMessage = onShowMessage,
            onDismiss = { shareLiveTarget = null }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun StreetViewWebViewDialog(
    url: String,
    vehicleName: String,
    isBangla: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            shadowElevation = 10.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isBangla) "$vehicleName • স্ট্রিট ভিউ" else "$vehicleName • Street View",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MapNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = if (isBangla) "স্ট্রিট ভিউ বন্ধ করুন" else "Close Street View",
                            tint = MapNavy
                        )
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))
                val streetWebView = remember(url) {
                    runCatching {
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = object : android.webkit.WebViewClient() {
                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: android.webkit.RenderProcessGoneDetail?
                                ): Boolean {
                                    runCatching {
                                        view?.stopLoading()
                                        view?.loadUrl("about:blank")
                                        view?.destroy()
                                    }
                                    onDismiss()
                                    return true
                                }
                            }
                            loadUrl(url)
                        }
                    }.getOrNull()
                }
                if (streetWebView != null) {
                    DisposableEffect(streetWebView) {
                        onDispose {
                            runCatching {
                                streetWebView.stopLoading()
                                streetWebView.loadUrl("about:blank")
                                streetWebView.clearHistory()
                                streetWebView.removeAllViews()
                                (streetWebView.parent as? ViewGroup)?.removeView(streetWebView)
                                streetWebView.destroy()
                            }
                        }
                    }
                    AndroidView(
                        factory = { streetWebView },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isBangla) "স্ট্রিট ভিউ লোড করা যায়নি" else "Street View unavailable",
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MapBoxAnimatedOverlay(
    visible: Boolean,
    enter: androidx.compose.animation.EnterTransition,
    exit: androidx.compose.animation.ExitTransition,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = enter,
        exit = exit,
        modifier = modifier
    ) {
        content()
    }
}

@Composable
private fun SpeedometerGaugeDial(
    speedValue: Int,
    unitLabel: String,
    isMoving: Boolean,
    modifier: Modifier = Modifier
) {
    val targetProgress = (speedValue / 140f).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 480),
        label = "speedometer_arc_progress"
    )
    val animatedSpeed by animateIntAsState(
        targetValue = speedValue,
        animationSpec = tween(durationMillis = 480),
        label = "speedometer_digits"
    )
    val activeColor = if (isMoving) MapGreen else MapNavy
    val ringAlpha = if (isMoving) {
        val pulse = rememberInfiniteTransition(label = "speed_ring_pulse")
        pulse.animateFloat(
            initialValue = 0.85f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700),
                repeatMode = RepeatMode.Reverse
            ),
            label = "speed_ring_alpha"
        ).value
    } else {
        0f
    }

    Surface(
        shape = CircleShape,
        color = Color(0xFAFFFFFF),
        border = if (isMoving) BorderStroke(2.dp, MapGreen.copy(alpha = ringAlpha)) else null,
        shadowElevation = 6.dp,
        modifier = modifier.size(72.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                val strokeWidth = 4.dp.toPx()
                val arcSize = Size(size.width, size.height)
                drawArc(
                    color = Color(0xFFE2E8F0),
                    startAngle = 140f,
                    sweepAngle = 260f,
                    useCenter = false,
                    topLeft = Offset.Zero,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                if (animatedProgress > 0f) {
                    drawArc(
                        color = activeColor,
                        startAngle = 140f,
                        sweepAngle = 260f * animatedProgress,
                        useCenter = false,
                        topLeft = Offset.Zero,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = animatedSpeed.toString(),
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = if (isMoving) MapGreen else Color(0xFF0F172A),
                    lineHeight = 19.sp
                )
                Text(
                    text = unitLabel,
                    fontSize = 10.sp,
                    color = MutedText,
                    lineHeight = 11.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VehicleLiveTelemetrySheet(
    vehicle: FleetVehicle,
    alertBadgeCount: Int = 0,
    distanceUnit: String,
    lastFleetSyncMillis: Long,
    maxExpandedBodyHeight: Dp,
    shutterState: TelemetryShutterState,
    isBangla: Boolean = false,
    onSetShutterState: (TelemetryShutterState) -> Unit,
    onPlayback: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenLock: () -> Unit,
    onOpenSetting: () -> Unit,
    onEditOdometer: () -> Unit,
    onPayBill: () -> Unit,
    onOpenSupport: () -> Unit = {},
    onOpenCommands: () -> Unit = {},
    onOpenReports: () -> Unit = {},
    onEditSim: () -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val expanded = shutterState == TelemetryShutterState.Expanded
    val minimized = shutterState == TelemetryShutterState.Minimized
    val currentShutterState by rememberUpdatedState(shutterState)
    val isImperial = distanceUnit.equals("Imperial", ignoreCase = true)
    val factor = if (isImperial) 0.621371 else 1.0
    val distUnitLabel = if (isImperial) "Mi" else "Km"
    val distUnitLower = if (isImperial) "mi" else "km"
    val numberFormat = remember { NumberFormat.getNumberInstance(Locale.US) }
    val clipboardManager = LocalClipboardManager.current
    val density = LocalDensity.current
    val dragStepThresholdPx = with(density) { 18.dp.toPx() }
    val bodyScrollState = rememberScrollState()
    LaunchedEffect(expanded, vehicle.id) {
        if (expanded) {
            bodyScrollState.scrollTo(0)
        }
    }

    val expandedNestedScroll = remember(bodyScrollState, dragStepThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y > dragStepThresholdPx && bodyScrollState.value == 0 && currentShutterState == TelemetryShutterState.Expanded) {
                    onSetShutterState(TelemetryShutterState.Collapsed)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }
        }
    }

    val effectiveCategory = vehicle.effectiveCategory
    val isLiveMoving = effectiveCategory == VehicleFilter.Moving
    val statusColor = when (effectiveCategory) {
        VehicleFilter.Expired -> MapPurple
        VehicleFilter.Inactive -> Color(0xFF727F8F)
        VehicleFilter.Offline -> Color(0xFF838F9E)
        VehicleFilter.Moving -> MapGreen
        VehicleFilter.Idle -> MapAmber
        else -> MapRed
    }
    val targetSpeedDisplay = (vehicle.speedKmh * factor).roundToInt()
    val animatedSpeedDisplay by animateIntAsState(
        targetValue = targetSpeedDisplay,
        animationSpec = tween(durationMillis = 480),
        label = "sheet_speed_digits"
    )
    val durationOrSpeed = when {
        isLiveMoving -> "$animatedSpeedDisplay ${if (isImperial) "mph" else "km/h"}"
        else -> vehicle.stopDuration
    }
    val relativeSync = remember(vehicle.lastTime, isBangla) { formatRelativeSyncTime(vehicle.lastTime, isBangla) }
    val daysUntilExpiry = remember(vehicle.expirationDate) { computeDaysUntilExpiry(vehicle.expirationDate) }
    val validUntilFormatted = remember(vehicle.expirationDate, isBangla) { formatValidUntilDate(vehicle.expirationDate, isBangla) }
    val isLocked = vehicle.engineLocked == true
    val serverTimeFormatted = remember(vehicle.serverTime, lastFleetSyncMillis) {
        vehicle.serverTime.takeIf { it.isNotBlank() }?.let(::formatDeviceTime12h)
            ?: formatMillisTime12h(lastFleetSyncMillis.takeIf { it > 0L } ?: System.currentTimeMillis())
    }
    val extraSensors = remember(vehicle.sensors) {
        vehicle.sensors.filter { s ->
            val key = s.name.lowercase(Locale.US)
            val type = s.type.lowercase(Locale.US)
            val tag = s.tagName.lowercase(Locale.US)
            type != "acc" &&
                type != "ignition" &&
                tag != "acc" &&
                tag != "ignition" &&
                !key.contains("ignition") &&
                key != "acc"
        }
    }
    val sheetDotAlpha = if (isLiveMoving) {
        val pulse = rememberInfiniteTransition(label = "sheet_dot_${vehicle.id}")
        pulse.animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 550),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sheet_dot_alpha"
        ).value
    } else {
        1f
    }
    val statusHeadline = when (effectiveCategory) {
        VehicleFilter.Expired -> if (isBangla) "মেয়াদ শেষ" else "Expired"
        VehicleFilter.Inactive -> if (isBangla) "নিষ্ক্রিয়" else "Inactive"
        VehicleFilter.Offline -> if (isBangla) "অফলাইন" else "Offline"
        VehicleFilter.Moving -> if (isBangla) "চলছে ($durationOrSpeed)" else "Running ($durationOrSpeed)"
        VehicleFilter.Idle -> if (isBangla) "ইঞ্জিন চালু (দাঁড়ানো)" else "Idle"
        else -> if (isBangla) "গাড়ি বন্ধ (দাঁড়িয়ে আছে)" else "Stopped"
    }

    var dragAccumulator by remember { mutableFloatStateOf(0f) }
    var handledDragGesture by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(topStart = if (minimized) 20.dp else 24.dp, topEnd = if (minimized) 20.dp else 24.dp),
        color = Color.White,
        shadowElevation = 14.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = if (minimized) 4.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (minimized) 2.dp else 12.dp)
        ) {
            // Draggable & clickable top header (handle + peek strip or quick tiles + status/address)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(dragStepThresholdPx) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragAccumulator = 0f
                                handledDragGesture = false
                            },
                            onDragCancel = {
                                dragAccumulator = 0f
                                handledDragGesture = false
                            },
                            onDragEnd = {
                                dragAccumulator = 0f
                                handledDragGesture = false
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                if (handledDragGesture) return@detectVerticalDragGestures
                                dragAccumulator += dragAmount
                                when {
                                    dragAccumulator < -dragStepThresholdPx -> {
                                        handledDragGesture = true
                                        when (currentShutterState) {
                                            TelemetryShutterState.Minimized -> onSetShutterState(TelemetryShutterState.Collapsed)
                                            TelemetryShutterState.Collapsed -> onSetShutterState(TelemetryShutterState.Expanded)
                                            TelemetryShutterState.Expanded -> Unit
                                        }
                                    }
                                    dragAccumulator > dragStepThresholdPx -> {
                                        handledDragGesture = true
                                        when (currentShutterState) {
                                            TelemetryShutterState.Expanded -> onSetShutterState(TelemetryShutterState.Collapsed)
                                            TelemetryShutterState.Collapsed -> onSetShutterState(TelemetryShutterState.Minimized)
                                            TelemetryShutterState.Minimized -> Unit
                                        }
                                    }
                                }
                            }
                        )
                    }
                    .testTag("telemetry_sheet_header"),
                verticalArrangement = Arrangement.spacedBy(if (minimized) 2.dp else 12.dp)
            ) {
                // Drag / tap handle bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 24.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            when (currentShutterState) {
                                TelemetryShutterState.Minimized -> onSetShutterState(TelemetryShutterState.Collapsed)
                                TelemetryShutterState.Collapsed -> onSetShutterState(TelemetryShutterState.Minimized)
                                TelemetryShutterState.Expanded -> onSetShutterState(TelemetryShutterState.Collapsed)
                            }
                        }
                        .padding(vertical = 6.dp)
                        .testTag("telemetry_sheet_handle"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF94A3B8))
                    )
                }

                // Tucked-away compact peek strip when Minimized
                AnimatedVisibility(visible = minimized) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSetShutterState(TelemetryShutterState.Collapsed) }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("telemetry_minimized_bar"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .alpha(sheetDotAlpha)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusHeadline,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = statusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!isLiveMoving && durationOrSpeed.isNotBlank() && durationOrSpeed != "—") {
                                Text(
                                    text = "• $durationOrSpeed",
                                    fontSize = 12.5.sp,
                                    color = MutedText,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFECFDF5)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowUp,
                                    contentDescription = if (isBangla) "সাটার উপরে তুলুন" else "Pull shutter up",
                                    tint = MapGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isBangla) "উপরে তুলুন" else "Open",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = MapGreen
                                )
                            }
                        }
                    }
                }

                // Normal / Expanded header (4 colored tiles + status + address)
                AnimatedVisibility(visible = !minimized) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 4 Colored Action Tiles matching Screenshots 1 & 3
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            QuickActionTile(
                                label = if (isBangla) "প্লেব্যাক" else "Play back",
                                icon = AppIcons.PlayArrow,
                                bgColor = MapBlue,
                                onClick = onPlayback,
                                testTag = "sheet_action_playback"
                            )
                            QuickActionTile(
                                label = if (isBangla) "অ্যালার্ট" else "Alert",
                                icon = Icons.Filled.Notifications,
                                bgColor = MapAmber,
                                badgeCount = alertBadgeCount,
                                onClick = onOpenAlerts,
                                testTag = "sheet_action_alert"
                            )
                            QuickActionTile(
                                label = if (isBangla) "লক" else "Lock",
                                icon = AppIcons.Lock,
                                bgColor = MapRed,
                                onClick = onOpenLock,
                                testTag = "sheet_action_lock"
                            )
                            QuickActionTile(
                                label = if (isBangla) "সেটিংস" else "Setting",
                                icon = AppIcons.Settings,
                                bgColor = MapSlate,
                                onClick = onOpenSetting,
                                testTag = "sheet_action_setting"
                            )
                        }

                        HorizontalDivider(color = Color(0xFFEFF2F6))

                        // Status line + address (clickable to toggle expand/collapse) + quick minimize button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        onSetShutterState(
                                            if (expanded) TelemetryShutterState.Collapsed else TelemetryShutterState.Expanded
                                        )
                                    },
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.align(Alignment.CenterVertically),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .alpha(sheetDotAlpha)
                                                .clip(CircleShape)
                                                .background(statusColor)
                                        )
                                        Text(
                                            text = statusHeadline,
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.5.sp,
                                            color = statusColor
                                        )
                                    }
                                    if (!isLiveMoving && durationOrSpeed.isNotBlank() && durationOrSpeed != "—") {
                                        Text(
                                            text = "• $durationOrSpeed",
                                            fontSize = 13.sp,
                                            color = MutedText,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                    }
                                    if (relativeSync.isNotBlank()) {
                                        Text(
                                            text = "• $relativeSync",
                                            fontSize = 13.sp,
                                            color = MutedText,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                    }
                                }

                                val sheetAddress = GpswoxApiClient.sanitizeAddressForDisplay(vehicle.address)
                                    ?: if (vehicle.latitude != 0.0 || vehicle.longitude != 0.0) {
                                        if (isBangla) stringResource(R.string.vehicle_location_resolving_bn) else stringResource(R.string.vehicle_location_resolving_en)
                                    } else {
                                        if (isBangla) stringResource(R.string.vehicle_location_unavailable_bn) else stringResource(R.string.vehicle_location_unavailable_en)
                                    }
                                Text(
                                    text = sheetAddress,
                                    fontSize = 13.5.sp,
                                    lineHeight = 18.sp,
                                    color = Color(0xFF475569),
                                    maxLines = if (expanded) 3 else 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Surface(
                                onClick = {
                                    onSetShutterState(
                                        if (expanded) TelemetryShutterState.Collapsed else TelemetryShutterState.Minimized
                                    )
                                },
                                shape = CircleShape,
                                color = Color(0xFFF1F5F9),
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                                    .testTag("telemetry_shutter_minimize_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = if (expanded) {
                                            if (isBangla) "সাটার ছোট করুন" else "Collapse shutter"
                                        } else {
                                            if (isBangla) "সাটার নিচে নামান" else "Minimize shutter"
                                        },
                                        tint = MapNavy,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxExpandedBodyHeight)
                        .nestedScroll(expandedNestedScroll)
                        .verticalScroll(bodyScrollState)
                        .padding(bottom = 8.dp)
                        .testTag("telemetry_expanded_scroll"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Expiration Warning Banner matching 3-day Pay vs Support rule
                    if (daysUntilExpiry != null && daysUntilExpiry <= 30) {
                        val isPast = daysUntilExpiry < 0
                        val showPay = isPast || daysUntilExpiry <= 3L
                        val expLabel = when {
                            isPast -> if (isBangla) "${-daysUntilExpiry} দিন আগে মেয়াদ শেষ হয়েছে" else "Expired ${-daysUntilExpiry} days ago"
                            daysUntilExpiry == 0L -> if (isBangla) "আজ মেয়াদ শেষ হবে" else "Expires today"
                            daysUntilExpiry == 1L -> if (isBangla) "১ দিনের মধ্যে মেয়াদ শেষ হবে" else "Expires in 1 day"
                            else -> if (isBangla) "$daysUntilExpiry দিনের মধ্যে মেয়াদ শেষ হবে" else "Expires in $daysUntilExpiry days"
                        }
                        Surface(
                            onClick = if (showPay) onPayBill else onOpenSupport,
                            shape = RoundedCornerShape(12.dp),
                            color = if (isPast) Color(0xFFFEE2E2) else Color(0xFFFDF2DF),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sheet_expiry_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = AppIcons.WarningAmber,
                                    contentDescription = null,
                                    tint = if (isPast) MapRed else Color(0xFF8A5A00),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = expLabel,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isPast) MapRed else Color(0xFF7C5100),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (showPay) {
                                        if (isBangla) "পেমেন্ট" else "Pay"
                                    } else {
                                        if (isBangla) "সাপোর্ট" else "Support"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (showPay) {
                                        if (isPast) MapRed else Color(0xFF7C5100)
                                    } else {
                                        Color(0xFF0F766E)
                                    }
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = if (showPay) {
                                        if (isPast) MapRed else Color(0xFF7C5100)
                                    } else {
                                        Color(0xFF0F766E)
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // 2x3 Telemetry Grid matching Screenshot 1 (WA0048)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TelemetryGridCell(
                                label = "ACC",
                                value = if (vehicle.ignitionOn == true) {
                                    if (isBangla) "চালু" else "On"
                                } else {
                                    if (isBangla) "বন্ধ" else "Off"
                                },
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryGridCell(
                                label = if (isBangla) "গাড়ির ব্যাটারি" else "Car battery",
                                value = vehicle.carBatteryLabel.ifBlank {
                                    if (isBangla) "সংযুক্ত" else "Connected"
                                },
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryGridCell(
                                label = if (isBangla) "ডিভাইস ব্যাটারি" else "Device battery",
                                value = vehicle.deviceBatteryPercent.ifBlank { "100%" },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val todayVal = (vehicle.todayMileageKm ?: 0.0) * factor
                            TelemetryGridCell(
                                label = if (isBangla) "আজকে" else "Today",
                                value = String.format(Locale.US, "%.2f %s", todayVal, distUnitLabel),
                                modifier = Modifier.weight(1f)
                            )
                            val odoStr = vehicle.totalKm?.let {
                                "${numberFormat.format((it * factor).roundToInt())} $distUnitLower"
                            } ?: "0 $distUnitLower"
                            TelemetryGridCell(
                                label = if (isBangla) "ওডোমিটার" else "Odometer",
                                value = odoStr,
                                showEditIcon = true,
                                editContentDescription = if (isBangla) "ওডোমিটার এডিট করুন" else "Edit odometer",
                                onClick = onEditOdometer,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sheet_odometer_cell")
                            )
                            TelemetryGridCell(
                                label = if (isBangla) "মেয়াদ" else "Valid until",
                                value = validUntilFormatted,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Engine lock + Device time + Server time container
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CardSoftBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenLock)
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("sheet_engine_lock_row"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isBangla) "ইঞ্জিন লক" else "Engine lock",
                                    fontSize = 14.5.sp,
                                    color = MutedText
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isLocked) AppIcons.Lock else AppIcons.LockOpen,
                                        contentDescription = null,
                                        tint = if (isLocked) MapRed else MapGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isLocked) {
                                            if (isBangla) "লক করা" else "Locked"
                                        } else {
                                            if (isBangla) "আনলক" else "Unlocked"
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.5.sp,
                                        color = if (isLocked) MapRed else MapGreen
                                    )
                                }
                            }

                            HorizontalDivider(
                                color = Color(0xFFE3E8EF),
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isBangla) "ডিভাইস সময়" else "Device time",
                                    fontSize = 14.5.sp,
                                    color = MutedText
                                )
                                Text(
                                    text = formatDeviceTime12h(vehicle.lastTime),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF111827),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            HorizontalDivider(
                                color = Color(0xFFE3E8EF),
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("sheet_server_time_row"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isBangla) "সার্ভার সময়" else "Server time",
                                    fontSize = 14.5.sp,
                                    color = MutedText
                                )
                                Text(
                                    text = serverTimeFormatted,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF111827),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // 3 Shortcut Action Cards: Tracker commands | Reports | Renewal
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SheetShortcutCard(
                            label = if (isBangla) "ট্র্যাকার\nকমান্ড" else "Tracker\ncommands",
                            icon = AppIcons.Dns,
                            onClick = onOpenCommands,
                            testTag = "sheet_shortcut_commands",
                            modifier = Modifier.weight(1f)
                        )
                        SheetShortcutCard(
                            label = if (isBangla) "রিপোর্ট" else "Reports",
                            icon = AppIcons.Description,
                            onClick = onOpenReports,
                            testTag = "sheet_shortcut_reports",
                            modifier = Modifier.weight(1f)
                        )
                        SheetShortcutCard(
                            label = if (isBangla) "রিনিউয়াল" else "Renewal",
                            icon = AppIcons.CreditCard,
                            onClick = onPayBill,
                            testTag = "sheet_shortcut_renewal",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Sensors Section (Ignition + any additional sensors)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isBangla) "সেন্সর" else "Sensors",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF475569)
                        )
                        val sensorItems = buildList {
                            val ignTitle = if (isBangla) "ইগনিশন" else "Ignition"
                            val ignState = if (vehicle.ignitionOn == true) {
                                if (isBangla) "চালু" else "On"
                            } else {
                                if (isBangla) "বন্ধ" else "Off"
                            }
                            add(ignTitle to ignState)
                            extraSensors.take(5).forEach { sensor ->
                                add(sensor.name to sensor.formattedValue.ifBlank { "—" })
                            }
                        }
                        sensorItems.chunked(2).forEachIndexed { rowIdx, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEachIndexed { colIdx, (sensorName, sensorVal) ->
                                    val isIgnitionCard = rowIdx == 0 && colIdx == 0
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = CardSoftBg,
                                        modifier = Modifier
                                            .weight(1f)
                                            .then(
                                                if (isIgnitionCard) Modifier.testTag("sheet_sensor_ignition")
                                                else Modifier
                                            )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = sensorName,
                                                fontSize = 13.sp,
                                                color = MutedText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = sensorVal,
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = when {
                                                    isIgnitionCard && vehicle.ignitionOn == true -> Color(0xFF15803D)
                                                    isIgnitionCard -> MapRed
                                                    else -> Color(0xFF111827)
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Tracker Section (IMEI with Copy + SIM with Add/Edit)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isBangla) "ট্র্যাকার" else "Tracker",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF475569)
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CardSoftBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "IMEI",
                                        fontSize = 14.5.sp,
                                        color = MutedText
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = vehicle.imei.ifBlank { "—" },
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = Color(0xFF111827),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        IconButton(
                                            onClick = {
                                                val imeiValue = vehicle.imei.trim()
                                                if (imeiValue.isNotBlank()) {
                                                    clipboardManager.setText(AnnotatedString(imeiValue))
                                                    onShowMessage(
                                                        if (isBangla) "IMEI কপি হয়েছে: $imeiValue"
                                                        else "IMEI copied: $imeiValue"
                                                    )
                                                } else {
                                                    onShowMessage(
                                                        if (isBangla) "IMEI পাওয়া যায়নি"
                                                        else "IMEI unavailable"
                                                    )
                                                }
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("sheet_copy_imei_button")
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.ContentCopy,
                                                contentDescription = if (isBangla) "IMEI কপি করুন" else "Copy IMEI",
                                                tint = MutedText,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(
                                    color = Color(0xFFE3E8EF),
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isBangla) "সিম" else "SIM",
                                        fontSize = 14.5.sp,
                                        color = MutedText
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        if (vehicle.simNumber.isNotBlank()) {
                                            Text(
                                                text = vehicle.simNumber,
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.5.sp,
                                                color = Color(0xFF111827),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            IconButton(
                                                onClick = {
                                                    val simValue = vehicle.simNumber.trim()
                                                    clipboardManager.setText(AnnotatedString(simValue))
                                                    onShowMessage(
                                                        if (isBangla) "সিম কপি হয়েছে: $simValue"
                                                        else "SIM copied: $simValue"
                                                    )
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("sheet_copy_sim_button")
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.ContentCopy,
                                                    contentDescription = if (isBangla) "সিম কপি করুন" else "Copy SIM",
                                                    tint = MutedText,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = onEditSim,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("sheet_sim_action_button")
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFFFDE8E8)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = AppIcons.Edit,
                                                        contentDescription = if (isBangla) "সিম এডিট করুন" else "Edit SIM",
                                                        tint = MapRed,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable(onClick = onEditSim)
                                                    .padding(horizontal = 6.dp)
                                                    .testTag("sheet_sim_action_button"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = Color(0xFFE7ECF2)
                                                ) {
                                                    Text(
                                                        text = if (isBangla) "যোগ করুন" else "Add",
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 13.5.sp,
                                                        color = Color(0xFF111827),
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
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
    }
}

@Composable
private fun SheetShortcutCard(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = CardSoftBg,
        modifier = modifier
            .heightIn(min = 84.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label.replace('\n', ' '),
                tint = MapRed,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                color = Color(0xFF1E293B),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    bgColor: Color,
    onClick: () -> Unit,
    testTag: String,
    badgeCount: Int = 0
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box {
            Surface(
                onClick = onClick,
                shape = RoundedCornerShape(14.dp),
                color = bgColor,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .size(54.dp)
                    .testTag(testTag)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = Color.White,
                        modifier = Modifier.size(25.dp)
                    )
                }
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 5.dp, y = (-5).dp)
                        .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0F172A))
                        .padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = Color.White
                    )
                }
            }
        }
        Text(
            text = label,
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp,
            color = Color(0xFF1E293B),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TelemetryGridCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    showEditIcon: Boolean = false,
    editContentDescription: String = "Edit odometer",
    onClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CardSoftBg,
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    color = MutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color(0xFF111827),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showEditIcon) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF6E4E7)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Edit,
                        contentDescription = editContentDescription,
                        tint = Color(0xFF9F1D24),
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

private fun formatRelativeSyncTime(rawLastTime: String, isBangla: Boolean = false): String {
    val parsed = parseServerTimestamp(rawLastTime) ?: return ""
    val diffSec = ((System.currentTimeMillis() - parsed.time) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> if (isBangla) "এইমাত্র" else "Just now"
        diffSec < 3600 -> if (isBangla) "${diffSec / 60} মিনিট আগে" else "${diffSec / 60} min ago"
        diffSec < 86_400 -> if (isBangla) "${diffSec / 3600} ঘণ্টা আগে" else "${diffSec / 3600} hr ago"
        else -> if (isBangla) "${diffSec / 86_400} দিন আগে" else "${diffSec / 86_400} d ago"
    }
}

private fun formatDeviceTime12h(rawLastTime: String): String {
    val parsed = parseServerTimestamp(rawLastTime) ?: return rawLastTime
    return GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd h:mm:ss a").format(parsed)
}

private fun formatMillisTime12h(millis: Long): String {
    return GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd h:mm:ss a").format(Date(millis))
}

private val SERVER_TIME_PATTERNS = listOf(
    "yyyy-MM-dd HH:mm:ss",
    "dd-MM-yyyy HH:mm:ss",
    "yyyy/MM/dd HH:mm:ss",
    "dd/MM/yyyy HH:mm:ss",
    "yyyy-MM-dd'T'HH:mm:ss"
)

private fun parseServerTimestamp(raw: String): Date? {
    val trimmed = raw.trim()
    if (trimmed.isBlank() || trimmed == "—") return null
    for (p in SERVER_TIME_PATTERNS) {
        val dt = runCatching { GpswoxApiClient.getThreadLocalDateFormat(p).parse(trimmed) }.getOrNull()
        if (dt != null && dt.time >= 1_500_000_000_000L) return dt
    }
    return null
}

private fun computeDaysUntilExpiry(rawDate: String?): Long? {
    val trimmed = rawDate?.trim().orEmpty()
    if (trimmed.isBlank() || trimmed.startsWith("0000-00-00") || trimmed.equals("never", true)) return null
    val datePart = trimmed.substringBefore("T").substringBefore(" ").trim()
    val fmt = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd")
    val expDate = runCatching { fmt.parse(datePart) }.getOrNull() ?: return null
    val todayStr = fmt.format(Date())
    val todayDate = runCatching { fmt.parse(todayStr) }.getOrNull() ?: return null
    return TimeUnit.MILLISECONDS.toDays(expDate.time - todayDate.time)
}

private fun formatValidUntilDate(rawDate: String?, isBangla: Boolean = false): String {
    val trimmed = rawDate?.trim().orEmpty()
    if (trimmed.isBlank() || trimmed.startsWith("0000-00-00") || trimmed.equals("never", true)) {
        return if (isBangla) "সক্রিয়" else "Active"
    }
    val datePart = trimmed.substringBefore("T").substringBefore(" ").trim()
    val inFmt = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd")
    val outFmt = GpswoxApiClient.getThreadLocalDateFormat("dd-MM-yyyy")
    val parsed = runCatching { inFmt.parse(datePart) }.getOrNull()
    return if (parsed != null) outFmt.format(parsed) else datePart
}

@Composable
private fun MapFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    containerColor: Color,
    icon: ImageVector?,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) containerColor else containerColor.copy(alpha = 0.90f),
        border = if (selected) BorderStroke(2.dp, Color.White) else null,
        shadowElevation = 4.dp,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = "$label  $count",
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = Color.White
            )
        }
    }
}

@Composable
private fun MapActionCircleButton(
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    onClick: () -> Unit,
    testTag: String,
    iconTint: Color = Color.White,
    border: BorderStroke? = null
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        border = border,
        shadowElevation = 5.dp,
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun FleetCarMapWebView(
    isVisible: Boolean,
    vehicles: List<FleetVehicle>,
    geofences: List<FleetGeofence>,
    showGeofences: Boolean,
    focusGeofencesPending: Boolean,
    onConsumeFocusGeofences: () -> Unit,
    fitAllPending: Boolean,
    onConsumeFitAll: () -> Unit,
    hasBottomSheet: Boolean,
    trafficEnabled: Boolean,
    vehicleTrails: Map<Long, List<Pair<Double, Double>>>,
    focusedVehicleId: Long?,
    userComparisonLocation: Pair<Double, Double>? = null,
    userComparisonFitSeq: Int = 0,
    chase3DEnabled: Boolean = false,
    qualityModeKey: String = "high",
    layerIndex: Int,
    isBangla: Boolean = false,
    onWebViewReady: (WebView) -> Unit,
    onMapRotationChanged: (Int) -> Unit = {},
    onVehicleTapped: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pageFinished by remember { mutableStateOf(false) }
    var webViewRecreateKey by remember { mutableIntStateOf(0) }
    var webViewAlive by remember(webViewRecreateKey) { mutableStateOf(true) }
    val sentSpriteKeys = remember(webViewRecreateKey) { HashSet<String>() }
    val sentChaseKeys = remember(webViewRecreateKey) { HashSet<String>() }
    var lastDispatchedFleetSig by remember(webViewRecreateKey) { mutableStateOf<Long?>(null) }

    val mapWebView = remember(webViewRecreateKey) {
        runCatching {
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setLayerType(android.view.View.LAYER_TYPE_NONE, null)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                com.example.ui.components.WebViewSecurityHelper.hardenWebSettings(settings, allowGeolocation = false)
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?
                    ): Boolean {
                        val scheme = request?.url?.scheme?.lowercase().orEmpty()
                        return scheme != "http" && scheme != "https"
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (webViewAlive) {
                            pageFinished = true
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: android.webkit.RenderProcessGoneDetail?
                    ): Boolean {
                        android.util.Log.w("FleetCarMapWebView", "WebView renderer gone; recreating cleanly")
                        webViewAlive = false
                        pageFinished = false
                        runCatching {
                            view?.stopLoading()
                            view?.removeAllViews()
                            (view?.parent as? ViewGroup)?.removeView(view)
                            view?.destroy()
                        }
                        sentSpriteKeys.clear()
                        lastDispatchedFleetSig = null
                        webViewRecreateKey += 1
                        return true
                    }
                }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onSelectVehicle(id: Long) {
                            if (id > 0L) {
                                post { onVehicleTapped(id) }
                            }
                        }

                        @JavascriptInterface
                        fun onMapRotationChanged(deg: Int) {
                            post { onMapRotationChanged(((deg % 360) + 360) % 360) }
                        }
                    },
                    "AndroidMapBridge"
                )
                loadDataWithBaseURL(
                    "https://moveongps.com",
                    buildCarFleetLeafletHtml(),
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }.getOrNull()
    }

    if (mapWebView == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFFE8EEF5))
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isBangla) {
                    "এই ডিভাইসে ম্যাপ ভিউ এখন উপলব্ধ নয়। অনুগ্রহ করে Android System WebView চালু আছে কিনা যাচাই করুন।"
                } else {
                    "Map view is currently unavailable on this device. Please ensure Android System WebView is enabled."
                },
                color = Color(0xFF475569),
                textAlign = TextAlign.Center
            )
        }
        return
    }

    LaunchedEffect(mapWebView, webViewAlive) {
        if (webViewAlive) {
            onWebViewReady(mapWebView)
        }
    }

    DisposableEffect(mapWebView) {
        onDispose {
            val wasAlive = webViewAlive
            webViewAlive = false
            pageFinished = false
            if (wasAlive) {
                runCatching {
                    mapWebView.evaluateJavascript("if (window.setMapPaused) { window.setMapPaused(true); }", null)
                    mapWebView.onPause()
                    mapWebView.stopLoading()
                    mapWebView.loadUrl("about:blank")
                    mapWebView.clearHistory()
                    mapWebView.removeAllViews()
                    (mapWebView.parent as? ViewGroup)?.removeView(mapWebView)
                    mapWebView.destroy()
                }
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive) {
        if (!pageFinished || !webViewAlive) return@LaunchedEffect
    }

    LaunchedEffect(pageFinished, webViewAlive, isVisible, mapWebView) {
        if (!webViewAlive) return@LaunchedEffect
        runCatching {
            if (isVisible) mapWebView.onResume() else mapWebView.onPause()
        }
        if (pageFinished && webViewAlive) {
            runCatching {
                mapWebView.evaluateJavascript(
                    "if (window.setMapPaused) { window.setMapPaused(${!isVisible}); }",
                    null
                )
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, layerIndex, trafficEnabled) {
        if (pageFinished && webViewAlive) {
            runCatching {
                mapWebView.evaluateJavascript(
                    "if (window.setMapLayer) { window.setMapLayer($layerIndex, $trafficEnabled); }",
                    null
                )
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, chase3DEnabled, webViewRecreateKey) {
        if (pageFinished && webViewAlive) {
            runCatching {
                mapWebView.evaluateJavascript(
                    "if (window.set3DChaseEnabled) { window.set3DChaseEnabled($chase3DEnabled); }",
                    null
                )
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, qualityModeKey, webViewRecreateKey) {
        if (pageFinished && webViewAlive) {
            runCatching {
                mapWebView.evaluateJavascript(
                    "if (window.setMapQualityMode) { window.setMapQualityMode('$qualityModeKey'); }",
                    null
                )
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, isVisible, userComparisonLocation, userComparisonFitSeq, hasBottomSheet, focusedVehicleId) {
        if (!pageFinished || !webViewAlive || !isVisible) return@LaunchedEffect
        val loc = userComparisonLocation
        runCatching {
            if (loc != null) {
                mapWebView.evaluateJavascript(
                    "if (window.setUserComparisonLocation) { window.setUserComparisonLocation(${loc.first}, ${loc.second}, true, $hasBottomSheet, $userComparisonFitSeq); }",
                    null
                )
            } else {
                mapWebView.evaluateJavascript(
                    "if (window.clearUserComparisonLocation) { window.clearUserComparisonLocation(); }",
                    null
                )
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, isVisible, showGeofences, geofences, focusGeofencesPending, hasBottomSheet) {
        if (!pageFinished || !webViewAlive || !isVisible) return@LaunchedEffect
        val quoted = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val arr = JSONArray()
            if (showGeofences) {
                geofences.filter {
                    (it.centerLat != null && it.centerLng != null) || it.coordinates.size >= 3
                }.forEach { gf ->
                    arr.put(JSONObject().apply {
                        put("id", gf.id)
                        put("name", gf.name)
                        if (gf.centerLat != null && gf.centerLng != null) {
                            put("lat", gf.centerLat)
                            put("lng", gf.centerLng)
                        }
                        if (gf.radiusMeters != null) {
                            put("radius", gf.radiusMeters)
                        }
                        put("coords", JSONArray().apply {
                            gf.coordinates.forEach { pt ->
                                put(JSONArray().put(pt.lat).put(pt.lng))
                            }
                        })
                        put("color", gf.colorHex.ifBlank { "#DC2626" })
                    })
                }
            }
            JSONObject.quote(arr.toString())
        }
        val shouldFocus = showGeofences && focusGeofencesPending && geofences.isNotEmpty()
        if (webViewAlive) {
            runCatching {
                mapWebView.evaluateJavascript(
                    "if (window.updateGeofences) { window.updateGeofences($quoted, $shouldFocus, $hasBottomSheet); }",
                    null
                )
            }
        }
        if (shouldFocus) {
            onConsumeFocusGeofences()
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, isVisible, vehicles, vehicleTrails, focusedVehicleId, fitAllPending, webViewRecreateKey) {
        if (!pageFinished || !webViewAlive || !isVisible) return@LaunchedEffect
        val knownKeysSnapshot = sentSpriteKeys.toHashSet()
        val knownChaseSnapshot = sentChaseKeys.toHashSet()
        val payload = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val sig = PerformanceUtils.computeVehicleDiffSignature(vehicles, focusedVehicleId, vehicleTrails)
            if (sig == lastDispatchedFleetSig && !fitAllPending) {
                return@withContext null
            }
            val array = JSONArray()
            val newSprites = JSONObject()
            val addedKeys = ArrayList<String>()
            val newChaseSprites = JSONObject()
            val addedChaseKeys = ArrayList<String>()
            vehicles.filter { it.latitude != 0.0 || it.longitude != 0.0 }.forEach { v ->
                val statusKey = when (v.effectiveCategory) {
                    VehicleFilter.Moving -> "moving"
                    VehicleFilter.Idle -> "idle"
                    VehicleFilter.Stopped -> "stopped"
                    VehicleFilter.Offline -> "offline"
                    VehicleFilter.Expired -> "expired"
                    VehicleFilter.Inactive, VehicleFilter.All -> "inactive"
                }
                val spriteStatusKey = statusKey
                val colorHex = when (v.effectiveCategory) {
                    VehicleFilter.Expired -> "#8B5CF6"
                    VehicleFilter.Inactive -> "#727F8F"
                    VehicleFilter.Offline -> "#838F9E"
                    VehicleFilter.Moving -> "#16A34A"
                    VehicleFilter.Idle -> "#F29915"
                    else -> "#DC2626"
                }
                val trailArray = JSONArray()
                vehicleTrails[v.id]?.forEach { (tLat, tLng) ->
                    trailArray.put(JSONArray().apply {
                        put(tLat)
                        put(tLng)
                    })
                }
                val spriteKey = VehicleSpriteRenderer.resolveMapSpriteKey(
                    iconTypeKey = v.iconTypeKey,
                    statusKey = spriteStatusKey,
                    customIconDataUri = v.customIconDataUri
                )
                var topSpriteUri: String? = null
                if (!knownKeysSnapshot.contains(spriteKey) && !newSprites.has(spriteKey)) {
                    topSpriteUri = VehicleSpriteRenderer.getCompactMapSpriteUri(
                        iconTypeKey = v.iconTypeKey,
                        statusKey = spriteStatusKey,
                        customIconDataUri = v.customIconDataUri
                    )
                    newSprites.put(spriteKey, topSpriteUri)
                    addedKeys.add(spriteKey)
                }
                val chaseSpriteKey = VehicleSpriteRenderer.resolveChaseSpriteKey(
                    iconTypeKey = v.iconTypeKey,
                    statusKey = spriteStatusKey,
                    customIconDataUri = v.customIconDataUri
                )
                if (!knownChaseSnapshot.contains(chaseSpriteKey) && !newChaseSprites.has(chaseSpriteKey)) {
                    val chaseUri = VehicleSpriteRenderer.getCompactChaseSpriteUri(
                        iconTypeKey = v.iconTypeKey,
                        statusKey = spriteStatusKey,
                        customIconDataUri = v.customIconDataUri
                    )
                    val resolvedTopUri = topSpriteUri ?: VehicleSpriteRenderer.getCompactMapSpriteUri(
                        iconTypeKey = v.iconTypeKey,
                        statusKey = spriteStatusKey,
                        customIconDataUri = v.customIconDataUri
                    )
                    // Only ship a separate chase sprite across the JS bridge when it actually differs
                    if (chaseUri != resolvedTopUri) {
                        newChaseSprites.put(chaseSpriteKey, chaseUri)
                        addedChaseKeys.add(chaseSpriteKey)
                    }
                }
                array.put(
                    JSONObject().apply {
                        put("id", v.id)
                        put("name", v.name)
                        put("lat", v.latitude)
                        put("lng", v.longitude)
                        put("course", v.courseDegrees.toDouble())
                        put("speed", v.speedKmh)
                        put("status", statusKey)
                        put("visualStatus", spriteStatusKey)
                        put("iconType", v.iconTypeKey)
                        put("spriteKey", spriteKey)
                        put("chaseSpriteKey", chaseSpriteKey)
                        put("color", colorHex)
                        put("ignition", if (v.ignitionOn == true) "On" else "Off")
                        put("address", GpswoxApiClient.sanitizeAddressForDisplay(v.address).orEmpty())
                        put("todayKm", v.todayMileageKm?.let { String.format(Locale.US, "%.2f km", it) } ?: "0.00 km")
                        put("focused", v.id == focusedVehicleId)
                        put("trail", trailArray)
                    }
                )
            }
            val newSpritesQuoted = if (newSprites.length() > 0) JSONObject.quote(newSprites.toString()) else null
            val newChaseQuoted = if (newChaseSprites.length() > 0) JSONObject.quote(newChaseSprites.toString()) else null
            listOf(sig, newSpritesQuoted, addedKeys, newChaseQuoted, addedChaseKeys, JSONObject.quote(array.toString()))
        }
        if (payload != null && webViewAlive) {
            val sig = payload[0] as Long
            val newSpritesQuoted = payload[1] as String?
            @Suppress("UNCHECKED_CAST")
            val addedKeys = payload[2] as List<String>
            val newChaseQuoted = payload[3] as String?
            @Suppress("UNCHECKED_CAST")
            val addedChaseKeys = payload[4] as List<String>
            val vehiclesQuoted = payload[5] as String
            if (sig != lastDispatchedFleetSig) {
                lastDispatchedFleetSig = sig
                if (newSpritesQuoted != null) {
                    sentSpriteKeys.addAll(addedKeys)
                    runCatching {
                        mapWebView.evaluateJavascript("if (window.registerSpriteCatalog) { window.registerSpriteCatalog($newSpritesQuoted); }", null)
                    }
                }
                if (newChaseQuoted != null) {
                    sentChaseKeys.addAll(addedChaseKeys)
                    runCatching {
                        mapWebView.evaluateJavascript("if (window.registerChaseSpriteCatalog) { window.registerChaseSpriteCatalog($newChaseQuoted); }", null)
                    }
                }
                runCatching {
                    mapWebView.evaluateJavascript("if (window.updateVehicles) { window.updateVehicles($vehiclesQuoted); }", null)
                }
            }
            if (fitAllPending && webViewAlive) {
                runCatching {
                    mapWebView.evaluateJavascript("if (window.fitAllVehicles) { window.fitAllVehicles($hasBottomSheet); }", null)
                }
                onConsumeFitAll()
            }
        }
    }

    AndroidView(
        factory = { mapWebView },
        modifier = modifier
    )
}

internal fun buildCarFleetLeafletHtml(): String = """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<style>
  html, body, #map-viewport { height: 100%; width: 100%; margin: 0; padding: 0; overflow: hidden; background: #e8eef5; touch-action: none; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
  #map-viewport {
    position: relative;
    perspective: 1000px;
    perspective-origin: 50% 56%;
  }
  #map-tilt {
    position: absolute;
    inset: 0;
    transform-origin: 50% 56%;
    transform: scale(var(--tilt-scale, 1)) rotateX(var(--map-tilt, 0deg));
    transition: transform 0.34s cubic-bezier(0.22, 1, 0.36, 1);
    will-change: transform;
  }
  #map-rotator {
    position: absolute;
    left: 50%;
    top: 50%;
    width: 100%;
    height: 100%;
    transform: translate(-50%, -50%) rotate(var(--map-rot, 0deg));
    transform-origin: center center;
    will-change: transform;
  }
  #map-rotator.anim-rot { transition: transform 0.24s cubic-bezier(0.22, 1, 0.36, 1); }
  #map-rotator.gesture-rot .car-label-pill { transition: none; }
  #map { height: 100%; width: 100%; margin: 0; padding: 0; background: #e8eef5; }
  .leaflet-control-attribution { font-size: 9px !important; opacity: 0.7; }
  .leaflet-marker-icon { will-change: transform; }
  @keyframes pulseRing {
    0% { transform: scale(0.76); opacity: 0.85; }
    75% { transform: scale(1.42); opacity: 0; }
    100% { transform: scale(1.42); opacity: 0; }
  }
  @keyframes liveDotBlink {
    0%, 100% { opacity: 1; transform: scale(1); }
    50% { opacity: 0.35; transform: scale(0.8); }
  }
  .car-marker-wrap {
    position: relative;
    width: 114px;
    height: 120px;
    overflow: visible;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: flex-start;
  }
  .car-zoom-box {
    position: relative;
    width: 78px;
    height: 78px;
    margin-top: 4px;
    display: flex;
    align-items: center;
    justify-content: center;
    transform: scale(var(--veh-scale, 1));
    transform-origin: center center;
    transition: transform 0.08s ease-out;
  }
  #map.zooming .car-zoom-box,
  #map.zooming .car-label-pill {
    transition: none !important;
  }
  body.map-paused .moving-pulse,
  body.map-paused .moving-pulse-outer,
  body.map-paused .live-dot,
  body.map-paused .user-loc-halo {
    animation-play-state: paused !important;
  }
  .car-stage {
    position: relative;
    width: 78px;
    height: 78px;
    display: flex;
    align-items: center;
    justify-content: center;
  }
  .focused-ring {
    position: absolute;
    width: 72px;
    height: 72px;
    border-radius: 50%;
    border: 1.6px solid #D91E2A;
    background: transparent;
    pointer-events: none;
  }
  .moving-pulse {
    position: absolute;
    width: 68px;
    height: 68px;
    border-radius: 50%;
    border: 1.6px solid #16A34A;
    background: transparent;
    animation: pulseRing 1.5s infinite ease-out;
    pointer-events: none;
  }
  .moving-pulse-outer {
    position: absolute;
    width: 74px;
    height: 74px;
    border-radius: 50%;
    border: 1.2px solid #22C55E;
    background: rgba(34, 197, 94, 0.05);
    animation: pulseRing 1.5s 0.75s infinite ease-out;
    pointer-events: none;
  }
  .car-upright {
    position: relative;
    width: 66px;
    height: 66px;
    z-index: 2;
    display: flex;
    align-items: center;
    justify-content: center;
    will-change: transform;
  }
  .car-rotator {
    position: relative;
    width: 62px;
    height: 62px;
    display: flex;
    align-items: center;
    justify-content: center;
    will-change: transform;
  }
  .car-photo-img {
    width: 58px;
    height: 58px;
    object-fit: contain;
    image-rendering: auto;
    filter: drop-shadow(0 2px 3px rgba(10, 18, 30, 0.36));
    will-change: transform;
  }
  .car-stage.chase-mode .car-photo-img {
    width: 64px;
    height: 64px;
    filter: drop-shadow(0 3px 5px rgba(8, 15, 28, 0.44));
  }
  .car-stage.chase-mode .dir-beam,
  .car-stage.chase-mode .dir-arrow {
    display: none;
  }
  .car-stage.moving .car-photo-img {
    filter: drop-shadow(0 2px 4px rgba(10, 18, 30, 0.40));
  }
  .car-stage.chase-mode.moving .car-photo-img {
    filter: drop-shadow(0 3px 5px rgba(8, 15, 28, 0.46));
  }
  .large-fleet .car-photo-img,
  .large-fleet .dir-arrow,
  body.map-quality-low .car-photo-img,
  body.map-quality-low .dir-arrow {
    filter: none !important;
  }
  .large-fleet .car-label-pill,
  body.map-quality-low .car-label-pill {
    box-shadow: none !important;
  }
  body.map-quality-low .moving-pulse {
    display: none !important;
  }
  .dir-beam {
    position: absolute;
    top: -12px;
    left: 50%;
    transform: translateX(-50%);
    width: 18px;
    height: 16px;
    background: linear-gradient(to top, rgba(22, 163, 74, 0.36), rgba(74, 222, 128, 0.0));
    clip-path: polygon(50% 0%, 0% 100%, 100% 100%);
    pointer-events: none;
  }
  .dir-arrow {
    position: absolute;
    top: -8px;
    left: 50%;
    transform: translateX(-50%);
    width: 0;
    height: 0;
    border-left: 5.5px solid transparent;
    border-right: 5.5px solid transparent;
    border-bottom: 9.5px solid #16A34A;
    filter: drop-shadow(0 1px 2px rgba(15, 23, 42, 0.38));
  }
  .car-label-pill {
    margin-top: 2px;
    padding: 2px 7px;
    border-radius: 7px;
    background: rgba(14, 37, 70, 0.92);
    color: #ffffff;
    font-size: 9.8px;
    font-weight: 700;
    line-height: 12px;
    white-space: nowrap;
    max-width: 124px;
    overflow: hidden;
    text-overflow: ellipsis;
    border: 1px solid rgba(255,255,255,0.9);
    box-shadow: 0 2px 4px rgba(0,0,0,0.3);
    display: inline-flex;
    align-items: center;
    gap: 4px;
    transform: translateY(var(--label-shift, 0px)) rotate(calc(var(--map-rot, 0deg) * -1)) scaleY(var(--tilt-inv-y, 1));
    transition: transform 0.08s ease-out;
  }
  .car-label-pill.moving {
    background: rgba(22, 163, 74, 0.96);
    border-color: #86EFAC;
  }
  .car-label-pill.idle {
    background: rgba(217, 119, 6, 0.96);
    border-color: #FDE68A;
  }
  .car-label-pill.stopped {
    background: rgba(220, 38, 38, 0.96);
    border-color: #FECACA;
  }
  .car-label-pill.inactive {
    background: rgba(114, 127, 143, 0.96);
    border-color: #E2E8F0;
  }
  .car-label-pill.offline {
    background: rgba(131, 143, 158, 0.96);
    border-color: #E2E8F0;
  }
  .car-label-pill.expired {
    background: rgba(139, 92, 246, 0.96);
    border-color: #EDE9FE;
  }
  .car-label-pill.focused {
    background: #DC2626;
    border-color: #FFFFFF;
    transform: translateY(var(--label-shift, 0px)) rotate(calc(var(--map-rot, 0deg) * -1)) scaleY(var(--tilt-inv-y, 1)) scale(1.06);
  }
  .car-label-pill.moving.focused {
    background: #15803D;
    border-color: #FFFFFF;
  }
  .car-label-pill.idle.focused {
    background: #B45309;
    border-color: #FFFFFF;
  }
  .car-label-pill.stopped.focused {
    background: #B91C1C;
    border-color: #FFFFFF;
  }
  .car-label-pill.inactive.focused {
    background: #526070;
    border-color: #FFFFFF;
  }
  .car-label-pill.offline.focused {
    background: #475569;
    border-color: #FFFFFF;
  }
  .car-label-pill.expired.focused {
    background: #6D28D9;
    border-color: #FFFFFF;
  }
  .live-dot {
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: #4ADE80;
    display: inline-block;
    flex-shrink: 0;
    animation: liveDotBlink 0.9s infinite ease-in-out;
  }
  .user-loc-wrap {
    position: relative;
    width: 44px;
    height: 44px;
    display: flex;
    align-items: center;
    justify-content: center;
  }
  .user-loc-halo {
    position: absolute;
    width: 40px;
    height: 40px;
    border-radius: 50%;
    background: rgba(37, 99, 235, 0.20);
    animation: pulseRing 2.0s infinite ease-out;
  }
  .user-loc-dot {
    position: relative;
    width: 18px;
    height: 18px;
    border-radius: 50%;
    background: #2563EB;
    border: 3px solid #FFFFFF;
    box-shadow: 0 2px 7px rgba(15, 23, 42, 0.45);
  }
</style>
</head>
<body>
<div id="map-viewport"><div id="map-tilt"><div id="map-rotator"><div id="map"></div></div></div></div>
<script>
  var map = L.map('map', { zoomControl: false, preferCanvas: true, touchZoom: 'center' }).setView([23.7805, 90.4125], 12);
  var userPannedMap = false;
  var manualPanActive = false;
  var manualPanResumeAtMs = 0;
  var dragStartCenter = null;
  var isMapZooming = false;
  var camLat = null;
  var camLng = null;
  var rawMapRotationDeg = 0;
  var rawMapTiltDeg = 0;
  var chase3DEnabled = false;
  var manualRotationLock = false;
  var lastNotifiedRotDeg = 0;
  var lastRotNotifyMs = 0;
  var lastRotatorSide = 0;

  function normalizedMapRotation() {
    return ((Math.round(rawMapRotationDeg) % 360) + 360) % 360;
  }
  function signedAngleDiff(deg) {
    return ((deg % 360) + 540) % 360 - 180;
  }
  function isMapRotated() {
    var norm = normalizedMapRotation();
    return norm > 0 && norm < 360;
  }
  function isMapTilted() {
    return rawMapTiltDeg > 1.0;
  }
  function needsCustomPan() {
    return isMapRotated() || isMapTilted();
  }
  function getFocusedVehicleState() {
    var keys = Object.keys(vehicleStateById || {});
    for (var i = 0; i < keys.length; i++) {
      var st = vehicleStateById[keys[i]];
      if (st && st.focused) return st;
    }
    return null;
  }
  function refreshAllMarkerChaseVisuals() {
    var keys = Object.keys(vehicleStateById || {});
    for (var i = 0; i < keys.length; i++) {
      var id = keys[i];
      updateMarkerOrientationAndSprite(vehicleStateById[id], markerRegistry[id]);
    }
  }
  function applyMapTilt(tiltDeg) {
    rawMapTiltDeg = Math.max(0, Math.min(45, Number(tiltDeg) || 0));
    var tiltEl = document.getElementById('map-tilt');
    var vpEl = document.getElementById('map-viewport');
    var tilted = isMapTilted();
    var scale = tilted ? 1.24 : 1.0;
    var rad = (rawMapTiltDeg * Math.PI) / 180.0;
    var invY = tilted ? Math.min(1.30, 1.0 / Math.max(0.68, Math.cos(rad))) : 1.0;
    if (tiltEl) {
      tiltEl.style.setProperty('--map-tilt', rawMapTiltDeg.toFixed(1) + 'deg');
      tiltEl.style.setProperty('--tilt-scale', scale.toFixed(3));
    }
    if (vpEl) {
      vpEl.style.setProperty('--tilt-inv-y', invY.toFixed(3));
    }
    try {
      if (needsCustomPan()) {
        if (map.dragging && map.dragging.enabled()) map.dragging.disable();
      } else {
        if (map.dragging && !map.dragging.enabled()) map.dragging.enable();
      }
    } catch (e) {}
    refreshAllMarkerChaseVisuals();
  }
  function applyMapRotation(newDeg, animated, forceBridgeNotify) {
    rawMapRotationDeg = newDeg;
    var rot = document.getElementById('map-rotator');
    if (rot) {
      if (animated) {
        rot.classList.remove('gesture-rot');
        rot.classList.add('anim-rot');
      } else {
        rot.classList.remove('anim-rot');
        rot.classList.add('gesture-rot');
      }
      rot.style.setProperty('--map-rot', rawMapRotationDeg.toFixed(2) + 'deg');
    }
    try {
      if (needsCustomPan()) {
        if (map.dragging && map.dragging.enabled()) map.dragging.disable();
      } else {
        if (map.dragging && !map.dragging.enabled()) map.dragging.enable();
      }
    } catch (e) {}
    refreshAllMarkerChaseVisuals();
    var norm = normalizedMapRotation();
    var nowMs = performance.now();
    var shouldNotify = Boolean(forceBridgeNotify) ||
      (norm !== lastNotifiedRotDeg && (Math.abs(norm - lastNotifiedRotDeg) >= 2 || (nowMs - lastRotNotifyMs) >= 120 || norm === 0));
    if (shouldNotify) {
      lastNotifiedRotDeg = norm;
      lastRotNotifyMs = nowMs;
      try {
        if (window.AndroidMapBridge && window.AndroidMapBridge.onMapRotationChanged) {
          window.AndroidMapBridge.onMapRotationChanged(norm);
        }
      } catch (e) {}
    }
    return norm;
  }
  window.rotateMapBy = function(deltaDeg) {
    manualRotationLock = true;
    return applyMapRotation(rawMapRotationDeg + (Number(deltaDeg) || 0), true, true);
  };
  window.resetMapRotation = function() {
    manualRotationLock = chase3DEnabled;
    var norm = ((rawMapRotationDeg % 360) + 360) % 360;
    var shortestDelta = norm > 180 ? (360 - norm) : -norm;
    return applyMapRotation(rawMapRotationDeg + shortestDelta, true, true);
  };
  window.set3DChaseEnabled = function(enabled) {
    chase3DEnabled = Boolean(enabled);
    if (chase3DEnabled && !userLocationCompareActive) {
      manualRotationLock = false;
      applyMapTilt(32);
      var fSt = getFocusedVehicleState();
      if (fSt) {
        applyMapRotation(-Number(fSt.currCourse || 0), true, true);
      }
      ensureAnimationRunning();
    } else {
      manualRotationLock = false;
      applyMapTilt(0);
      if (!chase3DEnabled) {
        var norm = ((rawMapRotationDeg % 360) + 360) % 360;
        var shortestDelta = norm > 180 ? (360 - norm) : -norm;
        applyMapRotation(rawMapRotationDeg + shortestDelta, true, true);
      }
    }
  };
  window.getMapRotationDeg = function() {
    return normalizedMapRotation();
  };

  function getVisiblePadding(tlX, tlY, brX, brY) {
    try {
      var vp = document.getElementById('map-viewport');
      var rot = document.getElementById('map-rotator');
      if (vp && rot && rot.clientWidth > 0 && vp.clientWidth > 0) {
        var padX = Math.max(0, Math.round((rot.clientWidth - vp.clientWidth) * 0.5));
        var padY = Math.max(0, Math.round((rot.clientHeight - vp.clientHeight) * 0.5));
        return {
          paddingTopLeft: [tlX + padX, tlY + padY],
          paddingBottomRight: [brX + padX, brY + padY]
        };
      }
    } catch (e) {}
    return {
      paddingTopLeft: [tlX, tlY],
      paddingBottomRight: [brX, brY]
    };
  }

  (function attachMapRotationAndPanGestures() {
    var vpEl = document.getElementById('map-viewport');
    if (!vpEl) return;
    var twoFingerActive = false;
    var prevTwistAngleDeg = null;
    var rotatedPanActive = false;
    var prevPanTouchX = 0;
    var prevPanTouchY = 0;
    var panTotalMovePx = 0;

    vpEl.addEventListener('touchstart', function(e) {
      if (e.touches && e.touches.length === 2) {
        twoFingerActive = true;
        rotatedPanActive = false;
        prevTwistAngleDeg = Math.atan2(
          e.touches[1].clientY - e.touches[0].clientY,
          e.touches[1].clientX - e.touches[0].clientX
        ) * 180.0 / Math.PI;
      } else if (e.touches && e.touches.length === 1 && needsCustomPan()) {
        rotatedPanActive = true;
        twoFingerActive = false;
        prevPanTouchX = e.touches[0].clientX;
        prevPanTouchY = e.touches[0].clientY;
        panTotalMovePx = 0;
      }
    }, { passive: true, capture: true });

    vpEl.addEventListener('touchmove', function(e) {
      if (twoFingerActive && e.touches && e.touches.length === 2) {
        var curAngle = Math.atan2(
          e.touches[1].clientY - e.touches[0].clientY,
          e.touches[1].clientX - e.touches[0].clientX
        ) * 180.0 / Math.PI;
        if (prevTwistAngleDeg !== null) {
          var dAng = curAngle - prevTwistAngleDeg;
          if (dAng > 180) dAng -= 360;
          if (dAng < -180) dAng += 360;
          if (Math.abs(dAng) >= 0.4 && Math.abs(dAng) < 45) {
            manualRotationLock = true;
            applyMapRotation(rawMapRotationDeg + dAng, false, false);
          }
        }
        prevTwistAngleDeg = curAngle;
      } else if (rotatedPanActive && e.touches && e.touches.length === 1 && needsCustomPan()) {
        var tx = e.touches[0].clientX;
        var ty = e.touches[0].clientY;
        var sdx = tx - prevPanTouchX;
        var sdy = ty - prevPanTouchY;
        prevPanTouchX = tx;
        prevPanTouchY = ty;
        panTotalMovePx += Math.hypot(sdx, sdy);
        if (panTotalMovePx > 6) {
          e.preventDefault();
          userPannedMap = true;
          manualPanActive = true;
          manualPanResumeAtMs = Infinity;
          var tiltFactor = isMapTilted() ? Math.max(0.60, Math.cos((rawMapTiltDeg * Math.PI) / 180.0)) : 1.0;
          var adjSdy = sdy / tiltFactor;
          var rad = (rawMapRotationDeg * Math.PI) / 180.0;
          var c = Math.cos(rad);
          var sn = Math.sin(rad);
          var mdx = sdx * c + adjSdy * sn;
          var mdy = -sdx * sn + adjSdy * c;
          try { map.panBy([-mdx, -mdy], { animate: false, noMoveStart: true }); } catch (err) {}
        }
      }
    }, { passive: false, capture: true });

    function endTouchRotOrPan(e) {
      if (!e.touches || e.touches.length < 2) {
        if (twoFingerActive) {
          twoFingerActive = false;
          prevTwistAngleDeg = null;
          var rot = document.getElementById('map-rotator');
          if (rot) rot.classList.remove('gesture-rot');
        }
      }
      if ((!e.touches || e.touches.length === 0) && rotatedPanActive) {
        rotatedPanActive = false;
        manualPanActive = false;
        if (panTotalMovePx >= 12) {
          manualPanResumeAtMs = performance.now() + 3500;
        } else {
          userPannedMap = false;
          manualPanResumeAtMs = 0;
        }
        ensureAnimationRunning();
      }
    }
    vpEl.addEventListener('touchend', endTouchRotOrPan, { passive: true, capture: true });
    vpEl.addEventListener('touchcancel', endTouchRotOrPan, { passive: true, capture: true });
  })();

  map.on('dragstart', function() {
    userPannedMap = true;
    manualPanActive = true;
    manualPanResumeAtMs = Infinity;
    try { dragStartCenter = map.getCenter(); } catch (e) { dragStartCenter = null; }
  });
  map.on('dragend', function() {
    manualPanActive = false;
    var movedPx = 0;
    try {
      if (dragStartCenter) {
        var p1 = map.latLngToContainerPoint(dragStartCenter);
        var p2 = map.latLngToContainerPoint(map.getCenter());
        movedPx = Math.hypot(p2.x - p1.x, p2.y - p1.y);
      }
    } catch (e) {}
    if (movedPx < 12) {
      userPannedMap = false;
      manualPanResumeAtMs = 0;
    } else {
      manualPanResumeAtMs = performance.now() + 3500;
    }
    ensureAnimationRunning();
  });
  map.on('zoomstart', function() {
    isMapZooming = true;
    try {
      var mapEl = map.getContainer();
      if (mapEl) mapEl.classList.add('zooming');
    } catch (e) {}
  });

  function safeInvalidateSize() {
    try {
      var vp = document.getElementById('map-viewport');
      var rot = document.getElementById('map-rotator');
      var el = document.getElementById('map');
      if (vp && rot && vp.clientWidth > 0 && vp.clientHeight > 0) {
        var side = Math.ceil(Math.max(vp.clientWidth * 2.0, vp.clientHeight * 1.72, Math.hypot(vp.clientWidth, vp.clientHeight) * 1.45) + 48);
        if (Math.abs(side - lastRotatorSide) >= 4) {
          rot.style.width = side + 'px';
          rot.style.height = side + 'px';
          lastRotatorSide = side;
        }
      }
      if (el && el.clientWidth > 0 && el.clientHeight > 0) {
        map.invalidateSize({ animate: false });
      }
    } catch (e) {}
  }

  var mapResizeObserver = null;
  try {
    if (window.ResizeObserver) {
      mapResizeObserver = new ResizeObserver(function() { safeInvalidateSize(); });
      var mapNode = document.getElementById('map-viewport') || document.getElementById('map');
      if (mapNode) mapResizeObserver.observe(mapNode);
    }
  } catch (e) {}
  safeInvalidateSize();
  window.addEventListener('resize', safeInvalidateSize);
  window.addEventListener('pagehide', function() {
    try { if (mapResizeObserver) mapResizeObserver.disconnect(); } catch (e) {}
    if (rafId !== null) { cancelAnimationFrame(rafId); rafId = null; }
  });

  var mapQualityMode = 'high';
  var mapQualityScaleMul = 1.12;
  var mapQualityTrailMs = 140;

  function calcVehicleZoomScale(z) {
    if (z <= 14) {
      return Math.max(0.60, 1.0 - (14 - z) * 0.09);
    }
    return Math.min(2.55, 1.0 + (z - 14) * 0.26);
  }

  function applyMapVehicleZoomScale(targetZoom) {
    try {
      var z = (typeof targetZoom === 'number' && isFinite(targetZoom)) ? targetZoom : map.getZoom();
      var scale = Math.min(2.80, calcVehicleZoomScale(z) * mapQualityScaleMul);
      var shift = Math.max(0, (scale - 1.0) * 42.0) + 3.0;
      var mapEl = map.getContainer();
      if (mapEl) {
        mapEl.style.setProperty('--veh-scale', scale.toFixed(3));
        mapEl.style.setProperty('--label-shift', shift.toFixed(1) + 'px');
      }
    } catch (e) {}
  }

  window.setMapQualityMode = function(mode) {
    var m = String(mode || 'high').toLowerCase();
    if (m !== 'low' && m !== 'medium' && m !== 'high') m = 'high';
    mapQualityMode = m;
    if (m === 'low') {
      mapQualityScaleMul = 0.88;
      mapQualityTrailMs = 440;
      document.body.classList.add('map-quality-low');
      document.body.classList.remove('map-quality-medium', 'map-quality-high');
    } else if (m === 'medium') {
      mapQualityScaleMul = 1.00;
      mapQualityTrailMs = 240;
      document.body.classList.add('map-quality-medium');
      document.body.classList.remove('map-quality-low', 'map-quality-high');
    } else {
      mapQualityScaleMul = 1.12;
      mapQualityTrailMs = 140;
      document.body.classList.add('map-quality-high');
      document.body.classList.remove('map-quality-low', 'map-quality-medium');
    }
    applyMapVehicleZoomScale();
  };

  map.on('zoom viewreset', function() { applyMapVehicleZoomScale(); });
  map.on('zoomanim', function(e) {
    applyMapVehicleZoomScale(e && typeof e.zoom === 'number' ? e.zoom : undefined);
  });
  map.on('zoomend', function() {
    isMapZooming = false;
    try {
      var mapEl = map.getContainer();
      if (mapEl) mapEl.classList.remove('zooming');
    } catch (e) {}
    applyMapVehicleZoomScale();
    ensureAnimationRunning();
  });
  applyMapVehicleZoomScale();

  function buildLayer(idx, traffic) {
    if (idx === 1) return L.tileLayer('https://{s}.google.com/vt/lyrs=s&x={x}&y={y}&z={z}&scale=2', { subdomains: ['mt0', 'mt1', 'mt2', 'mt3'], maxNativeZoom: 20, maxZoom: 21, updateWhenZooming: false, updateWhenIdle: false, keepBuffer: 4, attribution: 'Imagery &copy; Google' });
    if (idx === 2) {
      var lyr = traffic ? 'y,traffic' : 'y';
      return L.tileLayer('https://{s}.google.com/vt/lyrs=' + lyr + '&x={x}&y={y}&z={z}&scale=2', { subdomains: ['mt0', 'mt1', 'mt2', 'mt3'], maxNativeZoom: 20, maxZoom: 21, updateWhenZooming: false, updateWhenIdle: false, keepBuffer: 4, attribution: 'Map &copy; Google' });
    }
    if (idx === 3) return L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', { maxNativeZoom: 19, maxZoom: 21, updateWhenZooming: false, updateWhenIdle: false, keepBuffer: 4, attribution: '&copy; OpenStreetMap' });
    var streetLyrs = traffic ? 'm,traffic' : 'm';
    return L.tileLayer('https://{s}.google.com/vt/lyrs=' + streetLyrs + '&x={x}&y={y}&z={z}&scale=2', { subdomains: ['mt0', 'mt1', 'mt2', 'mt3'], maxNativeZoom: 20, maxZoom: 21, updateWhenZooming: false, updateWhenIdle: false, keepBuffer: 4, attribution: 'Map data &copy; Google' });
  }

  function buildTrafficOverlay() {
    return L.tileLayer('https://{s}.google.com/vt/lyrs=h@159000000,traffic&x={x}&y={y}&z={z}&scale=2', {
      subdomains: ['mt0', 'mt1', 'mt2', 'mt3'],
      maxNativeZoom: 20,
      maxZoom: 21,
      opacity: 0.92,
      zIndex: 10
    });
  }

  var activeLayerIdx = 0;
  var activeTraffic = false;
  var currentTileLayer = buildLayer(0, false).addTo(map);
  var trafficOverlayLayer = null;

  window.setMapLayer = function(idx, traffic) {
    try {
      if (idx < 0 || idx > 3) idx = 0;
      activeLayerIdx = idx;
      activeTraffic = Boolean(traffic);
      if (currentTileLayer) { map.removeLayer(currentTileLayer); }
      currentTileLayer = buildLayer(activeLayerIdx, activeTraffic).addTo(map);
      if (trafficOverlayLayer) {
        map.removeLayer(trafficOverlayLayer);
        trafficOverlayLayer = null;
      }
      if (activeTraffic && (activeLayerIdx === 1 || activeLayerIdx === 3)) {
        trafficOverlayLayer = buildTrafficOverlay().addTo(map);
      }
    } catch (e) {}
  };

  window.zoomMapIn = function() {
    safeInvalidateSize();
    map.zoomIn();
    applyMapVehicleZoomScale();
  };
  window.zoomMapOut = function() {
    safeInvalidateSize();
    map.zoomOut();
    applyMapVehicleZoomScale();
  };

  var carSprites = { moving: '', idle: '', stopped: '', inactive: '', offline: '' };
  var spriteCatalog = {};
  var chaseSpriteCatalog = {};

  window.registerSpriteCatalog = function(jsonStr) {
    try {
      var incoming = JSON.parse(jsonStr);
      if (!incoming) return;
      var keys = Object.keys(incoming);
      for (var i = 0; i < keys.length; i++) {
        var k = keys[i];
        spriteCatalog[k] = incoming[k];
      }
      var catalogKeys = Object.keys(spriteCatalog);
      if (catalogKeys.length > 80) {
        var activeKeys = {};
        var stateIds = Object.keys(vehicleStateById);
        for (var sIdx = 0; sIdx < stateIds.length; sIdx++) {
          var ask = vehicleStateById[stateIds[sIdx]] && vehicleStateById[stateIds[sIdx]].activeSpriteKey;
          if (ask) activeKeys[ask] = true;
        }
        for (var ck = 0; ck < catalogKeys.length && Object.keys(spriteCatalog).length > 80; ck++) {
          if (!activeKeys[catalogKeys[ck]]) {
            delete spriteCatalog[catalogKeys[ck]];
          }
        }
      }
      var vIds = Object.keys(vehicleStateById);
      for (var j = 0; j < vIds.length; j++) {
        var st = vehicleStateById[vIds[j]];
        if (st && st.activeSpriteKey && incoming[st.activeSpriteKey]) {
          st.topSpriteUri = incoming[st.activeSpriteKey];
          if (!st.inChaseVisual) {
            var marker = markerRegistry[vIds[j]];
            var el = marker ? marker.getElement() : null;
            var img = el ? el.querySelector('.car-photo-img') : null;
            if (img) {
              img.src = st.topSpriteUri;
            }
          }
        }
      }
    } catch (e) {}
  };

  window.registerChaseSpriteCatalog = function(jsonStr) {
    try {
      var incoming = JSON.parse(jsonStr);
      if (!incoming) return;
      var keys = Object.keys(incoming);
      for (var i = 0; i < keys.length; i++) {
        var k = keys[i];
        chaseSpriteCatalog[k] = incoming[k];
      }
      var chaseKeys = Object.keys(chaseSpriteCatalog);
      if (chaseKeys.length > 48) {
        for (var ck = 0; ck < chaseKeys.length && Object.keys(chaseSpriteCatalog).length > 48; ck++) {
          delete chaseSpriteCatalog[chaseKeys[ck]];
        }
      }
      var vIds = Object.keys(vehicleStateById);
      for (var j = 0; j < vIds.length; j++) {
        var st = vehicleStateById[vIds[j]];
        if (st && st.activeChaseSpriteKey && incoming[st.activeChaseSpriteKey]) {
          st.chaseSpriteUri = incoming[st.activeChaseSpriteKey];
        }
      }
      refreshAllMarkerChaseVisuals();
    } catch (e) {}
  };

  window.setCarSprites = function(jsonStr) {
    try {
      carSprites = JSON.parse(jsonStr);
    } catch (e) {}
  };

  var geofencesLayer = L.layerGroup().addTo(map);
  var trailsLayer = L.layerGroup().addTo(map);
  var userCompareLayer = L.layerGroup().addTo(map);
  var markersLayer = L.layerGroup().addTo(map);
  var markerRegistry = {};
  var vehicleStateById = {};
  var trailPolylineById = {};
  var baseTrailsById = {};
  var lastBounds = [];
  var initialFitDone = false;
  var lastFocusedVehicleId = null;
  var userCompareLatLng = null;
  var userCompareMarker = null;
  var userToCarCasingLine = null;
  var userToCarLine = null;
  var lastUserCompareFitSeq = -1;
  var userLocationCompareActive = false;
  var pendingUserCompareFit = false;
  var lastCompareBottomSheet = true;

  function getFocusedVehicleLatLng() {
    var keys = Object.keys(vehicleStateById);
    for (var i = 0; i < keys.length; i++) {
      var st = vehicleStateById[keys[i]];
      if (st && st.focused && isFinite(st.currLat) && isFinite(st.currLng) && (st.currLat !== 0 || st.currLng !== 0)) {
        return [st.currLat, st.currLng];
      }
    }
    if (lastFocusedVehicleId !== null) {
      var st2 = vehicleStateById[String(lastFocusedVehicleId)];
      if (st2 && isFinite(st2.currLat) && isFinite(st2.currLng)) {
        return [st2.currLat, st2.currLng];
      }
    }
    return null;
  }

  function syncUserToCarOverlay(shouldFit, hasBottomSheet) {
    if (!userCompareLatLng) return;
    var uLat = userCompareLatLng[0];
    var uLng = userCompareLatLng[1];
    if (!userCompareMarker) {
      var uIcon = L.divIcon({
        className: '',
        html: '<div class="user-loc-wrap"><div class="user-loc-halo"></div><div class="user-loc-dot"></div></div>',
        iconSize: [44, 44],
        iconAnchor: [22, 22]
      });
      userCompareMarker = L.marker([uLat, uLng], { icon: uIcon, zIndexOffset: 900 })
        .bindPopup('<b>Your device</b>')
        .addTo(userCompareLayer);
    } else {
      userCompareMarker.setLatLng([uLat, uLng]);
    }
    var carPt = getFocusedVehicleLatLng();
    if (carPt) {
      var pts = [[uLat, uLng], carPt];
      if (!userToCarCasingLine) {
        userToCarCasingLine = L.polyline(pts, {
          color: '#FFFFFF',
          weight: 7,
          opacity: 0.72,
          lineCap: 'round'
        }).addTo(userCompareLayer);
      } else {
        userToCarCasingLine.setLatLngs(pts);
      }
      if (!userToCarLine) {
        userToCarLine = L.polyline(pts, {
          color: '#2563EB',
          weight: 4.2,
          opacity: 0.94,
          lineCap: 'round'
        }).addTo(userCompareLayer);
      } else {
        userToCarLine.setLatLngs(pts);
      }
      if (shouldFit || pendingUserCompareFit) {
        pendingUserCompareFit = false;
        safeInvalidateSize();
        userPannedMap = true;
        manualPanActive = false;
        manualPanResumeAtMs = Infinity;
        camLat = null;
        camLng = null;
        var vp = document.getElementById('map-viewport');
        var vW = (vp && vp.clientWidth) ? vp.clientWidth : 360;
        var vH = (vp && vp.clientHeight) ? vp.clientHeight : 720;
        var padX = Math.min(72, Math.floor(vW * 0.18));
        var padT = Math.min(176, Math.floor(vH * 0.28));
        var padB = Math.min(hasBottomSheet ? 275 : 86, Math.floor(vH * 0.40));
        var vpPad = getVisiblePadding(padX, padT, padX, padB);
        map.fitBounds([ [uLat, uLng], carPt ], {
          paddingTopLeft: vpPad.paddingTopLeft,
          paddingBottomRight: vpPad.paddingBottomRight,
          maxZoom: 16
        });
      }
    } else if (shouldFit) {
      pendingUserCompareFit = true;
    }
  }

  window.setUserComparisonLocation = function(lat, lng, allowFit, hasBottomSheet, fitSeq) {
    try {
      if (!isFinite(lat) || !isFinite(lng) || (lat === 0 && lng === 0)) return;
      var firstAttach = !userLocationCompareActive || !userCompareLatLng;
      userLocationCompareActive = true;
      if (isMapTilted()) {
        applyMapTilt(0);
      }
      if (isMapRotated()) {
        manualRotationLock = false;
        var norm = ((rawMapRotationDeg % 360) + 360) % 360;
        var shortestDelta = norm > 180 ? (360 - norm) : -norm;
        applyMapRotation(rawMapRotationDeg + shortestDelta, true, true);
      }
      userCompareLatLng = [lat, lng];
      lastCompareBottomSheet = Boolean(hasBottomSheet);
      var seqChanged = (typeof fitSeq === 'number' && fitSeq !== lastUserCompareFitSeq);
      if (typeof fitSeq === 'number') lastUserCompareFitSeq = fitSeq;
      var wantFit = Boolean(allowFit) && (firstAttach || seqChanged);
      if (wantFit) pendingUserCompareFit = true;
      syncUserToCarOverlay(wantFit, lastCompareBottomSheet);
    } catch (e) {}
  };

  window.clearUserComparisonLocation = function() {
    try {
      userLocationCompareActive = false;
      pendingUserCompareFit = false;
      userCompareLatLng = null;
      lastUserCompareFitSeq = -1;
      userCompareLayer.clearLayers();
      userCompareMarker = null;
      userToCarCasingLine = null;
      userToCarLine = null;
      userPannedMap = false;
      manualPanResumeAtMs = 0;
      if (chase3DEnabled) {
        manualRotationLock = false;
        applyMapTilt(32);
      }
    } catch (e) {}
  };

  function makeGeofencePinIcon(name, col) {
    return L.divIcon({
      className: '',
      html: '<div style="display:flex;flex-direction:column;align-items:center;transform:translate(-50%,-100%);">' +
        '<div style="background:' + col + ';color:#fff;padding:2px 7px;border-radius:10px;font-size:10px;font-weight:700;white-space:nowrap;border:1.5px solid #fff;box-shadow:0 2px 5px rgba(0,0,0,0.3);">' + escapeHtml(name || 'Geofence') + '</div>' +
        '<div style="width:10px;height:10px;border-radius:50%;background:' + col + ';border:2px solid #fff;margin-top:2px;box-shadow:0 1px 4px rgba(0,0,0,0.35);"></div>' +
      '</div>',
      iconSize: [0, 0],
      iconAnchor: [0, 0]
    });
  }

  window.updateGeofences = function(jsonStr, focusIfOffscreen, hasBottomSheet) {
    try {
      safeInvalidateSize();
      geofencesLayer.clearLayers();
      var list = JSON.parse(jsonStr);
      var gfBoundsPts = [];
      list.forEach(function(gf) {
        var col = gf.color || '#DC2626';
        var popupHtml = '<b>Geofence:</b> ' + escapeHtml(gf.name || 'Zone');
        var centerPt = null;
        if (gf.coords && gf.coords.length >= 3) {
          var poly = L.polygon(gf.coords, {
            color: col,
            weight: 2.2,
            fillColor: col,
            fillOpacity: 0.16
          }).bindPopup(popupHtml).addTo(geofencesLayer);
          gf.coords.forEach(function(pt) { gfBoundsPts.push(pt); });
          var polyCenter = poly.getBounds().getCenter();
          centerPt = [polyCenter.lat, polyCenter.lng];
        } else if (typeof gf.lat === 'number' && typeof gf.lng === 'number') {
          var circle = L.circle([gf.lat, gf.lng], {
            radius: gf.radius || 220,
            color: col,
            weight: 2.2,
            fillColor: col,
            fillOpacity: 0.16
          }).bindPopup(popupHtml).addTo(geofencesLayer);
          gfBoundsPts.push([gf.lat, gf.lng]);
          centerPt = [gf.lat, gf.lng];
        }
        if (centerPt) {
          L.marker(centerPt, { icon: makeGeofencePinIcon(gf.name, col) })
            .bindPopup(popupHtml)
            .addTo(geofencesLayer);
        }
      });
      if (focusIfOffscreen && gfBoundsPts.length > 0) {
        var gfBounds = L.latLngBounds(gfBoundsPts);
        var curBounds = map.getBounds();
        if (!curBounds || !curBounds.intersects(gfBounds)) {
          userPannedMap = true;
          var gfPad = getVisiblePadding(66, 86, 66, hasBottomSheet ? 280 : 66);
          map.fitBounds(gfBounds, {
            paddingTopLeft: gfPad.paddingTopLeft,
            paddingBottomRight: gfPad.paddingBottomRight,
            maxZoom: 15
          });
        }
      }
    } catch (e) {}
  };

  window.fitAllVehicles = function(hasBottomSheet) {
    safeInvalidateSize();
    if (isMapTilted()) {
      applyMapTilt(0);
    }
    if (isMapRotated()) {
      manualRotationLock = false;
      var norm = ((rawMapRotationDeg % 360) + 360) % 360;
      var shortestDelta = norm > 180 ? (360 - norm) : -norm;
      applyMapRotation(rawMapRotationDeg + shortestDelta, true, true);
    }
    if (lastBounds.length > 0) {
      userPannedMap = lastBounds.length > 1;
      manualPanActive = false;
      manualPanResumeAtMs = 0;
      camLat = null;
      camLng = null;
      var fitPad = getVisiblePadding(66, 86, 66, hasBottomSheet ? 280 : 66);
      map.fitBounds(lastBounds, {
        paddingTopLeft: fitPad.paddingTopLeft,
        paddingBottomRight: fitPad.paddingBottomRight,
        maxZoom: 15
      });
      applyMapVehicleZoomScale();
    }
  };

  window.focusVehicleById = function(id, fallbackLat, fallbackLng) {
    safeInvalidateSize();
    userPannedMap = false;
    manualPanActive = false;
    manualPanResumeAtMs = 0;
    var idKey = String(id);
    var st = vehicleStateById[idKey];
    var m = markerRegistry[idKey];
    var targetLatLng = null;
    if (st && isFinite(st.currLat) && isFinite(st.currLng) && (st.currLat !== 0 || st.currLng !== 0)) {
      targetLatLng = [st.currLat, st.currLng];
    } else if (m) {
      var ll = m.getLatLng();
      targetLatLng = [ll.lat, ll.lng];
    } else if (typeof fallbackLat === 'number' && typeof fallbackLng === 'number' && (fallbackLat !== 0 || fallbackLng !== 0)) {
      targetLatLng = [fallbackLat, fallbackLng];
    }
    if (targetLatLng) {
      camLat = targetLatLng[0];
      camLng = targetLatLng[1];
      map.setView(targetLatLng, Math.max(map.getZoom(), 17), { animate: false });
      applyMapVehicleZoomScale();
      if (chase3DEnabled && !userLocationCompareActive) {
        manualRotationLock = false;
        applyMapTilt(32);
        if (st) applyMapRotation(-Number(st.currCourse || 0), true, true);
      }
    } else {
      camLat = null;
      camLng = null;
    }
  };

  window.focusVehicleSurroundings = function(id, fallbackLat, fallbackLng) {
    safeInvalidateSize();
    userPannedMap = false;
    manualPanActive = false;
    manualPanResumeAtMs = 0;
    var idKey = String(id);
    var st = vehicleStateById[idKey];
    var m = markerRegistry[idKey];
    var targetLatLng = null;
    if (st && isFinite(st.currLat) && isFinite(st.currLng) && (st.currLat !== 0 || st.currLng !== 0)) {
      targetLatLng = [st.currLat, st.currLng];
    } else if (m) {
      var ll = m.getLatLng();
      targetLatLng = [ll.lat, ll.lng];
    } else if (typeof fallbackLat === 'number' && typeof fallbackLng === 'number' && (fallbackLat !== 0 || fallbackLng !== 0)) {
      targetLatLng = [fallbackLat, fallbackLng];
    }
    if (!targetLatLng) {
      camLat = null;
      camLng = null;
      return;
    }
    var lat = targetLatLng[0];
    var lng = targetLatLng[1];
    camLat = lat;
    camLng = lng;
    var cosLat = Math.max(0.25, Math.cos((lat * Math.PI) / 180.0));
    var dLat = 0.0045;
    var dLng = 0.0045 / cosLat;
    var surroundingBounds = [
      [lat - dLat, lng - dLng],
      [lat + dLat, lng + dLng]
    ];
    var surPad = getVisiblePadding(48, 64, 48, 64);
    map.fitBounds(surroundingBounds, {
      paddingTopLeft: surPad.paddingTopLeft,
      paddingBottomRight: surPad.paddingBottomRight,
      maxZoom: 16,
      animate: false
    });
    if (chase3DEnabled && !userLocationCompareActive) {
      manualRotationLock = false;
      applyMapTilt(32);
      if (st) applyMapRotation(-Number(st.currCourse || 0), true, true);
    }
  };

  function carFallbackSvg(fillColor) {
    return '<svg width="58" height="58" viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg">' +
      '<rect x="17" y="5" width="30" height="54" rx="11" fill="' + fillColor + '" stroke="#FFFFFF" stroke-width="2.4"/>' +
      '<path d="M21 18 C21 13, 43 13, 43 18 L41 28 L23 28 Z" fill="#0F172A" opacity="0.9"/>' +
      '<rect x="22.5" y="30" width="19" height="15" rx="4" fill="' + fillColor + '" opacity="0.88"/>' +
      '</svg>';
  }

  function escapeHtml(text) {
    return String(text || '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;');
  }

  function shortestAngleLerp(fromDeg, toDeg, factor) {
    var diff = ((toDeg - fromDeg + 540) % 360) - 180;
    return (fromDeg + diff * factor + 360) % 360;
  }

  var enableHeavyPulse = true;

  function resolveMarkerChaseMode(vCourse, focused, chaseUri) {
    if (!isMapTilted() || !chase3DEnabled || !focused || !chaseUri) return false;
    var netDeg = signedAngleDiff((vCourse || 0) + rawMapRotationDeg);
    return Math.abs(netDeg) <= 40;
  }

  function buildMarkerHtml(v) {
    var vis = v.visualStatus || v.status;
    var topUri = v.sprite || (v.spriteKey && spriteCatalog[v.spriteKey]) || carSprites[vis] || carSprites[v.status] || '';
    var chaseUri = (v.chaseSpriteKey && chaseSpriteCatalog[v.chaseSpriteKey]) || topUri || '';
    var useChase = resolveMarkerChaseMode(v.course || 0, v.focused, chaseUri);
    var activeUri = useChase ? chaseUri : topUri;
    var carVisualHtml = activeUri
      ? '<img class="car-photo-img" src="' + activeUri + '" alt="vehicle" />'
      : carFallbackSvg(v.color);
    var isLiveMoving = vis === 'moving';
    var stageClass = 'car-stage' + (isLiveMoving ? ' moving' : '') + (useChase ? ' chase-mode' : '');
    var movingRingHtml = (isLiveMoving && enableHeavyPulse)
      ? '<div class="moving-pulse"></div>'
      : '';
    var focusedRingHtml = v.focused
      ? '<div class="focused-ring" style="border-color:' + v.color + ';background:transparent;"></div>'
      : '';
    var courseNow = Number(v.course || 0);
    var dirInsideHtml = isLiveMoving
      ? '<div class="dir-beam"></div><div class="dir-arrow"></div>'
      : '';
    var statusPillCls = ' ' + vis;
    var pillClass = 'car-label-pill' + statusPillCls + (v.focused ? ' focused' : '');
    var labelContent = buildLabelInnerHtml(v.name, vis, v.speed);
    var rotStyle = ' style="transform: rotate(' + courseNow.toFixed(1) + 'deg);"';

    return '<div class="car-marker-wrap">' +
      '<div class="car-zoom-box">' +
        '<div class="' + stageClass + '">' +
          focusedRingHtml +
          movingRingHtml +
          '<div class="car-upright">' +
            '<div class="car-rotator"' + rotStyle + '>' +
              dirInsideHtml +
              carVisualHtml +
            '</div>' +
          '</div>' +
        '</div>' +
      '</div>' +
      '<div class="' + pillClass + '">' + labelContent + '</div>' +
    '</div>';
  }

  function buildLabelInnerHtml(name, status, speed) {
    if (status === 'moving') {
      return '<span class="live-dot"></span><span>' + escapeHtml(name) + ' • <span class="car-speed-txt">' + speed + '</span> km/h</span>';
    }
    return '<span>' + escapeHtml(name) + '</span>';
  }

  function buildPopupHtml(v) {
    return '<div style="min-width:165px;font-size:12.5px;">' +
      '<b>' + escapeHtml(v.name) + '</b><br/>' +
      '<span style="color:' + v.color + ';font-weight:700;">' + v.speed + ' km/h • Ign: ' + escapeHtml(v.ignition) + '</span><br/>' +
      '<span style="color:#334155;">' + escapeHtml(v.address) + '</span><br/>' +
      '<span style="color:#2563EB;font-weight:600;">Today: ' + escapeHtml(v.todayKm) + '</span>' +
    '</div>';
  }

  function approxMeters(lat1, lng1, lat2, lng2) {
    var dLat = (lat2 - lat1) * 111320.0;
    var avgLatRad = ((lat1 + lat2) * 0.5) * Math.PI / 180.0;
    var dLng = (lng2 - lng1) * 111320.0 * Math.max(0.2, Math.cos(avgLatRad));
    return Math.hypot(dLat, dLng);
  }

  function bearingDegBetween(lat1, lng1, lat2, lng2) {
    var dLat = (lat2 - lat1) * 111320.0;
    var avgLatRad = ((lat1 + lat2) * 0.5) * Math.PI / 180.0;
    var dLng = (lng2 - lng1) * 111320.0 * Math.max(0.2, Math.cos(avgLatRad));
    var rad = Math.atan2(dLng, dLat);
    return ((rad * 180.0 / Math.PI) + 360.0) % 360.0;
  }

  var lastTickMs = performance.now();
  var lastRenderMs = 0;
  var dashStep = 0;
  var lastCamPanMs = 0;
  var isMapPaused = false;
  var rafId = null;

  function ensureAnimationRunning() {
    if (!isMapPaused && rafId === null) {
      lastTickMs = performance.now();
      rafId = requestAnimationFrame(animateFleetFrame);
    }
  }

  function bindMarkerDomRefs(st, marker) {
    var el = marker ? marker.getElement() : null;
    if (!el) {
      st.el = null; st.stageEl = null; st.uprightEl = null; st.rotEl = null; st.imgEl = null; st.spdEl = null; st.pillEl = null;
      return;
    }
    if (st.el !== el) {
      st.el = el;
      st.stageEl = el.querySelector('.car-stage');
      st.uprightEl = el.querySelector('.car-upright');
      st.rotEl = el.querySelector('.car-rotator');
      st.imgEl = el.querySelector('.car-photo-img');
      st.spdEl = el.querySelector('.car-speed-txt');
      st.pillEl = el.querySelector('.car-label-pill');
    }
  }

  function updateMarkerOrientationAndSprite(st, marker) {
    if (!st) return;
    if (marker) bindMarkerDomRefs(st, marker);
    var cDeg = Number(st.currCourse || 0);
    var netDeg = signedAngleDiff(cDeg + rawMapRotationDeg);
    var chaseThreshold = st.inChaseVisual ? 42 : 38;
    var wantChase = Boolean(
      isMapTilted() &&
      chase3DEnabled &&
      st.focused &&
      st.chaseSpriteUri &&
      Math.abs(netDeg) <= chaseThreshold
    );
    if (wantChase !== Boolean(st.inChaseVisual)) {
      st.inChaseVisual = wantChase;
      if (st.stageEl) {
        st.stageEl.classList.toggle('chase-mode', wantChase);
      }
      if (st.imgEl) {
        var nextSrc = wantChase ? st.chaseSpriteUri : st.topSpriteUri;
        if (nextSrc && st.imgEl.getAttribute('src') !== nextSrc) {
          st.imgEl.src = nextSrc;
        }
      }
    }
    if (st.rotEl) {
      st.rotEl.style.transform = 'rotate(' + cDeg.toFixed(1) + 'deg)';
    }
  }

  window.setMapPaused = function(paused) {
    isMapPaused = Boolean(paused);
    if (document.body) {
      document.body.classList.toggle('map-paused', isMapPaused);
    }
    if (!isMapPaused) {
      safeInvalidateSize();
      applyMapVehicleZoomScale();
      requestAnimationFrame(safeInvalidateSize);
      ensureAnimationRunning();
    } else if (rafId !== null) {
      cancelAnimationFrame(rafId);
      rafId = null;
    }
  };

  function trimTrailBehindCar(pts, carLat, carLng, courseDeg) {
    if (!pts || pts.length === 0) return [];
    var out = pts.slice();
    var rad = ((courseDeg || 0) * Math.PI) / 180.0;
    var ux = Math.cos(rad);
    var uy = Math.sin(rad);
    var cosLat = Math.max(0.2, Math.cos((carLat * Math.PI) / 180.0));
    while (out.length > 1) {
      var tail = out[out.length - 1];
      var dNorth = (tail[0] - carLat) * 111320.0;
      var dEast = (tail[1] - carLng) * 111320.0 * cosLat;
      var forwardMeters = dNorth * ux + dEast * uy;
      if (forwardMeters > 1.5) {
        out.pop();
      } else {
        break;
      }
    }
    out.push([carLat, carLng]);
    return out;
  }

  function stepVehicleMotion(st, dt, nowMs) {
    var reportedMps = (st.status === 'moving' && st.targetSpeed >= 1)
      ? (Math.min(st.targetSpeed, 160) * 1000.0) / 3600.0
      : 0.0;
    var avgInt = Math.max(0.8, Math.min(16.0, st.avgIntervalSec || 1.0));

    if (st.waypoints && st.waypoints.length > 0) {
      var totalQueueDist = approxMeters(st.currLat, st.currLng, st.waypoints[0].lat, st.waypoints[0].lng);
      for (var i = 0; i < st.waypoints.length - 1; i++) {
        totalQueueDist += approxMeters(
          st.waypoints[i].lat, st.waypoints[i].lng,
          st.waypoints[i + 1].lat, st.waypoints[i + 1].lng
        );
      }

      var paceMps = totalQueueDist / Math.max(1.1, avgInt * 0.90);
      var desiredMps;
      if (st.waypoints.length >= 2 || totalQueueDist > Math.max(48.0, reportedMps * 6.5)) {
        // Gentle catch-up without high-speed teleporting
        desiredMps = Math.min(46.0, Math.max(reportedMps * 1.35, totalQueueDist / Math.max(1.8, avgInt * 0.72)));
      } else if (reportedMps >= 0.8) {
        desiredMps = Math.max(reportedMps * 0.85, Math.min(reportedMps * 1.25, Math.max(reportedMps, paceMps)));
      } else {
        desiredMps = Math.min(18.0, Math.max(2.0, totalQueueDist * 1.4));
      }

      var accelAlpha = Math.min(1.0, 1.0 - Math.exp(-dt * 4.2));
      st.glideSpeedMps += (desiredMps - st.glideSpeedMps) * accelAlpha;
      var budget = Math.max(0.0, st.glideSpeedMps * dt);

      while (st.waypoints.length > 0 && budget > 0.001) {
        var wp = st.waypoints[0];
        var segDist = approxMeters(st.currLat, st.currLng, wp.lat, wp.lng);
        if (segDist <= 0.35 || budget >= segDist) {
          st.currLat = wp.lat;
          st.currLng = wp.lng;
          st.coastMetersUsed = 0.0;
          if (wp.course > 0.5) {
            st.targetCourse = wp.course;
          }
          st.waypoints.shift();
          budget -= segDist;
        } else {
          var frac = budget / segDist;
          if (segDist >= 0.8) {
            st.targetCourse = bearingDegBetween(st.currLat, st.currLng, wp.lat, wp.lng);
          }
          st.currLat += (wp.lat - st.currLat) * frac;
          st.currLng += (wp.lng - st.currLng) * frac;
          st.coastMetersUsed = 0.0;
          budget = 0;
        }
      }
    } else if (st.status === 'moving' && reportedMps >= 0.5) {
      // Bounded smooth micro-coast between GPS packets: never halts abruptly and never overshoots far ahead
      var maxCoast = Math.min(52.0, Math.max(15.0, reportedMps * 4.2));
      var coastUsed = st.coastMetersUsed || 0.0;
      var remainingRatio = Math.max(0.0, 1.0 - coastUsed / maxCoast);
      var desiredCoastMps = (remainingRatio > 0.01)
        ? (reportedMps * 0.78 * Math.sqrt(remainingRatio))
        : 0.0;

      var coastAlpha = Math.min(1.0, 1.0 - Math.exp(-dt * 3.6));
      st.glideSpeedMps += (desiredCoastMps - st.glideSpeedMps) * coastAlpha;

      var step = Math.min(Math.max(0.0, maxCoast - coastUsed), Math.max(0.0, st.glideSpeedMps * dt));
      if (step > 0.001) {
        var rad = ((st.currCourse || 0) * Math.PI) / 180.0;
        var cosLat = Math.max(0.2, Math.cos((st.currLat * Math.PI) / 180.0));
        st.currLat += (step * Math.cos(rad)) / 111320.0;
        st.currLng += (step * Math.sin(rad)) / (111320.0 * cosLat);
        st.coastMetersUsed = coastUsed + step;
      }
    } else {
      st.coastMetersUsed = 0.0;
      st.glideSpeedMps += (0.0 - st.glideSpeedMps) * Math.min(1.0, 1.0 - Math.exp(-dt * 6.0));
      var stopDist = approxMeters(st.currLat, st.currLng, st.serverLat, st.serverLng);
      if (stopDist > 0.1 && stopDist <= 28.0) {
        var stopAlpha = Math.min(1.0, 1.0 - Math.exp(-dt * 5.0));
        st.currLat += (st.serverLat - st.currLat) * stopAlpha;
        st.currLng += (st.serverLng - st.currLng) * stopAlpha;
      }
    }
  }

  function animateFleetFrame(nowMs) {
    if (isMapPaused) {
      rafId = null;
      return;
    }
    var minFrameMs = (Object.keys(vehicleStateById).length > 20) ? 28 : 15;
    if (mapQualityMode === 'low') {
      minFrameMs = Math.max(minFrameMs, 32);
    } else if (mapQualityMode === 'medium') {
      minFrameMs = Math.max(minFrameMs, 18);
    }
    if ((nowMs - lastRenderMs) < minFrameMs) {
      rafId = requestAnimationFrame(animateFleetFrame);
      return;
    }
    lastRenderMs = nowMs;
    var dt = Math.min(0.08, Math.max(0.004, (nowMs - lastTickMs) / 1000.0));
    lastTickMs = nowMs;
    dashStep = (dashStep + dt * 36) % 28;
    var rotBlend = Math.min(1.0, 1.0 - Math.exp(-dt * 7.5));
    var speedBlend = Math.min(1.0, 1.0 - Math.exp(-dt * 4.5));
    var camAlpha = Math.min(1.0, 1.0 - Math.exp(-dt * 8.0));

    if (userPannedMap && !manualPanActive && manualPanResumeAtMs > 0 && nowMs >= manualPanResumeAtMs) {
      userPannedMap = false;
      manualPanResumeAtMs = 0;
      camLat = null;
      camLng = null;
    }

    var currentZoom = map.getZoom();
    var mapCenterNow = map.getCenter();
    var anyActiveWork = false;
    var focusedFollowTarget = null;
    var renderIds = [];

    var keys = Object.keys(vehicleStateById);
    for (var k = 0; k < keys.length; k++) {
      var id = keys[k];
      var st = vehicleStateById[id];
      var marker = markerRegistry[id];
      if (!st || !marker) continue;

      var isVehicleMoving = (st.status === 'moving') || (st.waypoints && st.waypoints.length > 0);
      var needsSettle = !isVehicleMoving && approxMeters(st.currLat, st.currLng, st.serverLat, st.serverLng) > 0.25;
      var courseDelta = Math.abs(((st.targetCourse - st.currCourse + 540) % 360) - 180);
      var focusedNeedsRecenter = Boolean(
        st.focused &&
        !userLocationCompareActive &&
        !userPannedMap &&
        !isMapZooming &&
        !manualPanActive &&
        (isVehicleMoving || approxMeters(mapCenterNow.lat, mapCenterNow.lng, st.currLat, st.currLng) > 2.5)
      );

      if (!isVehicleMoving && !needsSettle && courseDelta < 0.35 && Math.abs(st.targetSpeed - st.currSpeed) < 0.2 && !focusedNeedsRecenter) {
        continue;
      }
      anyActiveWork = true;

      if (isVehicleMoving || needsSettle || courseDelta >= 0.35 || Math.abs(st.targetSpeed - st.currSpeed) >= 0.2) {
        stepVehicleMotion(st, dt, nowMs);
        st.currCourse = shortestAngleLerp(st.currCourse, st.targetCourse, rotBlend);
        st.currSpeed += (st.targetSpeed - st.currSpeed) * speedBlend;

        if (approxMeters(st.lastSetLat || 0, st.lastSetLng || 0, st.currLat, st.currLng) >= 0.8) {
          marker.setLatLng([st.currLat, st.currLng]);
          st.lastSetLat = st.currLat;
          st.lastSetLng = st.currLng;
        } else {
          marker._latlng = L.latLng(st.currLat, st.currLng);
        }
      }

      if (st.focused) {
        focusedFollowTarget = st;
      }
      renderIds.push(id);
    }

    if (userLocationCompareActive && userCompareLatLng && focusedFollowTarget) {
      var comparePts = [userCompareLatLng, [focusedFollowTarget.currLat, focusedFollowTarget.currLng]];
      if (userToCarCasingLine) userToCarCasingLine.setLatLngs(comparePts);
      if (userToCarLine) userToCarLine.setLatLngs(comparePts);
    }

    if (focusedFollowTarget && !userLocationCompareActive && !userPannedMap && !isMapZooming && !manualPanActive) {
      try {
        if (chase3DEnabled && isMapTilted() && !manualRotationLock) {
          var desiredRot = -Number(focusedFollowTarget.currCourse || 0);
          var rotDiff = signedAngleDiff(desiredRot - rawMapRotationDeg);
          if (Math.abs(rotDiff) >= 0.4) {
            applyMapRotation(rawMapRotationDeg + rotDiff * rotBlend, false, false);
            anyActiveWork = true;
          }
        }
        if (camLat === null || camLng === null) {
          camLat = focusedFollowTarget.currLat;
          camLng = focusedFollowTarget.currLng;
        } else {
          camLat += (focusedFollowTarget.currLat - camLat) * camAlpha;
          camLng += (focusedFollowTarget.currLng - camLng) * camAlpha;
        }
        var targetCamLat = camLat;
        var targetCamLng = camLng;
        if (isMapTilted() && chase3DEnabled && currentZoom >= 14) {
          var vpEl = document.getElementById('map-viewport');
          var vpH = (vpEl && vpEl.clientHeight) ? vpEl.clientHeight : 720;
          var aheadPx = Math.min(48, Math.max(24, vpH * 0.06));
          var hdRad = (Number(focusedFollowTarget.currCourse || 0) * Math.PI) / 180.0;
          var cPx = map.project([camLat, camLng], currentZoom);
          var lookPx = L.point(cPx.x + Math.sin(hdRad) * aheadPx, cPx.y - Math.cos(hdRad) * aheadPx);
          var lookLL = map.unproject(lookPx, currentZoom);
          targetCamLat = lookLL.lat;
          targetCamLng = lookLL.lng;
        }
        var centerPx = map.project(map.getCenter(), currentZoom);
        var targetPx = map.project([targetCamLat, targetCamLng], currentZoom);
        var distPx = Math.hypot(targetPx.x - centerPx.x, targetPx.y - centerPx.y);
        if (distPx >= 0.75) {
          map.panTo([targetCamLat, targetCamLng], { animate: false, noMoveStart: true });
        }
      } catch (e) {}
    }

    var pixelOrigin = isMapZooming ? null : map.getPixelOrigin();
    var paddedBounds = null;
    try { paddedBounds = map.getBounds().pad(0.35); } catch (e) {}

    for (var r = 0; r < renderIds.length; r++) {
      var rid = renderIds[r];
      var rst = vehicleStateById[rid];
      var rmarker = markerRegistry[rid];
      if (!rst || !rmarker) continue;

      var inViewport = !paddedBounds || paddedBounds.contains([rst.currLat, rst.currLng]);
      if (inViewport) {
        bindMarkerDomRefs(rst, rmarker);
        if (rst.el) {
          if (!isMapZooming && pixelOrigin) {
            var proj = map.project([rst.currLat, rst.currLng], currentZoom);
            var px = proj.x - pixelOrigin.x;
            var py = proj.y - pixelOrigin.y;
            if (isFinite(px) && isFinite(py)) {
              rst.el.style.transform = 'translate3d(' + px.toFixed(2) + 'px, ' + py.toFixed(2) + 'px, 0)';
            }
          }
          updateMarkerOrientationAndSprite(rst, rmarker);
          var roundedSpd = Math.round(rst.currSpeed);
          if (rst.status === 'moving' && rst.shownSpeed !== roundedSpd) {
            rst.shownSpeed = roundedSpd;
            if (rst.spdEl) {
              rst.spdEl.textContent = String(roundedSpd);
            }
          }
        }

        var poly = trailPolylineById[rid];
        if (poly) {
          var baseTrail = baseTrailsById[rid];
          if (baseTrail && baseTrail.length >= 1) {
            var movedPoly = approxMeters(rst.lastPolyLat || rst.currLat, rst.lastPolyLng || rst.currLng, rst.currLat, rst.currLng);
            if ((nowMs - (rst.lastPolyMs || 0)) >= mapQualityTrailMs || movedPoly >= 4.0) {
              poly.setLatLngs(trimTrailBehindCar(baseTrail, rst.currLat, rst.currLng, rst.currCourse));
              rst.lastPolyMs = nowMs;
              rst.lastPolyLat = rst.currLat;
              rst.lastPolyLng = rst.currLng;
            }
          }
          if (poly._path) {
            poly._path.style.strokeDashoffset = String(-dashStep);
          }
        }
      }
    }

    if (!isMapPaused && (anyActiveWork || (userPannedMap && !manualPanActive && manualPanResumeAtMs > 0 && manualPanResumeAtMs !== Infinity))) {
      rafId = requestAnimationFrame(animateFleetFrame);
    } else {
      rafId = null;
    }
  }

  function compactVehiclePopupInfo(v) {
    return {
      name: v.name,
      speed: v.speed,
      ignition: v.ignition,
      address: v.address,
      todayKm: v.todayKm,
      color: v.color
    };
  }

  window.updateVehicles = function(jsonStr) {
    try {
      var list = JSON.parse(jsonStr);
      if (document.body) {
        document.body.classList.toggle('large-fleet', list.length > 25);
      }
      var movingCount = 0;
      for (var mc = 0; mc < list.length; mc++) {
        if (list[mc].status === 'moving') movingCount++;
      }
      enableHeavyPulse = movingCount <= 5;

      var bounds = [];
      var activeIds = {};
      var focusedMarker = null;
      var focusedIdThisFrame = null;
      var nowMs = performance.now();

      list.forEach(function(v) {
        var idKey = String(v.id);
        activeIds[idKey] = true;
        var existingState = vehicleStateById[idKey];
        var existingMarker = markerRegistry[idKey];

        if (v.trail && v.trail.length >= 1 && v.status === 'moving') {
          baseTrailsById[idKey] = v.trail;
          if (!trailPolylineById[idKey]) {
            var initTailLat = existingState ? existingState.currLat : v.lat;
            var initTailLng = existingState ? existingState.currLng : v.lng;
            var initCourse = existingState ? existingState.currCourse : (v.course || 0);
            trailPolylineById[idKey] = L.polyline(
              trimTrailBehindCar(v.trail, initTailLat, initTailLng, initCourse),
              {
                color: '#16A34A',
                weight: 4.5,
                opacity: 0.85,
                dashArray: '8, 6'
              }
            ).addTo(trailsLayer);
          }
        } else {
          delete baseTrailsById[idKey];
          if (trailPolylineById[idKey]) {
            trailsLayer.removeLayer(trailPolylineById[idKey]);
            delete trailPolylineById[idKey];
          }
        }

        var visKey = v.visualStatus || v.status;
        var spriteKey = visKey + '|' + v.status + '|' + (v.color || '') + '|' + (v.spriteKey || v.iconType || 'car') + '|' + (v.focused ? '1' : '0') + '|' + v.name + '|' + (enableHeavyPulse ? 'p1' : 'p0');

        if (existingMarker && existingState) {
          var prevStatus = existingState.status;
          var serverDeltaMeters = approxMeters(existingState.serverLat, existingState.serverLng, v.lat, v.lng);
          var jumpMeters = approxMeters(existingState.currLat, existingState.currLng, v.lat, v.lng);
          var resolvedCourse = (v.course && v.course > 0.5)
            ? v.course
            : (serverDeltaMeters >= 0.8
                ? bearingDegBetween(existingState.serverLat, existingState.serverLng, v.lat, v.lng)
                : existingState.targetCourse);

          if (serverDeltaMeters >= 0.7) {
            var rawIntSec = (nowMs - (existingState.lastServerMoveMs || nowMs)) / 1000.0;
            if (rawIntSec >= 0.3 && rawIntSec <= 25.0) {
              var clampedInt = Math.max(0.8, Math.min(16.0, rawIntSec));
              existingState.avgIntervalSec = (existingState.avgIntervalSec || 1.0) * 0.65 + clampedInt * 0.35;
            }
            existingState.lastServerMoveMs = nowMs;
            existingState.serverLat = v.lat;
            existingState.serverLng = v.lng;

            if (jumpMeters > 600) {
              existingState.currLat = v.lat;
              existingState.currLng = v.lng;
              existingState.waypoints = [];
              existingState.glideSpeedMps = 0.0;
              existingState.coastMetersUsed = 0.0;
            } else {
              var queue = existingState.waypoints || (existingState.waypoints = []);
              var rad = ((resolvedCourse || 0) * Math.PI) / 180.0;
              var cosLat = Math.max(0.2, Math.cos((v.lat * Math.PI) / 180.0));
              var dNorth = (existingState.currLat - v.lat) * 111320.0;
              var dEast = (existingState.currLng - v.lng) * 111320.0 * cosLat;
              var aheadMeters = dNorth * Math.cos(rad) + dEast * Math.sin(rad);
              var crossMeters = Math.abs(-dNorth * Math.sin(rad) + dEast * Math.cos(rad));

              if (queue.length === 0 && aheadMeters > 0.5 && aheadMeters < 22.0 && crossMeters < 8.0 && v.status === 'moving') {
                var estSpeedMps = (Math.min(v.speed, 160) * 1000.0) / 3600.0;
                var estMaxCoast = Math.min(52.0, Math.max(15.0, estSpeedMps * 4.2));
                existingState.glideSpeedMps *= 0.60;
                existingState.coastMetersUsed = Math.min(
                  estMaxCoast * 0.65,
                  Math.max(existingState.coastMetersUsed || 0.0, aheadMeters)
                );
              } else {
                var lastPt = queue.length > 0 ? queue[queue.length - 1] : null;
                var distFromTail = lastPt ? approxMeters(lastPt.lat, lastPt.lng, v.lat, v.lng) : jumpMeters;
                if (distFromTail >= 0.6) {
                  queue.push({
                    lat: v.lat,
                    lng: v.lng,
                    course: resolvedCourse,
                    speedMps: (Math.min(v.speed, 160) * 1000.0) / 3600.0
                  });
                  if (queue.length > 4) {
                    queue.shift();
                  }
                }
              }
            }
          } else {
            existingState.serverLat = v.lat;
            existingState.serverLng = v.lng;
            if (v.status === 'moving' && prevStatus !== 'moving') {
              existingState.coastMetersUsed = 0.0;
            }
          }

          existingState.name = v.name;
          existingState.activeSpriteKey = v.spriteKey || null;
          existingState.activeChaseSpriteKey = v.chaseSpriteKey || null;
          existingState.topSpriteUri = v.sprite || (v.spriteKey && spriteCatalog[v.spriteKey]) || carSprites[visKey] || carSprites[v.status] || '';
          existingState.chaseSpriteUri = (v.chaseSpriteKey && chaseSpriteCatalog[v.chaseSpriteKey]) || existingState.topSpriteUri || '';
          existingState.latestVehicle = compactVehiclePopupInfo(v);
          if (!existingState.waypoints || existingState.waypoints.length === 0) {
            existingState.targetCourse = resolvedCourse;
          }
          existingState.speed = v.speed;
          existingState.targetSpeed = (v.status === 'moving') ? v.speed : 0;
          existingState.status = v.status;
          existingState.focused = Boolean(v.focused);

          if (existingState.spriteKey !== spriteKey) {
            existingState.spriteKey = spriteKey;
            existingState.el = null;
            existingState.stageEl = null;
            existingState.uprightEl = null;
            existingState.rotEl = null;
            existingState.imgEl = null;
            existingState.spdEl = null;
            existingState.pillEl = null;
            existingState.inChaseVisual = resolveMarkerChaseMode(existingState.currCourse, existingState.focused, existingState.chaseSpriteUri);
            existingMarker.setIcon(L.divIcon({
              className: '',
              html: buildMarkerHtml(v),
              iconSize: [114, 120],
              iconAnchor: [57, 43],
              popupAnchor: [0, -30]
            }));
          } else {
            bindMarkerDomRefs(existingState, existingMarker);
            updateMarkerOrientationAndSprite(existingState, existingMarker);
            if (existingState.pillEl) {
              var expectedCls = 'car-label-pill ' + visKey + (v.focused ? ' focused' : '');
              if (existingState.pillEl.className !== expectedCls) {
                existingState.pillEl.className = expectedCls;
              }
              if (visKey !== 'moving') {
                existingState.pillEl.innerHTML = buildLabelInnerHtml(v.name, visKey, v.speed);
              }
            }
          }
          if (existingMarker.isPopupOpen && existingMarker.isPopupOpen()) {
            existingMarker.setPopupContent(buildPopupHtml(existingState.latestVehicle));
          }
        } else {
          var initSpeedMps = (v.status === 'moving') ? ((Math.min(v.speed, 160) * 1000.0) / 3600.0) : 0.0;
          var initTopUri = v.sprite || (v.spriteKey && spriteCatalog[v.spriteKey]) || carSprites[visKey] || carSprites[v.status] || '';
          var initChaseUri = (v.chaseSpriteKey && chaseSpriteCatalog[v.chaseSpriteKey]) || initTopUri || '';
          vehicleStateById[idKey] = {
            name: v.name,
            activeSpriteKey: v.spriteKey || null,
            activeChaseSpriteKey: v.chaseSpriteKey || null,
            topSpriteUri: initTopUri,
            chaseSpriteUri: initChaseUri,
            inChaseVisual: resolveMarkerChaseMode(v.course || 0, v.focused, initChaseUri),
            latestVehicle: compactVehiclePopupInfo(v),
            currLat: v.lat,
            currLng: v.lng,
            serverLat: v.lat,
            serverLng: v.lng,
            lastSetLat: v.lat,
            lastSetLng: v.lng,
            waypoints: [],
            avgIntervalSec: 1.0,
            lastServerMoveMs: nowMs,
            glideSpeedMps: initSpeedMps,
            coastMetersUsed: 0.0,
            currCourse: v.course || 0,
            targetCourse: v.course || 0,
            currSpeed: (v.status === 'moving') ? v.speed : 0,
            targetSpeed: (v.status === 'moving') ? v.speed : 0,
            shownSpeed: v.speed,
            speed: v.speed,
            lastPolyMs: 0,
            lastPolyLat: v.lat,
            lastPolyLng: v.lng,
            status: v.status,
            focused: Boolean(v.focused),
            spriteKey: spriteKey,
            el: null,
            stageEl: null,
            uprightEl: null,
            rotEl: null,
            imgEl: null,
            spdEl: null,
            pillEl: null
          };
          var divIcon = L.divIcon({
            className: '',
            html: buildMarkerHtml(v),
            iconSize: [114, 120],
            iconAnchor: [57, 43],
            popupAnchor: [0, -30]
          });
          var marker = L.marker([v.lat, v.lng], { icon: divIcon }).bindPopup('');
          marker.on('popupopen', function() {
            var stPopup = vehicleStateById[idKey];
            if (stPopup && stPopup.latestVehicle) {
              marker.setPopupContent(buildPopupHtml(stPopup.latestVehicle));
            }
          });
          marker.on('click', function() {
            if (window.AndroidMapBridge && window.AndroidMapBridge.onSelectVehicle) {
              window.AndroidMapBridge.onSelectVehicle(v.id);
            }
          });
          marker.addTo(markersLayer);
          markerRegistry[idKey] = marker;
        }

        bounds.push([v.lat, v.lng]);
        if (v.focused) {
          focusedMarker = markerRegistry[idKey];
          focusedIdThisFrame = v.id;
        }
      });

      Object.keys(markerRegistry).forEach(function(idKey) {
        if (!activeIds[idKey]) {
          markersLayer.removeLayer(markerRegistry[idKey]);
          delete markerRegistry[idKey];
          delete vehicleStateById[idKey];
          delete baseTrailsById[idKey];
          if (trailPolylineById[idKey]) {
            trailsLayer.removeLayer(trailPolylineById[idKey]);
            delete trailPolylineById[idKey];
          }
        }
      });

      lastBounds = bounds;
      if (userLocationCompareActive && userCompareLatLng) {
        syncUserToCarOverlay(pendingUserCompareFit, lastCompareBottomSheet);
      } else if (focusedMarker && focusedIdThisFrame !== lastFocusedVehicleId) {
        lastFocusedVehicleId = focusedIdThisFrame;
        userPannedMap = false;
        manualPanActive = false;
        manualPanResumeAtMs = 0;
        var fLatLng = focusedMarker.getLatLng();
        camLat = fLatLng.lat;
        camLng = fLatLng.lng;
        map.setView(fLatLng, Math.max(map.getZoom(), 17), { animate: false });
        applyMapVehicleZoomScale();
        if (chase3DEnabled && !userLocationCompareActive) {
          manualRotationLock = false;
          applyMapTilt(32);
          var fStateInit = vehicleStateById[String(focusedIdThisFrame)];
          if (fStateInit) {
            applyMapRotation(-Number(fStateInit.currCourse || 0), false, true);
          }
        }
      } else if (!focusedIdThisFrame) {
        lastFocusedVehicleId = null;
        camLat = null;
        camLng = null;
        if (isMapTilted()) {
          applyMapTilt(0);
        }
        if (isMapRotated()) {
          manualRotationLock = false;
          var normR = ((rawMapRotationDeg % 360) + 360) % 360;
          var deltaR = normR > 180 ? (360 - normR) : -normR;
          applyMapRotation(rawMapRotationDeg + deltaR, true, true);
        }
        if (!initialFitDone && bounds.length > 0) {
          var initPad = getVisiblePadding(54, 54, 54, 54);
          map.fitBounds(bounds, {
            paddingTopLeft: initPad.paddingTopLeft,
            paddingBottomRight: initPad.paddingBottomRight,
            maxZoom: 14
          });
          applyMapVehicleZoomScale();
          initialFitDone = true;
        }
      }
      ensureAnimationRunning();
    } catch (e) {}
  };
</script>
</body>
</html>
""".trimIndent()

internal fun triggerMapActionVibration(context: Context, haptic: HapticFeedback) {
    runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(28L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(28L)
            }
        }
    }
}

@Composable
private fun DistanceFromYouCard(
    userLocation: Pair<Double, Double>?,
    vehicleLocation: Pair<Double, Double>,
    distanceUnit: String,
    gpsEnabled: Boolean,
    isBangla: Boolean = false,
    onDirectionsClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val distanceLabel = remember(userLocation, vehicleLocation, distanceUnit, gpsEnabled, isBangla) {
        when {
            userLocation != null -> {
                val meters = computeStraightLineDistanceMeters(
                    lat1 = userLocation.first,
                    lng1 = userLocation.second,
                    lat2 = vehicleLocation.first,
                    lng2 = vehicleLocation.second
                )
                formatStraightLineDistanceLabel(meters, distanceUnit)
            }
            !gpsEnabled -> if (isBangla) "জিপিএস বন্ধ" else "GPS Off"
            else -> if (isBangla) "খোঁজা হচ্ছে..." else "Locating..."
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFAFFFFFF),
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 380.dp)
            .testTag("map_distance_from_you_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.MyLocation,
                        contentDescription = null,
                        tint = MapTeal,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (isBangla) "আপনার থেকে দূরত্ব" else "Distance from you",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp,
                        color = MutedText
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("map_distance_card_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = if (isBangla) "দূরত্ব কার্ড বন্ধ করুন" else "Close distance card",
                        tint = MutedText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = distanceLabel,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        color = Color(0xFF1F2937),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (userLocation != null) {
                            if (isBangla) "সরাসরি দূরত্ব" else "in a straight line"
                        } else if (!gpsEnabled) {
                            if (isBangla) "ফোনের জিপিএস চালু করুন" else "turn on phone GPS"
                        } else {
                            if (isBangla) "ফোনের লোকেশনের জন্য অপেক্ষা করছে" else "waiting for phone location"
                        },
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 11.5.sp,
                        color = MutedText
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onDirectionsClick,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color(0xFFC94A4A),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .testTag("map_distance_directions_btn")
                ) {
                    Text(
                        text = if (isBangla) "দিকনির্দেশনা" else "Directions",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

internal fun computeStraightLineDistanceMeters(
    lat1: Double,
    lng1: Double,
    lat2: Double,
    lng2: Double
): Double {
    val earthRadiusMeters = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLng / 2.0) * sin(dLng / 2.0)
    val c = 2.0 * atan2(sqrt(a), sqrt(maxOf(0.0, 1.0 - a)))
    return earthRadiusMeters * c
}

internal fun formatStraightLineDistanceLabel(meters: Double, distanceUnit: String): String {
    val safeMeters = meters.coerceAtLeast(0.0)
    val isImperial = distanceUnit.equals("Imperial", ignoreCase = true)
    return if (isImperial) {
        val miles = safeMeters / 1609.344
        when {
            miles < 0.2 -> "${(safeMeters * 3.28084).roundToInt()} ft"
            miles < 100.0 -> "${String.format(Locale.US, "%.1f", miles)} mi"
            else -> "${miles.roundToInt()} mi"
        }
    } else {
        val km = safeMeters / 1000.0
        when {
            safeMeters < 1000.0 -> "${safeMeters.roundToInt()} m"
            km < 100.0 -> "${String.format(Locale.US, "%.1f", km)} km"
            else -> "${km.roundToInt()} km"
        }
    }
}

internal fun buildGoogleMapsLocationUri(vehicle: FleetVehicle): Uri {
    val label = Uri.encode(
        vehicle.name.ifBlank { vehicle.plateNumber }.ifBlank { "Vehicle" }
    )
    return Uri.parse(
        "geo:${vehicle.latitude},${vehicle.longitude}?q=${vehicle.latitude},${vehicle.longitude}($label)"
    )
}

internal fun buildGoogleMapsLocationIntent(vehicle: FleetVehicle): Intent {
    return Intent(Intent.ACTION_VIEW, buildGoogleMapsLocationUri(vehicle)).apply {
        setPackage("com.google.android.apps.maps")
    }
}

internal fun openVehicleInGoogleMaps(
    context: Context,
    vehicle: FleetVehicle,
    isBangla: Boolean,
    onShowMessage: (String) -> Unit
) {
    if (vehicle.latitude == 0.0 && vehicle.longitude == 0.0) {
        onShowMessage(
            if (isBangla) "গাড়ির জিপিএস অবস্থান পাওয়া যায়নি"
            else "Vehicle GPS coordinates unavailable"
        )
        return
    }
    fun launchIntent(intent: Intent): Boolean {
        if (context !is android.app.Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    val mapsAppIntent = buildGoogleMapsLocationIntent(vehicle)
    if (launchIntent(mapsAppIntent)) return

    val anyMapsIntent = Intent(Intent.ACTION_VIEW, buildGoogleMapsLocationUri(vehicle))
    if (launchIntent(anyMapsIntent)) return

    val webMapsUri = Uri.parse(
        "https://www.google.com/maps/search/?api=1&query=${vehicle.latitude},${vehicle.longitude}"
    )
    if (launchIntent(Intent(Intent.ACTION_VIEW, webMapsUri))) return

    onShowMessage(
        if (isBangla) "গুগল ম্যাপ খোলার জন্য কোনো অ্যাপ পাওয়া যায়নি"
        else "No app installed to open Google Maps"
    )
}

@Composable
private fun HudLivePulseDot(vehicleId: Long) {
    val livePulse = rememberInfiniteTransition(label = "hud_live_$vehicleId")
    val hudAlphaState = livePulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hud_live_alpha"
    )
    Box(
        modifier = Modifier
            .size(6.dp)
            .graphicsLayer { alpha = hudAlphaState.value }
            .clip(CircleShape)
            .background(MapGreen)
    )
}

private enum class MapQualityMode(
    val jsKey: String,
    val label: String,
    val dots: String
) {
    LOW("low", "Low", "●○○"),
    MEDIUM("medium", "Medium", "●●○"),
    HIGH("high", "High", "●●●");

    fun next(): MapQualityMode = when (this) {
        HIGH -> LOW
        LOW -> MEDIUM
        MEDIUM -> HIGH
    }
}
