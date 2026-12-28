package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import com.example.ui.theme.AppIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.DeviceTelemetryState
import com.example.data.GpsTrackLog
import com.example.data.UiState
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DeviceGpsScreen(
    telemetryState: DeviceTelemetryState,
    isTrackingEnabled: Boolean,
    autoSyncGps: Boolean,
    isSavingGpsLog: Boolean,
    gpsLogsState: UiState<List<GpsTrackLog>>,
    onPermissionResult: (Boolean) -> Unit,
    onRetryGps: () -> Unit,
    onToggleTracking: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onSaveCheckpoint: (String, String) -> Unit,
    onDeleteCheckpoint: (String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    onNavigateBack: () -> Unit,
    isBangla: Boolean = false,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboardManager = LocalClipboardManager.current
    val copiedMessage = if (isBangla) "ক্লিপবোর্ডে স্থানাঙ্ক কপি হয়েছে" else stringResource(R.string.gps_coords_copied)
    val savedMessage = if (isBangla) "ক্লাউডে জিপিএস চেকপয়েন্ট সেভ হয়েছে" else stringResource(R.string.gps_checkpoint_saved)
    val deletedMessage = if (isBangla) "ক্লাউড জিপিএস চেকপয়েন্ট মুছে ফেলা হয়েছে" else stringResource(R.string.gps_checkpoint_deleted)

    // Refresh permission/provider state automatically when user returns from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRetryGps()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        onPermissionResult(granted)
    }

    val requestLocationPermission = {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    AppPullToRefreshBox(
        isRefreshing = gpsLogsState is UiState.Loading,
        onRefresh = onRetryGps,
        contentAlignment = Alignment.TopCenter,
        testTag = "device_gps_pull_refresh",
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBangla) "লাইভ জিপিএস টেলিমেট্রি" else stringResource(R.string.gps_screen_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (isBangla) "সরাসরি ডিভাইস স্যাটেলাইট পজিশনিং" else stringResource(R.string.gps_screen_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (telemetryState is DeviceTelemetryState.Active ||
                    telemetryState is DeviceTelemetryState.WaitingForFix ||
                    telemetryState is DeviceTelemetryState.Paused
                ) {
                    FilledTonalButton(
                        onClick = onToggleTracking,
                        modifier = Modifier.testTag("gps_toggle_tracking_button"),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = if (isTrackingEnabled) AppIcons.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isBangla) {
                                if (isTrackingEnabled) "বিরতি" else "চালু করুন"
                            } else {
                                stringResource(
                                    if (isTrackingEnabled) R.string.gps_pause else R.string.gps_resume
                                )
                            }
                        )
                    }
                }
            }

            when (telemetryState) {
                DeviceTelemetryState.PermissionRequired,
                DeviceTelemetryState.PermissionDenied -> {
                    LocationPermissionCard(
                        wasDenied = telemetryState is DeviceTelemetryState.PermissionDenied,
                        onGrantClick = requestLocationPermission,
                        isBangla = isBangla
                    )
                }

                DeviceTelemetryState.GpsDisabled -> {
                    GpsDisabledCard(
                        onOpenSettings = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                            }
                        },
                        onRetry = onRetryGps,
                        isBangla = isBangla
                    )
                }

                DeviceTelemetryState.WaitingForFix -> {
                    WaitingForFixCard(isBangla = isBangla)
                }

                DeviceTelemetryState.Paused -> {
                    PausedTrackingCard(onResume = onToggleTracking, isBangla = isBangla)
                }

                is DeviceTelemetryState.Active -> {
                    ActiveTelemetryContent(
                        state = telemetryState,
                        isSavingGpsLog = isSavingGpsLog,
                        onCopy = {
                            val formatted = String.format(
                                Locale.US,
                                "%.6f, %.6f",
                                telemetryState.latitude,
                                telemetryState.longitude
                            )
                            clipboardManager.setText(AnnotatedString(formatted))
                            onShowMessage(copiedMessage)
                        },
                        onShare = {
                            val formatted = String.format(
                                Locale.US,
                                if (isBangla) {
                                    "VIP GPS লোকেশন: %.6f, %.6f\nhttps://maps.google.com/?q=%.6f,%.6f"
                                } else {
                                    "VIP GPS Location: %.6f, %.6f\nhttps://maps.google.com/?q=%.6f,%.6f"
                                },
                                telemetryState.latitude,
                                telemetryState.longitude,
                                telemetryState.latitude,
                                telemetryState.longitude
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, formatted)
                            }
                            context.startActivity(
                                Intent.createChooser(
                                    shareIntent,
                                    if (isBangla) "জিপিএস লোকেশন শেয়ার করুন" else "Share GPS Location"
                                )
                            )
                        },
                        onOpenMaps = {
                            openCoordinatesInMaps(
                                context = context,
                                lat = telemetryState.latitude,
                                lng = telemetryState.longitude,
                                label = if (isBangla) "ভিআইপি জিপিএস লাইভ" else "VIP GPS Live"
                            )
                        },
                        onSaveCheckpoint = {
                            onSaveCheckpoint("", savedMessage)
                        },
                        isBangla = isBangla
                    )
                }
            }

            // Firebase Cloud Sync Switch
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.CloudSync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isBangla) "অটো-সিঙ্ক লাইভ ট্র্যাক" else stringResource(R.string.gps_auto_sync_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isBangla) {
                                "প্রতি ৩০ সেকেন্ড পরপর আপনার ক্লাউড অ্যাকাউন্টে চলমান চেকপয়েন্ট লগ করুন"
                            } else {
                                stringResource(R.string.gps_auto_sync_desc)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = autoSyncGps,
                        onCheckedChange = onToggleAutoSync,
                        modifier = Modifier.testTag("gps_auto_sync_switch")
                    )
                }
            }

            // Cloud GPS History from Firestore
            CloudGpsHistorySection(
                state = gpsLogsState,
                onOpenOnMap = { log ->
                    openCoordinatesInMaps(
                        context = context,
                        lat = log.latitude,
                        lng = log.longitude,
                        label = log.label
                    )
                },
                onDelete = { logId ->
                    onDeleteCheckpoint(logId, deletedMessage)
                },
                isBangla = isBangla
            )
        }
    }
}

private fun openCoordinatesInMaps(
    context: android.content.Context,
    lat: Double,
    lng: Double,
    label: String
) {
    val encodedLabel = Uri.encode(label.ifBlank { "VIP GPS" })
    val geoUri = Uri.parse(
        String.format(
            Locale.US,
            "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
            lat,
            lng,
            lat,
            lng,
            encodedLabel
        )
    )
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
    }
}

@Composable
private fun GpsDisabledCard(
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    isBangla: Boolean = false
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = AppIcons.GpsOff,
                contentDescription = null,
                tint = Color(0xFFD91E2A),
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = if (isBangla) "লোকেশন সার্ভিস বন্ধ আছে" else stringResource(R.string.gps_disabled_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (isBangla) {
                    "সরাসরি স্যাটেলাইট স্থানাঙ্ক পেতে আপনার ডিভাইসের সেটিংস থেকে জিপিএস বা লোকেশন সার্ভিস চালু করুন।"
                } else {
                    stringResource(R.string.gps_disabled_description)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gps_open_settings_button")
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isBangla) "সেটিংস খুলুন" else stringResource(R.string.gps_open_settings))
                }
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("gps_retry_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isBangla) "পুনরায় চেষ্টা" else stringResource(R.string.gps_retry_fix))
                }
            }
        }
    }
}

@Composable
private fun LocationPermissionCard(
    wasDenied: Boolean,
    onGrantClick: () -> Unit,
    isBangla: Boolean = false
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_banner),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.surfaceContainer
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 20.dp, bottom = 12.dp)
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.SatelliteAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = if (isBangla) "ডিভাইস জিপিএস চালু করুন" else stringResource(R.string.gps_permission_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isBangla) {
                        if (wasDenied) {
                            "জিপিএস অনুমতি বাতিল করা হয়েছে। রিয়েল-টাইম টেলিমেট্রি এবং ম্যাপে দূরত্ব দেখতে লোকেশন অ্যাক্সেস দিন।"
                        } else {
                            "অ্যান্ড্রয়েডের নিখুঁত লোকেশন ব্যবহার করে রিয়েল-টাইম অক্ষাংশ, দ্রাঘিমাংশ, গতি এবং দিকনির্দেশনা দেখুন।"
                        }
                    } else {
                        stringResource(
                            if (wasDenied) R.string.gps_permission_denied
                            else R.string.gps_permission_description
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onGrantClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("enable_gps_button")
                ) {
                    Icon(AppIcons.GpsFixed, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isBangla) "জিপিএস অ্যাক্সেস চালু করুন" else stringResource(R.string.gps_permission_grant))
                }
            }
        }
    }
}

@Composable
private fun WaitingForFixCard(isBangla: Boolean = false) {
    val infiniteTransition = rememberInfiniteTransition(label = "radarPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseRadius"
    )
    val primaryColor = MaterialTheme.colorScheme.primary

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(140.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.minDimension / 2f
                    drawCircle(
                        color = primaryColor.copy(alpha = (1f - pulse) * 0.45f),
                        radius = maxRadius * pulse,
                        center = center,
                        style = Stroke(width = 4.dp.toPx())
                    )
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.25f),
                        radius = maxRadius * 0.5f,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
                Icon(
                    imageVector = AppIcons.SatelliteAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (isBangla) "স্যাটেলাইট ফিক্স নেওয়া হচ্ছে…" else stringResource(R.string.gps_waiting_fix),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PausedTrackingCard(
    onResume: () -> Unit,
    isBangla: Boolean = false
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = AppIcons.Explore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (isBangla) "জিপিএস টেলিমেট্রি বিরতিতে আছে" else stringResource(R.string.gps_paused),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onResume,
                modifier = Modifier.testTag("gps_resume_button")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isBangla) "চালু করুন" else stringResource(R.string.gps_resume))
            }
        }
    }
}

@Composable
private fun ActiveTelemetryContent(
    state: DeviceTelemetryState.Active,
    isSavingGpsLog: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpenMaps: () -> Unit,
    onSaveCheckpoint: () -> Unit,
    isBangla: Boolean = false
) {
    val speedKmh = ((state.speedMps ?: 0f) * 3.6f)
    val animatedBearing by animateFloatAsState(
        targetValue = state.bearingDegrees ?: 0f,
        animationSpec = spring(),
        label = "compassBearing"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(200.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerRadius = size.minDimension / 2f - 10.dp.toPx()

                    drawCircle(
                        color = outlineColor,
                        radius = outerRadius,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.22f),
                        radius = outerRadius * 0.72f,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )

                    for (tick in 0 until 36) {
                        val angle = tick * 10f
                        val isCardinal = tick % 9 == 0
                        val inner = if (isCardinal) outerRadius - 12.dp.toPx() else outerRadius - 6.dp.toPx()
                        rotate(degrees = angle, pivot = center) {
                            drawLine(
                                color = if (isCardinal) primaryColor else outlineColor,
                                start = Offset(center.x, center.y - outerRadius),
                                end = Offset(center.x, center.y - inner),
                                strokeWidth = if (isCardinal) 3.dp.toPx() else 1.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    if (state.bearingDegrees != null) {
                        rotate(degrees = animatedBearing, pivot = center) {
                            val tipY = center.y - outerRadius + 16.dp.toPx()
                            val arrowPath = Path().apply {
                                moveTo(center.x, tipY)
                                lineTo(center.x - 8.dp.toPx(), tipY + 18.dp.toPx())
                                lineTo(center.x + 8.dp.toPx(), tipY + 18.dp.toPx())
                                close()
                            }
                            drawPath(arrowPath, color = secondaryColor)
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = speedKmh.roundToInt().toString(),
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 44.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isBangla) "কিমি/ঘণ্টা" else "KM/H",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            Text(
                text = if (isBangla) {
                    "ফিক্স ${timeFormat.format(Date(state.timestampMillis))} • ${state.provider.uppercase(Locale.US)}"
                } else {
                    "FIX ${timeFormat.format(Date(state.timestampMillis))} • ${state.provider.uppercase(Locale.US)}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBangla) "অক্ষাংশ (Latitude)" else stringResource(R.string.gps_latitude),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = String.format(Locale.US, "%.6f°", state.latitude),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBangla) "দ্রাঘিমাংশ (Longitude)" else stringResource(R.string.gps_longitude),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = String.format(Locale.US, "%.6f°", state.longitude),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gps_copy_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isBangla) "কপি" else stringResource(R.string.gps_copy_coords))
                }
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gps_share_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isBangla) "শেয়ার" else stringResource(R.string.gps_share_coords))
                }
                FilledTonalButton(
                    onClick = onOpenMaps,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gps_open_maps_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(AppIcons.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isBangla) "ম্যাপস" else stringResource(R.string.gps_open_maps))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onSaveCheckpoint,
                enabled = !isSavingGpsLog,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0E2546),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gps_save_checkpoint_button")
            ) {
                if (isSavingGpsLog) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isBangla) "সেভ হচ্ছে…" else stringResource(R.string.gps_saving_checkpoint))
                } else {
                    Icon(AppIcons.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isBangla) "ক্লাউডে চেকপয়েন্ট সেভ করুন" else stringResource(R.string.gps_save_checkpoint))
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TelemetryMetricCard(
            label = if (isBangla) "নির্ভুলতা" else stringResource(R.string.gps_accuracy),
            value = state.accuracyMeters?.let { "±${it.roundToInt()} m" } ?: "—",
            modifier = Modifier.weight(1f)
        )
        TelemetryMetricCard(
            label = if (isBangla) "দিক" else stringResource(R.string.gps_heading),
            value = state.bearingDegrees?.let { "${it.roundToInt()}°" } ?: "—",
            modifier = Modifier.weight(1f)
        )
        TelemetryMetricCard(
            label = if (isBangla) "উচ্চতা" else stringResource(R.string.gps_altitude),
            value = state.altitudeMeters?.let { "${it.roundToInt()} m" } ?: "—",
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CloudGpsHistorySection(
    state: UiState<List<GpsTrackLog>>,
    onOpenOnMap: (GpsTrackLog) -> Unit,
    onDelete: (String) -> Unit,
    isBangla: Boolean = false
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (isBangla) "সেভ করা ক্লাউড চেকপয়েন্ট" else stringResource(R.string.gps_cloud_history_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        when (state) {
            UiState.Loading -> {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            text = if (isBangla) "ক্লাউড চেকপয়েন্ট সিঙ্ক হচ্ছে…" else "Syncing cloud checkpoints…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is UiState.Error -> {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = Color(0xFFFDECEC),
                    border = BorderStroke(1.dp, Color(0xFFD91E2A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.message,
                        color = Color(0xFFB31924),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isBangla) {
                                "এখনো কোনো চেকপয়েন্ট সেভ করা হয়নি। প্রথম ফিক্স রেকর্ড করতে উপরে সেভ চাপুন।"
                            } else {
                                stringResource(R.string.gps_cloud_history_empty)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                } else {
                    val dateFormat = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault())
                    state.data.forEach { log ->
                        val timestamp = log.createdAt ?: Timestamp.now()
                        Surface(
                            onClick = { onOpenOnMap(log) },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gps_log_${log.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = log.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%.5f, %.5f • %d km/h",
                                            log.latitude,
                                            log.longitude,
                                            log.speedKmh.roundToInt()
                                        ),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${dateFormat.format(timestamp.toDate())} • ${log.provider.uppercase(Locale.US)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onDelete(log.id) },
                                    modifier = Modifier.testTag("delete_gps_log_${log.id}")
                                ) {
                                    Icon(
                                        imageVector = AppIcons.DeleteOutline,
                                        contentDescription = if (isBangla) "চেকপয়েন্ট মুছুন" else "Delete checkpoint",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun TelemetryMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
