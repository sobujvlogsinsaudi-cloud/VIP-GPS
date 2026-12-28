package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EngineOnOffReport
import com.example.data.EngineOnOffSession
import com.example.data.FleetVehicle
import com.example.data.ReportPdfPrinter
import com.example.data.VehicleMotionStatus
import com.example.ui.EngineOnOffReportUiState
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.theme.AppIcons
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

private enum class EngineDatePreset {
    Today,
    Yesterday,
    Last7Days,
    ThisMonth,
    Custom
}

private enum class EngineEventFilter {
    All,
    OnOnly,
    OffOnly
}

private val ReportSurfaceBg = Color(0xFFF8FAFC)
private val ReportCardBg = Color(0xFFFFFFFF)
private val ReportBorder = Color(0xFFD5DCE6)
private val ReportTextDark = Color(0xFF111827)
private val ReportTextMuted = Color(0xFF5A6577)
private val ReportCrimson = Color(0xFFD91E2A)
private val ReportGreen = Color(0xFF1F8E3D)
private val ReportGreenBg = Color(0xFFEAF7EE)
private val ReportGreenBorder = Color(0xFFCDEBD7)
private val ReportRed = Color(0xFFDC2626)
private val ReportRedBg = Color(0xFFFDF0F0)
private val ReportRedBorder = Color(0xFFF7D4D4)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EngineOnOffReportScreen(
    vehicles: List<FleetVehicle>,
    selectedVehicleId: Long?,
    reportState: EngineOnOffReportUiState,
    distanceUnit: String,
    appLanguage: String,
    onSelectVehicle: (Long?) -> Unit,
    onLoadReport: (vehicle: FleetVehicle?, fromDate: String, toDate: String) -> Unit,
    onOpenPlayback: (vehicle: FleetVehicle, label: String, fromDate: String, toDate: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onShowMessage: (String) -> Unit = {},
    isRefreshingFleet: Boolean = false,
    onRefreshFleet: () -> Unit = {}
) {
    BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    val isBangla = appLanguage.contains("বাংলা")
    val isImperial = distanceUnit.equals("Imperial", ignoreCase = true)
    val unitSuffix = if (isImperial) "mi" else "km"
    val speedUnit = if (isImperial) "mph" else "km/h"
    val factor = if (isImperial) 0.621371 else 1.0

    val activeVehicle = remember(vehicles, selectedVehicleId) {
        selectedVehicleId?.let { id -> vehicles.firstOrNull { it.id == id } }
    }
    val isAllVehicles = activeVehicle == null

    var selectedPreset by remember { mutableStateOf(EngineDatePreset.Today) }
    var customFromDate by remember { mutableStateOf(formatLocalIsoDate(0)) }
    var customToDate by remember { mutableStateOf(formatLocalIsoDate(0)) }

    var showVehiclePicker by remember { mutableStateOf(false) }
    var customPickerStep by remember { mutableIntStateOf(0) } // 0 = closed, 1 = pick start, 2 = pick end
    var eventFilter by remember { mutableStateOf(EngineEventFilter.All) }

    val (fromDate, toDate) = remember(selectedPreset, customFromDate, customToDate) {
        when (selectedPreset) {
            EngineDatePreset.Today -> {
                val today = formatLocalIsoDate(0)
                today to today
            }
            EngineDatePreset.Yesterday -> {
                val yesterday = formatLocalIsoDate(-1)
                yesterday to yesterday
            }
            EngineDatePreset.Last7Days -> {
                formatLocalIsoDate(-6) to formatLocalIsoDate(0)
            }
            EngineDatePreset.ThisMonth -> {
                val cal = Calendar.getInstance()
                val to = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                val from = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
                from to to
            }
            EngineDatePreset.Custom -> {
                if (customFromDate <= customToDate) {
                    customFromDate to customToDate
                } else {
                    customToDate to customFromDate
                }
            }
        }
    }

    val dateSummaryLabel = if (fromDate == toDate) fromDate else "$fromDate → $toDate"
    val isLoading = reportState is EngineOnOffReportUiState.Loading

    Surface(
        modifier = modifier.fillMaxSize(),
        color = ReportSurfaceBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar matching Image 2
            Surface(
                color = ReportCardBg,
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
                        modifier = Modifier.testTag("engine_report_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = ReportTextDark
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isBangla) "ইঞ্জিন অন/অফ রিপোর্ট" else "Engine on/off report",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = ReportTextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            AppPullToRefreshBox(
                isRefreshing = isLoading || isRefreshingFleet,
                onRefresh = {
                    if (vehicles.isNotEmpty()) {
                        onLoadReport(activeVehicle, fromDate, toDate)
                    } else {
                        onRefreshFleet()
                    }
                },
                contentAlignment = Alignment.TopCenter,
                testTag = "engine_on_off_pull_refresh",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                // Vehicle Selector
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isBangla) "গাড়ি" else "Vehicle",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 14.sp,
                            color = ReportTextMuted
                        )
                        Surface(
                            onClick = { if (vehicles.isNotEmpty()) showVehiclePicker = true },
                            shape = RoundedCornerShape(14.dp),
                            color = ReportCardBg,
                            border = BorderStroke(1.dp, ReportBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("engine_report_vehicle_selector")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        vehicles.isEmpty() -> if (isBangla) "কোনো গাড়ি নেই" else "No vehicles available"
                                        activeVehicle != null -> activeVehicle.name
                                        else -> if (isBangla) "সকল গাড়ি (${vehicles.size})" else "All vehicles (${vehicles.size})"
                                    },
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 16.sp,
                                    color = ReportTextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Select vehicle",
                                    tint = ReportTextMuted
                                )
                            }
                        }
                    }
                }

                // Date Range Chips
                item {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PresetChip(
                            label = if (isBangla) "আজ" else "Today",
                            selected = selectedPreset == EngineDatePreset.Today,
                            onClick = { selectedPreset = EngineDatePreset.Today },
                            testTag = "engine_preset_today"
                        )
                        PresetChip(
                            label = if (isBangla) "গতকাল" else "Yesterday",
                            selected = selectedPreset == EngineDatePreset.Yesterday,
                            onClick = { selectedPreset = EngineDatePreset.Yesterday },
                            testTag = "engine_preset_yesterday"
                        )
                        PresetChip(
                            label = if (isBangla) "গত ৭ দিন" else "Last 7 days",
                            selected = selectedPreset == EngineDatePreset.Last7Days,
                            onClick = { selectedPreset = EngineDatePreset.Last7Days },
                            testTag = "engine_preset_7days"
                        )
                        PresetChip(
                            label = if (isBangla) "এই মাস" else "This month",
                            selected = selectedPreset == EngineDatePreset.ThisMonth,
                            onClick = { selectedPreset = EngineDatePreset.ThisMonth },
                            testTag = "engine_preset_month"
                        )
                        PresetChip(
                            label = if (isBangla) "কাস্টম তারিখ" else "Custom dates",
                            selected = selectedPreset == EngineDatePreset.Custom,
                            onClick = { customPickerStep = 1 },
                            testTag = "engine_preset_custom"
                        )
                    }
                }

                // Selected date preview text
                item {
                    Text(
                        text = dateSummaryLabel,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 15.sp,
                        color = Color(0xFF4B5563),
                        modifier = Modifier.testTag("engine_report_date_label")
                    )
                }

                // Primary Crimson CTA Button + ACC caption
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (vehicles.isNotEmpty()) {
                                    eventFilter = EngineEventFilter.All
                                    onLoadReport(activeVehicle, fromDate, toDate)
                                }
                            },
                            enabled = vehicles.isNotEmpty() && !isLoading,
                            shape = RoundedCornerShape(26.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ReportCrimson,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("show_engine_on_off_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.5.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = if (isBangla) "লোড হচ্ছে..." else "Loading report...",
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp
                                )
                            } else {
                                Text(
                                    text = if (isBangla) "ইঞ্জিন অন/অফ দেখান" else "Show engine on/off",
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            }
                        }

                        Text(
                            text = if (isBangla) {
                                "প্রতিটি লোকেশনের সাথে ট্র্যাকারের পাঠানো ইঞ্জিন স্টেট (ACC) থেকে প্রাপ্ত।"
                            } else {
                                "Found from the engine state (ACC) the tracker sends with each position."
                            },
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 14.sp,
                            color = ReportTextMuted,
                            lineHeight = 20.sp
                        )
                    }
                }

                // Report Output States
                when (reportState) {
                    EngineOnOffReportUiState.Idle -> Unit

                    is EngineOnOffReportUiState.Loading -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = ReportCardBg,
                                border = BorderStroke(1.dp, ReportBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = ReportCrimson,
                                        strokeWidth = 2.5.dp
                                    )
                                    Text(
                                        text = if (isBangla) {
                                            "${reportState.vehicleName}-এর ইঞ্জিন অন/অফ তথ্য আনা হচ্ছে..."
                                        } else {
                                            "Fetching ACC engine events for ${reportState.vehicleName}..."
                                        },
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 14.sp,
                                        color = ReportTextDark
                                    )
                                }
                            }
                        }
                    }

                    is EngineOnOffReportUiState.Error -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = ReportRedBg,
                                border = BorderStroke(1.dp, ReportRedBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = reportState.message,
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 14.sp,
                                        color = ReportRed,
                                        fontWeight = FontWeight.Medium
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            if (vehicles.isNotEmpty()) onLoadReport(activeVehicle, fromDate, toDate)
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(if (isBangla) "আবার চেষ্টা করুন" else "Retry")
                                    }
                                }
                            }
                        }
                    }

                    is EngineOnOffReportUiState.Ready -> {
                        val report = reportState.report
                        item {
                            EngineReportSummaryCard(
                                report = report,
                                factor = factor,
                                unitSuffix = unitSuffix,
                                isBangla = isBangla,
                                showPlaybackButton = activeVehicle != null,
                                onPrintPdf = {
                                    val doc = ReportPdfPrinter.fromEngineOnOffReport(
                                        report = report,
                                        factor = factor,
                                        unitSuffix = unitSuffix,
                                        speedUnit = speedUnit
                                    )
                                    ReportPdfPrinter.printOrSharePdf(context, doc) { startedDialog, detail ->
                                        if (!startedDialog) {
                                            onShowMessage(if (isBangla) "PDF তৈরি হয়েছে: $detail" else "PDF ready: $detail")
                                        }
                                    }
                                },
                                onOpenPlayback = {
                                    activeVehicle?.let { v ->
                                        val label = if (fromDate == toDate) fromDate else "$fromDate..$toDate"
                                        onOpenPlayback(v, label, report.fromDate, report.toDate)
                                    }
                                }
                            )
                        }

                        if (report.sessions.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = ReportCardBg,
                                    border = BorderStroke(1.dp, ReportBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (isBangla) {
                                            "নির্বাচিত তারিখে ${report.vehicleName}-এর কোনো ইঞ্জিন অন/অফ তথ্য পাওয়া যায়নি।"
                                        } else {
                                            "No engine on/off transitions found for ${report.vehicleName} on $dateSummaryLabel."
                                        },
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 14.sp,
                                        color = ReportTextMuted,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        } else {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PresetChip(
                                        label = if (isBangla) "সব (${report.sessions.size})" else "All (${report.sessions.size})",
                                        selected = eventFilter == EngineEventFilter.All,
                                        onClick = { eventFilter = EngineEventFilter.All },
                                        testTag = "engine_filter_all"
                                    )
                                    PresetChip(
                                        label = if (isBangla) "চালু (${report.totalOnCount})" else "Engine ON (${report.totalOnCount})",
                                        selected = eventFilter == EngineEventFilter.OnOnly,
                                        onClick = { eventFilter = EngineEventFilter.OnOnly },
                                        testTag = "engine_filter_on"
                                    )
                                    PresetChip(
                                        label = if (isBangla) "বন্ধ (${report.totalOffCount})" else "Engine OFF (${report.totalOffCount})",
                                        selected = eventFilter == EngineEventFilter.OffOnly,
                                        onClick = { eventFilter = EngineEventFilter.OffOnly },
                                        testTag = "engine_filter_off"
                                    )
                                }
                            }

                            val filtered = when (eventFilter) {
                                EngineEventFilter.All -> report.sessions
                                EngineEventFilter.OnOnly -> report.sessions.filter { it.isOn }
                                EngineEventFilter.OffOnly -> report.sessions.filter { !it.isOn }
                            }

                            items(
                                items = filtered,
                                key = { "${it.index}_${it.vehicleName}_${it.isOn}_${it.startTimeLabel}" }
                            ) { session ->
                                EngineSessionEventCard(
                                    session = session,
                                    showVehicleName = report.isAllVehicles,
                                    factor = factor,
                                    unitSuffix = unitSuffix,
                                    speedUnit = speedUnit,
                                    isBangla = isBangla
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showVehiclePicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var query by remember { mutableStateOf("") }
        val filteredVehicles = remember(vehicles, query) {
            val q = query.trim().lowercase(Locale.US)
            if (q.isBlank()) vehicles
            else vehicles.filter {
                it.name.lowercase(Locale.US).contains(q) ||
                    it.plateNumber.lowercase(Locale.US).contains(q)
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showVehiclePicker = false },
            sheetState = sheetState,
            containerColor = ReportCardBg,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isBangla) "গাড়ি নির্বাচন করুন" else "Select Vehicle",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = ReportTextDark
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    placeholder = {
                        Text(if (isBangla) "গাড়ির নাম বা নম্বর খুঁজুন" else "Search vehicle name or plate")
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (query.isBlank() && vehicles.size > 1) {
                        item(key = "all_vehicles_option") {
                            Surface(
                                onClick = {
                                    onSelectVehicle(null)
                                    showVehiclePicker = false
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isAllVehicles) Color(0xFFF1F5F9) else ReportCardBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isAllVehicles) Color(0xFF94A3B8) else ReportBorder
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(ReportCrimson)
                                    )
                                    Text(
                                        text = if (isBangla) "সকল গাড়ি (${vehicles.size})" else "All vehicles (${vehicles.size})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = ReportTextDark,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isAllVehicles) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = ReportCrimson
                                        )
                                    }
                                }
                            }
                        }
                    }
                    items(filteredVehicles, key = { it.id }) { vehicle ->
                        val isSelected = vehicle.id == activeVehicle?.id
                        val dotColor = when {
                            vehicle.isExpired -> Color(0xFF7C3AED)
                            vehicle.isOffline -> Color(0xFF737F8D)
                            vehicle.status == VehicleMotionStatus.Moving -> ReportGreen
                            vehicle.status == VehicleMotionStatus.Idle -> Color(0xFFD9820B)
                            else -> ReportRed
                        }
                        Surface(
                            onClick = {
                                onSelectVehicle(vehicle.id)
                                showVehiclePicker = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) Color(0xFFF1F5F9) else ReportCardBg,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Color(0xFF94A3B8) else ReportBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = vehicle.name,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        color = ReportTextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (vehicle.plateNumber.isNotBlank() && vehicle.plateNumber != vehicle.name) {
                                        Text(
                                            text = vehicle.plateNumber,
                                            fontSize = 12.sp,
                                            color = ReportTextMuted
                                        )
                                    }
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = ReportCrimson
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (customPickerStep == 1) {
        val startState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { customPickerStep = 0 },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = startState.selectedDateMillis?.let { formatUtcMillisToIso(it) }
                        if (picked != null) {
                            customFromDate = picked
                            customToDate = picked
                        }
                        customPickerStep = 2
                    }
                ) {
                    Text(if (isBangla) "পরবর্তী (শেষ তারিখ)" else "Next (End Date)")
                }
            },
            dismissButton = {
                TextButton(onClick = { customPickerStep = 0 }) {
                    Text(if (isBangla) "বাতিল" else "Cancel")
                }
            }
        ) {
            DatePicker(
                state = startState,
                title = {
                    Text(
                        text = if (isBangla) "শুরুর তারিখ" else "Select Start Date",
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }
    } else if (customPickerStep == 2) {
        val endState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { customPickerStep = 0 },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedEnd = endState.selectedDateMillis?.let { formatUtcMillisToIso(it) }
                        if (pickedEnd != null) {
                            customToDate = pickedEnd
                        }
                        selectedPreset = EngineDatePreset.Custom
                        customPickerStep = 0
                    }
                ) {
                    Text(if (isBangla) "নিশ্চিত করুন" else "Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { customPickerStep = 0 }) {
                    Text(if (isBangla) "বাতিল" else "Cancel")
                }
            }
        ) {
            DatePicker(
                state = endState,
                title = {
                    Text(
                        text = if (isBangla) "শেষ তারিখ" else "Select End Date",
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ReportTextDark else ReportCardBg,
        border = if (selected) null else BorderStroke(1.dp, ReportBorder),
        modifier = Modifier
            .heightIn(min = 42.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 14.sp,
                color = if (selected) Color.White else ReportTextDark
            )
        }
    }
}

@Composable
private fun EngineReportSummaryCard(
    report: EngineOnOffReport,
    factor: Double,
    unitSuffix: String,
    isBangla: Boolean,
    showPlaybackButton: Boolean = true,
    onPrintPdf: () -> Unit,
    onOpenPlayback: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ReportCardBg,
        border = BorderStroke(1.dp, ReportBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = report.vehicleName,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = ReportTextDark
                    )
                    Text(
                        text = if (report.fromDate == report.toDate) report.fromDate else "${report.fromDate} → ${report.toDate}",
                        fontSize = 12.5.sp,
                        color = ReportTextMuted
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onPrintPdf,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .testTag("engine_on_off_print_pdf_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.Print,
                            contentDescription = if (isBangla) "PDF প্রিন্ট করুন" else "Print PDF",
                            tint = ReportCrimson,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isBangla) "PDF প্রিন্ট" else "Print PDF",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ReportCrimson
                        )
                    }
                    if (showPlaybackButton) {
                        OutlinedButton(
                            onClick = onOpenPlayback,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.heightIn(min = 42.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Route,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isBangla) "প্লেব্যাক" else "Playback",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryStatBox(
                    title = if (isBangla) "মোট চালু" else "Engine ON",
                    value = "${report.totalOnCount}× • ${report.totalOnDurationLabel}",
                    accent = ReportGreen,
                    bg = ReportGreenBg,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatBox(
                    title = if (isBangla) "মোট বন্ধ" else "Engine OFF",
                    value = "${report.totalOffCount}× • ${report.totalOffDurationLabel}",
                    accent = ReportRed,
                    bg = ReportRedBg,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryStatBox(
                    title = if (isBangla) "দূরত্ব" else "Distance",
                    value = String.format(Locale.US, "%.2f %s", report.totalDistanceKm * factor, unitSuffix),
                    accent = ReportTextDark,
                    bg = ReportSurfaceBg,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatBox(
                    title = if (isBangla) "চলা / আইডল" else "Move / Idle",
                    value = "${report.moveDurationLabel} / ${report.idleDurationLabel}",
                    accent = ReportTextDark,
                    bg = ReportSurfaceBg,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SummaryStatBox(
    title: String,
    value: String,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                color = ReportTextMuted
            )
            Text(
                text = value,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EngineSessionEventCard(
    session: EngineOnOffSession,
    showVehicleName: Boolean,
    factor: Double,
    unitSuffix: String,
    speedUnit: String,
    isBangla: Boolean
) {
    val bg = if (session.isOn) ReportGreenBg else ReportRedBg
    val border = if (session.isOn) ReportGreenBorder else ReportRedBorder
    val accent = if (session.isOn) ReportGreen else ReportRed
    val baseTitle = when {
        session.isOn && isBangla -> "#${session.index} • ইঞ্জিন চালু (ON)"
        session.isOn -> "#${session.index} • Engine ON"
        isBangla -> "#${session.index} • ইঞ্জিন বন্ধ (OFF)"
        else -> "#${session.index} • Engine OFF"
    }
    val title = if (showVehicleName && session.vehicleName.isNotBlank()) {
        "$baseTitle • ${session.vehicleName}"
    } else {
        baseTitle
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ReportCardBg
                ) {
                    Text(
                        text = session.durationLabel,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = ReportTextDark,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "${session.startTimeLabel}  →  ${session.endTimeLabel}",
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 13.sp,
                color = ReportTextDark
            )

            if (!session.placeLabel.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.PinDrop,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(14.dp)
                    )
                    Text(
                        text = session.placeLabel,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 12.5.sp,
                        color = Color(0xFF334155),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (session.isOn) {
                Text(
                    text = String.format(
                        Locale.US,
                        if (isBangla) "দূরত্ব: %.2f %s • সর্বোচ্চ গতি: %d %s" else "Distance: %.2f %s • Max speed: %d %s",
                        session.distanceKm * factor,
                        unitSuffix,
                        (session.maxSpeedKmh * factor).roundToInt(),
                        speedUnit
                    ),
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 12.5.sp,
                    color = ReportTextMuted
                )
            }
        }
    }
}

private fun formatLocalIsoDate(offsetDays: Int): String {
    val cal = Calendar.getInstance()
    if (offsetDays != 0) cal.add(Calendar.DAY_OF_YEAR, offsetDays)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

private fun formatUtcMillisToIso(millis: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date(millis))
}
