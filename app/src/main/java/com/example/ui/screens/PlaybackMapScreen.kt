package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.FleetVehicle
import com.example.data.GpswoxApiClient
import com.example.data.PlaybackPoint
import com.example.data.PlaybackStopSegment
import com.example.data.PlaybackTimelineSegment
import com.example.data.PlaybackTripSegment
import com.example.data.VehicleIconType
import com.example.data.VehicleMotionStatus
import com.example.data.VehiclePlaybackSummary
import com.example.ui.PlaybackUiState
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.components.ShareLiveLocationSheet
import com.example.ui.components.VehicleLiveShareTarget
import com.example.ui.theme.AppIcons
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val PlayRed = Color(0xFFD91E2A)
private val PlayNavy = Color(0xFF0E2546)
private val PlayGreen = Color(0xFF16A34A)
private val PlayAmber = Color(0xFFF59E0B)
private val PlayMuted = Color(0xFF64748B)
private val PlayIndigo = Color(0xFF4F46E5)

private fun localizePlaybackRangeLabel(label: String, isBangla: Boolean): String {
    if (!isBangla) return label
    return when (label) {
        "Today" -> "আজ"
        "Yesterday" -> "গতকাল"
        "Last 3 days" -> "গত ৩ দিন"
        "Last 7 days" -> "গত ৭ দিন"
        else -> label
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackMapScreen(
    playbackState: PlaybackUiState,
    vehicle: FleetVehicle?,
    distanceUnit: String,
    selectedRangeLabel: String,
    onSelectDateRange: (label: String, fromDate: String, toDate: String) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false,
    onShowMessage: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    val showMessage: (String) -> Unit = remember(context, onShowMessage) {
        { msg ->
            if (onShowMessage != null) {
                onShowMessage(msg)
            } else {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }
    var showRangeMenu by remember { mutableStateOf(false) }
    var showCustomDatePicker by remember { mutableStateOf(false) }
    var shareLiveTarget by remember { mutableStateOf<VehicleLiveShareTarget?>(null) }
    val localizedRangeLabel = localizePlaybackRangeLabel(selectedRangeLabel, isBangla)

    val vehicleTitle = when (playbackState) {
        is PlaybackUiState.Loading -> playbackState.vehicleName
        is PlaybackUiState.Error -> playbackState.vehicleName
        is PlaybackUiState.Ready -> playbackState.summary.deviceName
        PlaybackUiState.Hidden -> vehicle?.name.orEmpty()
    }

    val isImperial = distanceUnit.equals("Imperial", ignoreCase = true)
    val distUnitLabel = if (isImperial) "mi" else "km"
    val speedUnitLabel = if (isImperial) "mph" else "km/h"
    val distFactor = if (isImperial) 0.621371 else 1.0

    Surface(
        color = Color(0xFFF4F6FA),
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar matching Screenshot 4
            Surface(
                color = Color.White,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("playback_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isBangla) "পেছনে যান" else "Back",
                            tint = PlayNavy
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "VIP GPS",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = PlayRed,
                            letterSpacing = 0.6.sp
                        )
                        Text(
                            text = stringResource(R.string.brand_scrutiny_subtitle),
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.35.sp,
                            color = PlayMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isBangla) "$vehicleTitle প্লেব্যাক" else "$vehicleTitle Playback",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = PlayNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("playback_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = if (isBangla) "রিফ্রেশ করুন" else "Refresh playback",
                            tint = PlayNavy
                        )
                    }

                    Box {
                        Surface(
                            onClick = { showRangeMenu = true },
                            shape = CircleShape,
                            color = Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, Color(0xFFDCE3EE)),
                            modifier = Modifier.testTag("playback_date_selector")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.CalendarMonth,
                                    contentDescription = null,
                                    tint = PlayNavy,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = localizedRangeLabel,
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    color = PlayNavy
                                )
                                Text(
                                    text = "▾",
                                    fontSize = 12.sp,
                                    color = PlayMuted
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showRangeMenu,
                            onDismissRequest = { showRangeMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isBangla) "আজ" else "Today") },
                                onClick = {
                                    showRangeMenu = false
                                    val iso = offsetDateIso(0)
                                    onSelectDateRange("Today", iso, iso)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isBangla) "গতকাল" else "Yesterday") },
                                onClick = {
                                    showRangeMenu = false
                                    val iso = offsetDateIso(-1)
                                    onSelectDateRange("Yesterday", iso, iso)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isBangla) "গত ৩ দিন" else "Last 3 days") },
                                onClick = {
                                    showRangeMenu = false
                                    onSelectDateRange("Last 3 days", offsetDateIso(-2), offsetDateIso(0))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isBangla) "গত ৭ দিন" else "Last 7 days") },
                                onClick = {
                                    showRangeMenu = false
                                    onSelectDateRange("Last 7 days", offsetDateIso(-6), offsetDateIso(0))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isBangla) "কাস্টম তারিখ..." else "Custom date...") },
                                onClick = {
                                    showRangeMenu = false
                                    showCustomDatePicker = true
                                }
                            )
                        }
                    }
                }
            }

            // Body
            when (playbackState) {
                PlaybackUiState.Hidden -> Unit

                is PlaybackUiState.Loading -> {
                    AppPullToRefreshBox(
                        isRefreshing = true,
                        onRefresh = onRetry,
                        testTag = "playback_pull_refresh",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = PlayRed)
                                Text(
                                    text = if (isBangla) {
                                        "$localizedRangeLabel-এর রুট ইতিহাস লোড হচ্ছে..."
                                    } else {
                                        "Loading route history for $selectedRangeLabel..."
                                    },
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 14.sp,
                                    color = PlayNavy
                                )
                            }
                        }
                    }
                }

                is PlaybackUiState.Error -> {
                    AppPullToRefreshBox(
                        isRefreshing = false,
                        onRefresh = onRetry,
                        testTag = "playback_pull_refresh",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White,
                                shadowElevation = 3.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.History,
                                        contentDescription = null,
                                        tint = PlayRed,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = playbackState.message,
                                        color = PlayNavy,
                                        fontSize = 14.sp
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        TextButton(onClick = onDismiss) {
                                            Text(if (isBangla) "বন্ধ করুন" else "Close", color = PlayMuted)
                                        }
                                        Button(
                                            onClick = onRetry,
                                            colors = ButtonDefaults.buttonColors(containerColor = PlayRed)
                                        ) {
                                            Text(if (isBangla) "আবার চেষ্টা" else "Retry")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                is PlaybackUiState.Ready -> {
                    val summary = playbackState.summary
                    val engineHoursLabel = remember(summary) {
                        GpswoxApiClient.computePlaybackEngineHoursLabel(summary)
                    }
                    PlaybackReadyBody(
                        summary = summary,
                        engineHoursLabel = engineHoursLabel,
                        vehicle = vehicle,
                        distUnitLabel = distUnitLabel,
                        speedUnitLabel = speedUnitLabel,
                        distFactor = distFactor,
                        isBangla = isBangla,
                        onRefresh = onRetry,
                        onShareSummary = {
                            val summaryText = buildString {
                                if (isBangla) {
                                    append("VIP GPS রুট প্লেব্যাক: ${summary.deviceName}\n")
                                    append("সময়সীমা: $localizedRangeLabel\n")
                                    append("মোট দূরত্ব: ${summary.distanceLabel}\n")
                                    append("সর্বোচ্চ গতি: ${summary.topSpeedKmh} km/h\n")
                                    append("চলছে: ${summary.moveDuration} • আইডল: ${summary.idleDuration}\n")
                                    append("ইঞ্জিন চলেছে: $engineHoursLabel • বন্ধ: ${summary.stopDuration}")
                                } else {
                                    append("VIP GPS Route Playback: ${summary.deviceName}\n")
                                    append("Range: $selectedRangeLabel\n")
                                    append("Total Distance: ${summary.distanceLabel}\n")
                                    append("Top Speed: ${summary.topSpeedKmh} km/h\n")
                                    append("Moving: ${summary.moveDuration} • Idle: ${summary.idleDuration}\n")
                                    append("Engine hours: $engineHoursLabel • Stopped: ${summary.stopDuration}")
                                }
                            }
                            val liveVehicle = vehicle?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }
                            val fallbackPoint = summary.points.lastOrNull { it.latitude != 0.0 || it.longitude != 0.0 }
                            val shareLat = liveVehicle?.latitude ?: fallbackPoint?.latitude ?: 0.0
                            val shareLng = liveVehicle?.longitude ?: fallbackPoint?.longitude ?: 0.0
                            if (shareLat == 0.0 && shareLng == 0.0) {
                                showMessage(
                                    if (isBangla) "গাড়ির জিপিএস অবস্থান পাওয়া যায়নি"
                                    else "Vehicle GPS coordinates unavailable"
                                )
                            } else {
                                val rawSpeedKmh = liveVehicle?.speedKmh ?: fallbackPoint?.speedKmh ?: 0
                                val displaySpeed = (rawSpeedKmh * distFactor).roundToInt()
                                val statusLabel = when {
                                    liveVehicle != null -> when (liveVehicle.status) {
                                        VehicleMotionStatus.Moving -> if (isBangla) "চলমান" else "Moving"
                                        VehicleMotionStatus.Idle -> if (isBangla) "আইডল" else "Idle"
                                        VehicleMotionStatus.Stopped -> if (isBangla) "বন্ধ" else "Stopped"
                                    }
                                    fallbackPoint != null -> when {
                                        fallbackPoint.speedKmh > 5 -> if (isBangla) "চলমান" else "Moving"
                                        fallbackPoint.speedKmh >= 1 -> if (isBangla) "আইডল" else "Idle"
                                        else -> if (isBangla) "বন্ধ" else "Stopped"
                                    }
                                    else -> null
                                }
                                shareLiveTarget = VehicleLiveShareTarget(
                                    vehicleName = liveVehicle?.name ?: summary.deviceName,
                                    plateNumber = liveVehicle?.plateNumber.orEmpty(),
                                    latitude = shareLat,
                                    longitude = shareLng,
                                    speedKmh = displaySpeed,
                                    speedUnitLabel = speedUnitLabel,
                                    address = liveVehicle?.address ?: vehicle?.address,
                                    statusLabel = statusLabel,
                                    timestampLabel = liveVehicle?.lastTime?.takeIf { it.isNotBlank() }
                                        ?: fallbackPoint?.time,
                                    playbackSummaryText = summaryText
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    shareLiveTarget?.let { target ->
        ShareLiveLocationSheet(
            target = target,
            isBangla = isBangla,
            onShowMessage = showMessage,
            onDismiss = { shareLiveTarget = null }
        )
    }

    if (showCustomDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showCustomDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCustomDatePicker = false
                        val millis = datePickerState.selectedDateMillis ?: return@TextButton
                        val date = Date(millis)
                        val iso = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd").format(date)
                        val label = GpswoxApiClient.getThreadLocalDateFormat("dd MMM").format(date)
                        onSelectDateRange(label, iso, iso)
                    }
                ) {
                    Text(if (isBangla) "লোড" else "Load", color = PlayRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDatePicker = false }) {
                    Text(if (isBangla) "বাতিল" else "Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun PlaybackReadyBody(
    summary: VehiclePlaybackSummary,
    engineHoursLabel: String,
    vehicle: FleetVehicle?,
    distUnitLabel: String,
    speedUnitLabel: String,
    distFactor: Double,
    isBangla: Boolean = false,
    onRefresh: () -> Unit,
    onShareSummary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val points = summary.points
    var currentIndex by remember(summary) { mutableIntStateOf(0) }
    var seekRequestSeq by remember(summary) { mutableIntStateOf(0) }
    var pendingSeekIndex by remember(summary) { mutableIntStateOf(0) }
    var isPlaying by remember(summary) { mutableStateOf(false) }
    var speedMultiplier by remember { mutableIntStateOf(1) }
    var followCamera by remember(summary) { mutableStateOf(true) }
    var showRoutePath by remember { mutableStateOf(true) }
    var layerIndex by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val cumulativeKmList = remember(points) {
        if (points.isEmpty()) emptyList()
        else {
            val acc = DoubleArray(points.size)
            var sum = 0.0
            for (i in 1 until points.size) {
                sum += GpswoxApiClient.computePathDistanceKm(listOf(points[i - 1], points[i]))
                acc[i] = sum
            }
            acc.toList()
        }
    }

    val parkingStops = remember(points, summary.segments) {
        val fromSegments = summary.segments.filterIsInstance<PlaybackStopSegment>().map {
            ParkingStopMarker(
                number = it.stopNumber,
                latitude = it.latitude,
                longitude = it.longitude,
                time = it.startTime
            )
        }
        if (fromSegments.isNotEmpty()) fromSegments.take(25) else extractParkingStops(points)
    }

    val stepDurationMs = remember(speedMultiplier) { playbackStepDurationMs(speedMultiplier) }

    fun requestSeek(targetIdx: Int) {
        val clamped = targetIdx.coerceIn(0, (points.size - 1).coerceAtLeast(0))
        currentIndex = clamped
        pendingSeekIndex = clamped
        seekRequestSeq += 1
    }

    val currentPoint = points.getOrNull(currentIndex)
    val currentStatus = when {
        currentPoint == null -> "Stopped"
        currentPoint.speedKmh > 5 -> "Moving"
        currentPoint.speedKmh >= 1 -> "Idle"
        else -> "Stopped"
    }
    val statusColor = when (currentStatus) {
        "Moving" -> PlayGreen
        "Idle" -> PlayAmber
        else -> PlayRed
    }
    val statusBg = when (currentStatus) {
        "Moving" -> Color(0xFFDCFCE7)
        "Idle" -> Color(0xFFFEF3C7)
        else -> Color(0xFFFEE2E2)
    }
    val iconKey = vehicle?.iconTypeKey ?: VehicleIconType.Car.key
    val customIconUri = vehicle?.customIconDataUri

    if (points.isEmpty()) {
        AppPullToRefreshBox(
            isRefreshing = false,
            onRefresh = onRefresh,
            testTag = "playback_pull_refresh",
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFFE8EEF5))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    shadowElevation = 3.dp,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Route,
                            contentDescription = null,
                            tint = PlayMuted,
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = if (isBangla) "এই তারিখে কোনো রুট পয়েন্ট পাওয়া যায়নি" else "No route points recorded for this date",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = PlayNavy
                        )
                        Text(
                            text = if (isBangla) {
                                "রুট প্লেব্যাক দেখতে ওপরের মেনু থেকে অন্য তারিখ নির্বাচন করুন।"
                            } else {
                                "Select another date range from the top menu to view route playback."
                            },
                            fontSize = 12.5.sp,
                            color = PlayMuted
                        )
                    }
                }
            }
        }
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val scope = rememberCoroutineScope()
        val listState = rememberLazyListState()

        val collapsedHeightDp = minOf(282.dp, maxHeight * 0.40f)
        val minimizedHeightDp = minOf(66.dp, maxOf(58.dp, collapsedHeightDp * 0.45f))
        val expandedHeightDp = maxOf(collapsedHeightDp + 160.dp, maxHeight * 0.82f)
        val minimizedPx = with(density) { minimizedHeightDp.toPx() }
        val collapsedPx = with(density) { collapsedHeightDp.toPx() }
        val expandedPx = with(density) { expandedHeightDp.toPx() }

        val sheetHeightAnim = remember(collapsedPx) { Animatable(collapsedPx) }
        LaunchedEffect(minimizedPx, collapsedPx, expandedPx) {
            val clamped = sheetHeightAnim.value.coerceIn(minimizedPx, expandedPx)
            if (clamped != sheetHeightAnim.value) {
                sheetHeightAnim.snapTo(clamped)
            }
        }

        val currentSheetHeightDp = with(density) { sheetHeightAnim.value.toDp() }
        val maxMapBottomPaddingDp = (collapsedHeightDp - 16.dp).coerceAtLeast(0.dp)
        val mapBottomPaddingDp = (currentSheetHeightDp - 16.dp).coerceIn(0.dp, maxMapBottomPaddingDp)
        val isMinimized by remember(minimizedPx, collapsedPx) {
            derivedStateOf { sheetHeightAnim.value < (minimizedPx + collapsedPx) * 0.5f }
        }
        val isExpanded by remember(collapsedPx, expandedPx) {
            derivedStateOf { sheetHeightAnim.value > (collapsedPx + expandedPx) * 0.5f }
        }

        fun resolveSnapTarget(
            currentPx: Float,
            velocityY: Float = 0f,
            dragDeltaPx: Float = 0f
        ): Float {
            val dragThresholdPx = with(density) { 18.dp.toPx() }
            if (velocityY < -420f) {
                return if (currentPx < collapsedPx - 2f) collapsedPx else expandedPx
            }
            if (velocityY > 420f) {
                return if (currentPx > collapsedPx + 2f) collapsedPx else minimizedPx
            }
            if (dragDeltaPx < -dragThresholdPx) {
                return when {
                    currentPx < collapsedPx - 4f ->
                        if (currentPx > minimizedPx + (collapsedPx - minimizedPx) * 0.22f) collapsedPx else minimizedPx
                    currentPx > collapsedPx + (expandedPx - collapsedPx) * 0.22f -> expandedPx
                    else -> collapsedPx
                }
            }
            if (dragDeltaPx > dragThresholdPx) {
                return when {
                    currentPx > collapsedPx + 4f ->
                        if (currentPx < expandedPx - (expandedPx - collapsedPx) * 0.22f) collapsedPx else expandedPx
                    currentPx < collapsedPx - (collapsedPx - minimizedPx) * 0.22f -> minimizedPx
                    else -> collapsedPx
                }
            }
            val midMinCol = (minimizedPx + collapsedPx) * 0.5f
            val midColExp = (collapsedPx + expandedPx) * 0.5f
            return when {
                currentPx < midMinCol -> minimizedPx
                currentPx < midColExp -> collapsedPx
                else -> expandedPx
            }
        }

        fun animateSheetTo(targetPx: Float) {
            scope.launch {
                sheetHeightAnim.animateTo(
                    targetValue = targetPx.coerceIn(minimizedPx, expandedPx),
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                )
            }
        }

        val sheetNestedScroll = remember(minimizedPx, collapsedPx, expandedPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    val deltaY = available.y
                    // Pulling UP while sheet isn't fully expanded -> grow sheet first
                    if (deltaY < 0f && sheetHeightAnim.value < expandedPx - 0.5f) {
                        val prev = sheetHeightAnim.value
                        val next = (prev - deltaY).coerceIn(minimizedPx, expandedPx)
                        val consumedY = prev - next
                        scope.launch { sheetHeightAnim.snapTo(next) }
                        return Offset(0f, consumedY)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    val deltaY = available.y
                    // Pulling DOWN at the very top of LazyColumn -> tuck sheet all the way down
                    if (deltaY > 0f && sheetHeightAnim.value > minimizedPx + 0.5f) {
                        val prev = sheetHeightAnim.value
                        val next = (prev - deltaY).coerceIn(minimizedPx, expandedPx)
                        val consumedY = prev - next
                        scope.launch { sheetHeightAnim.snapTo(next) }
                        return Offset(0f, consumedY)
                    }
                    return Offset.Zero
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    val current = sheetHeightAnim.value
                    val nearMinimized = kotlin.math.abs(current - minimizedPx) <= 1f
                    val nearCollapsed = kotlin.math.abs(current - collapsedPx) <= 1f
                    val nearExpanded = kotlin.math.abs(current - expandedPx) <= 1f
                    if (!nearMinimized && !nearCollapsed && !nearExpanded) {
                        val target = resolveSnapTarget(currentPx = current, velocityY = available.y)
                        sheetHeightAnim.animateTo(
                            targetValue = target,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                    return Velocity.Zero
                }
            }
        }

        // Map viewport positioned strictly above the Playback control shutter
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = mapBottomPaddingDp)
        ) {
            PlaybackLeafletWebView(
                points = points,
                parkingStops = parkingStops,
                seekIndex = pendingSeekIndex,
                seekRequestSeq = seekRequestSeq,
                isPlaying = isPlaying,
                stepDurationMs = stepDurationMs,
                iconTypeKey = iconKey,
                customIconDataUri = customIconUri,
                layerIndex = layerIndex,
                showRoutePath = showRoutePath,
                followCamera = followCamera && (isPlaying || currentIndex > 0),
                onIndexFromJs = { idx, reachedEnd ->
                    currentIndex = idx.coerceIn(0, (points.size - 1).coerceAtLeast(0))
                    if (reachedEnd) {
                        isPlaying = false
                    }
                },
                onUserMapDrag = { followCamera = false },
                onWebViewReady = { webViewRef = it },
                modifier = Modifier.fillMaxSize()
            )

            // Floating Left Action Buttons (Layers, Route, Fit, Share)
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = { layerIndex = (layerIndex + 1) % 4 },
                    shape = CircleShape,
                    color = PlayIndigo,
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .size(42.dp)
                        .testTag("playback_layers_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.Layers,
                            contentDescription = if (isBangla) "ম্যাপ লেয়ার বদলান" else "Switch map layer",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Surface(
                    onClick = { showRoutePath = !showRoutePath },
                    shape = CircleShape,
                    color = if (showRoutePath) PlayGreen else Color(0xFF475569),
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .size(42.dp)
                        .testTag("playback_route_toggle_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.Route,
                            contentDescription = if (isBangla) "রুট পথ চালু/বন্ধ" else "Toggle route path",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Surface(
                    onClick = {
                        followCamera = false
                        webViewRef?.evaluateJavascript("if (window.fitPlaybackBounds) { window.fitPlaybackBounds(); }", null)
                    },
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .size(42.dp)
                        .testTag("playback_fit_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.CenterFocusStrong,
                            contentDescription = if (isBangla) "রুট ফিট করুন" else "Fit route",
                            tint = PlayNavy,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Surface(
                    onClick = onShareSummary,
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .size(42.dp)
                        .testTag("playback_share_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = if (isBangla) "লাইভ লোকেশন শেয়ার" else "Share live location",
                            tint = Color(0xFFC026D3),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Legend Pill riding neatly just above the playback shutter top edge (cleared from left action buttons)
            Surface(
                shape = CircleShape,
                color = Color(0xF5FFFFFF),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 64.dp, end = 12.dp, bottom = 22.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LegendDotItem(color = PlayGreen, label = if (isBangla) "চলছে" else "Moving", square = false)
                    LegendDotItem(color = PlayAmber, label = if (isBangla) "আইডল" else "Idle", square = false)
                    LegendDotItem(color = PlayRed, label = if (isBangla) "বন্ধ" else "Stopped", square = true)
                }
            }
        }

        // Slide-up / Slide-down Bottom Playback Shutter (tucks to bottom peek bar, expands to 82%)
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            shadowElevation = 14.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(currentSheetHeightDp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                var headerCumulativeDragPx by remember { mutableFloatStateOf(0f) }
                // Draggable Top Sheet Handle + Header ("Playback control" | Tuck/Restore | "Details ▴/▾")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(minimizedPx, collapsedPx, expandedPx) {
                            detectVerticalDragGestures(
                                onDragStart = { headerCumulativeDragPx = 0f },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    headerCumulativeDragPx += dragAmount
                                    val next = (sheetHeightAnim.value - dragAmount)
                                        .coerceIn(minimizedPx, expandedPx)
                                    scope.launch { sheetHeightAnim.snapTo(next) }
                                },
                                onDragEnd = {
                                    animateSheetTo(
                                        resolveSnapTarget(
                                            currentPx = sheetHeightAnim.value,
                                            dragDeltaPx = headerCumulativeDragPx
                                        )
                                    )
                                    headerCumulativeDragPx = 0f
                                },
                                onDragCancel = {
                                    animateSheetTo(
                                        resolveSnapTarget(
                                            currentPx = sheetHeightAnim.value,
                                            dragDeltaPx = headerCumulativeDragPx
                                        )
                                    )
                                    headerCumulativeDragPx = 0f
                                }
                            )
                        }
                        .padding(start = 14.dp, end = 10.dp, top = 2.dp, bottom = 2.dp)
                        .testTag("playback_shutter_header")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                val target = when {
                                    isMinimized -> collapsedPx
                                    isExpanded -> collapsedPx
                                    else -> minimizedPx
                                }
                                animateSheetTo(target)
                            }
                            .padding(top = 5.dp, bottom = 3.dp)
                            .testTag("playback_shutter_handle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF94A3B8))
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBangla) "প্লেব্যাক নিয়ন্ত্রণ" else "Playback control",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = PlayNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    if (isMinimized) {
                                        animateSheetTo(collapsedPx)
                                    }
                                }
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Surface(
                                onClick = {
                                    val target = when {
                                        isMinimized -> collapsedPx
                                        isExpanded -> collapsedPx
                                        else -> minimizedPx
                                    }
                                    animateSheetTo(target)
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isMinimized) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                                modifier = Modifier.testTag("playback_shutter_minimize_btn")
                            ) {
                                Icon(
                                    imageVector = if (isMinimized) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = when {
                                        isMinimized -> if (isBangla) "সাটার উপরে তুলুন" else "Open shutter"
                                        isExpanded -> if (isBangla) "সাটার ছোট করুন" else "Collapse shutter"
                                        else -> if (isBangla) "সাটার নিচে নামান" else "Minimize shutter"
                                    },
                                    tint = if (isMinimized) Color(0xFF15803D) else PlayNavy,
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .size(18.dp)
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val target = when {
                                            isMinimized -> collapsedPx
                                            isExpanded -> collapsedPx
                                            else -> expandedPx
                                        }
                                        animateSheetTo(target)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("playback_details_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = when {
                                        isMinimized -> if (isBangla) "খুলুন" else "Show"
                                        else -> if (isBangla) "বিস্তারিত" else "Details"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    color = PlayRed
                                )
                                Text(
                                    text = if (isMinimized || isExpanded) "▴" else "▾",
                                    fontSize = 13.sp,
                                    color = PlayRed
                                )
                            }
                        }
                    }
                }

                // Scrollable Sheet Content (Controls + Live Telemetry + Moving/Idle/EngineHours/Stopped + Trips & Stops)
                val bodyAlpha = ((sheetHeightAnim.value - minimizedPx) / (collapsedPx - minimizedPx).coerceAtLeast(1f) * 3f)
                    .coerceIn(0f, 1f)
                AppPullToRefreshBox(
                    isRefreshing = false,
                    onRefresh = onRefresh,
                    testTag = "playback_pull_refresh",
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .alpha(bodyAlpha)
                ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(sheetNestedScroll)
                        .testTag("playback_sheet_list"),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 1. Playback Control Card (slim & compact)
                    item(key = "playback_controls") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFFAFBFD),
                            border = BorderStroke(1.dp, Color(0xFFE7ECF3)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = if (isBangla) "ইতিহাসের সময়" else "HISTORY TIME",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PlayMuted,
                                        letterSpacing = 0.5.sp
                                    )
                                    Text(
                                        text = formatHistoryBannerTime(currentPoint?.time.orEmpty()),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = PlayNavy
                                    )
                                }

                                // Speed multiplier pills: 1x 2x 4x 6x 8x 16x
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(1, 2, 4, 6, 8, 16).forEach { mult ->
                                        val selected = speedMultiplier == mult
                                        Surface(
                                            onClick = { speedMultiplier = mult },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (selected) PlayRed else Color.White,
                                            border = if (selected) null else BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                            modifier = Modifier.testTag("playback_speed_${mult}x")
                                        ) {
                                            Text(
                                                text = "${mult}x",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.5.sp,
                                                color = if (selected) Color.White else PlayNavy,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }

                                // Color-segmented scrubber bar
                                SegmentedPlaybackTimeline(
                                    points = points,
                                    currentIndex = currentIndex,
                                    onSeek = { targetIdx ->
                                        requestSeek(targetIdx)
                                    }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = formatShortClockTime(points.first().time),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        color = PlayMuted
                                    )
                                    Text(
                                        text = formatShortClockTime(points.last().time),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        color = PlayMuted
                                    )
                                }

                                // Transport buttons: Reset | Play/Pause | Follow route
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        onClick = {
                                            isPlaying = false
                                            followCamera = true
                                            requestSeek(0)
                                            webViewRef?.evaluateJavascript(
                                                "if (window.centerPlaybackMarker) { window.centerPlaybackMarker(); }",
                                                null
                                            )
                                        },
                                        shape = CircleShape,
                                        color = Color.White,
                                        border = BorderStroke(1.dp, Color(0xFFD5DCE6)),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("playback_reset_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.Refresh,
                                                contentDescription = if (isBangla) "প্লেব্যাক রিস্টার্ট" else "Restart playback",
                                                tint = PlayNavy,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(14.dp))

                                    Surface(
                                        onClick = {
                                            if (currentIndex >= points.lastIndex) {
                                                requestSeek(0)
                                            }
                                            isPlaying = !isPlaying
                                        },
                                        shape = CircleShape,
                                        color = PlayRed,
                                        shadowElevation = 5.dp,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .testTag("playback_play_pause_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isPlaying) AppIcons.Pause else AppIcons.PlayArrow,
                                                contentDescription = if (isPlaying) {
                                                    if (isBangla) "বিরতি" else "Pause"
                                                } else {
                                                    if (isBangla) "চালু" else "Play"
                                                },
                                                tint = Color.White,
                                                modifier = Modifier.size(23.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(14.dp))

                                    Surface(
                                        onClick = {
                                            followCamera = !followCamera
                                            if (followCamera) {
                                                webViewRef?.evaluateJavascript(
                                                    "if (window.centerPlaybackMarker) { window.centerPlaybackMarker(); }",
                                                    null
                                                )
                                            }
                                        },
                                        shape = CircleShape,
                                        color = if (followCamera) PlayGreen else Color(0xFF64748B),
                                        shadowElevation = 4.dp,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("playback_follow_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = AppIcons.Route,
                                                contentDescription = if (isBangla) "গাড়ি অনুসরণ" else "Follow vehicle",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Live Frame Telemetry Strip (0 km/h | • Idle | 0.0 km)
                    item(key = "live_telemetry") {
                        val currentSpeed = ((currentPoint?.speedKmh ?: 0) * distFactor).roundToInt()
                        val currentDist = (cumulativeKmList.getOrElse(currentIndex) { 0.0 }) * distFactor
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFD),
                            border = BorderStroke(1.dp, Color(0xFFE7ECF3)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Speed,
                                        contentDescription = null,
                                        tint = PlayGreen,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Text(
                                        text = "$currentSpeed $speedUnitLabel",
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = PlayNavy
                                    )
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = statusBg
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
                                                .background(statusColor)
                                        )
                                        Text(
                                            text = when (currentStatus) {
                                                "Moving" -> if (isBangla) "চলছে" else "Moving"
                                                "Idle" -> if (isBangla) "আইডল" else "Idle"
                                                else -> if (isBangla) "বন্ধ" else "Stopped"
                                            },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = statusColor
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Route,
                                        contentDescription = null,
                                        tint = PlayGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.1f %s", currentDist, distUnitLabel),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = PlayNavy
                                    )
                                }
                            }
                        }
                    }

                    // 3. Moving / Idle / Engine hours / Stopped Duration Summary Cards (2x2 grid)
                    item(key = "duration_summary_cards") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("playback_duration_grid"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DurationStatCard(
                                    label = if (isBangla) "চলছে" else "Moving",
                                    value = summary.moveDuration,
                                    labelColor = Color(0xFF15803D),
                                    bgColor = Color(0xFFE7F7EB),
                                    borderColor = Color(0xFFBBE7C7),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("playback_stat_moving")
                                )
                                DurationStatCard(
                                    label = if (isBangla) "আইডল" else "Idle",
                                    value = summary.idleDuration,
                                    labelColor = Color(0xFFD97706),
                                    bgColor = Color(0xFFFBF0DC),
                                    borderColor = Color(0xFFF2D6A2),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("playback_stat_idle")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DurationStatCard(
                                    label = if (isBangla) "ইঞ্জিন চলেছে" else "Engine hours",
                                    value = engineHoursLabel,
                                    labelColor = Color(0xFF1D4ED8),
                                    bgColor = Color(0xFFEFF6FF),
                                    borderColor = Color(0xFFBFDBFE),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("playback_stat_engine_hours")
                                )
                                DurationStatCard(
                                    label = if (isBangla) "বন্ধ" else "Stopped",
                                    value = summary.stopDuration,
                                    labelColor = Color(0xFFD91E2A),
                                    bgColor = Color(0xFFFDE8EA),
                                    borderColor = Color(0xFFF5C2C7),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("playback_stat_stopped")
                                )
                            }
                        }
                    }

                    // 4. Distance, Top Speed & Engine Run Row
                    item(key = "distance_top_speed") {
                        val topSpeedConverted = (summary.topSpeedKmh * distFactor).roundToInt()
                        val displayDist = formatSummaryDistance(summary.distanceLabel, distFactor, distUnitLabel)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("playback_distance_speed_row"),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isBangla) "দূরত্ব" else "Distance",
                                    fontSize = 13.sp,
                                    color = PlayMuted
                                )
                                Text(
                                    text = displayDist,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = PlayNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isBangla) "সর্বোচ্চ গতি" else "Top speed",
                                    fontSize = 13.sp,
                                    color = PlayMuted
                                )
                                Text(
                                    text = "$topSpeedConverted $speedUnitLabel",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = PlayNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1.15f)
                                    .testTag("playback_stat_engine_run"),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isBangla) {
                                        stringResource(R.string.playback_engine_run_bn)
                                    } else {
                                        stringResource(R.string.playback_engine_run_en)
                                    },
                                    fontSize = 13.sp,
                                    color = PlayMuted
                                )
                                Text(
                                    text = engineHoursLabel,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = PlayNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // 5. Chronological Trip & Stop Cards
                    if (summary.segments.isEmpty()) {
                        item(key = "empty_segments_note") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isBangla) {
                                        "এই সময়সীমায় কোনো আলাদা ট্রিপ বা স্টপ পাওয়া যায়নি।"
                                    } else {
                                        "No individual trips or stop intervals recorded in this range."
                                    },
                                    fontSize = 13.sp,
                                    color = PlayMuted,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(
                            items = summary.segments,
                            key = { seg ->
                                when (seg) {
                                    is PlaybackStopSegment -> "stop_${seg.stopNumber}_${seg.startIndex}"
                                    is PlaybackTripSegment -> "trip_${seg.startIndex}_${seg.endIndex}"
                                }
                            }
                        ) { segment ->
                            when (segment) {
                                is PlaybackTripSegment -> {
                                    TripTimelineCard(
                                        segment = segment,
                                        distFactor = distFactor,
                                        distUnitLabel = distUnitLabel,
                                        speedUnitLabel = speedUnitLabel,
                                        isBangla = isBangla,
                                        onClick = {
                                            isPlaying = false
                                            val target = segment.startIndex.coerceIn(0, points.lastIndex)
                                            requestSeek(target)
                                            val pt = points[target]
                                            webViewRef?.evaluateJavascript(
                                                "if (window.focusPlaybackLatLng) { window.focusPlaybackLatLng(${pt.latitude}, ${pt.longitude}); }",
                                                null
                                            )
                                        }
                                    )
                                }

                                is PlaybackStopSegment -> {
                                    StopTimelineCard(
                                        segment = segment,
                                        isBangla = isBangla,
                                        onClick = {
                                            isPlaying = false
                                            val target = segment.startIndex.coerceIn(0, points.lastIndex)
                                            requestSeek(target)
                                            webViewRef?.evaluateJavascript(
                                                "if (window.focusPlaybackLatLng) { window.focusPlaybackLatLng(${segment.latitude}, ${segment.longitude}); }",
                                                null
                                            )
                                        }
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

@Composable
private fun DurationStatCard(
    label: String,
    value: String,
    labelColor: Color,
    bgColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = labelColor
            )
            Text(
                text = value,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp,
                color = PlayNavy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TripTimelineCard(
    segment: PlaybackTripSegment,
    distFactor: Double,
    distUnitLabel: String,
    speedUnitLabel: String,
    isBangla: Boolean = false,
    onClick: () -> Unit
) {
    val convertedDist = segment.distanceKm * distFactor
    val convertedMaxSpeed = (segment.maxSpeedKmh * distFactor).roundToInt()

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFE7F7EB),
        border = BorderStroke(1.dp, Color(0xFFBBE7C7)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("playback_trip_card_${segment.startIndex}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(
                        Locale.US,
                        if (isBangla) "দূরত্ব: %.2f %s" else "Distance: %.2f %s",
                        convertedDist,
                        distUnitLabel
                    ),
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = PlayNavy
                )

                Surface(
                    shape = CircleShape,
                    color = Color(0xFF47B868)
                ) {
                    Text(
                        text = if (isBangla) "ট্রিপ" else "Trip",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = if (isBangla) "সর্বোচ্চ গতি: $convertedMaxSpeed $speedUnitLabel" else "Max speed: $convertedMaxSpeed $speedUnitLabel",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = PlayNavy
                )
            }

            TimelineKeyValueRow(
                kind = TimelineRowKind.Start,
                label = if (isBangla) "শুরু" else "Start",
                value = segment.startTime,
                dividerColor = Color(0xFFC8ECD2)
            )
            HorizontalDivider(color = Color(0xFFC8ECD2), thickness = 1.dp)
            TimelineKeyValueRow(
                kind = TimelineRowKind.Duration,
                label = if (isBangla) "সময়কাল" else "Duration",
                value = segment.durationLabel,
                dividerColor = Color(0xFFC8ECD2)
            )
            HorizontalDivider(color = Color(0xFFC8ECD2), thickness = 1.dp)
            TimelineKeyValueRow(
                kind = TimelineRowKind.End,
                label = if (isBangla) "শেষ" else "End",
                value = segment.endTime,
                dividerColor = Color(0xFFC8ECD2)
            )
        }
    }
}

@Composable
private fun StopTimelineCard(
    segment: PlaybackStopSegment,
    isBangla: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFFDECEC),
        border = BorderStroke(1.dp, Color(0xFFF6C6CA)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("playback_stop_card_${segment.stopNumber}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = PlayRed,
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    Text(
                        text = "P${segment.stopNumber}",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = PlayRed,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = if (isBangla) "বিরতি" else "Stop",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                    )
                }
            }

            TimelineKeyValueRow(
                kind = TimelineRowKind.Start,
                label = if (isBangla) "শুরু" else "Start",
                value = segment.startTime,
                dividerColor = Color(0xFFF5D0D3)
            )
            HorizontalDivider(color = Color(0xFFF5D0D3), thickness = 1.dp)
            TimelineKeyValueRow(
                kind = TimelineRowKind.Duration,
                label = if (isBangla) "সময়কাল" else "Duration",
                value = segment.durationLabel,
                dividerColor = Color(0xFFF5D0D3)
            )
            HorizontalDivider(color = Color(0xFFF5D0D3), thickness = 1.dp)
            TimelineKeyValueRow(
                kind = TimelineRowKind.End,
                label = if (isBangla) "শেষ" else "End",
                value = segment.endTime,
                dividerColor = Color(0xFFF5D0D3)
            )

            if (!segment.engineOnLabel.isNullOrBlank()) {
                Text(
                    text = segment.engineOnLabel,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = Color(0xFFD97706)
                )
            }
        }
    }
}

private enum class TimelineRowKind { Start, Duration, End }

@Composable
private fun TimelineKeyValueRow(
    kind: TimelineRowKind,
    label: String,
    value: String,
    dividerColor: Color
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
            when (kind) {
                TimelineRowKind.Start -> {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .border(1.3.dp, PlayMuted, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.PlayArrow,
                            contentDescription = null,
                            tint = PlayMuted,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }

                TimelineRowKind.Duration -> {
                    Icon(
                        imageVector = AppIcons.Schedule,
                        contentDescription = null,
                        tint = PlayMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }

                TimelineRowKind.End -> {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .border(1.3.dp, PlayMuted, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(RoundedCornerShape(1.5.dp))
                                .background(PlayMuted)
                        )
                    }
                }
            }
            Text(
                text = label,
                fontSize = 13.5.sp,
                color = Color(0xFF475569)
            )
        }

        Text(
            text = value,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = PlayNavy
        )
    }
}

@Composable
private fun LegendDotItem(color: Color, label: String, square: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(if (square) RoundedCornerShape(2.dp) else CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = PlayNavy
        )
    }
}

@Composable
private fun SegmentedPlaybackTimeline(
    points: List<PlaybackPoint>,
    currentIndex: Int,
    onSeek: (Int) -> Unit
) {
    val maxIdx = (points.size - 1).coerceAtLeast(1)
    var barWidthPx by remember { mutableFloatStateOf(1f) }
    val segmentColors = remember(points) {
        val bins = 64
        List(bins) { b ->
            val pIdx = ((b.toFloat() / bins) * points.size).toInt().coerceIn(0, points.lastIndex)
            val sp = points[pIdx].speedKmh
            when {
                sp > 5 -> PlayGreen
                sp >= 1 -> PlayAmber
                else -> PlayRed
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .pointerInput(points.size) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onSeek((frac * maxIdx).roundToInt())
                }
            }
            .pointerInput(points.size) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onSeek((frac * maxIdx).roundToInt())
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            barWidthPx = size.width
            val trackHeight = 6.dp.toPx()
            val topY = (size.height - trackHeight) / 2f
            val binCount = segmentColors.size
            val binWidth = size.width / binCount

            segmentColors.forEachIndexed { idx, col ->
                drawRoundRect(
                    color = col,
                    topLeft = Offset(idx * binWidth, topY),
                    size = Size(binWidth + 1f, trackHeight),
                    cornerRadius = if (idx == 0 || idx == binCount - 1) CornerRadius(trackHeight / 2f) else CornerRadius.Zero
                )
            }

            val progress = (currentIndex.toFloat() / maxIdx.toFloat()).coerceIn(0f, 1f)
            val thumbX = (progress * size.width).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
            val thumbY = size.height / 2f
            drawCircle(color = PlayRed, radius = 7.5.dp.toPx(), center = Offset(thumbX, thumbY))
            drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(thumbX, thumbY))
        }
    }
}

private data class ParkingStopMarker(
    val number: Int,
    val latitude: Double,
    val longitude: Double,
    val time: String
)

private fun extractParkingStops(points: List<PlaybackPoint>): List<ParkingStopMarker> {
    if (points.isEmpty()) return emptyList()
    val stops = mutableListOf<ParkingStopMarker>()
    var inStopRun = false
    var runCount = 0
    var runLat = 0.0
    var runLng = 0.0
    var runTime = ""

    points.forEach { pt ->
        if (pt.speedKmh <= 1) {
            if (!inStopRun) {
                inStopRun = true
                runCount = 1
                runLat = pt.latitude
                runLng = pt.longitude
                runTime = pt.time
            } else {
                runCount += 1
            }
        } else {
            if (inStopRun && runCount >= 2) {
                stops.add(ParkingStopMarker(stops.size + 1, runLat, runLng, runTime))
            }
            inStopRun = false
            runCount = 0
        }
    }
    if (inStopRun && runCount >= 2) {
        stops.add(ParkingStopMarker(stops.size + 1, runLat, runLng, runTime))
    }
    return stops.take(25)
}

private val PLAYBACK_DATE_PATTERNS = arrayOf(
    "yyyy-MM-dd HH:mm:ss",
    "dd-MM-yyyy HH:mm:ss",
    "yyyy-MM-dd'T'HH:mm:ss",
    "dd MMM yyyy HH:mm:ss",
    "dd MMM yyyy h:mm:ss a",
    "yyyy-MM-dd h:mm:ss a",
    "HH:mm:ss",
    "h:mm:ss a"
)

private fun parseRawTimestampDate(raw: String): Date? {
    val clean = raw.trim().replace(",", " ").replace(Regex("""\s+"""), " ")
    if (clean.isBlank()) return null
    for (p in PLAYBACK_DATE_PATTERNS) {
        val parsed = runCatching {
            GpswoxApiClient.getThreadLocalDateFormat(p).apply { isLenient = false }.parse(clean)
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}

private fun formatHistoryBannerTime(raw: String): String {
    val date = parseRawTimestampDate(raw) ?: return raw.trim().ifBlank { "—" }
    return GpswoxApiClient.getThreadLocalDateFormat("dd MMM yyyy, h:mm:ss a").format(date)
}

private fun formatShortClockTime(raw: String): String {
    val date = parseRawTimestampDate(raw)
    if (date != null) {
        return GpswoxApiClient.getThreadLocalDateFormat("h:mm:ss a").format(date)
    }
    val trimmed = raw.trim()
    val spaceIdx = trimmed.indexOf(' ')
    return if (spaceIdx > 0 && spaceIdx < trimmed.length - 1) {
        trimmed.substring(spaceIdx + 1)
    } else {
        trimmed
    }
}

private fun formatSummaryDistance(
    rawLabel: String,
    distFactor: Double,
    distUnitLabel: String
): String {
    val km = GpswoxApiClient.parseDistanceStringKm(rawLabel) ?: return rawLabel
    return String.format(Locale.US, "%.1f %s", km * distFactor, distUnitLabel)
}

private fun offsetDateIso(offsetDays: Int): String {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, offsetDays)
    return GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd").format(cal.time)
}

private fun playbackStepDurationMs(speedMultiplier: Int): Long = when (speedMultiplier) {
    1 -> 420L
    2 -> 240L
    4 -> 130L
    6 -> 90L
    8 -> 65L
    else -> 40L
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun PlaybackLeafletWebView(
    points: List<PlaybackPoint>,
    parkingStops: List<ParkingStopMarker>,
    seekIndex: Int,
    seekRequestSeq: Int,
    isPlaying: Boolean,
    stepDurationMs: Long,
    iconTypeKey: String,
    customIconDataUri: String? = null,
    layerIndex: Int,
    showRoutePath: Boolean,
    followCamera: Boolean,
    onIndexFromJs: (Int, Boolean) -> Unit,
    onUserMapDrag: () -> Unit,
    onWebViewReady: (WebView) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pageFinished by remember { mutableStateOf(false) }
    val currentOnIndexFromJs by rememberUpdatedState(onIndexFromJs)
    val currentOnUserMapDrag by rememberUpdatedState(onUserMapDrag)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var webViewRecreateKey by remember { mutableIntStateOf(0) }
    var webViewAlive by remember(webViewRecreateKey) { mutableStateOf(true) }

    val mapWebView = remember(webViewRecreateKey) {
        runCatching {
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                com.example.ui.components.WebViewSecurityHelper.hardenWebSettings(settings, allowGeolocation = false)
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onUserDrag() {
                            mainHandler.post { currentOnUserMapDrag() }
                        }

                        @JavascriptInterface
                        fun onPlaybackIndex(index: Int, reachedEnd: Boolean) {
                            if (index >= 0) {
                                mainHandler.post { currentOnIndexFromJs(index, reachedEnd) }
                            }
                        }
                    },
                    "AndroidBridge"
                )
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?
                    ): Boolean {
                        val scheme = request?.url?.scheme?.lowercase().orEmpty()
                        return scheme != "http" && scheme != "https"
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        pageFinished = true
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: android.webkit.RenderProcessGoneDetail?
                    ): Boolean {
                        webViewAlive = false
                        runCatching {
                            view?.stopLoading()
                            view?.removeAllViews()
                            (view?.parent as? ViewGroup)?.removeView(view)
                            view?.destroy()
                        }
                        pageFinished = false
                        webViewRecreateKey += 1
                        return true
                    }
                }
                loadDataWithBaseURL(
                    "https://moveongps.com",
                    buildPlaybackLeafletHtml(),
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
                text = "Playback map is unavailable because Android System WebView could not initialize.",
                color = Color(0xFF475569)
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
            if (wasAlive) {
                runCatching {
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

    LaunchedEffect(pageFinished, webViewAlive, layerIndex) {
        if (pageFinished && webViewAlive) {
            runCatching {
                mapWebView.evaluateJavascript("if (window.setPlaybackLayer) { window.setPlaybackLayer($layerIndex); }", null)
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, showRoutePath) {
        if (pageFinished && webViewAlive) {
            runCatching {
                mapWebView.evaluateJavascript("if (window.setShowRoute) { window.setShowRoute($showRoutePath); }", null)
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, points, parkingStops, iconTypeKey, customIconDataUri, webViewRecreateKey) {
        if (!pageFinished || !webViewAlive) return@LaunchedEffect
        val quoted = withContext(Dispatchers.Default) {
            val maxPts = 1800
            val renderPoints = if (points.size > maxPts) {
                val stride = (points.size.toDouble() / maxPts).coerceAtLeast(1.0)
                buildList(maxPts + 2) {
                    var cursor = 0.0
                    var prevAddedIdx = -1
                    while (cursor.toInt() < points.size) {
                        val idx = cursor.toInt()
                        if (idx != prevAddedIdx) {
                            add(points[idx])
                            prevAddedIdx = idx
                        }
                        cursor += stride
                    }
                    if (prevAddedIdx != points.lastIndex) {
                        add(points.last())
                    }
                }
            } else {
                points
            }
            val ptsArray = JSONArray()
            renderPoints.forEach { pt ->
                ptsArray.put(JSONObject().apply {
                    put("lat", pt.latitude)
                    put("lng", pt.longitude)
                    put("speed", pt.speedKmh)
                    put("time", pt.time)
                })
            }
            val stopsArray = JSONArray()
            parkingStops.forEach { st ->
                stopsArray.put(JSONObject().apply {
                    put("num", st.number)
                    put("lat", st.latitude)
                    put("lng", st.longitude)
                    put("time", st.time)
                })
            }
            val payload = JSONObject().apply {
                put("points", ptsArray)
                put("stops", stopsArray)
                put("spriteMoving", VehicleSpriteRenderer.getCompactMapSpriteUri(iconTypeKey, "moving", customIconDataUri))
                put("spriteIdle", VehicleSpriteRenderer.getCompactMapSpriteUri(iconTypeKey, "idle", customIconDataUri))
                put("spriteStopped", VehicleSpriteRenderer.getCompactMapSpriteUri(iconTypeKey, "stopped", customIconDataUri))
            }
            JSONObject.quote(payload.toString())
        }
        if (webViewAlive) {
            runCatching {
                mapWebView.evaluateJavascript("if (window.loadPlaybackRoute) { window.loadPlaybackRoute($quoted); }", null)
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, seekRequestSeq) {
        if (!pageFinished || !webViewAlive || seekRequestSeq == 0) return@LaunchedEffect
        runCatching {
            mapWebView.evaluateJavascript(
                "if (window.seekPlaybackIndex) { window.seekPlaybackIndex($seekIndex, $followCamera); }",
                null
            )
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, isPlaying, stepDurationMs, followCamera) {
        if (!pageFinished || !webViewAlive) return@LaunchedEffect
        runCatching {
            mapWebView.evaluateJavascript(
                "if (window.setPlaybackTransport) { window.setPlaybackTransport($isPlaying, $stepDurationMs, $followCamera); }",
                null
            )
        }
    }

    if (webViewAlive) {
        AndroidView(factory = { mapWebView }, modifier = modifier)
    }
}

private fun buildPlaybackLeafletHtml(): String = """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<style>
  html, body, #map { height: 100%; width: 100%; margin: 0; padding: 0; background: #e8eef5; font-family: -apple-system, sans-serif; }
  .leaflet-marker-icon { transition: none !important; }
  .p-badge {
    width: 22px; height: 22px; border-radius: 5px;
    background: #DC2626; color: #FFFFFF; font-size: 10px; font-weight: 800;
    display: flex; align-items: center; justify-content: center;
    border: 1.5px solid #FFFFFF; box-shadow: 0 2px 5px rgba(0,0,0,0.35);
  }
  .veh-play-wrap {
    width: 64px; height: 64px; overflow: visible;
    display: flex; align-items: center; justify-content: center;
    will-change: transform;
  }
  .veh-play-zoom {
    position: relative;
    width: 64px; height: 64px;
    display: flex; align-items: center; justify-content: center;
    transform: scale(var(--veh-scale, 1));
    transform-origin: center center;
  }
  .veh-play-arrow {
    position: absolute;
    top: -8px;
    left: 50%;
    transform: translateX(-50%);
    width: 0;
    height: 0;
    border-left: 5px solid transparent;
    border-right: 5px solid transparent;
    border-bottom: 9px solid #16A34A;
    filter: drop-shadow(0 1px 2px rgba(255,255,255,0.95));
  }
  .veh-play-rot {
    position: relative;
    width: 58px; height: 58px; display: flex; align-items: center; justify-content: center;
    will-change: transform;
  }
  .veh-play-img { width: 56px; height: 56px; object-fit: contain; image-rendering: auto; filter: contrast(1.04) saturate(1.10) drop-shadow(0 4px 6px rgba(10,18,30,0.46)); will-change: transform; }
</style>
</head>
<body>
<div id="map"></div>
<script>
  var map = L.map('map', { zoomControl: false }).setView([23.7805, 90.4125], 13);

  var isMapZooming = false;
  function calcPlaybackZoomScale(z) {
    if (z <= 14) {
      return Math.max(0.60, 1.0 - (14 - z) * 0.09);
    }
    return Math.min(2.50, 1.0 + (z - 14) * 0.25);
  }
  function applyPlaybackZoomScale(targetZoom) {
    try {
      var z = (typeof targetZoom === 'number' && isFinite(targetZoom)) ? targetZoom : map.getZoom();
      var scale = calcPlaybackZoomScale(z);
      var mapEl = map.getContainer();
      if (mapEl) mapEl.style.setProperty('--veh-scale', scale.toFixed(3));
    } catch (e) {}
  }
  map.on('zoomstart', function() {
    isMapZooming = true;
    userInteracted = true;
  });
  map.on('zoomend', function() {
    isMapZooming = false;
    applyPlaybackZoomScale();
    if (vehicleMarker && stabPoints.length > 0) {
      applyMarkerPoseSmooth(playState.curLat, playState.curLng, playState.curCourse, lastSpriteUrl, map.getPixelOrigin(), map.getZoom());
    }
  });
  map.on('zoom viewreset', function() { applyPlaybackZoomScale(); });
  map.on('zoomanim', function(e) {
    applyPlaybackZoomScale(e && typeof e.zoom === 'number' ? e.zoom : undefined);
  });
  applyPlaybackZoomScale();
  var layers = [
    L.tileLayer('https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}', { maxZoom: 20 }),
    L.tileLayer('https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}', { maxZoom: 20 }),
    L.tileLayer('https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}', { maxZoom: 20 }),
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19 })
  ];
  var currentTile = layers[0].addTo(map);
  window.setPlaybackLayer = function(idx) {
    if (currentTile) map.removeLayer(currentTile);
    currentTile = layers[idx % layers.length].addTo(map);
  };

  var routeLayer = L.layerGroup().addTo(map);
  var stopsLayer = L.layerGroup().addTo(map);
  var markerLayer = L.layerGroup().addTo(map);
  var routePoints = [];
  var stabPoints = [];
  var routeHeadings = [];
  var routeSprites = {};
  var vehicleMarker = null;
  var markerEl = null;
  var markerRotEl = null;
  var markerImgEl = null;
  var lastSpriteUrl = '';
  var routeBounds = null;
  var routeVisible = true;
  var userInteracted = false;
  var initialFitDone = false;

  var playState = {
    rafId: null,
    playing: false,
    stepDurationMs: 420,
    follow: false,
    cursor: 0,
    reportedIdx: -1,
    lastTickMs: 0,
    curLat: 0,
    curLng: 0,
    curCourse: 0,
    lastSetLat: 0,
    lastSetLng: 0,
    camLat: null,
    camLng: null,
    lastCamPanMs: 0
  };

  map.on('dragstart', function() {
    userInteracted = true;
    try {
      if (window.AndroidBridge && window.AndroidBridge.onUserDrag) {
        window.AndroidBridge.onUserDrag();
      }
    } catch (e) {}
  });

  function getUpperBiasedLatLng(lat, lng, targetZoom) {
    var z = (typeof targetZoom === 'number') ? targetZoom : map.getZoom();
    var projected = map.project([lat, lng], z);
    return map.unproject([projected.x, projected.y + 18], z);
  }

  function panWithUpperBias(lat, lng, targetZoom, animatePan, durSec) {
    var biasedCenter = getUpperBiasedLatLng(lat, lng, targetZoom);
    var useAnim = (typeof animatePan === 'boolean') ? animatePan : true;
    if (typeof targetZoom === 'number') {
      map.setView(biasedCenter, targetZoom, { animate: useAnim });
    } else {
      map.panTo(biasedCenter, {
        animate: useAnim,
        duration: typeof durSec === 'number' ? durSec : 0.36,
        easeLinearity: 1.0,
        noMoveStart: true
      });
    }
  }

  function fitRouteUpper() {
    if (!routeBounds) return;
    map.invalidateSize(false);
    map.fitBounds(routeBounds, {
      paddingTopLeft: [46, 48],
      paddingBottomRight: [46, 56],
      maxZoom: 16
    });
  }

  if (typeof ResizeObserver !== 'undefined') {
    try {
      new ResizeObserver(function() {
        map.invalidateSize(false);
        if (!initialFitDone && !userInteracted && !playState.playing && routeBounds) {
          fitRouteUpper();
          initialFitDone = true;
        }
      }).observe(document.getElementById('map'));
    } catch (e) {}
  }

  window.setShowRoute = function(visible) {
    routeVisible = visible;
    if (visible) { if (!map.hasLayer(routeLayer)) map.addLayer(routeLayer); }
    else { if (map.hasLayer(routeLayer)) map.removeLayer(routeLayer); }
  };

  window.fitPlaybackBounds = function() {
    fitRouteUpper();
  };

  window.centerPlaybackMarker = function() {
    playState.camLat = null;
    playState.camLng = null;
    if (vehicleMarker) {
      var ll = vehicleMarker.getLatLng();
      panWithUpperBias(ll.lat, ll.lng, undefined, true, 0.35);
    }
  };

  window.focusPlaybackLatLng = function(lat, lng) {
    playState.camLat = lat;
    playState.camLng = lng;
    panWithUpperBias(lat, lng, Math.max(map.getZoom(), 16), true, 0.35);
  };

  function haversineMeters(lat1, lng1, lat2, lng2) {
    var dLat = (lat2 - lat1) * 111320.0;
    var avgLatRad = ((lat1 + lat2) * 0.5) * Math.PI / 180.0;
    var dLng = (lng2 - lng1) * 111320.0 * Math.max(0.2, Math.cos(avgLatRad));
    return Math.hypot(dLat, dLng);
  }

  function calcCourse(p1, p2) {
    var dLat = (p2.lat - p1.lat) * 111320.0;
    var avgLatRad = ((p1.lat + p2.lat) * 0.5) * Math.PI / 180.0;
    var dLon = (p2.lng - p1.lng) * 111320.0 * Math.max(0.2, Math.cos(avgLatRad));
    return ((Math.atan2(dLon, dLat) * 180.0 / Math.PI) + 360.0) % 360.0;
  }

  function shortestAngleDelta(fromDeg, toDeg) {
    var fromNorm = ((fromDeg % 360) + 360) % 360;
    var toNorm = ((toDeg % 360) + 360) % 360;
    return ((toNorm - fromNorm + 540) % 360) - 180;
  }

  function shortestAngleLerp(fromDeg, toDeg, factor) {
    return (fromDeg + shortestAngleDelta(fromDeg, toDeg) * factor + 360) % 360;
  }

  function buildStabilizedPoints(pts) {
    var n = pts.length;
    var out = new Array(n);
    if (n === 0) return out;
    var anchorLat = pts[0].lat;
    var anchorLng = pts[0].lng;
    out[0] = { lat: anchorLat, lng: anchorLng, speed: pts[0].speed };
    for (var i = 1; i < n; i++) {
      var pt = pts[i];
      var d = haversineMeters(anchorLat, anchorLng, pt.lat, pt.lng);
      // Pin stationary/low-speed GPS scatter directly to anchor so car never vibrates in place
      if (pt.speed <= 2 || (pt.speed <= 4 && d < 14.0)) {
        out[i] = { lat: anchorLat, lng: anchorLng, speed: pt.speed };
      } else {
        anchorLat = pt.lat;
        anchorLng = pt.lng;
        out[i] = { lat: pt.lat, lng: pt.lng, speed: pt.speed };
      }
    }
    return out;
  }

  function computeStableHeadings(pts) {
    var n = pts.length;
    var headings = new Array(n);
    if (n === 0) return headings;
    var lastBearing = 0;
    for (var k = 1; k < n; k++) {
      if (haversineMeters(pts[0].lat, pts[0].lng, pts[k].lat, pts[k].lng) >= 24.0) {
        lastBearing = calcCourse(pts[0], pts[k]);
        break;
      }
    }
    for (var i = 0; i < n; i++) {
      var p = pts[i];
      if (p.speed > 4 || i === 0) {
        var found = false;
        var limit = Math.min(n - 1, i + 24);
        for (var j = i + 1; j <= limit; j++) {
          if (haversineMeters(p.lat, p.lng, pts[j].lat, pts[j].lng) >= 26.0) {
            var nextCourse = calcCourse(p, pts[j]);
            lastBearing = (i === 0) ? nextCourse : shortestAngleLerp(lastBearing, nextCourse, 0.55);
            found = true;
            break;
          }
        }
        if (!found && i > 0 && p.speed > 4) {
          for (var b = i - 1; b >= Math.max(0, i - 16); b--) {
            if (haversineMeters(pts[b].lat, pts[b].lng, p.lat, p.lng) >= 24.0) {
              var backCourse = calcCourse(pts[b], p);
              lastBearing = shortestAngleLerp(lastBearing, backCourse, 0.55);
              break;
            }
          }
        }
      }
      headings[i] = lastBearing;
    }
    return headings;
  }

  function segmentColor(speed) {
    if (speed > 5) return '#16A34A';
    if (speed >= 1) return '#F59E0B';
    return '#DC2626';
  }

  function bindMarkerDomRefs() {
    var el = vehicleMarker ? vehicleMarker.getElement() : null;
    if (!el) {
      markerEl = null; markerRotEl = null; markerImgEl = null;
      return;
    }
    if (markerEl !== el) {
      markerEl = el;
      markerRotEl = el.querySelector('.veh-play-rot');
      markerImgEl = el.querySelector('.veh-play-img');
    }
  }

  function applyMarkerPoseSmooth(lat, lng, courseDeg, spriteUrl, pixelOrigin, currentZoom) {
    var rotDeg = Number(courseDeg || 0).toFixed(1);
    if (!vehicleMarker) {
      var html = '<div class="veh-play-wrap"><div class="veh-play-zoom">' +
        '<div class="veh-play-rot" style="transform: rotate(' + rotDeg + 'deg);">' +
          '<div class="veh-play-arrow"></div>' +
          '<img class="veh-play-img" src="' + spriteUrl + '" alt="vehicle" />' +
        '</div>' +
      '</div></div>';
      vehicleMarker = L.marker([lat, lng], {
        icon: L.divIcon({ className: '', html: html, iconSize: [64, 64], iconAnchor: [32, 32] }),
        zIndexOffset: 1000
      }).addTo(markerLayer);
      playState.lastSetLat = lat;
      playState.lastSetLng = lng;
      lastSpriteUrl = spriteUrl || '';
      bindMarkerDomRefs();
      return;
    }

    if (haversineMeters(playState.lastSetLat, playState.lastSetLng, lat, lng) >= 0.8) {
      vehicleMarker.setLatLng([lat, lng]);
      playState.lastSetLat = lat;
      playState.lastSetLng = lng;
    } else {
      vehicleMarker._latlng = L.latLng(lat, lng);
    }

    bindMarkerDomRefs();
    if (markerEl && !isMapZooming && pixelOrigin && typeof currentZoom === 'number') {
      var proj = map.project([lat, lng], currentZoom);
      var px = proj.x - pixelOrigin.x;
      var py = proj.y - pixelOrigin.y;
      if (isFinite(px) && isFinite(py)) {
        markerEl.style.transform = 'translate3d(' + px.toFixed(2) + 'px, ' + py.toFixed(2) + 'px, 0)';
      }
    }
    if (markerRotEl) {
      markerRotEl.style.transform = 'rotate(' + rotDeg + 'deg)';
    }
    if (markerImgEl) {
      if (spriteUrl && lastSpriteUrl !== spriteUrl) {
        markerImgEl.src = spriteUrl;
        lastSpriteUrl = spriteUrl;
      }
    }
  }

  function stopPlaybackLoop() {
    if (playState.rafId !== null) {
      cancelAnimationFrame(playState.rafId);
      playState.rafId = null;
    }
  }

  function reportIndexToKotlin(idx, reachedEnd) {
    try {
      if (window.AndroidBridge && window.AndroidBridge.onPlaybackIndex) {
        window.AndroidBridge.onPlaybackIndex(idx, !!reachedEnd);
      }
    } catch (e) {}
  }

  function tickPlayback(nowMs) {
    if (!playState.playing || stabPoints.length === 0) {
      playState.rafId = null;
      return;
    }
    var dtMs = Math.min(64, Math.max(4, nowMs - playState.lastTickMs));
    var dtSec = dtMs / 1000.0;
    playState.lastTickMs = nowMs;

    var maxIdx = stabPoints.length - 1;
    var stepMs = Math.max(32, playState.stepDurationMs || 420);
    playState.cursor = Math.min(maxIdx, playState.cursor + (dtMs / stepMs));

    var i0 = Math.floor(playState.cursor);
    var i1 = Math.min(maxIdx, i0 + 1);
    var frac = playState.cursor - i0;

    var p0 = stabPoints[i0];
    var p1 = stabPoints[i1];
    var targetLat = p0.lat + (p1.lat - p0.lat) * frac;
    var targetLng = p0.lng + (p1.lng - p0.lng) * frac;
    var c0 = routeHeadings.length > i0 ? routeHeadings[i0] : 0;
    var c1 = routeHeadings.length > i1 ? routeHeadings[i1] : c0;
    var desiredCourse = shortestAngleLerp(c0, c1, frac);

    var rotBlend = Math.min(1.0, 1.0 - Math.exp(-dtSec * 8.0));
    playState.curLat = targetLat;
    playState.curLng = targetLng;
    playState.curCourse = shortestAngleLerp(playState.curCourse, desiredCourse, rotBlend);

    var rawPt = routePoints[i0] || p0;
    var sprite = rawPt.speed > 5 ? routeSprites.moving : (rawPt.speed >= 1 ? routeSprites.idle : routeSprites.stopped);
    var currentZoom = map.getZoom();
    var pixelOrigin = isMapZooming ? null : map.getPixelOrigin();
    applyMarkerPoseSmooth(playState.curLat, playState.curLng, playState.curCourse, sprite, pixelOrigin, currentZoom);

    if (playState.follow && !isMapZooming) {
      var camAlpha = Math.min(1.0, 1.0 - Math.exp(-dtSec * 4.5));
      if (playState.camLat === null || playState.camLng === null) {
        playState.camLat = playState.curLat;
        playState.camLng = playState.curLng;
      } else {
        playState.camLat += (playState.curLat - playState.camLat) * camAlpha;
        playState.camLng += (playState.curLng - playState.camLng) * camAlpha;
      }
      if ((nowMs - playState.lastCamPanMs) >= 260) {
        try {
          var targetCenter = getUpperBiasedLatLng(playState.camLat, playState.camLng, currentZoom);
          var centerPx = map.latLngToContainerPoint(map.getCenter());
          var targetPx = map.latLngToContainerPoint(targetCenter);
          var distPx = Math.hypot(targetPx.x - centerPx.x, targetPx.y - centerPx.y);
          if (distPx >= 6.0) {
            var panDur = distPx > 180 ? 0.44 : 0.36;
            map.panTo(targetCenter, { animate: true, duration: panDur, easeLinearity: 1.0, noMoveStart: true });
            playState.lastCamPanMs = nowMs;
          }
        } catch (e) {}
      }
    }

    var reachedEnd = playState.cursor >= maxIdx;
    if (i0 !== playState.reportedIdx || reachedEnd) {
      playState.reportedIdx = i0;
      reportIndexToKotlin(i0, reachedEnd);
    }

    if (reachedEnd) {
      playState.playing = false;
      playState.rafId = null;
      return;
    }
    playState.rafId = requestAnimationFrame(tickPlayback);
  }

  window.loadPlaybackRoute = function(jsonStr) {
    try {
      stopPlaybackLoop();
      var data = JSON.parse(jsonStr);
      routePoints = data.points || [];
      stabPoints = buildStabilizedPoints(routePoints);
      routeHeadings = computeStableHeadings(stabPoints);
      userInteracted = false;
      initialFitDone = false;
      playState.playing = false;
      playState.cursor = 0;
      playState.reportedIdx = -1;
      playState.camLat = null;
      playState.camLng = null;
      routeSprites = {
        moving: data.spriteMoving || '',
        idle: data.spriteIdle || '',
        stopped: data.spriteStopped || ''
      };
      routeLayer.clearLayers();
      stopsLayer.clearLayers();
      markerLayer.clearLayers();
      vehicleMarker = null;
      markerEl = null;
      markerRotEl = null;
      markerImgEl = null;
      lastSpriteUrl = '';
      if (routePoints.length === 0) return;

      var latlngs = routePoints.map(function(p) { return [p.lat, p.lng]; });
      routeBounds = L.latLngBounds(latlngs);

      if (stabPoints.length >= 2) {
        function pointToSegDistMeters(px, py, ax, ay, bx, by) {
          var dx = bx - ax;
          var dy = by - ay;
          var lenSq = dx * dx + dy * dy;
          if (lenSq < 1e-6) return Math.hypot(px - ax, py - ay);
          var t = ((px - ax) * dx + (py - ay) * dy) / lenSq;
          if (t < 0) t = 0; else if (t > 1) t = 1;
          return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
        }

        function cleanVisualNodes(pts) {
          var raw = [{ lat: pts[0].lat, lng: pts[0].lng, speed: pts[0].speed }];
          for (var k = 1; k < pts.length; k++) {
            var prev = raw[raw.length - 1];
            var cur = pts[k];
            var dist = haversineMeters(prev.lat, prev.lng, cur.lat, cur.lng);
            var isLast = (k === pts.length - 1);
            var colorChanged = segmentColor(prev.speed) !== segmentColor(cur.speed);
            if (isLast || dist >= 10.0 || (colorChanged && dist >= 4.0)) {
              raw.push({ lat: cur.lat, lng: cur.lng, speed: cur.speed });
            }
          }
          if (raw.length >= 3) {
            var smoothed = [raw[0]];
            for (var m = 1; m < raw.length - 1; m++) {
              var a = smoothed[smoothed.length - 1];
              var b = raw[m];
              var c = raw[m + 1];
              var dAB = haversineMeters(a.lat, a.lng, b.lat, b.lng);
              var dBC = haversineMeters(b.lat, b.lng, c.lat, c.lng);
              var dAC = haversineMeters(a.lat, a.lng, c.lat, c.lng);
              if (dAB < 120.0 && dBC < 120.0 && (dAB + dBC) > 12.0 && dAC < 0.45 * (dAB + dBC)) {
                continue;
              }
              smoothed.push(b);
            }
            smoothed.push(raw[raw.length - 1]);
            raw = smoothed;
          }
          return raw;
        }

        var vNodes = cleanVisualNodes(stabPoints);
        var subSegs = [];
        for (var vi = 0; vi < vNodes.length - 1; vi++) {
          var pA = vNodes[vi];
          var pB = vNodes[vi + 1];
          var segLen = haversineMeters(pA.lat, pA.lng, pB.lat, pB.lng);
          if (segLen < 2.0) continue;
          var segCol = segmentColor(pB.speed);
          var parts = segLen > 45.0 ? Math.min(20, Math.ceil(segLen / 45.0)) : 1;
          for (var sp = 0; sp < parts; sp++) {
            var f0 = sp / parts;
            var f1 = (sp + 1) / parts;
            subSegs.push({
              lat1: pA.lat + (pB.lat - pA.lat) * f0,
              lng1: pA.lng + (pB.lng - pA.lng) * f0,
              lat2: pA.lat + (pB.lat - pA.lat) * f1,
              lng2: pA.lng + (pB.lng - pA.lng) * f1,
              color: segCol
            });
          }
        }

        var cosScale = Math.max(0.2, Math.cos(vNodes[0].lat * Math.PI / 180.0)) * 111320.0;
        var latScale = 111320.0;
        var drawnSegs = [];
        function isDuplicateVisualSeg(seg) {
          var x1 = seg.lng1 * cosScale, y1 = seg.lat1 * latScale;
          var x2 = seg.lng2 * cosScale, y2 = seg.lat2 * latScale;
          var xm = (x1 + x2) * 0.5, ym = (y1 + y2) * 0.5;
          var vx = x2 - x1, vy = y2 - y1;
          var vLen = Math.hypot(vx, vy);
          if (vLen < 1.5) return true;
          var checkLimit = Math.max(0, drawnSegs.length - 3);
          for (var dIdx = 0; dIdx < checkLimit; dIdx++) {
            var q = drawnSegs[dIdx];
            if (Math.max(x1, x2) + 22.0 < q.minX || Math.min(x1, x2) - 22.0 > q.maxX) continue;
            if (Math.max(y1, y2) + 22.0 < q.minY || Math.min(y1, y2) - 22.0 > q.maxY) continue;
            var dm = pointToSegDistMeters(xm, ym, q.x1, q.y1, q.x2, q.y2);
            if (dm > 18.0) continue;
            var d1 = pointToSegDistMeters(x1, y1, q.x1, q.y1, q.x2, q.y2);
            var d2 = pointToSegDistMeters(x2, y2, q.x1, q.y1, q.x2, q.y2);
            if (d1 > 20.0 || d2 > 20.0) continue;
            var align = Math.abs((vx * q.ux + vy * q.uy) / vLen);
            if (align >= 0.80) return true;
          }
          return false;
        }

        var curColor = null;
        var curChunk = [];
        function flushChunk() {
          if (curChunk.length >= 2 && curColor) {
            L.polyline(curChunk, {
              color: curColor,
              weight: 4.5,
              opacity: 1.0,
              lineCap: 'round',
              lineJoin: 'round'
            }).addTo(routeLayer);
          }
          curChunk = [];
          curColor = null;
        }

        for (var si = 0; si < subSegs.length; si++) {
          var s = subSegs[si];
          if (isDuplicateVisualSeg(s)) {
            flushChunk();
            continue;
          }
          var sx1 = s.lng1 * cosScale, sy1 = s.lat1 * latScale;
          var sx2 = s.lng2 * cosScale, sy2 = s.lat2 * latScale;
          var qLen = Math.hypot(sx2 - sx1, sy2 - sy1);
          drawnSegs.push({
            x1: sx1, y1: sy1, x2: sx2, y2: sy2,
            minX: Math.min(sx1, sx2), maxX: Math.max(sx1, sx2),
            minY: Math.min(sy1, sy2), maxY: Math.max(sy1, sy2),
            ux: qLen > 0 ? (sx2 - sx1) / qLen : 1,
            uy: qLen > 0 ? (sy2 - sy1) / qLen : 0
          });
          var canAppend = curChunk.length > 0 && curColor === s.color;
          if (canAppend) {
            var tailPt = curChunk[curChunk.length - 1];
            canAppend = Math.abs(tailPt[0] - s.lat1) < 1e-7 && Math.abs(tailPt[1] - s.lng1) < 1e-7;
          }
          if (!canAppend) {
            flushChunk();
            curColor = s.color;
            curChunk = [[s.lat1, s.lng1], [s.lat2, s.lng2]];
          } else {
            curChunk.push([s.lat2, s.lng2]);
          }
        }
        flushChunk();
      }

      L.circleMarker([stabPoints[0].lat, stabPoints[0].lng], { radius: 7, color: '#FFFFFF', weight: 2.5, fillColor: '#16A34A', fillOpacity: 1 }).addTo(routeLayer);
      L.circleMarker([stabPoints[stabPoints.length - 1].lat, stabPoints[stabPoints.length - 1].lng], { radius: 7, color: '#FFFFFF', weight: 2.5, fillColor: '#0F172A', fillOpacity: 1 }).addTo(routeLayer);

      (data.stops || []).forEach(function(st) {
        var icon = L.divIcon({
          className: '',
          html: '<div class="p-badge">P' + st.num + '</div>',
          iconSize: [22, 22],
          iconAnchor: [11, 11]
        });
        L.marker([st.lat, st.lng], { icon: icon }).bindPopup('Stop P' + st.num + ' • ' + st.time).addTo(stopsLayer);
      });

      fitRouteUpper();
      initialFitDone = true;
      window.seekPlaybackIndex(0, false);
      setTimeout(function() {
        if (!userInteracted && !playState.playing) fitRouteUpper();
      }, 120);
    } catch (e) {}
  };

  window.seekPlaybackIndex = function(idx, follow) {
    if (!stabPoints || stabPoints.length === 0) return;
    var i = Math.max(0, Math.min(idx, stabPoints.length - 1));
    playState.cursor = i;
    playState.reportedIdx = i;
    playState.follow = !!follow;

    var pt = stabPoints[i];
    var rawPt = routePoints[i] || pt;
    var stableCourse = routeHeadings.length > i ? routeHeadings[i] : 0;
    var sprite = rawPt.speed > 5 ? routeSprites.moving : (rawPt.speed >= 1 ? routeSprites.idle : routeSprites.stopped);

    playState.curLat = pt.lat;
    playState.curLng = pt.lng;
    playState.curCourse = stableCourse;
    applyMarkerPoseSmooth(pt.lat, pt.lng, stableCourse, sprite, map.getPixelOrigin(), map.getZoom());

    if (follow) {
      playState.camLat = pt.lat;
      playState.camLng = pt.lng;
      panWithUpperBias(pt.lat, pt.lng, undefined, true, 0.30);
    }
  };

  window.setPlaybackTransport = function(playing, stepDurationMs, follow) {
    playState.stepDurationMs = (typeof stepDurationMs === 'number' && stepDurationMs > 0) ? stepDurationMs : 420;
    playState.follow = !!follow;
    var wantPlay = !!playing && stabPoints.length >= 2;
    if (wantPlay && !playState.playing) {
      if (playState.cursor >= stabPoints.length - 1) {
        window.seekPlaybackIndex(0, playState.follow);
      }
      playState.playing = true;
      playState.lastTickMs = performance.now();
      playState.lastCamPanMs = 0;
      if (playState.follow && stabPoints.length > 0) {
        playState.camLat = playState.curLat;
        playState.camLng = playState.curLng;
        panWithUpperBias(playState.curLat, playState.curLng, undefined, true, 0.32);
      }
      stopPlaybackLoop();
      playState.rafId = requestAnimationFrame(tickPlayback);
    } else if (!wantPlay) {
      playState.playing = false;
      stopPlaybackLoop();
    }
  };
</script>
</body>
</html>
""".trimIndent()
