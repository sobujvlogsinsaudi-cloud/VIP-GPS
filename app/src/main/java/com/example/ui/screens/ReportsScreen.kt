package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.EngineHoursReportResult
import com.example.data.FleetVehicle
import com.example.data.GpswoxApiClient
import com.example.data.MileageReportResult
import com.example.data.ReportFileFormat
import com.example.data.ReportPdfPrinter
import com.example.data.ReportTypeOption
import com.example.data.TripHistoryDaySummary
import com.example.data.TripHistoryItem
import com.example.data.TripHistoryReportResult
import com.example.data.VehicleMotionStatus
import com.example.data.defaultReportTypes
import com.example.ui.EngineHoursReportUiState
import com.example.ui.MileageReportUiState
import com.example.ui.ReportFileUiState
import com.example.ui.ReportsSection
import com.example.ui.TripHistoryReportUiState
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.theme.AppIcons
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class ReportDatePreset {
    Today,
    Yesterday,
    Last7Days,
    ThisMonth,
    Custom
}

private val ReportsBg = Color(0xFFF4F6FA)
private val ReportsCard = Color(0xFFFFFFFF)
private val ReportsBorder = Color(0xFFE2E8F0)
private val ReportsSoftPill = Color(0xFFEEF2F7)
private val ReportsDark = Color(0xFF0F172A)
private val ReportsMuted = Color(0xFF5A6577)
private val ReportsCrimson = Color(0xFFD91E2A)
private val ReportsBlue = Color(0xFF1A73E8)
private val ReportsPurple = Color(0xFF8B3DFF)
private val ReportsAmber = Color(0xFFC26A00)
private val ReportsIdleAmber = Color(0xFFF59E0B)
private val ReportsGreen = Color(0xFF16803A)
private val ReportsDriveGreen = Color(0xFF16A34A)
private val ReportsTeal = Color(0xFF0D9488)
private val ReportsRed = Color(0xFFDC2626)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    vehicles: List<FleetVehicle>,
    selectedVehicleId: Long?,
    activeSection: ReportsSection,
    mileageState: MileageReportUiState,
    tripHistoryState: TripHistoryReportUiState = TripHistoryReportUiState.Idle,
    engineHoursState: EngineHoursReportUiState,
    reportFileState: ReportFileUiState,
    distanceUnit: String,
    appLanguage: String,
    onSelectSection: (ReportsSection) -> Unit,
    onSelectVehicle: (Long?) -> Unit,
    onLoadMileage: (vehicle: FleetVehicle?, fromDate: String, toDate: String) -> Unit,
    onLoadTripHistory: (vehicle: FleetVehicle?, fromDate: String, toDate: String) -> Unit = { _, _, _ -> },
    onLoadEngineHours: (vehicle: FleetVehicle?, fromDate: String, toDate: String) -> Unit,
    onCreateAndOpenFile: (
        vehicle: FleetVehicle?,
        allVehicles: Boolean,
        reportType: ReportTypeOption,
        format: ReportFileFormat,
        fromDate: String,
        toDate: String
    ) -> Unit,
    onPrintReportFilePdf: (
        vehicle: FleetVehicle?,
        allVehicles: Boolean,
        reportType: ReportTypeOption,
        fromDate: String,
        toDate: String
    ) -> Unit = { _, _, _, _, _ -> },
    onConsumeFileReady: () -> Unit,
    onOpenEngineOnOffReport: (FleetVehicle?) -> Unit,
    onOpenPlayback: (vehicle: FleetVehicle, label: String, fromDate: String, toDate: String) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isRefreshingFleet: Boolean = false,
    onRefreshFleet: () -> Unit = {}
) {
    val handleBack = {
        if (activeSection != ReportsSection.Hub) {
            onSelectSection(ReportsSection.Hub)
        } else {
            onDismiss()
        }
    }
    BackHandler(onBack = handleBack)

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

    var selectedPreset by remember { mutableStateOf(ReportDatePreset.Today) }
    var customFromDate by remember { mutableStateOf(formatLocalDate(0)) }
    var customToDate by remember { mutableStateOf(formatLocalDate(0)) }

    val reportTypes = remember { defaultReportTypes() }
    var selectedReportType by remember { mutableStateOf(reportTypes.first()) }
    var selectedFormat by remember { mutableStateOf(ReportFileFormat.PDF) }
    var allVehiclesToggle by remember { mutableStateOf(false) }

    var showVehiclePicker by remember { mutableStateOf(false) }
    var showReportTypePicker by remember { mutableStateOf(false) }
    var customPickerStep by remember { mutableIntStateOf(0) }

    val (fromDate, toDate) = remember(selectedPreset, customFromDate, customToDate) {
        when (selectedPreset) {
            ReportDatePreset.Today -> {
                val today = formatLocalDate(0)
                today to today
            }
            ReportDatePreset.Yesterday -> {
                val y = formatLocalDate(-1)
                y to y
            }
            ReportDatePreset.Last7Days -> formatLocalDate(-6) to formatLocalDate(0)
            ReportDatePreset.ThisMonth -> {
                val cal = Calendar.getInstance()
                val to = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                val from = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
                from to to
            }
            ReportDatePreset.Custom -> {
                if (customFromDate <= customToDate) customFromDate to customToDate else customToDate to customFromDate
            }
        }
    }

    val dateSummaryLabel = if (fromDate == toDate) fromDate else "$fromDate → $toDate"
    val isLoadingMileage = mileageState is MileageReportUiState.Loading
    val isLoadingTripHistory = tripHistoryState is TripHistoryReportUiState.Loading
    val isLoadingEngineHours = engineHoursState is EngineHoursReportUiState.Loading
    val isGeneratingFile = reportFileState is ReportFileUiState.Generating

    LaunchedEffect(reportFileState) {
        when (reportFileState) {
            is ReportFileUiState.Ready -> {
                val opened = when {
                    reportFileState.file != null -> {
                        com.example.data.ReportFileGenerator.openReportFile(
                            context,
                            reportFileState.file,
                            reportFileState.mimeType
                        )
                    }
                    !reportFileState.url.isNullOrBlank() -> {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(reportFileState.url)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                            true
                        }.getOrDefault(false)
                    }
                    else -> false
                }
                if (opened) {
                    onShowMessage("Report ready: ${reportFileState.fileName}")
                } else {
                    onShowMessage("Saved report: ${reportFileState.fileName}")
                }
                onConsumeFileReady()
            }
            is ReportFileUiState.Error -> {
                onShowMessage(reportFileState.message)
                onConsumeFileReady()
            }
            else -> Unit
        }
    }

    val topTitle = when (activeSection) {
        ReportsSection.Hub -> if (isBangla) "রিপোর্টস" else "Reports"
        ReportsSection.Mileage -> if (isBangla) "মাইলেজ রিপোর্ট" else "Mileage report"
        ReportsSection.TripHistory -> if (isBangla) "ট্রিপ হিস্টোরি" else "Trip history"
        ReportsSection.EngineHours -> if (isBangla) "ইঞ্জিন আওয়ার্স রিপোর্ট" else "Engine hours report"
        ReportsSection.ReportFile -> if (isBangla) "রিপোর্ট ফাইল" else "Report file"
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = ReportsBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top App Header matching screenshot
            Surface(
                color = ReportsCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = handleBack,
                        modifier = Modifier.testTag("reports_screen_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = ReportsDark
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "VIP GPS",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = ReportsCrimson,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = stringResource(R.string.brand_scrutiny_subtitle),
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.35.sp,
                            color = ReportsMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = topTitle,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp,
                            color = ReportsDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            when (activeSection) {
                ReportsSection.Hub -> {
                    AppPullToRefreshBox(
                        isRefreshing = isRefreshingFleet,
                        onRefresh = onRefreshFleet,
                        contentAlignment = Alignment.TopCenter,
                        testTag = "reports_hub_pull_refresh",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        ReportsHubContent(
                            isBangla = isBangla,
                            onOpenMileage = { onSelectSection(ReportsSection.Mileage) },
                            onOpenTripHistory = { onSelectSection(ReportsSection.TripHistory) },
                            onOpenEngineOnOff = { onOpenEngineOnOffReport(activeVehicle) },
                            onOpenEngineHours = { onSelectSection(ReportsSection.EngineHours) },
                            onOpenReportFile = { onSelectSection(ReportsSection.ReportFile) },
                            modifier = Modifier
                                .widthIn(max = 600.dp)
                                .fillMaxSize()
                        )
                    }
                }

                ReportsSection.Mileage -> {
                    AppPullToRefreshBox(
                        isRefreshing = isLoadingMileage || isRefreshingFleet,
                        onRefresh = {
                            if (vehicles.isNotEmpty()) {
                                onLoadMileage(activeVehicle, fromDate, toDate)
                            } else {
                                onRefreshFleet()
                            }
                        },
                        contentAlignment = Alignment.TopCenter,
                        testTag = "reports_mileage_pull_refresh",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .widthIn(max = 600.dp)
                                .fillMaxSize()
                                .testTag("reports_section_list"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                        item {
                            VehicleAndDateSelectorCard(
                                vehicles = vehicles,
                                activeVehicle = activeVehicle,
                                isBangla = isBangla,
                                selectedPreset = selectedPreset,
                                dateSummaryLabel = dateSummaryLabel,
                                onOpenVehiclePicker = { if (vehicles.isNotEmpty()) showVehiclePicker = true },
                                onSelectPreset = { selectedPreset = it },
                                onOpenCustomDates = { customPickerStep = 1 }
                            )
                        }

                        item {
                            Button(
                                onClick = {
                                    if (vehicles.isNotEmpty()) {
                                        onLoadMileage(activeVehicle, fromDate, toDate)
                                    }
                                },
                                enabled = vehicles.isNotEmpty() && !isLoadingMileage,
                                shape = RoundedCornerShape(26.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ReportsCrimson,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("show_mileage_button")
                            ) {
                                if (isLoadingMileage) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color.White,
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = if (isBangla) "লোড হচ্ছে..." else "Loading mileage...",
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.5.sp
                                    )
                                } else {
                                    Text(
                                        text = if (isBangla) "মাইলেজ দেখুন" else "Show mileage",
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                }
                            }
                        }

                        when (mileageState) {
                            MileageReportUiState.Idle -> Unit
                            is MileageReportUiState.Loading -> {
                                item {
                                    ReportLoadingBanner(
                                        message = if (isBangla) {
                                            "${mileageState.vehicleName}-এর মাইলেজ হিসাব করা হচ্ছে..."
                                        } else {
                                            "Calculating mileage for ${mileageState.vehicleName}..."
                                        }
                                    )
                                }
                            }
                            is MileageReportUiState.Error -> {
                                item { ReportErrorBanner(mileageState.message) }
                            }
                            is MileageReportUiState.Ready -> {
                                item {
                                    MileageSummaryCard(
                                        report = mileageState.report,
                                        vehicles = vehicles,
                                        factor = factor,
                                        unitSuffix = unitSuffix,
                                        speedUnit = speedUnit,
                                        isBangla = isBangla,
                                        onPrintPdf = {
                                            val doc = ReportPdfPrinter.fromMileageReport(
                                                report = mileageState.report,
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
                                        onOpenPlaybackForVehicle = { vehicle ->
                                            val label = if (fromDate == toDate) fromDate else "$fromDate..$toDate"
                                            onOpenPlayback(vehicle, label, mileageState.report.fromDate, mileageState.report.toDate)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    }
                }

                ReportsSection.TripHistory -> {
                    AppPullToRefreshBox(
                        isRefreshing = isLoadingTripHistory || isRefreshingFleet,
                        onRefresh = {
                            if (vehicles.isNotEmpty()) {
                                onLoadTripHistory(activeVehicle, fromDate, toDate)
                            } else {
                                onRefreshFleet()
                            }
                        },
                        contentAlignment = Alignment.TopCenter,
                        testTag = "reports_trip_history_pull_refresh",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .widthIn(max = 600.dp)
                                .fillMaxSize()
                                .testTag("reports_section_list"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                        item {
                            VehicleAndDateSelectorCard(
                                vehicles = vehicles,
                                activeVehicle = activeVehicle,
                                isBangla = isBangla,
                                selectedPreset = selectedPreset,
                                dateSummaryLabel = dateSummaryLabel,
                                onOpenVehiclePicker = { if (vehicles.isNotEmpty()) showVehiclePicker = true },
                                onSelectPreset = { selectedPreset = it },
                                onOpenCustomDates = { customPickerStep = 1 }
                            )
                        }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (vehicles.isNotEmpty()) {
                                            onLoadTripHistory(activeVehicle, fromDate, toDate)
                                        }
                                    },
                                    enabled = vehicles.isNotEmpty() && !isLoadingTripHistory,
                                    shape = RoundedCornerShape(26.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ReportsCrimson,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("show_trip_history_button")
                                ) {
                                    if (isLoadingTripHistory) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.White,
                                            strokeWidth = 2.5.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = if (isBangla) "লোড হচ্ছে..." else "Loading trips...",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.5.sp
                                        )
                                    } else {
                                        Text(
                                            text = if (isBangla) "ট্রিপ হিস্টোরি দেখান" else "Show trip history",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                    }
                                }

                                Text(
                                    text = if (isBangla) {
                                        "প্রতিদিন গাড়িটি কয়টি ট্রিপ করেছে, প্রতিটি ট্রিপের সময়, দূরত্ব ও রুট দেখুন।"
                                    } else {
                                        "Daily trip count, trip start/end times, distances, and route details."
                                    },
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 13.5.sp,
                                    color = ReportsMuted
                                )
                            }
                        }

                        when (tripHistoryState) {
                            TripHistoryReportUiState.Idle -> Unit
                            is TripHistoryReportUiState.Loading -> {
                                item {
                                    ReportLoadingBanner(
                                        message = if (isBangla) {
                                            "${tripHistoryState.vehicleName}-এর ট্রিপ হিস্টোরি আনা হচ্ছে..."
                                        } else {
                                            "Loading trip history for ${tripHistoryState.vehicleName}..."
                                        }
                                    )
                                }
                            }
                            is TripHistoryReportUiState.Error -> {
                                item { ReportErrorBanner(tripHistoryState.message) }
                            }
                            is TripHistoryReportUiState.Ready -> {
                                item {
                                    TripHistorySummaryCard(
                                        report = tripHistoryState.report,
                                        vehicles = vehicles,
                                        factor = factor,
                                        unitSuffix = unitSuffix,
                                        speedUnit = speedUnit,
                                        isBangla = isBangla,
                                        onPrintPdf = {
                                            val doc = ReportPdfPrinter.fromTripHistoryReport(
                                                report = tripHistoryState.report,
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
                                        onOpenPlaybackForVehicle = { vehicle ->
                                            val label = if (fromDate == toDate) fromDate else "$fromDate..$toDate"
                                            onOpenPlayback(vehicle, label, tripHistoryState.report.fromDate, tripHistoryState.report.toDate)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    }
                }

                ReportsSection.EngineHours -> {
                    AppPullToRefreshBox(
                        isRefreshing = isLoadingEngineHours || isRefreshingFleet,
                        onRefresh = {
                            if (vehicles.isNotEmpty()) {
                                onLoadEngineHours(activeVehicle, fromDate, toDate)
                            } else {
                                onRefreshFleet()
                            }
                        },
                        contentAlignment = Alignment.TopCenter,
                        testTag = "reports_engine_hours_pull_refresh",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .widthIn(max = 600.dp)
                                .fillMaxSize()
                                .testTag("reports_section_list"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                        item {
                            VehicleAndDateSelectorCard(
                                vehicles = vehicles,
                                activeVehicle = activeVehicle,
                                isBangla = isBangla,
                                selectedPreset = selectedPreset,
                                dateSummaryLabel = dateSummaryLabel,
                                onOpenVehiclePicker = { if (vehicles.isNotEmpty()) showVehiclePicker = true },
                                onSelectPreset = { selectedPreset = it },
                                onOpenCustomDates = { customPickerStep = 1 }
                            )
                        }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (vehicles.isNotEmpty()) {
                                            onLoadEngineHours(activeVehicle, fromDate, toDate)
                                        }
                                    },
                                    enabled = vehicles.isNotEmpty() && !isLoadingEngineHours,
                                    shape = RoundedCornerShape(26.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ReportsCrimson,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("show_engine_hours_button")
                                ) {
                                    if (isLoadingEngineHours) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.White,
                                            strokeWidth = 2.5.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = if (isBangla) "লোড হচ্ছে..." else "Loading engine hours...",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.5.sp
                                        )
                                    } else {
                                        Text(
                                            text = if (isBangla) "ইঞ্জিন আওয়ার্স দেখুন" else "Show engine hours",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                    }
                                }

                                Text(
                                    text = if (isBangla) {
                                        "প্রতিদিনের ড্রাইভিং এবং আইডল (ইঞ্জিন চালু অবস্থায় থেমে থাকা) সময়সহ মোট ইঞ্জিন চলার হিসাব।"
                                    } else {
                                        "Day-by-day driving time, idle time while engine is on, and total engine hours."
                                    },
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 13.5.sp,
                                    color = ReportsMuted
                                )
                            }
                        }

                        when (engineHoursState) {
                            EngineHoursReportUiState.Idle -> Unit
                            is EngineHoursReportUiState.Loading -> {
                                item {
                                    ReportLoadingBanner(
                                        message = if (isBangla) {
                                            "${engineHoursState.vehicleName}-এর ইঞ্জিন আওয়ার্স হিসাব করা হচ্ছে..."
                                        } else {
                                            "Calculating engine hours for ${engineHoursState.vehicleName}..."
                                        }
                                    )
                                }
                            }
                            is EngineHoursReportUiState.Error -> {
                                item { ReportErrorBanner(engineHoursState.message) }
                            }
                            is EngineHoursReportUiState.Ready -> {
                                item {
                                    EngineHoursSummaryCard(
                                        report = engineHoursState.report,
                                        vehicles = vehicles,
                                        isBangla = isBangla,
                                        onPrintPdf = {
                                            val doc = ReportPdfPrinter.fromEngineHoursReport(engineHoursState.report)
                                            ReportPdfPrinter.printOrSharePdf(context, doc) { startedDialog, detail ->
                                                if (!startedDialog) {
                                                    onShowMessage(if (isBangla) "PDF তৈরি হয়েছে: $detail" else "PDF ready: $detail")
                                                }
                                            }
                                        },
                                        onOpenPlaybackForVehicle = { vehicle ->
                                            val label = if (fromDate == toDate) fromDate else "$fromDate..$toDate"
                                            onOpenPlayback(vehicle, label, engineHoursState.report.fromDate, engineHoursState.report.toDate)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    }
                }

                ReportsSection.ReportFile -> {
                    AppPullToRefreshBox(
                        isRefreshing = isGeneratingFile || isRefreshingFleet,
                        onRefresh = onRefreshFleet,
                        contentAlignment = Alignment.TopCenter,
                        testTag = "reports_file_pull_refresh",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .widthIn(max = 600.dp)
                                .fillMaxSize()
                                .testTag("reports_section_list"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (isBangla) "রিপোর্টের ধরন" else "Report type",
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 14.sp,
                                        color = ReportsMuted
                                    )
                                    Surface(
                                        onClick = { showReportTypePicker = true },
                                        shape = RoundedCornerShape(14.dp),
                                        color = ReportsCard,
                                        border = BorderStroke(1.dp, ReportsBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("reports_type_selector")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (isBangla) selectedReportType.banglaTitle else selectedReportType.title,
                                                fontFamily = PlusJakartaSansFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 16.sp,
                                                color = ReportsDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = Icons.Filled.KeyboardArrowDown,
                                                contentDescription = "Select report type",
                                                tint = ReportsMuted
                                            )
                                        }
                                    }
                                }

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(ReportFileFormat.entries, key = { it.name }) { fmt ->
                                        ReportFilterPill(
                                            label = fmt.label,
                                            selected = selectedFormat == fmt,
                                            onClick = { selectedFormat = fmt },
                                            testTag = "report_format_${fmt.apiCode}"
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = ReportsCard,
                                    border = BorderStroke(1.dp, ReportsBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isBangla) "সকল গাড়ি (${vehicles.size})" else "All vehicles",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 15.5.sp,
                                            color = ReportsDark
                                        )
                                        Switch(
                                            checked = allVehiclesToggle,
                                            onCheckedChange = { allVehiclesToggle = it },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = ReportsDark
                                            ),
                                            modifier = Modifier.testTag("reports_all_vehicles_switch")
                                        )
                                    }
                                }

                                if (!allVehiclesToggle) {
                                    val chosenSingle = activeVehicle ?: vehicles.firstOrNull()
                                    Surface(
                                        onClick = { if (vehicles.isNotEmpty()) showVehiclePicker = true },
                                        shape = RoundedCornerShape(14.dp),
                                        color = ReportsCard,
                                        border = BorderStroke(1.dp, ReportsBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("reports_vehicle_selector")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = chosenSingle?.name ?: if (isBangla) "কোনো গাড়ি নেই" else "No vehicles available",
                                                fontFamily = PlusJakartaSansFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 15.5.sp,
                                                color = ReportsDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = Icons.Filled.KeyboardArrowDown,
                                                contentDescription = "Select vehicle",
                                                tint = ReportsMuted
                                            )
                                        }
                                    }
                                }

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ReportFilterPill(
                                        label = if (isBangla) "আজ" else "Today",
                                        selected = selectedPreset == ReportDatePreset.Today,
                                        onClick = { selectedPreset = ReportDatePreset.Today },
                                        testTag = "file_preset_today"
                                    )
                                    ReportFilterPill(
                                        label = if (isBangla) "গতকাল" else "Yesterday",
                                        selected = selectedPreset == ReportDatePreset.Yesterday,
                                        onClick = { selectedPreset = ReportDatePreset.Yesterday },
                                        testTag = "file_preset_yesterday"
                                    )
                                    ReportFilterPill(
                                        label = if (isBangla) "গত ৭ দিন" else "Last 7 days",
                                        selected = selectedPreset == ReportDatePreset.Last7Days,
                                        onClick = { selectedPreset = ReportDatePreset.Last7Days },
                                        testTag = "file_preset_7days"
                                    )
                                    ReportFilterPill(
                                        label = if (isBangla) "এই মাস" else "This month",
                                        selected = selectedPreset == ReportDatePreset.ThisMonth,
                                        onClick = { selectedPreset = ReportDatePreset.ThisMonth },
                                        testTag = "file_preset_month"
                                    )
                                    ReportFilterPill(
                                        label = if (isBangla) "কাস্টম তারিখ" else "Custom dates",
                                        selected = selectedPreset == ReportDatePreset.Custom,
                                        onClick = { customPickerStep = 1 },
                                        testTag = "file_preset_custom"
                                    )
                                }

                                Text(
                                    text = dateSummaryLabel,
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 14.5.sp,
                                    color = Color(0xFF4B5563)
                                )

                                Button(
                                    onClick = {
                                        onCreateAndOpenFile(
                                            activeVehicle ?: vehicles.firstOrNull(),
                                            allVehiclesToggle,
                                            selectedReportType,
                                            selectedFormat,
                                            fromDate,
                                            toDate
                                        )
                                    },
                                    enabled = !isGeneratingFile && (allVehiclesToggle || activeVehicle != null || vehicles.isNotEmpty()),
                                    shape = RoundedCornerShape(26.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ReportsCrimson,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("create_and_open_report_button")
                                ) {
                                    if (isGeneratingFile) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.White,
                                            strokeWidth = 2.5.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = if (isBangla) "ফাইল তৈরি হচ্ছে..." else "Creating ${selectedFormat.label}...",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.5.sp
                                        )
                                    } else {
                                        Text(
                                            text = if (isBangla) "তৈরি করুন ও খুলুন" else "Create and open",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        onPrintReportFilePdf(
                                            activeVehicle ?: vehicles.firstOrNull(),
                                            allVehiclesToggle,
                                            selectedReportType,
                                            fromDate,
                                            toDate
                                        )
                                    },
                                    enabled = !isGeneratingFile && (allVehiclesToggle || activeVehicle != null || vehicles.isNotEmpty()),
                                    shape = RoundedCornerShape(26.dp),
                                    border = BorderStroke(1.2.dp, ReportsCrimson),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("report_file_print_pdf_button")
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Print,
                                        contentDescription = if (isBangla) "PDF প্রিন্ট করুন" else "Print PDF",
                                        tint = ReportsCrimson,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isBangla) "PDF ফাইল প্রিন্ট / সেভ করুন" else "Print / Save as PDF",
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = ReportsCrimson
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
            containerColor = ReportsCard,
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
                    color = ReportsDark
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
                    if (query.isBlank() && vehicles.size > 1 && activeSection != ReportsSection.ReportFile) {
                        item(key = "all_vehicles_row") {
                            Surface(
                                onClick = {
                                    onSelectVehicle(null)
                                    showVehiclePicker = false
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isAllVehicles) Color(0xFFF1F5F9) else ReportsCard,
                                border = BorderStroke(1.dp, if (isAllVehicles) Color(0xFF94A3B8) else ReportsBorder),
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
                                            .background(ReportsCrimson)
                                    )
                                    Text(
                                        text = if (isBangla) "সকল গাড়ি (${vehicles.size})" else "All vehicles (${vehicles.size})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = ReportsDark,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isAllVehicles) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = ReportsCrimson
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
                            vehicle.status == VehicleMotionStatus.Moving -> ReportsDriveGreen
                            vehicle.status == VehicleMotionStatus.Idle -> Color(0xFFD9820B)
                            else -> ReportsRed
                        }
                        Surface(
                            onClick = {
                                onSelectVehicle(vehicle.id)
                                showVehiclePicker = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) Color(0xFFF1F5F9) else ReportsCard,
                            border = BorderStroke(1.dp, if (isSelected) Color(0xFF94A3B8) else ReportsBorder),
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
                                        color = ReportsDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (vehicle.plateNumber.isNotBlank() && vehicle.plateNumber != vehicle.name) {
                                        Text(
                                            text = vehicle.plateNumber,
                                            fontSize = 12.sp,
                                            color = ReportsMuted
                                        )
                                    }
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = ReportsCrimson
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReportTypePicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showReportTypePicker = false },
            sheetState = sheetState,
            containerColor = ReportsCard,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isBangla) "রিপোর্টের ধরন" else "Report type",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = ReportsDark
                )
                reportTypes.forEach { option ->
                    val selected = option.id == selectedReportType.id
                    Surface(
                        onClick = {
                            selectedReportType = option
                            showReportTypePicker = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) Color(0xFFF1F5F9) else ReportsCard,
                        border = BorderStroke(1.dp, if (selected) Color(0xFF94A3B8) else ReportsBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isBangla) option.banglaTitle else option.title,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                                color = ReportsDark
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = ReportsCrimson
                                )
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
                        val picked = startState.selectedDateMillis?.let { formatUtcToIso(it) }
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
                        val picked = endState.selectedDateMillis?.let { formatUtcToIso(it) }
                        if (picked != null) customToDate = picked
                        selectedPreset = ReportDatePreset.Custom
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
private fun ReportsHubContent(
    isBangla: Boolean,
    onOpenMileage: () -> Unit,
    onOpenTripHistory: () -> Unit,
    onOpenEngineOnOff: () -> Unit,
    onOpenEngineHours: () -> Unit,
    onOpenReportFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = if (isBangla) "অ্যাপের ভেতরের রিপোর্ট" else "REPORTS IN THE APP",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                letterSpacing = 0.8.sp,
                color = ReportsMuted,
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
            )
        }

        item {
            ReportsHubOptionCard(
                icon = AppIcons.Speed,
                iconBg = ReportsBlue,
                title = if (isBangla) "মাইলেজ রিপোর্ট" else "Mileage report",
                subtitle = if (isBangla) "প্রতিদিন বা প্রতিটি গাড়ির অতিক্রান্ত দূরত্ব" else "Distance driven each day or by each vehicle",
                badges = listOf(
                    if (isBangla) "দিন অনুযায়ী" else "Day by day",
                    if (isBangla) "জ্বালানি খরচ" else "Fuel cost"
                ),
                onClick = onOpenMileage,
                testTag = "reports_card_mileage"
            )
        }

        item {
            ReportsHubOptionCard(
                icon = AppIcons.Route,
                iconBg = ReportsTeal,
                title = if (isBangla) "ট্রিপ হিস্টোরি" else "Trip history",
                subtitle = if (isBangla) "প্রতিদিন কয়টি ট্রিপ, সময়, দূরত্ব ও রুট" else "Daily trip count, durations and routes",
                badges = listOf(
                    if (isBangla) "দৈনিক ট্রিপ সংখ্যা" else "Daily trip count",
                    if (isBangla) "PDF প্রিন্ট" else "PDF print"
                ),
                onClick = onOpenTripHistory,
                testTag = "reports_card_trip_history"
            )
        }

        item {
            ReportsHubOptionCard(
                icon = AppIcons.PowerSettingsNew,
                iconBg = ReportsPurple,
                title = if (isBangla) "ইঞ্জিন অন/অফ রিপোর্ট" else "Engine on/off report",
                subtitle = if (isBangla) "কখন ইঞ্জিন চালু ও বন্ধ হয়েছে" else "When the engine went on and off",
                badges = listOf(
                    if (isBangla) "প্রতিটি অন ও অফ" else "Each on and off",
                    if (isBangla) "স্থানসহ" else "With place"
                ),
                onClick = onOpenEngineOnOff,
                testTag = "reports_card_engine_on_off"
            )
        }

        item {
            ReportsHubOptionCard(
                icon = AppIcons.Schedule,
                iconBg = ReportsAmber,
                title = if (isBangla) "ইঞ্জিন আওয়ার্স রিপোর্ট" else "Engine hours report",
                subtitle = if (isBangla) "প্রতিদিন ইঞ্জিন কতক্ষণ চলেছে" else "How long the engine ran each day",
                badges = listOf(
                    if (isBangla) "দিন অনুযায়ী" else "Day by day",
                    if (isBangla) "ড্রাইভিং ও আইডল" else "Driving and idle"
                ),
                onClick = onOpenEngineHours,
                testTag = "reports_card_engine_hours"
            )
        }

        item {
            Text(
                text = if (isBangla) "রিপোর্ট ফাইল" else "REPORT FILES",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                letterSpacing = 0.8.sp,
                color = ReportsMuted,
                modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 2.dp)
            )
        }

        item {
            ReportsHubOptionCard(
                icon = AppIcons.Description,
                iconBg = ReportsGreen,
                title = if (isBangla) "রিপোর্ট ফাইল" else "Report file",
                subtitle = if (isBangla) {
                    "সার্ভার থেকে তৈরি ফাইল — সেভ, প্রিন্ট বা শেয়ার করুন"
                } else {
                    "A file made by the server, to save, print or send"
                },
                badges = listOf("PDF", "Excel"),
                onClick = onOpenReportFile,
                testTag = "reports_card_report_file"
            )
        }

        item {
            Text(
                text = if (isBangla) {
                    "প্রতিটি রিপোর্টে আপনি একটি গাড়ি অথবা সব গাড়ি এবং দিন নির্বাচন করতে পারবেন।"
                } else {
                    "Every report lets you choose one vehicle or all of them, and the days."
                },
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 14.5.sp,
                lineHeight = 20.sp,
                color = ReportsMuted,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportsHubOptionCard(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String,
    badges: List<String>,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = ReportsCard,
        border = BorderStroke(1.dp, ReportsBorder),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = ReportsDark
                )
                Text(
                    text = subtitle,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    color = ReportsMuted
                )
                Spacer(modifier = Modifier.height(2.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    badges.forEach { badge ->
                        Surface(
                            shape = CircleShape,
                            color = ReportsSoftPill
                        ) {
                            Text(
                                text = badge,
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                color = Color(0xFF475569),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VehicleAndDateSelectorCard(
    vehicles: List<FleetVehicle>,
    activeVehicle: FleetVehicle?,
    isBangla: Boolean,
    selectedPreset: ReportDatePreset,
    dateSummaryLabel: String,
    onOpenVehiclePicker: () -> Unit,
    onSelectPreset: (ReportDatePreset) -> Unit,
    onOpenCustomDates: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isBangla) "গাড়ি" else "Vehicle",
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 14.sp,
                color = ReportsMuted
            )
            Surface(
                onClick = onOpenVehiclePicker,
                shape = RoundedCornerShape(14.dp),
                color = ReportsCard,
                border = BorderStroke(1.dp, ReportsBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("reports_vehicle_selector")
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
                        color = ReportsDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Select vehicle",
                        tint = ReportsMuted
                    )
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReportFilterPill(
                label = if (isBangla) "আজ" else "Today",
                selected = selectedPreset == ReportDatePreset.Today,
                onClick = { onSelectPreset(ReportDatePreset.Today) },
                testTag = "mileage_preset_today"
            )
            ReportFilterPill(
                label = if (isBangla) "গতকাল" else "Yesterday",
                selected = selectedPreset == ReportDatePreset.Yesterday,
                onClick = { onSelectPreset(ReportDatePreset.Yesterday) },
                testTag = "mileage_preset_yesterday"
            )
            ReportFilterPill(
                label = if (isBangla) "গত ৭ দিন" else "Last 7 days",
                selected = selectedPreset == ReportDatePreset.Last7Days,
                onClick = { onSelectPreset(ReportDatePreset.Last7Days) },
                testTag = "mileage_preset_7days"
            )
            ReportFilterPill(
                label = if (isBangla) "এই মাস" else "This month",
                selected = selectedPreset == ReportDatePreset.ThisMonth,
                onClick = { onSelectPreset(ReportDatePreset.ThisMonth) },
                testTag = "mileage_preset_month"
            )
            ReportFilterPill(
                label = if (isBangla) "কাস্টম তারিখ" else "Custom dates",
                selected = selectedPreset == ReportDatePreset.Custom,
                onClick = onOpenCustomDates,
                testTag = "mileage_preset_custom"
            )
        }

        Text(
            text = dateSummaryLabel,
            fontFamily = PlusJakartaSansFontFamily,
            fontSize = 15.sp,
            color = Color(0xFF4B5563),
            modifier = Modifier.testTag("mileage_report_date_label")
        )
    }
}

@Composable
private fun ReportLoadingBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ReportsCard,
        border = BorderStroke(1.dp, ReportsBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = ReportsCrimson,
                strokeWidth = 2.5.dp
            )
            Text(
                text = message,
                fontSize = 14.sp,
                color = ReportsDark
            )
        }
    }
}

@Composable
private fun ReportErrorBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFFDF0F0),
        border = BorderStroke(1.dp, Color(0xFFF7D4D4)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            color = ReportsRed,
            fontSize = 14.sp,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun ReportFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ReportsDark else ReportsCard,
        border = if (selected) null else BorderStroke(1.dp, ReportsBorder),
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
                color = if (selected) Color.White else ReportsDark
            )
        }
    }
}

@Composable
private fun MileageSummaryCard(
    report: MileageReportResult,
    vehicles: List<FleetVehicle>,
    factor: Double,
    unitSuffix: String,
    speedUnit: String,
    isBangla: Boolean,
    onPrintPdf: () -> Unit,
    onOpenPlaybackForVehicle: (FleetVehicle) -> Unit
) {
    val maxDayKm = remember(report.dailyBreakdown) {
        report.dailyBreakdown.maxOfOrNull { it.distanceKm }?.coerceAtLeast(0.1) ?: 1.0
    }
    val singleVehicle = remember(report.vehicleId, vehicles) {
        report.vehicleId?.let { id -> vehicles.firstOrNull { it.id == id } }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ReportsCard,
        border = BorderStroke(1.dp, ReportsBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mileage_summary_card")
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
                        color = ReportsDark
                    )
                    Text(
                        text = if (report.fromDate == report.toDate) report.fromDate else "${report.fromDate} → ${report.toDate}",
                        fontSize = 12.5.sp,
                        color = ReportsMuted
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
                            .testTag("mileage_print_pdf_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.Print,
                            contentDescription = if (isBangla) "PDF প্রিন্ট করুন" else "Print PDF",
                            tint = ReportsCrimson,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isBangla) "PDF" else "PDF",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ReportsCrimson
                        )
                    }
                    if (singleVehicle != null) {
                        OutlinedButton(
                            onClick = { onOpenPlaybackForVehicle(singleVehicle) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .testTag("mileage_playback_button")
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
                ReportMetricCell(
                    title = if (isBangla) "মোট দূরত্ব" else "Total distance",
                    value = String.format(Locale.US, "%.2f %s", report.totalDistanceKm * factor, unitSuffix),
                    accent = ReportsBlue,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mileage_metric_distance")
                )
                ReportMetricCell(
                    title = if (isBangla) "সর্বোচ্চ গতি" else "Top speed",
                    value = "${(report.topSpeedKmh * factor).toInt()} $speedUnit",
                    accent = ReportsDark,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mileage_metric_top_speed")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportMetricCell(
                    title = if (isBangla) "চলার সময়" else "Move duration",
                    value = report.moveDurationLabel,
                    accent = ReportsDriveGreen,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mileage_metric_move")
                )
                ReportMetricCell(
                    title = if (isBangla) "বন্ধ / আইডল" else "Stop / Idle",
                    value = "${report.stopDurationLabel} / ${report.idleDurationLabel}",
                    accent = ReportsDark,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mileage_metric_stop_idle")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportMetricCell(
                    title = if (isBangla) "আনুমানিক জ্বালানি খরচ" else "Estimated fuel cost",
                    value = report.estimatedFuelCost?.let {
                        String.format(Locale.US, "%.2f %s", it, report.currencyCode)
                    } ?: "—",
                    accent = ReportsCrimson,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mileage_metric_fuel_cost")
                )
                ReportMetricCell(
                    title = if (isBangla) "আনুমানিক জ্বালানি" else "Estimated fuel",
                    value = report.estimatedFuelLitres?.let {
                        String.format(Locale.US, "%.2f L", it)
                    } ?: "—",
                    accent = ReportsAmber,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mileage_metric_fuel_litres")
                )
            }

            if (report.isDefaultFuelEstimate) {
                Text(
                    text = if (isBangla) {
                        "* ডিফল্ট জ্বালানি হিসাবে অনুমান করা হয়েছে — পরিবর্তন করতে More → Fuel price দেখুন।"
                    } else {
                        "* Estimated using default benchmark — customize in More → Fuel price."
                    },
                    fontSize = 11.5.sp,
                    color = ReportsMuted
                )
            }

            if (report.dailyBreakdown.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isBangla) "দৈনিক মাইলেজ" else "Day-by-day mileage",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = ReportsMuted
                    )
                    report.dailyBreakdown.forEach { day ->
                        val ratio = (day.distanceKm / maxDayKm).toFloat().coerceIn(0.03f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${day.dayLabel} (${day.dateIso})",
                                    fontSize = 13.sp,
                                    color = ReportsDark
                                )
                                val fuelNote = day.estimatedFuelCost?.let {
                                    String.format(Locale.US, " • %.0f %s", it, report.currencyCode)
                                }.orEmpty()
                                Text(
                                    text = String.format(Locale.US, "%.2f %s%s", day.distanceKm * factor, unitSuffix, fuelNote),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = ReportsDark
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFFE5EAF2))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(if (day.distanceKm <= 0.01) 0f else ratio)
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(ReportsCrimson)
                                )
                            }
                        }
                    }
                }
            }

            if (report.isAllVehicles && report.vehicleBreakdown.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isBangla) "গাড়ি অনুযায়ী মাইলেজ" else "By each vehicle",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = ReportsMuted
                    )
                    report.vehicleBreakdown.forEach { row ->
                        val matchedVehicle = vehicles.firstOrNull { it.id == row.vehicleId }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ReportsBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = row.vehicleName,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = ReportsDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val fuelSub = row.estimatedFuelCost?.let {
                                        String.format(Locale.US, " • %.0f %s", it, report.currencyCode)
                                    }.orEmpty()
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%.2f %s • %s%s",
                                            row.distanceKm * factor,
                                            unitSuffix,
                                            row.moveDurationLabel,
                                            fuelSub
                                        ),
                                        fontSize = 12.5.sp,
                                        color = ReportsMuted
                                    )
                                }
                                if (matchedVehicle != null) {
                                    IconButton(onClick = { onOpenPlaybackForVehicle(matchedVehicle) }) {
                                        Icon(
                                            imageVector = AppIcons.Route,
                                            contentDescription = "Playback",
                                            tint = ReportsCrimson,
                                            modifier = Modifier.size(18.dp)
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
private fun TripHistorySummaryCard(
    report: TripHistoryReportResult,
    vehicles: List<FleetVehicle>,
    factor: Double,
    unitSuffix: String,
    speedUnit: String,
    isBangla: Boolean,
    onPrintPdf: () -> Unit,
    onOpenPlaybackForVehicle: (FleetVehicle) -> Unit
) {
    val maxDayTrips = remember(report.dailyBreakdown) {
        report.dailyBreakdown.maxOfOrNull { it.tripCount }?.coerceAtLeast(1) ?: 1
    }
    val singleVehicle = remember(report.vehicleId, vehicles) {
        report.vehicleId?.let { id -> vehicles.firstOrNull { it.id == id } }
    }
    var expandedDateIso by remember(report) {
        mutableStateOf(
            report.dailyBreakdown.firstOrNull { it.tripCount > 0 }?.dateIso
                ?: report.dailyBreakdown.firstOrNull()?.dateIso
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ReportsCard,
            border = BorderStroke(1.dp, ReportsBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("trip_history_summary_card")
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
                            color = ReportsDark
                        )
                        Text(
                            text = if (report.fromDate == report.toDate) report.fromDate else "${report.fromDate} → ${report.toDate}",
                            fontSize = 12.5.sp,
                            color = ReportsMuted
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
                                .testTag("trip_history_print_pdf_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.Print,
                                contentDescription = if (isBangla) "PDF প্রিন্ট করুন" else "Print PDF",
                                tint = ReportsCrimson,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isBangla) "PDF" else "PDF",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ReportsCrimson
                            )
                        }
                        if (singleVehicle != null) {
                            OutlinedButton(
                                onClick = { onOpenPlaybackForVehicle(singleVehicle) },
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
                    ReportMetricCell(
                        title = if (isBangla) "মোট ট্রিপ" else "Total trips",
                        value = if (isBangla) "${report.totalTrips} টি" else "${report.totalTrips}",
                        accent = ReportsTeal,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("trip_history_metric_total")
                    )
                    ReportMetricCell(
                        title = if (isBangla) "গড় ট্রিপ / দিন" else "Avg trips / day",
                        value = String.format(Locale.US, "%.1f", report.averageTripsPerDay),
                        accent = ReportsDark,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportMetricCell(
                        title = if (isBangla) "মোট দূরত্ব" else "Total distance",
                        value = String.format(Locale.US, "%.2f %s", report.totalDistanceKm * factor, unitSuffix),
                        accent = ReportsBlue,
                        modifier = Modifier.weight(1f)
                    )
                    ReportMetricCell(
                        title = if (isBangla) "চলার সময় / গতি" else "Move / Top speed",
                        value = "${report.totalMoveLabel} • ${(report.topSpeedKmh * factor).toInt()} $speedUnit",
                        accent = ReportsDriveGreen,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (report.dailyBreakdown.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isBangla) "প্রতিদিনের ট্রিপ সংখ্যা (বিস্তারিত দেখতে ট্যাপ করুন)" else "Daily trip count (tap a day for trip details)",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = ReportsMuted
                        )
                        report.dailyBreakdown.forEach { day ->
                            val isExpanded = expandedDateIso == day.dateIso || report.dailyBreakdown.size == 1
                            TripHistoryDayBlock(
                                day = day,
                                maxDayTrips = maxDayTrips,
                                showVehicleName = report.isAllVehicles,
                                isExpanded = isExpanded,
                                factor = factor,
                                unitSuffix = unitSuffix,
                                speedUnit = speedUnit,
                                isBangla = isBangla,
                                onToggleExpand = {
                                    expandedDateIso = if (expandedDateIso == day.dateIso) null else day.dateIso
                                }
                            )
                        }
                    }
                }

                if (report.isAllVehicles && report.vehicleBreakdown.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isBangla) "গাড়ি অনুযায়ী ট্রিপ সংখ্যা" else "Trips by vehicle",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = ReportsMuted
                        )
                        report.vehicleBreakdown.forEach { row ->
                            val matchedVehicle = vehicles.firstOrNull { it.id == row.vehicleId }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ReportsBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = row.vehicleName,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            color = ReportsDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isBangla) {
                                                "${row.tripCount} টি ট্রিপ • ${String.format(Locale.US, "%.2f %s", row.totalDistanceKm * factor, unitSuffix)} • ${row.totalMoveLabel}"
                                            } else {
                                                "${row.tripCount} trips • ${String.format(Locale.US, "%.2f %s", row.totalDistanceKm * factor, unitSuffix)} • ${row.totalMoveLabel}"
                                            },
                                            fontSize = 12.5.sp,
                                            color = ReportsMuted
                                        )
                                    }
                                    if (matchedVehicle != null) {
                                        IconButton(onClick = { onOpenPlaybackForVehicle(matchedVehicle) }) {
                                            Icon(
                                                imageVector = AppIcons.Route,
                                                contentDescription = "Playback",
                                                tint = ReportsCrimson,
                                                modifier = Modifier.size(18.dp)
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
private fun TripHistoryDayBlock(
    day: TripHistoryDaySummary,
    maxDayTrips: Int,
    showVehicleName: Boolean,
    isExpanded: Boolean,
    factor: Double,
    unitSuffix: String,
    speedUnit: String,
    isBangla: Boolean,
    onToggleExpand: () -> Unit
) {
    val ratio = (day.tripCount.toFloat() / maxDayTrips.toFloat()).coerceIn(0.03f, 1f)
    Surface(
        onClick = onToggleExpand,
        shape = RoundedCornerShape(14.dp),
        color = ReportsBg,
        border = BorderStroke(1.dp, ReportsBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${day.dayLabel} (${day.dateIso})",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = ReportsDark
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.2f %s • %s",
                            day.totalDistanceKm * factor,
                            unitSuffix,
                            day.totalMoveLabel
                        ),
                        fontSize = 12.sp,
                        color = ReportsMuted
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (day.tripCount > 0) Color(0xFFCCFBF1) else Color(0xFFE2E8F0)
                ) {
                    Text(
                        text = if (isBangla) "${day.tripCount} টি ট্রিপ" else "${day.tripCount} trips",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = if (day.tripCount > 0) ReportsTeal else ReportsMuted,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFE2E8F0))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (day.tripCount == 0) 0f else ratio)
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(ReportsTeal)
                )
            }

            if (isExpanded && day.trips.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    day.trips.forEach { trip ->
                        TripItemDetailRow(
                            trip = trip,
                            showVehicleName = showVehicleName,
                            factor = factor,
                            unitSuffix = unitSuffix,
                            speedUnit = speedUnit,
                            isBangla = isBangla
                        )
                    }
                }
            } else if (isExpanded && day.trips.isEmpty()) {
                Text(
                    text = if (isBangla) "এই দিনে কোনো ট্রিপ রেকর্ড পাওয়া যায়নি।" else "No trips recorded on this day.",
                    fontSize = 12.5.sp,
                    color = ReportsMuted
                )
            }
        }
    }
}

@Composable
private fun TripItemDetailRow(
    trip: TripHistoryItem,
    showVehicleName: Boolean,
    factor: Double,
    unitSuffix: String,
    speedUnit: String,
    isBangla: Boolean
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = ReportsCard,
        border = BorderStroke(1.dp, ReportsBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val head = if (showVehicleName) {
                    "#${trip.tripNumber} • ${trip.vehicleName}"
                } else {
                    if (isBangla) "ট্রিপ #${trip.tripNumber}" else "Trip #${trip.tripNumber}"
                }
                Text(
                    text = head,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = ReportsTeal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${trip.startTimeLabel} → ${trip.endTimeLabel}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ReportsDark
                )
            }

            Text(
                text = String.format(
                    Locale.US,
                    "%.2f %s  •  %s  •  Max %d %s",
                    trip.distanceKm * factor,
                    unitSuffix,
                    trip.durationLabel,
                    (trip.topSpeedKmh * factor).toInt(),
                    speedUnit
                ),
                fontSize = 12.5.sp,
                color = ReportsDark,
                fontWeight = FontWeight.SemiBold
            )

            val routeNote = listOfNotNull(
                trip.startPlaceLabel?.takeIf { it.isNotBlank() },
                trip.endPlaceLabel?.takeIf { it.isNotBlank() && it != trip.startPlaceLabel }
            ).joinToString(" → ")
            if (routeNote.isNotBlank()) {
                Text(
                    text = routeNote,
                    fontSize = 11.5.sp,
                    color = ReportsMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EngineHoursSummaryCard(
    report: EngineHoursReportResult,
    vehicles: List<FleetVehicle>,
    isBangla: Boolean,
    onPrintPdf: () -> Unit,
    onOpenPlaybackForVehicle: (FleetVehicle) -> Unit
) {
    val maxDayTotal = remember(report.dailyBreakdown) {
        report.dailyBreakdown.maxOfOrNull { it.totalEngineMillis }?.coerceAtLeast(1L) ?: 1L
    }
    val singleVehicle = remember(report.vehicleId, vehicles) {
        report.vehicleId?.let { id -> vehicles.firstOrNull { it.id == id } }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ReportsCard,
        border = BorderStroke(1.dp, ReportsBorder),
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
                        color = ReportsDark
                    )
                    Text(
                        text = if (report.fromDate == report.toDate) report.fromDate else "${report.fromDate} → ${report.toDate}",
                        fontSize = 12.5.sp,
                        color = ReportsMuted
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
                            .testTag("engine_hours_print_pdf_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.Print,
                            contentDescription = if (isBangla) "PDF প্রিন্ট করুন" else "Print PDF",
                            tint = ReportsCrimson,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isBangla) "PDF" else "PDF",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ReportsCrimson
                        )
                    }
                    if (singleVehicle != null) {
                        OutlinedButton(
                            onClick = { onOpenPlaybackForVehicle(singleVehicle) },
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
                ReportMetricCell(
                    title = if (isBangla) "মোট ইঞ্জিন আওয়ার্স" else "Total engine hours",
                    value = report.totalEngineLabel,
                    accent = ReportsAmber,
                    modifier = Modifier.weight(1f)
                )
                ReportMetricCell(
                    title = if (isBangla) "বন্ধ ছিল" else "Engine off",
                    value = report.stoppedLabel,
                    accent = ReportsDark,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportMetricCell(
                    title = if (isBangla) "ড্রাইভিং সময়" else "Driving time",
                    value = report.drivingLabel,
                    accent = ReportsDriveGreen,
                    modifier = Modifier.weight(1f)
                )
                ReportMetricCell(
                    title = if (isBangla) "আইডল সময়" else "Idle time",
                    value = report.idleLabel,
                    accent = ReportsIdleAmber,
                    modifier = Modifier.weight(1f)
                )
            }

            if (report.dailyBreakdown.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBangla) "দৈনিক ইঞ্জিন আওয়ার্স" else "Day-by-day breakdown",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = ReportsMuted
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LegendChipDot(ReportsDriveGreen, if (isBangla) "ড্রাইভ" else "Driving")
                            LegendChipDot(ReportsIdleAmber, if (isBangla) "আইডল" else "Idle")
                        }
                    }

                    report.dailyBreakdown.forEach { day ->
                        val driveLabel = GpswoxApiClient.formatDurationHourMin(day.drivingMillis)
                        val idleLabel = GpswoxApiClient.formatDurationHourMin(day.idleMillis)
                        val totalLabel = GpswoxApiClient.formatDurationHourMin(day.totalEngineMillis)
                        val totalFrac = (day.totalEngineMillis.toFloat() / maxDayTotal.toFloat()).coerceIn(0f, 1f)
                        val driveShare = if (day.totalEngineMillis > 0L) {
                            (day.drivingMillis.toFloat() / day.totalEngineMillis.toFloat()).coerceIn(0f, 1f)
                        } else 0f

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${day.dayLabel} (${day.dateIso})",
                                    fontSize = 13.sp,
                                    color = ReportsDark
                                )
                                Text(
                                    text = "$totalLabel ($driveLabel + $idleLabel)",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = ReportsDark
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFFE5EAF2))
                            ) {
                                if (day.totalEngineMillis > 0L) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth(totalFrac.coerceAtLeast(0.03f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(ReportsIdleAmber)
                                    ) {
                                        if (driveShare > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(driveShare)
                                                    .fillMaxHeight()
                                                    .background(ReportsDriveGreen)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (report.isAllVehicles && report.vehicleBreakdown.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isBangla) "গাড়ি অনুযায়ী ইঞ্জিন আওয়ার্স" else "By each vehicle",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = ReportsMuted
                    )
                    report.vehicleBreakdown.forEach { row ->
                        val matchedVehicle = vehicles.firstOrNull { it.id == row.vehicleId }
                        val totalLabel = GpswoxApiClient.formatDurationHourMin(row.totalEngineMillis)
                        val driveLabel = GpswoxApiClient.formatDurationHourMin(row.drivingMillis)
                        val idleLabel = GpswoxApiClient.formatDurationHourMin(row.idleMillis)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ReportsBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = row.vehicleName,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = ReportsDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isBangla) {
                                            "মোট: $totalLabel • ড্রাইভ: $driveLabel • আইডল: $idleLabel"
                                        } else {
                                            "Total: $totalLabel • Driving: $driveLabel • Idle: $idleLabel"
                                        },
                                        fontSize = 12.5.sp,
                                        color = ReportsMuted
                                    )
                                }
                                if (matchedVehicle != null) {
                                    IconButton(onClick = { onOpenPlaybackForVehicle(matchedVehicle) }) {
                                        Icon(
                                            imageVector = AppIcons.Route,
                                            contentDescription = "Playback",
                                            tint = ReportsCrimson,
                                            modifier = Modifier.size(18.dp)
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
private fun LegendChipDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            color = ReportsMuted,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ReportMetricCell(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ReportsBg,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                color = ReportsMuted
            )
            Text(
                text = value,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                lineHeight = 18.sp,
                color = accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatLocalDate(offsetDays: Int): String {
    val cal = Calendar.getInstance()
    if (offsetDays != 0) cal.add(Calendar.DAY_OF_YEAR, offsetDays)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

private fun formatUtcToIso(millis: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date(millis))
}
