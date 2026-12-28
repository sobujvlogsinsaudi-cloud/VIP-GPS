package com.example.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import com.example.ui.theme.AppIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.FleetVehicle
import com.example.data.GpswoxApiClient
import com.example.data.VehicleFilter
import com.example.data.VehicleIconType
import com.example.data.VehicleMotionStatus
import com.example.ui.PlaybackUiState
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val PortalPageBg = Color(0xFFF3F6FA)
private val FleetNavy = Color(0xFF0E2546)
private val FleetGreen = Color(0xFF1B9E4B)
private val FleetGreenSoft = Color(0xFFE7F7ED)
private val FleetGreenBorder = Color(0xFFA7DFBC)
private val FleetRed = Color(0xFFD91E2A)
private val FleetRedSoft = Color(0xFFFCECEC)
private val FleetRedBorder = Color(0xFFF5B7BC)
private val FleetAmber = Color(0xFFF29915)
private val FleetAmberSoft = Color(0xFFFEF5E7)
private val FleetAmberBorder = Color(0xFFFAD7A0)
private val FleetOfflineGray = Color(0xFF838F9E)
private val FleetExpiredPurple = Color(0xFF8B5CF6)
private val FleetInactiveGray = Color(0xFF727F8F)
private val ActionBlue = Color(0xFF1B6EF3)
private val ActionBlueSoft = Color(0xFFEEF4FF)
private val MetricBg = Color(0xFFF4F7FC)
private val MutedSlate = Color(0xFF60708A)

@Composable
fun VehiclesScreen(
    allVehicles: List<FleetVehicle>,
    filteredVehicles: List<FleetVehicle>,
    searchQuery: String,
    selectedFilter: VehicleFilter,
    isLoading: Boolean,
    fleetError: String?,
    lastFleetSyncMillis: Long = 0L,
    distanceUnit: String = "Metric",
    appLanguage: String = "English",
    alertsCount: Int,
    playbackState: PlaybackUiState,
    selectedVehicleDetail: FleetVehicle?,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (VehicleFilter) -> Unit,
    onRefresh: () -> Unit,
    onResolveAddress: (FleetVehicle) -> Unit = {},
    onLiveTrack: (FleetVehicle) -> Unit,
    onPlayback: (FleetVehicle) -> Unit,
    onDismissPlayback: () -> Unit,
    onOpenVehicleDetail: (FleetVehicle) -> Unit,
    onDismissVehicleDetail: () -> Unit,
    onPayBill: (FleetVehicle) -> Unit,
    onSupport: (FleetVehicle) -> Unit = {},
    onOpenAlerts: () -> Unit,
    onOpenWebPortal: () -> Unit,
    onOpenDeviceGps: () -> Unit = {},
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusCounts = remember(allVehicles) {
        var mv = 0
        var idl = 0
        var stp = 0
        var off = 0
        var exp = 0
        var ina = 0
        for (v in allVehicles) {
            when (v.effectiveCategory) {
                VehicleFilter.Moving -> mv++
                VehicleFilter.Idle -> idl++
                VehicleFilter.Stopped -> stp++
                VehicleFilter.Offline -> off++
                VehicleFilter.Expired -> exp++
                VehicleFilter.Inactive -> ina++
                VehicleFilter.All -> Unit
            }
        }
        intArrayOf(mv, idl, stp, off, exp, ina)
    }
    val movingCount = statusCounts[0]
    val idleCount = statusCounts[1]
    val stoppedCount = statusCounts[2]
    val offlineCount = statusCounts[3]
    val expiredCount = statusCounts[4]
    val inactiveCount = statusCounts[5]

    val isBangla = appLanguage.contains("বাংলা")
    var menuExpanded by remember { mutableStateOf(false) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(searchQuery.isNotEmpty()) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotEmpty()) {
            isSearchExpanded = true
        }
    }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PortalPageBg)
    ) {
        // Header bar matching Image 1
        Surface(
            color = Color.White,
            shadowElevation = 1.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BrandHeaderBadge(
                        lastFleetSyncMillis = lastFleetSyncMillis,
                        movingCount = movingCount,
                        isBangla = isBangla,
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        onClick = {
                            if (isSearchExpanded && searchQuery.isEmpty()) {
                                isSearchExpanded = false
                            } else {
                                isSearchExpanded = true
                            }
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSearchExpanded) FleetNavy else MetricBg,
                        border = BorderStroke(
                            1.dp,
                            if (isSearchExpanded) FleetNavy else Color(0xFFD5DFED)
                        ),
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 40.dp)
                            .padding(end = 4.dp)
                            .testTag("vehicles_search_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = if (isBangla) "গাড়ি খুঁজুন" else stringResource(R.string.search_vehicles_hint),
                                tint = if (isSearchExpanded) Color.White else FleetNavy,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isBangla) "খুঁজুন" else "Search",
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = if (isSearchExpanded) Color.White else FleetNavy
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("vehicles_refresh_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = if (isBangla) "রিফ্রেশ" else stringResource(R.string.vehicles_refresh),
                            tint = FleetNavy
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("vehicles_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = if (isBangla) "আরও" else stringResource(R.string.portal_more),
                                tint = FleetNavy,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isBangla) "ফ্লিট রিফ্রেশ করুন" else stringResource(R.string.vehicles_refresh)) },
                                onClick = {
                                    menuExpanded = false
                                    onRefresh()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isBangla) "ওয়েব পোর্টাল খুলুন" else stringResource(R.string.home_open_portal)) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenWebPortal()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isBangla) "ডিভাইস জিপিএস লোকেশন" else stringResource(R.string.home_open_device_gps)) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenDeviceGps()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isBangla) "সাইন আউট" else stringResource(R.string.settings_sign_out)) },
                                onClick = {
                                    menuExpanded = false
                                    onSignOut()
                                }
                            )
                        }
                    }
                }

                // Collapsible search input opened by the compact Search button
                AnimatedVisibility(
                    visible = isSearchExpanded || searchQuery.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(
                                text = if (isBangla) "নাম, প্লেট বা এলাকা দিয়ে খুঁজুন" else stringResource(R.string.search_vehicles_hint),
                                color = MutedSlate,
                                fontSize = 15.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = MutedSlate
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    onSearchQueryChange("")
                                    isSearchExpanded = false
                                },
                                modifier = Modifier.testTag("vehicles_search_close")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = if (isBangla) "বন্ধ করুন" else stringResource(R.string.close),
                                    tint = MutedSlate
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFFF8FAFD),
                            unfocusedContainerColor = Color(0xFFF8FAFD),
                            focusedBorderColor = FleetNavy,
                            unfocusedBorderColor = Color(0xFFD9E2EE),
                            focusedTextColor = FleetNavy,
                            unfocusedTextColor = FleetNavy
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(bottom = 12.dp)
                            .focusRequester(searchFocusRequester)
                            .testTag("vehicles_search_input")
                    )
                }

                // Status Filter Chips row matching Image 1
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusFilterPill(
                        label = if (isBangla) "সব" else stringResource(R.string.filter_all),
                        count = allVehicles.size,
                        selected = selectedFilter == VehicleFilter.All,
                        containerColor = FleetNavy,
                        icon = null,
                        onClick = { onSelectFilter(VehicleFilter.All) },
                        testTag = "filter_all"
                    )
                    StatusFilterPill(
                        label = if (isBangla) "চলছে" else stringResource(R.string.filter_moving),
                        count = movingCount,
                        selected = selectedFilter == VehicleFilter.Moving,
                        containerColor = FleetGreen,
                        icon = AppIcons.DirectionsCar,
                        onClick = { onSelectFilter(VehicleFilter.Moving) },
                        testTag = "filter_moving"
                    )
                    StatusFilterPill(
                        label = if (isBangla) "আইডল" else stringResource(R.string.filter_idle),
                        count = idleCount,
                        selected = selectedFilter == VehicleFilter.Idle,
                        containerColor = FleetAmber,
                        icon = AppIcons.PauseCircle,
                        onClick = { onSelectFilter(VehicleFilter.Idle) },
                        testTag = "filter_idle"
                    )
                    StatusFilterPill(
                        label = if (isBangla) "বন্ধ" else stringResource(R.string.filter_stopped),
                        count = stoppedCount,
                        selected = selectedFilter == VehicleFilter.Stopped,
                        containerColor = FleetRed,
                        icon = AppIcons.StopCircle,
                        onClick = { onSelectFilter(VehicleFilter.Stopped) },
                        testTag = "filter_stopped"
                    )
                    StatusFilterPill(
                        label = if (isBangla) "অফলাইন" else stringResource(R.string.filter_offline),
                        count = offlineCount,
                        selected = selectedFilter == VehicleFilter.Offline,
                        containerColor = FleetOfflineGray,
                        icon = null,
                        onClick = { onSelectFilter(VehicleFilter.Offline) },
                        testTag = "filter_offline"
                    )
                    StatusFilterPill(
                        label = if (isBangla) "মেয়াদ শেষ" else stringResource(R.string.filter_expired),
                        count = expiredCount,
                        selected = selectedFilter == VehicleFilter.Expired,
                        containerColor = FleetExpiredPurple,
                        icon = null,
                        onClick = { onSelectFilter(VehicleFilter.Expired) },
                        testTag = "filter_expired"
                    )
                    StatusFilterPill(
                        label = if (isBangla) "নিষ্ক্রিয়" else stringResource(R.string.filter_inactive),
                        count = inactiveCount,
                        selected = selectedFilter == VehicleFilter.Inactive,
                        containerColor = FleetInactiveGray,
                        icon = null,
                        onClick = { onSelectFilter(VehicleFilter.Inactive) },
                        testTag = "filter_inactive"
                    )
                }

                if (isLoading && allVehicles.isNotEmpty()) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = FleetGreen,
                        trackColor = Color.Transparent
                    )
                }
            }
        }

        AppPullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            contentAlignment = Alignment.TopCenter,
            testTag = "vehicles_pull_refresh",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                isLoading && allVehicles.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = FleetNavy)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = if (isBangla) "গাড়িগুলো লোড হচ্ছে..." else stringResource(R.string.vehicles_loading),
                            style = MaterialTheme.typography.bodyLarge,
                            color = FleetNavy
                        )
                    }
                }

                !fleetError.isNullOrBlank() && allVehicles.isEmpty() -> {
                    EmptyOrErrorFleetCard(
                        title = if (isBangla) "গাড়ি সিঙ্ক করা যাচ্ছে না" else "Unable to sync vehicles",
                        subtitle = fleetError,
                        isBangla = isBangla,
                        onRefresh = onRefresh,
                        onOpenWebPortal = onOpenWebPortal
                    )
                }

                filteredVehicles.isEmpty() -> {
                    EmptyOrErrorFleetCard(
                        title = if (isBangla) "কোনো গাড়ি পাওয়া যায়নি" else stringResource(R.string.vehicles_empty_title),
                        subtitle = if (isBangla) "সার্চ ফিল্টার বদলান বা আপনার ফ্লিট রিফ্রেশ করুন।" else stringResource(R.string.vehicles_empty_subtitle),
                        isBangla = isBangla,
                        onRefresh = onRefresh,
                        onOpenWebPortal = onOpenWebPortal
                    )
                }

                else -> {
                    val shouldPulseMovingDots = movingCount in 1..12 && filteredVehicles.isNotEmpty()
                    val pulseState = if (shouldPulseMovingDots) {
                        val pulse = rememberInfiniteTransition(label = "vehicles_moving_pulse")
                        pulse.animateFloat(
                            initialValue = 1f,
                            targetValue = 0.25f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 650),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "vehicles_moving_pulse_alpha"
                        )
                    } else {
                        null
                    }
                    val pulseAlphaProvider: () -> Float = remember(pulseState) {
                        { pulseState?.value ?: 1f }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxSize()
                            .testTag("vehicles_list"),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(
                            items = filteredVehicles,
                            key = { it.id },
                            contentType = { if (it.isExpired) "expired" else "active" }
                        ) { vehicle ->
                            FleetVehicleCard(
                                vehicle = vehicle,
                                distanceUnit = distanceUnit,
                                appLanguage = appLanguage,
                                pulseAlphaProvider = pulseAlphaProvider,
                                onResolveAddress = onResolveAddress,
                                onLiveTrack = { onLiveTrack(vehicle) },
                                onPlayback = { onPlayback(vehicle) },
                                onPayBill = { onPayBill(vehicle) },
                                onSupport = { onSupport(vehicle) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSyncPill(
    lastFleetSyncMillis: Long,
    movingCount: Int,
    isBangla: Boolean
) {
    if (lastFleetSyncMillis <= 0L) return
    var secondsAgo by remember(lastFleetSyncMillis) { mutableIntStateOf(0) }
    LaunchedEffect(lastFleetSyncMillis) {
        while (true) {
            secondsAgo = ((System.currentTimeMillis() - lastFleetSyncMillis) / 1000L)
                .coerceAtLeast(0L)
                .toInt()
            kotlinx.coroutines.delay(2_000L)
        }
    }
    Surface(
        shape = CircleShape,
        color = if (movingCount > 0) FleetGreenSoft else Color(0xFFF1F5F9)
    ) {
        Text(
            text = if (isBangla) "লাইভ ${secondsAgo}সে." else "LIVE ${secondsAgo}s",
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            color = if (movingCount > 0) FleetGreen else MutedSlate,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun BrandHeaderBadge(
    lastFleetSyncMillis: Long = 0L,
    movingCount: Int = 0,
    isBangla: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0A1324)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = null,
                tint = Color(0xFF00D2B8),
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "VIP GPS",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = FleetRed,
                    letterSpacing = 0.6.sp
                )
                LiveSyncPill(
                    lastFleetSyncMillis = lastFleetSyncMillis,
                    movingCount = movingCount,
                    isBangla = isBangla
                )
            }
            Text(
                text = stringResource(R.string.brand_scrutiny_subtitle),
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                letterSpacing = 0.4.sp,
                color = FleetNavy.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("vehicles_brand_scrutiny")
            )
        }
    }
}

@Composable
private fun StatusFilterPill(
    label: String,
    count: Int,
    selected: Boolean,
    containerColor: Color,
    icon: ImageVector?,
    onClick: () -> Unit,
    testTag: String
) {
    val bgColor = if (selected) containerColor else containerColor.copy(alpha = 0.88f)
    val borderStroke = if (selected) BorderStroke(2.dp, Color(0xFF0A1324)) else null

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bgColor,
        border = borderStroke,
        shadowElevation = if (selected) 3.dp else 0.dp,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = "$label  $count",
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = Color.White
            )
        }
    }
}

@Composable
private fun FleetVehicleCard(
    vehicle: FleetVehicle,
    distanceUnit: String,
    appLanguage: String = "English",
    pulseAlphaProvider: () -> Float = { 1f },
    onResolveAddress: (FleetVehicle) -> Unit = {},
    onLiveTrack: () -> Unit,
    onPlayback: () -> Unit,
    onPayBill: () -> Unit,
    onSupport: () -> Unit
) {
    val isBangla = appLanguage.contains("বাংলা")
    if (vehicle.isExpired) {
        ExpiredFleetVehicleCard(
            vehicle = vehicle,
            onPayBill = onPayBill,
            isBangla = isBangla,
            purpleExpiredStyle = true
        )
        return
    }
    val isImperial = distanceUnit.equals("Imperial", ignoreCase = true)
    val factor = if (isImperial) 0.621371 else 1.0
    val distLabel = if (isImperial) "mi" else "km"
    val speedUnitLabel = if (isImperial) "mph" else "km/h"
    val displaySpeed = (vehicle.speedKmh * factor).roundToInt()
    val effectiveCategory = vehicle.effectiveCategory
    val (borderColor, statusBg, statusFg) = when (effectiveCategory) {
        VehicleFilter.Expired -> Triple(FleetExpiredPurple, Color(0xFFF3E8FF), FleetExpiredPurple)
        VehicleFilter.Inactive -> Triple(FleetInactiveGray, Color(0xFFE9EEF5), FleetInactiveGray)
        VehicleFilter.Offline -> Triple(FleetOfflineGray, Color(0xFFF1F4F8), FleetOfflineGray)
        VehicleFilter.Moving -> Triple(Color(0xFF16B81A), Color(0xFFE7FAEA), Color(0xFF15803D))
        VehicleFilter.Idle -> Triple(FleetAmber, FleetAmberSoft, Color(0xFFB45309))
        else -> Triple(FleetRed, FleetRedSoft, FleetRed)
    }

    val showPayBill = remember(vehicle.id, vehicle.isExpired, vehicle.expirationDate) {
        GpswoxApiClient.isWithinPayBillWindow(vehicle)
    }
    val formattedExpireDate = remember(vehicle.expirationDate) {
        GpswoxApiClient.formatExpiredDateDdMmYyyy(vehicle.expirationDate)
    }
    val expireDateLabel = remember(formattedExpireDate, isBangla) {
        if (isBangla) {
            formattedExpireDate?.let { "মেয়াদ: $it" } ?: "মেয়াদ: সক্রিয়"
        } else {
            formattedExpireDate?.let { "Exp: $it" } ?: "expire date"
        }
    }
    val todayMileageText = remember(vehicle.todayMileageKm, factor, distLabel) {
        vehicle.todayMileageKm?.let { km ->
            String.format(Locale.US, "%.1f %s", km * factor, distLabel)
        }
    }
    val totalKmText = remember(vehicle.totalKm, factor, distLabel) {
        vehicle.totalKm?.let { km ->
            val fmt = SHARED_NUMBER_FORMAT.get() ?: NumberFormat.getNumberInstance(Locale.US)
            "${fmt.format((km * factor).toLong())} $distLabel"
        }
    }
    val vehicleSubId = remember(vehicle.plateNumber, vehicle.imei, vehicle.name) {
        vehicle.plateNumber
            .takeIf { it.isNotBlank() && !it.equals(vehicle.name, ignoreCase = true) }
            ?: vehicle.imei.takeIf { it.isNotBlank() && !it.equals(vehicle.name, ignoreCase = true) }
    }

    val isMutedVehicle = effectiveCategory == VehicleFilter.Inactive ||
        effectiveCategory == VehicleFilter.Offline ||
        effectiveCategory == VehicleFilter.Expired
    val statusSpriteKey = when (effectiveCategory) {
        VehicleFilter.Expired -> "expired"
        VehicleFilter.Inactive -> "inactive"
        VehicleFilter.Offline -> "offline"
        VehicleFilter.Moving -> "moving"
        VehicleFilter.Idle -> "idle"
        else -> "stopped"
    }
    val carDrawableRes = when (effectiveCategory) {
        VehicleFilter.Moving -> R.drawable.img_car_angle_moving
        VehicleFilter.Idle -> R.drawable.img_car_angle_idle
        else -> R.drawable.img_car_angle_stopped
    }
    val carImageFilter = when (effectiveCategory) {
        VehicleFilter.Expired -> EXPIRED_CAR_PURPLE_FILTER
        VehicleFilter.Inactive -> INACTIVE_CAR_COLOR_FILTER
        VehicleFilter.Offline -> OFFLINE_CAR_COLOR_FILTER
        else -> null
    }
    val vehicleType = VehicleIconType.fromKey(vehicle.iconTypeKey)
    val wifiTint = when (effectiveCategory) {
        VehicleFilter.Inactive -> FleetInactiveGray
        VehicleFilter.Offline -> FleetOfflineGray
        VehicleFilter.Expired -> FleetExpiredPurple
        VehicleFilter.Moving -> Color(0xFF16A34A)
        VehicleFilter.Idle -> FleetAmber
        else -> FleetRed
    }
    val thumbContainerColor = when (effectiveCategory) {
        VehicleFilter.Expired -> Color(0xFFF3E8FF)
        VehicleFilter.Inactive -> Color(0xFFE6ECF3)
        VehicleFilter.Offline -> Color(0xFFF1F4F8)
        else -> Color(0xFFF6F9FC)
    }
    val isIgnOn = vehicle.ignitionOn == true
    val sanitizedAddress = remember(vehicle.address) {
        GpswoxApiClient.sanitizeAddressForDisplay(vehicle.address)
    }
    val hasValidCoords = vehicle.latitude != 0.0 || vehicle.longitude != 0.0
    val coordKey = remember(vehicle.latitude, vehicle.longitude) {
        if (hasValidCoords) String.format(Locale.US, "%.4f,%.4f", vehicle.latitude, vehicle.longitude) else ""
    }
    LaunchedEffect(vehicle.id, coordKey, sanitizedAddress) {
        if (sanitizedAddress == null && hasValidCoords) {
            onResolveAddress(vehicle)
        }
    }
    val isResolvingAddress = sanitizedAddress == null && hasValidCoords
    val locationLabel = when {
        sanitizedAddress != null -> sanitizedAddress
        hasValidCoords -> if (isBangla) {
            stringResource(R.string.vehicle_location_resolving_bn)
        } else {
            stringResource(R.string.vehicle_location_resolving_en)
        }
        else -> if (isBangla) {
            stringResource(R.string.vehicle_location_unavailable_bn)
        } else {
            stringResource(R.string.vehicle_location_unavailable_en)
        }
    }

    Surface(
        onClick = onLiveTrack,
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.6.dp, borderColor.copy(alpha = 0.85f)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vehicle_card_${vehicle.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top two-column area:
            // Left: Full 3/4 angled car thumbnail + lower Speedometer gauge + Expire date anchored near divider
            // Right: Vehicle number/name & status + Circular ignition button + Red pin & address
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .width(108.dp)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = thumbContainerColor,
                        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Image(
                                painter = painterResource(id = carDrawableRes),
                                contentDescription = vehicle.name,
                                contentScale = ContentScale.Fit,
                                colorFilter = carImageFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 5.dp, end = 5.dp, top = 6.dp, bottom = 3.dp)
                            )
                            Icon(
                                imageVector = AppIcons.Wifi,
                                contentDescription = null,
                                tint = wifiTint,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(12.dp)
                            )
                        }
                    }

                    Spacer(
                        modifier = Modifier
                            .heightIn(min = 7.dp)
                            .weight(0.55f, fill = true)
                    )

                    VehicleCardSpeedometerGauge(
                        speedValue = displaySpeed,
                        unitLabel = speedUnitLabel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    )

                    Spacer(
                        modifier = Modifier
                            .heightIn(min = 3.dp)
                            .weight(0.45f, fill = true)
                    )

                    Text(
                        text = expireDateLabel,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = if (isMutedVehicle) statusFg else FleetRed,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Header row: Vehicle Name/Number + Status Chip | Circular Power Ignition Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = vehicle.name,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.5.sp,
                                lineHeight = 19.sp,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = statusBg,
                                    border = BorderStroke(0.8.dp, borderColor.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        MovingPulseDot(
                                            isPulsing = vehicle.effectiveCategory == VehicleFilter.Moving && !isMutedVehicle,
                                            pulseAlphaProvider = pulseAlphaProvider,
                                            color = statusFg
                                        )
                                        Text(
                                            text = when (vehicle.effectiveCategory) {
                                                VehicleFilter.Expired -> if (isBangla) "মেয়াদ শেষ" else "Expired"
                                                VehicleFilter.Inactive -> if (isBangla) "নিষ্ক্রিয়" else "Inactive"
                                                VehicleFilter.Offline -> if (isBangla) "অফলাইন - ${vehicle.stopDuration}" else "Offline - ${vehicle.stopDuration}"
                                                VehicleFilter.Moving -> if (isBangla) "চলছে - ${vehicle.stopDuration}" else "Running - ${vehicle.stopDuration}"
                                                VehicleFilter.Idle -> if (isBangla) "আইডল - ${vehicle.stopDuration}" else "Idle - ${vehicle.stopDuration}"
                                                else -> if (isBangla) "বন্ধ - ${vehicle.stopDuration}" else "Stopped - ${vehicle.stopDuration}"
                                            },
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.sp,
                                            color = statusFg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (vehicleSubId != null) {
                                    Text(
                                        text = vehicleSubId,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        color = MutedSlate,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Circular Ignition Power Button
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Surface(
                                onClick = onLiveTrack,
                                shape = CircleShape,
                                color = if (isIgnOn) Color(0xFF16A34A) else Color(0xFFEF232A),
                                border = BorderStroke(
                                    2.5.dp,
                                    if (isIgnOn) Color(0xFFBBF7D0) else Color(0xFFFECACA)
                                ),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .size(41.dp)
                                    .testTag("vehicle_ignition_${vehicle.id}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppIcons.PowerSettingsNew,
                                        contentDescription = if (isBangla) "ইগনিশন" else "Ignition",
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (isBangla) {
                                    if (isIgnOn) "চালু" else "বন্ধ"
                                } else {
                                    if (isIgnOn) "ON" else "OFF"
                                },
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.5.sp,
                                lineHeight = 10.sp,
                                color = if (isIgnOn) Color(0xFF15803D) else FleetRed
                            )
                        }
                    }

                    // Address Row: Prominent Location Pin + Compact Multi-line Address
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = if (vehicle.isInactive || vehicle.isOffline) statusFg else Color(0xFFD92626),
                            modifier = Modifier.size(24.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = locationLabel,
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                lineHeight = 14.5.sp,
                                color = if (isResolvingAddress) MutedSlate else Color(0xFF111827),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("vehicle_location_${vehicle.id}")
                            )
                            if (vehicle.engineLocked == true) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Lock,
                                        contentDescription = null,
                                        tint = FleetRed,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = if (isBangla) "ইঞ্জিন লকড" else "Engine Locked",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = FleetRed
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = Color(0xFFEAEEF5)
            )

            // Metrics Row: Today mileage  |  Road Icon  |  Total kilometres
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = if (isBangla) "আজকের মাইলেজ" else stringResource(R.string.today_mileage),
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        color = MutedSlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = todayMileageText ?: if (isBangla) "সিঙ্ক হচ্ছে" else "Syncing",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        lineHeight = 15.sp,
                        color = if (todayMileageText != null) FleetNavy else MutedSlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TotalKilometerRoadGraphic(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(22.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = if (isBangla) "মোট কিলোমিটার" else stringResource(R.string.total_kilometer),
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        color = MutedSlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = totalKmText ?: "—",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        lineHeight = 15.sp,
                        color = FleetNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Bottom Action Row: Live Track | Playback | Pay Bill / Support
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VehicleActionButton(
                    icon = Icons.Filled.LocationOn,
                    label = if (isBangla) "লাইভ ট্র্যাক" else stringResource(R.string.action_live_track),
                    bgColor = Color(0xFFF3F8F4),
                    fgColor = Color(0xFF16A34A),
                    textColor = Color(0xFF0F172A),
                    showChevron = false,
                    onClick = onLiveTrack,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("live_track_${vehicle.id}")
                )
                VehicleActionButton(
                    icon = AppIcons.History,
                    label = if (isBangla) "প্লেব্যাক" else stringResource(R.string.action_playback),
                    bgColor = Color(0xFFF1F5FE),
                    fgColor = ActionBlue,
                    textColor = Color(0xFF0F172A),
                    showChevron = false,
                    onClick = onPlayback,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("playback_${vehicle.id}")
                )
                if (showPayBill) {
                    VehicleActionButton(
                        icon = AppIcons.AccountBalanceWallet,
                        label = if (isBangla) "বিল দিন" else stringResource(R.string.action_pay_bill),
                        bgColor = Color(0xFFFEF2F2),
                        fgColor = FleetRed,
                        textColor = Color(0xFF0F172A),
                        showChevron = false,
                        onClick = onPayBill,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pay_bill_${vehicle.id}")
                    )
                } else {
                    VehicleActionButton(
                        icon = AppIcons.SupportAgent,
                        label = if (isBangla) "সাপোর্ট" else stringResource(R.string.action_support),
                        bgColor = Color(0xFFF4F6FA),
                        fgColor = FleetNavy,
                        textColor = Color(0xFF0F172A),
                        showChevron = false,
                        onClick = onSupport,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("support_${vehicle.id}")
                    )
                }
            }
        }
    }
}

private val OFFLINE_CAR_COLOR_FILTER = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.213f * 0.96f, 0.715f * 0.96f, 0.072f * 0.96f, 0f, 12f,
            0.213f * 0.98f, 0.715f * 0.98f, 0.072f * 0.98f, 0f, 14f,
            0.213f * 1.01f, 0.715f * 1.01f, 0.072f * 1.01f, 0f, 17f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

private val EXPIRED_CAR_PURPLE_FILTER = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.213f * 0.88f, 0.715f * 0.88f, 0.072f * 0.88f, 0f, 44f,
            0.213f * 0.56f, 0.715f * 0.56f, 0.072f * 0.56f, 0f, 18f,
            0.213f * 1.06f, 0.715f * 1.06f, 0.072f * 1.06f, 0f, 62f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

private val EXPIRED_CAR_GRAYSCALE_FILTER = ColorFilter.colorMatrix(
    ColorMatrix().apply { setToSaturation(0f) }
)

private val INACTIVE_CAR_COLOR_FILTER = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.213f * 0.92f, 0.715f * 0.92f, 0.072f * 0.92f, 0f, 8f,
            0.213f * 0.98f, 0.715f * 0.98f, 0.072f * 0.98f, 0f, 14f,
            0.213f * 1.06f, 0.715f * 1.06f, 0.072f * 1.06f, 0f, 22f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

@Composable
internal fun ExpiredFleetVehicleCard(
    vehicle: FleetVehicle,
    onPayBill: () -> Unit,
    isBangla: Boolean = false,
    isDarkTheme: Boolean = false,
    showSelectionBox: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    purpleExpiredStyle: Boolean = false,
    cardTestTag: String = "vehicle_card_${vehicle.id}",
    payTestTag: String = "pay_bill_${vehicle.id}",
    checkboxTestTag: String = "pay_bill_checkbox_${vehicle.id}"
) {
    val vehicleType = VehicleIconType.fromKey(vehicle.iconTypeKey)
    val expiredDateFormatted = remember(vehicle.expirationDate) {
        GpswoxApiClient.formatExpiredDateDdMmYyyy(vehicle.expirationDate)
    }
    val expiredBadgeText = remember(expiredDateFormatted, isBangla) {
        if (isBangla) {
            if (expiredDateFormatted != null) "মেয়াদ শেষ $expiredDateFormatted" else "মেয়াদ শেষ"
        } else {
            if (expiredDateFormatted != null) "EXPIRED $expiredDateFormatted" else "EXPIRED"
        }
    }
    val dueBillText = remember(vehicle.expirationDate, isBangla) {
        if (isBangla) {
            GpswoxApiClient.computeDueBillMonths(vehicle.expirationDate)?.let { months ->
                "বকেয়া বিল $months মাস"
            }
        } else {
            GpswoxApiClient.formatDueBillLabel(vehicle.expirationDate)
        }
    }
    val cardBg = if (isDarkTheme) Color(0xFF1E222B) else Color.White
    val expiredRed = if (purpleExpiredStyle) {
        if (isDarkTheme) Color(0xFFA78BFA) else FleetExpiredPurple
    } else if (isDarkTheme) {
        Color(0xFFF87171)
    } else {
        Color(0xFFD93025)
    }
    val cardBorder = if (showSelectionBox && isSelected) {
        expiredRed
    } else if (purpleExpiredStyle) {
        FleetExpiredPurple.copy(alpha = 0.80f)
    } else if (isDarkTheme) {
        Color(0xFF2B313F)
    } else {
        Color(0xFFD5DCE6)
    }
    val thumbBg = when {
        purpleExpiredStyle -> if (isDarkTheme) Color(0xFF2B2240) else Color(0xFFF3E8FF)
        isDarkTheme -> Color(0xFF282E3B)
        else -> Color(0xFFF1F4F9)
    }
    val titleColor = if (isDarkTheme) Color(0xFFF3F4F6) else Color(0xFF0F172A)
    val pillBg = when {
        purpleExpiredStyle -> if (isDarkTheme) Color(0xFF2E224A) else Color(0xFFF3E8FF)
        isDarkTheme -> Color(0xFF282E3B)
        else -> Color(0xFFE9EDF2)
    }
    val pillText = when {
        purpleExpiredStyle -> if (isDarkTheme) Color(0xFFC4B5FD) else FleetExpiredPurple
        isDarkTheme -> Color(0xFF94A3B8)
        else -> Color(0xFF64748B)
    }
    val dividerColor = if (isDarkTheme) Color(0xFF292F3C) else Color(0xFFE5EAF0)

    Surface(
        onClick = {
            if (showSelectionBox && onToggleSelect != null) {
                onToggleSelect()
            } else {
                onPayBill()
            }
        },
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(if (showSelectionBox && isSelected) 1.5.dp else 1.dp, cardBorder),
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTestTag)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top section: Thumbnail | Vehicle Name + EXPIRED pill + Due bill | Checkbox or Chevron
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = if (showSelectionBox) 6.dp else 12.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = thumbBg,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_car_angle_stopped),
                            contentDescription = vehicle.name,
                            contentScale = ContentScale.Fit,
                            colorFilter = if (purpleExpiredStyle) EXPIRED_CAR_PURPLE_FILTER else EXPIRED_CAR_GRAYSCALE_FILTER,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = vehicle.name,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = pillBg
                        ) {
                            Text(
                                text = expiredBadgeText,
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.5.sp,
                                color = pillText,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (dueBillText != null) {
                            Text(
                                text = dueBillText,
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = expiredRed,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (showSelectionBox && onToggleSelect != null) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() },
                        colors = CheckboxDefaults.colors(
                            checkedColor = expiredRed,
                            uncheckedColor = pillText,
                            checkmarkColor = Color.White
                        ),
                        modifier = Modifier.testTag(checkboxTestTag)
                    )
                } else {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = pillText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = dividerColor
            )

            // Bottom action strip: Red credit card icon + "Pay bill now"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPayBill)
                    .padding(vertical = 11.dp)
                    .testTag(payTestTag),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.CreditCard,
                    contentDescription = null,
                    tint = expiredRed,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isBangla) "এখনই বিল দিন" else "Pay bill now",
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = expiredRed
                )
            }
        }
    }
}

private val SHARED_NUMBER_FORMAT = object : ThreadLocal<NumberFormat>() {
    override fun initialValue(): NumberFormat = NumberFormat.getNumberInstance(Locale.US)
}

private val SPEEDOMETER_GAUGE_COLORS = listOf(
    Color(0xFF22C55E),
    Color(0xFF84CC16),
    Color(0xFFFACC15),
    Color(0xFFF97316),
    Color(0xFFEF4444)
)

private val SPEEDOMETER_MARKS = intArrayOf(20, 40, 60, 80, 100)

@Composable
private fun VehicleCardSpeedometerGauge(
    speedValue: Int,
    unitLabel: String,
    modifier: Modifier = Modifier
) {
    val animatedNeedleFrac by animateFloatAsState(
        targetValue = (speedValue / 120f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 550),
        label = "vehicle_card_speed_needle"
    )
    val density = LocalDensity.current
    val labelTextSizePx = with(density) { 6.2.sp.toPx() }
    val textPaint = remember(labelTextSizePx) {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = labelTextSizePx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val diameter = minOf(size.width, size.height) * 1.18f
            val left = (size.width - diameter) / 2f
            val top = 2.dp.toPx()
            val arcSize = Size(diameter, diameter)
            val strokePx = 5.dp.toPx()

            val segmentSweep = 210f / SPEEDOMETER_GAUGE_COLORS.size
            SPEEDOMETER_GAUGE_COLORS.forEachIndexed { idx, col ->
                drawArc(
                    color = col,
                    startAngle = 165f + idx * segmentSweep,
                    sweepAngle = segmentSweep + 1.5f,
                    useCenter = false,
                    topLeft = Offset(left, top),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            val cx = size.width / 2f
            val cy = top + diameter / 2f
            val radius = diameter / 2f
            val labelOffsetY = 2.dp.toPx()
            val labelRadius = radius - strokePx * 1.85f
            for (mark in SPEEDOMETER_MARKS) {
                val frac = (mark / 120f).coerceIn(0f, 1f)
                val angleRad = ((165f + frac * 210f) * PI / 180.0)
                val lx = (cx + labelRadius * cos(angleRad)).toFloat()
                val ly = (cy + labelRadius * sin(angleRad)).toFloat() + labelOffsetY
                drawContext.canvas.nativeCanvas.drawText(mark.toString(), lx, ly, textPaint)
            }

            // Needle
            val needleAngle = ((165f + animatedNeedleFrac * 210f) * PI / 180.0)
            val needleEnd = Offset(
                x = (cx + (radius - strokePx * 0.7f) * cos(needleAngle)).toFloat(),
                y = (cy + (radius - strokePx * 0.7f) * sin(needleAngle)).toFloat()
            )
            drawLine(
                color = FleetRed,
                start = Offset(cx, cy),
                end = needleEnd,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = FleetNavy,
                radius = 2.8.dp.toPx(),
                center = Offset(cx, cy)
            )
        }

        Surface(
            shape = RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp, bottomStart = 5.dp, bottomEnd = 5.dp),
            color = Color(0xFF0A5C14),
            modifier = Modifier.padding(bottom = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = speedValue.toString(),
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 13.sp,
                    color = Color.White
                )
                Text(
                    text = unitLabel,
                    fontSize = 7.5.sp,
                    lineHeight = 8.sp,
                    color = Color(0xFFD1FAE5)
                )
            }
        }
    }
}

@Composable
private fun TotalKilometerRoadGraphic(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val roadPath = Path().apply {
            moveTo(w * 0.34f, h * 0.12f)
            lineTo(w * 0.66f, h * 0.12f)
            lineTo(w * 0.84f, h * 0.88f)
            lineTo(w * 0.16f, h * 0.88f)
            close()
        }
        drawPath(roadPath, color = Color(0xFF1E293B))
        // Dashed center markings
        val dashColor = Color.White
        for (i in 0..2) {
            val yStart = h * (0.20f + i * 0.24f)
            val yEnd = yStart + h * 0.13f
            drawLine(
                color = dashColor,
                start = Offset(w * 0.5f, yStart),
                end = Offset(w * 0.5f, yEnd),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        // Two green route pins
        drawCircle(color = FleetGreen, radius = w * 0.12f, center = Offset(w * 0.18f, h * 0.44f))
        drawCircle(color = FleetGreen, radius = w * 0.12f, center = Offset(w * 0.82f, h * 0.44f))
    }
}

@Composable
private fun VehicleActionButton(
    icon: ImageVector,
    label: String,
    bgColor: Color,
    fgColor: Color,
    textColor: Color,
    showChevron: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(0.8.dp, fgColor.copy(alpha = 0.22f)),
        modifier = modifier.height(41.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = textColor.copy(alpha = 0.9f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyOrErrorFleetCard(
    title: String,
    subtitle: String,
    isBangla: Boolean = false,
    onRefresh: () -> Unit,
    onOpenWebPortal: () -> Unit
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
            shadowElevation = 2.dp,
            modifier = Modifier.widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = AppIcons.DirectionsCar,
                    contentDescription = null,
                    tint = FleetNavy,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = title,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = FleetNavy,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    fontSize = 13.5.sp,
                    color = MutedSlate,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onRefresh,
                    colors = ButtonDefaults.buttonColors(containerColor = FleetNavy),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isBangla) "ফ্লিট রিফ্রেশ করুন" else stringResource(R.string.vehicles_refresh))
                }
                TextButton(onClick = onOpenWebPortal) {
                    Text(if (isBangla) "ওয়েব পোর্টাল খুলুন" else stringResource(R.string.home_open_portal), color = ActionBlue)
                }
            }
        }
    }
}

@Composable
internal fun PlaybackDialog(
    state: PlaybackUiState,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isBangla) "প্লেব্যাক ইতিহাস" else stringResource(R.string.playback_title),
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            when (state) {
                PlaybackUiState.Hidden -> Unit
                is PlaybackUiState.Loading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = ActionBlue)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "${state.vehicleName} — ${if (isBangla) "রুট ইতিহাস লোড হচ্ছে..." else stringResource(R.string.playback_loading)}"
                        )
                    }
                }
                is PlaybackUiState.Error -> {
                    Text("${state.vehicleName}: ${state.message}")
                }
                is PlaybackUiState.Ready -> {
                    val s = state.summary
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = s.deviceName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MetricBg,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        if (isBangla) "দূরত্ব" else stringResource(R.string.playback_distance_label),
                                        fontSize = 11.sp,
                                        color = MutedSlate
                                    )
                                    Text(s.distanceLabel, fontWeight = FontWeight.Bold, color = FleetNavy)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MetricBg,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        if (isBangla) "সর্বোচ্চ গতি" else stringResource(R.string.playback_top_speed_label),
                                        fontSize = 11.sp,
                                        color = MutedSlate
                                    )
                                    Text("${s.topSpeedKmh} km/h", fontWeight = FontWeight.Bold, color = FleetNavy)
                                }
                            }
                        }
                        val engineHours = remember(s) {
                            GpswoxApiClient.computePlaybackEngineHoursLabel(s)
                        }
                        Text(
                            text = if (isBangla) {
                                "পয়েন্ট: ${s.points.size} • চলছে: ${s.moveDuration} • ইঞ্জিন চলেছে: $engineHours • বন্ধ: ${s.stopDuration}"
                            } else {
                                "${stringResource(R.string.playback_points_label)}: ${s.points.size} • Moving: ${s.moveDuration} • Engine hours: $engineHours • Stopped: ${s.stopDuration}"
                            },
                            fontSize = 13.sp,
                            color = MutedSlate
                        )
                        if (s.points.isEmpty()) {
                            Text(
                                if (isBangla) "এই তারিখে কোনো রুট ডেটা পাওয়া যায়নি।" else stringResource(R.string.playback_empty),
                                fontSize = 13.sp
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                s.points.take(25).forEach { pt ->
                                    Text(
                                        text = "${pt.time} — ${pt.speedKmh} km/h (${String.format(Locale.US, "%.4f, %.4f", pt.latitude, pt.longitude)})",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isBangla) "বন্ধ করুন" else stringResource(R.string.close))
            }
        }
    )
}

@Composable
internal fun VehicleDetailDialog(
    vehicle: FleetVehicle,
    onDismiss: () -> Unit,
    onLiveTrack: () -> Unit,
    onOpenBilling: () -> Unit,
    onOpenSupport: () -> Unit = {},
    isBangla: Boolean = false
) {
    val showPayBill = remember(vehicle.id, vehicle.isExpired, vehicle.expirationDate) {
        GpswoxApiClient.isWithinPayBillWindow(vehicle)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = vehicle.name,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            val effectiveCategory = vehicle.effectiveCategory
            val statusSpriteKey = when (effectiveCategory) {
                VehicleFilter.Expired -> "expired"
                VehicleFilter.Inactive -> "inactive"
                VehicleFilter.Offline -> "offline"
                VehicleFilter.Moving -> "moving"
                VehicleFilter.Idle -> "idle"
                else -> "stopped"
            }
            val vehicleType = VehicleIconType.fromKey(vehicle.iconTypeKey)
            val detailCarRes = when (effectiveCategory) {
                VehicleFilter.Moving -> R.drawable.img_car_angle_moving
                VehicleFilter.Idle -> R.drawable.img_car_angle_idle
                else -> R.drawable.img_car_angle_stopped
            }
            val detailCarFilter = when (effectiveCategory) {
                VehicleFilter.Expired -> EXPIRED_CAR_PURPLE_FILTER
                VehicleFilter.Inactive -> INACTIVE_CAR_COLOR_FILTER
                VehicleFilter.Offline -> OFFLINE_CAR_COLOR_FILTER
                else -> null
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = when (effectiveCategory) {
                        VehicleFilter.Expired -> Color(0xFFF3E8FF)
                        VehicleFilter.Inactive -> Color(0xFFE6ECF3)
                        VehicleFilter.Offline -> Color(0xFFF1F4F8)
                        else -> Color(0xFFF3F6FA)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(116.dp)
                ) {
                    Image(
                        painter = painterResource(id = detailCarRes),
                        contentDescription = vehicle.name,
                        contentScale = ContentScale.Fit,
                        colorFilter = detailCarFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                    )
                }
                val statusSummary = when (effectiveCategory) {
                    VehicleFilter.Expired -> if (isBangla) "মেয়াদ শেষ" else "Expired"
                    VehicleFilter.Inactive -> if (isBangla) "নিষ্ক্রিয়" else "Inactive"
                    VehicleFilter.Offline -> if (isBangla) "অফলাইন" else "Offline"
                    VehicleFilter.Moving -> if (isBangla) "চলছে • ${vehicle.speedKmh} km/h" else "Moving • ${vehicle.speedKmh} km/h"
                    VehicleFilter.Idle -> if (isBangla) "আইডল • ${vehicle.stopDuration}" else "Idle • ${vehicle.stopDuration}"
                    else -> if (isBangla) "বন্ধ • ${vehicle.stopDuration}" else "Stopped • ${vehicle.stopDuration}"
                }
                Text(
                    if (isBangla) "অবস্থা: $statusSummary" else "Status: $statusSummary",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (isBangla) {
                        "ইগনিশন (ACC): ${if (vehicle.ignitionOn == true) "চালু" else "বন্ধ"}"
                    } else {
                        "Ignition (ACC): ${if (vehicle.ignitionOn == true) "On" else "Off"}"
                    },
                    fontSize = 13.sp
                )
                vehicle.todayMileageKm?.let { todayKm ->
                    Text(
                        String.format(
                            Locale.US,
                            if (isBangla) "আজকের মাইলেজ: %.2f km" else "Today's Mileage: %.2f km",
                            todayKm
                        ),
                        fontSize = 13.sp
                    )
                }
                if (vehicle.imei.isNotBlank()) {
                    Text("IMEI: ${vehicle.imei}", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
                }
                if (vehicle.plateNumber.isNotBlank()) {
                    Text(
                        if (isBangla) "প্লেট: ${vehicle.plateNumber}" else "Plate: ${vehicle.plateNumber}",
                        fontSize = 13.sp
                    )
                }
                val detailLocation = remember(vehicle.address, vehicle.latitude, vehicle.longitude, isBangla) {
                    GpswoxApiClient.sanitizeAddressForDisplay(vehicle.address)
                        ?: if (vehicle.latitude != 0.0 || vehicle.longitude != 0.0) {
                            if (isBangla) "রোড ও এলাকার নাম খোঁজা হচ্ছে…" else "Finding road & area name…"
                        } else {
                            if (isBangla) "লোকেশন পাওয়া যায়নি" else "Location unavailable"
                        }
                }
                Text(
                    if (isBangla) "লোকেশন: $detailLocation" else "Location: $detailLocation",
                    fontSize = 13.sp
                )
                Text(
                    if (isBangla) "সর্বশেষ সিঙ্ক: ${vehicle.lastTime}" else "Last Sync: ${vehicle.lastTime}",
                    fontSize = 12.5.sp,
                    color = MutedSlate
                )
                if (!vehicle.expirationDate.isNullOrBlank()) {
                    Text(
                        if (isBangla) "মেয়াদ শেষ: ${vehicle.expirationDate}" else "Expires: ${vehicle.expirationDate}",
                        fontSize = 13.sp,
                        color = FleetAmber,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (vehicle.sensors.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(if (isBangla) "সেন্সর" else "Sensors", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    vehicle.sensors.forEach { sensor ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(sensor.name, fontSize = 12.5.sp, color = MutedSlate)
                            Text(sensor.formattedValue, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.5.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onLiveTrack) {
                Text(if (isBangla) "লাইভ ট্র্যাক" else stringResource(R.string.action_live_track))
            }
        },
        dismissButton = {
            Row {
                if (showPayBill) {
                    TextButton(onClick = onOpenBilling) {
                        Text(if (isBangla) "বিল দিন" else stringResource(R.string.action_pay_bill), color = FleetRed)
                    }
                }
                TextButton(onClick = onOpenSupport) {
                    Text(if (isBangla) "সাপোর্ট" else stringResource(R.string.action_support), color = Color(0xFF0F766E))
                }
                TextButton(onClick = onDismiss) {
                    Text(if (isBangla) "বন্ধ করুন" else stringResource(R.string.close))
                }
            }
        }
    )
}

@Composable
private fun MovingPulseDot(
    isPulsing: Boolean,
    pulseAlphaProvider: () -> Float,
    color: Color
) {
    Box(
        modifier = Modifier
            .size(6.5.dp)
            .graphicsLayer {
                alpha = if (isPulsing) pulseAlphaProvider() else 1f
            }
            .clip(CircleShape)
            .background(color)
    )
}
