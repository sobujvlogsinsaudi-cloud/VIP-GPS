package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.FleetVehicle
import com.example.data.GpswoxApiClient
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.theme.AppIcons
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.util.Locale
import kotlin.math.roundToLong

private enum class BillingDurationOption(val periodMonths: Int) {
    CurrentBill(1),
    WholeYear(12)
}

@Composable
internal fun RenewalBillingDialog(
    vehicles: List<FleetVehicle>,
    deviceMonthlyRates: Map<Long, Double> = emptyMap(),
    defaultMonthlyRate: Double? = null,
    currencyCode: String = "BDT",
    isBangla: Boolean,
    isDarkTheme: Boolean,
    onPayVehicle: (FleetVehicle, Int?) -> Unit,
    onPayVehicles: (List<FleetVehicle>, Int?) -> Unit,
    onOpenServerPayment: () -> Unit,
    onDismiss: () -> Unit,
    isRefreshingFleet: Boolean = false,
    onRefreshFleet: () -> Unit = {},
    onRefreshMonthlyRates: () -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true
        )
    ) {
        RenewalBillingScreen(
            vehicles = vehicles,
            deviceMonthlyRates = deviceMonthlyRates,
            defaultMonthlyRate = defaultMonthlyRate,
            currencyCode = currencyCode,
            isBangla = isBangla,
            isDarkTheme = isDarkTheme,
            isRefreshingFleet = isRefreshingFleet,
            onRefreshFleet = onRefreshFleet,
            onRefreshMonthlyRates = onRefreshMonthlyRates,
            onPayVehicle = onPayVehicle,
            onPayVehicles = onPayVehicles,
            onOpenServerPayment = onOpenServerPayment,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun RenewalBillingScreen(
    vehicles: List<FleetVehicle>,
    deviceMonthlyRates: Map<Long, Double> = emptyMap(),
    defaultMonthlyRate: Double? = null,
    currencyCode: String = "BDT",
    isBangla: Boolean,
    isDarkTheme: Boolean,
    onPayVehicle: (FleetVehicle, Int?) -> Unit,
    onPayVehicles: (List<FleetVehicle>, Int?) -> Unit,
    onOpenServerPayment: () -> Unit,
    onDismiss: () -> Unit,
    isRefreshingFleet: Boolean = false,
    onRefreshFleet: () -> Unit = {},
    onRefreshMonthlyRates: () -> Unit = {}
) {
    BackHandler(onBack = onDismiss)
    LaunchedEffect(Unit) {
        onRefreshMonthlyRates()
    }

    val palette = if (isDarkTheme) DarkSettingsPalette else LightSettingsPalette
    val primaryCrimson = if (isDarkTheme) Color(0xFFE0313D) else Color(0xFFC81E2B)
    val heroGradient = if (isDarkTheme) {
        Brush.verticalGradient(listOf(Color(0xFF2D191E), Color(0xFF1E222B)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFFDECEE), Color(0xFFFFFFFF)))
    }
    val heroBorder = if (isDarkTheme) Color(0xFF47242C) else Color(0xFFF3D4DA)
    val badgeBg = if (isDarkTheme) Color(0xFF472128) else Color(0xFFFAD8DD)
    val expiredPillBg = if (isDarkTheme) Color(0xFF3A1D23) else Color(0xFFFCE8EA)
    val expiredPillText = if (isDarkTheme) Color(0xFFFCA5A5) else Color(0xFFC81E2B)
    val activePillBg = if (isDarkTheme) Color(0xFF173324) else Color(0xFFE7F7ED)
    val activePillText = if (isDarkTheme) Color(0xFF86EFAC) else Color(0xFF15803D)
    val currencySymbol = remember(currencyCode) { currencySymbolForCode(currencyCode) }

    val expiredVehicles = remember(vehicles) {
        vehicles.filter { it.isExpired }
    }
    val dueOrAllOrderedVehicles = remember(vehicles) {
        vehicles.sortedWith(
            compareByDescending<FleetVehicle> { it.isExpired }
                .thenByDescending { GpswoxApiClient.isWithinPayBillWindow(it) }
                .thenBy { it.name.lowercase() }
        )
    }
    var showAllVehicles by remember {
        mutableStateOf(expiredVehicles.isEmpty() && vehicles.isNotEmpty())
    }
    val displayedVehicles = if (showAllVehicles) dueOrAllOrderedVehicles else expiredVehicles

    // Keep user checkbox selections persistent across background fleet polling updates
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val selectedDisplayedVehicles = remember(displayedVehicles, selectedIds) {
        displayedVehicles.filter { it.id in selectedIds }
    }
    val allDisplayedSelected = displayedVehicles.isNotEmpty() &&
        selectedDisplayedVehicles.size == displayedVehicles.size

    var activePlanVehicles by remember { mutableStateOf<List<FleetVehicle>?>(null) }

    fun effectiveMonthlyRate(vehicle: FleetVehicle): Double? {
        return (vehicle.monthlyBillAmount ?: deviceMonthlyRates[vehicle.id] ?: defaultMonthlyRate)
            ?.takeIf { it > 0.0 }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
        ) {
            // Top App Bar matching Renewal screenshot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("renewal_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = if (isBangla) "পিছনে" else "Back",
                        tint = palette.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "VIP GPS",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.8.sp,
                        color = primaryCrimson
                    )
                    Text(
                        text = stringResource(R.string.brand_scrutiny_subtitle),
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.35.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isBangla) "রিনিউয়াল ও বিল পে" else "Renewal",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        color = palette.textPrimary
                    )
                }
                if (vehicles.isNotEmpty()) {
                    Surface(
                        onClick = { showAllVehicles = !showAllVehicles },
                        shape = RoundedCornerShape(10.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.cardBorder),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("renewal_filter_toggle")
                    ) {
                        Text(
                            text = if (showAllVehicles) {
                                if (isBangla) "মেয়াদ শেষ (${expiredVehicles.size})" else "Expired (${expiredVehicles.size})"
                            } else {
                                if (isBangla) "সব গাড়ি (${vehicles.size})" else "All (${vehicles.size})"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            AppPullToRefreshBox(
                isRefreshing = isRefreshingFleet,
                onRefresh = onRefreshFleet,
                contentAlignment = Alignment.TopCenter,
                testTag = "renewal_pull_refresh",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                // Hero Summary Card
                item(key = "renewal_hero") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, heroBorder),
                        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(heroGradient)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(badgeBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.CreditCard,
                                        contentDescription = null,
                                        tint = primaryCrimson,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (isBangla) "পরিশোধযোগ্য বিল" else "Bills to pay",
                                        fontSize = 13.sp,
                                        color = palette.textSecondary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = if (isBangla) {
                                            "${displayedVehicles.size} টি গাড়ি"
                                        } else {
                                            "${displayedVehicles.size} vehicles"
                                        },
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 27.sp,
                                        color = palette.textPrimary
                                    )
                                }
                            }

                            Text(
                                text = when {
                                    expiredVehicles.isNotEmpty() && isBangla ->
                                        "${expiredVehicles.size} টি গাড়ির বিল মেয়াদ শেষ হওয়ায় ট্র্যাকিং বন্ধ আছে। চালু করতে পেমেন্ট করুন।"
                                    expiredVehicles.isNotEmpty() ->
                                        "${expiredVehicles.size} stopped tracking because the bill ran out. Pay to start it again."
                                    isBangla ->
                                        "সব গাড়ি সচল আছে। চাইলে আগে থেকেই রিনিউ করতে নিচের গাড়ি নির্বাচন করুন।"
                                    else ->
                                        "All vehicles are active. Select any vehicle below to renew early."
                                },
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = palette.textSecondary
                            )

                            val heroTargetVehicles = if (selectedDisplayedVehicles.isNotEmpty()) {
                                selectedDisplayedVehicles
                            } else {
                                displayedVehicles
                            }
                            Button(
                                onClick = {
                                    if (heroTargetVehicles.isNotEmpty()) {
                                        activePlanVehicles = heroTargetVehicles
                                    } else {
                                        onOpenServerPayment()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = primaryCrimson,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(vertical = 13.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("renewal_hero_pay_button")
                            ) {
                                Icon(
                                    imageVector = AppIcons.CreditCard,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        selectedDisplayedVehicles.isNotEmpty() && isBangla ->
                                            "নির্বাচিত ${selectedDisplayedVehicles.size} টি গাড়ির বিল দিন"
                                        selectedDisplayedVehicles.isNotEmpty() ->
                                            "Pay ${selectedDisplayedVehicles.size} selected bills"
                                        displayedVehicles.isNotEmpty() && isBangla ->
                                            "সব ${displayedVehicles.size} টি বিল পরিশোধ করুন"
                                        displayedVehicles.isNotEmpty() ->
                                            "Pay all ${displayedVehicles.size} bills"
                                        isBangla -> "পেমেন্ট পোর্টাল খুলুন"
                                        else -> "Open payment options"
                                    },
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }

                // Section Header ("PAY NOW" + quick All Select)
                item(key = "renewal_section_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBangla) "এখনই পরিশোধ করুন" else "PAY NOW",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = palette.sectionTitle
                        )
                        if (displayedVehicles.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val displayedIdSet = displayedVehicles.map { it.id }.toSet()
                                        selectedIds = if (allDisplayedSelected) {
                                            selectedIds - displayedIdSet
                                        } else {
                                            selectedIds + displayedIdSet
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("renewal_top_all_select")
                            ) {
                                Text(
                                    text = if (allDisplayedSelected) {
                                        if (isBangla) "সব বাতিল করুন" else "Clear All"
                                    } else {
                                        if (isBangla) "সব নির্বাচন (${displayedVehicles.size})"
                                        else "All Select (${displayedVehicles.size})"
                                    },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryCrimson
                                )
                            }
                        }
                    }
                }

                if (displayedVehicles.isEmpty()) {
                    item(key = "renewal_empty") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, palette.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = if (isBangla) {
                                        "বর্তমানে কোনো গাড়ির মেয়াদ শেষ হয়নি।"
                                    } else {
                                        "No expired vehicles right now."
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    color = palette.textPrimary
                                )
                                if (vehicles.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { showAllVehicles = true },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, primaryCrimson)
                                    ) {
                                        Text(
                                            text = if (isBangla) "সব গাড়ি দেখুন" else "View All Vehicles",
                                            color = primaryCrimson,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = displayedVehicles,
                        key = { _, v -> v.id }
                    ) { index, vehicle ->
                        val isFirst = index == 0
                        val isLast = index == displayedVehicles.lastIndex
                        val rowShape = when {
                            isFirst && isLast -> RoundedCornerShape(16.dp)
                            isFirst -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                            isLast -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        val isSelected = vehicle.id in selectedIds
                        val toggleSelection = {
                            selectedIds = if (isSelected) selectedIds - vehicle.id else selectedIds + vehicle.id
                        }
                        val monthlyRate = effectiveMonthlyRate(vehicle)
                        val dateMmm = remember(vehicle.expirationDate) {
                            GpswoxApiClient.formatExpiredDateDdMmmYyyy(vehicle.expirationDate)
                        }
                        val statusLabel = when {
                            vehicle.isExpired && dateMmm != null ->
                                if (isBangla) "মেয়াদ শেষ $dateMmm" else "Expired $dateMmm"
                            vehicle.isExpired ->
                                if (isBangla) "মেয়াদ শেষ" else "Expired"
                            GpswoxApiClient.isWithinPayBillWindow(vehicle) && dateMmm != null ->
                                if (isBangla) "মেয়াদ শেষ হচ্ছে $dateMmm" else "Expiring $dateMmm"
                            dateMmm != null ->
                                if (isBangla) "মেয়াদ $dateMmm" else "Valid $dateMmm"
                            else -> if (isBangla) "সক্রিয়" else "Active"
                        }

                        Surface(
                            shape = rowShape,
                            color = if (isSelected) {
                                if (isDarkTheme) Color(0xFF2B1C22) else Color(0xFFFFF5F6)
                            } else {
                                palette.cardBg
                            },
                            border = BorderStroke(1.dp, palette.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pay_bill_card_${vehicle.id}")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { activePlanVehicles = listOf(vehicle) }
                                        .padding(start = 6.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .clip(CircleShape)
                                            .clickable { toggleSelection() }
                                            .testTag("pay_bill_checkbox_${vehicle.id}")
                                    ) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { toggleSelection() },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = primaryCrimson,
                                                uncheckedColor = palette.textSecondary.copy(alpha = 0.75f),
                                                checkmarkColor = Color.White
                                            )
                                        )
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 2.dp, end = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = vehicle.name,
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.5.sp,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = if (vehicle.isExpired) expiredPillBg else activePillBg
                                        ) {
                                            Text(
                                                text = statusLabel,
                                                fontFamily = PlusJakartaSansFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.sp,
                                                color = if (vehicle.isExpired) expiredPillText else activePillText,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    if (monthlyRate != null && monthlyRate > 0.0) {
                                        Text(
                                            text = if (isBangla) {
                                                "$currencySymbol${formatBillingAmount(monthlyRate)}/মাস"
                                            } else {
                                                "$currencySymbol${formatBillingAmount(monthlyRate)} per month"
                                            },
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.5.sp,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                if (!isLast) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = palette.divider
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            // Bottom Action Bar: Floating "Pay for N selected" + "Clear" pill when checked
            if (displayedVehicles.isNotEmpty()) {
                if (selectedDisplayedVehicles.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = palette.cardBg,
                            tonalElevation = 4.dp,
                            shadowElevation = 10.dp,
                            border = BorderStroke(1.dp, palette.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        activePlanVehicles = selectedDisplayedVehicles
                                    },
                                    shape = RoundedCornerShape(13.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = primaryCrimson,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("pay_bill_selected_button")
                                ) {
                                    Icon(
                                        imageVector = AppIcons.CreditCard,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isBangla) {
                                            "নির্বাচিত ${selectedDisplayedVehicles.size} টি পরিশোধ"
                                        } else {
                                            "Pay for ${selectedDisplayedVehicles.size} selected"
                                        },
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Surface(
                                    onClick = { selectedIds = emptySet() },
                                    shape = RoundedCornerShape(13.dp),
                                    color = if (isDarkTheme) Color(0xFF282E38) else Color(0xFFF1F5F9),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
                                        .testTag("pay_bill_clear_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    ) {
                                        Text(
                                            text = if (isBangla) "বাতিল" else "Clear",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            color = palette.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        color = palette.headerBg,
                        tonalElevation = 2.dp,
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.dp, palette.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val displayedIdSet = displayedVehicles.map { it.id }.toSet()
                                        selectedIds = selectedIds + displayedIdSet
                                    }
                                    .padding(end = 10.dp)
                                    .testTag("pay_bill_all_select")
                            ) {
                                Checkbox(
                                    checked = false,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            selectedIds = selectedIds + displayedVehicles.map { it.id }
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = primaryCrimson,
                                        uncheckedColor = palette.textSecondary,
                                        checkmarkColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("pay_bill_all_select_checkbox")
                                )
                                Text(
                                    text = if (isBangla) "সব নির্বাচন (${displayedVehicles.size})"
                                    else "All Select (${displayedVehicles.size})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = palette.textPrimary
                                )
                            }

                            Text(
                                text = if (isBangla) {
                                    "পেমেন্টের জন্য গাড়ি সিলেক্ট করুন"
                                } else {
                                    "Select vehicle to pay"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textSecondary,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    activePlanVehicles?.takeIf { it.isNotEmpty() }?.let { targetVehicles ->
        PayForVehicleBottomSheet(
            vehicles = targetVehicles,
            deviceMonthlyRates = deviceMonthlyRates,
            defaultMonthlyRate = defaultMonthlyRate,
            currencySymbol = currencySymbol,
            isBangla = isBangla,
            isDarkTheme = isDarkTheme,
            onConfirmPay = { periodMonths ->
                activePlanVehicles = null
                if (targetVehicles.size == 1) {
                    onPayVehicle(targetVehicles.first(), periodMonths)
                } else {
                    onPayVehicles(targetVehicles, periodMonths)
                }
            },
            onDismiss = { activePlanVehicles = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PayForVehicleBottomSheet(
    vehicles: List<FleetVehicle>,
    deviceMonthlyRates: Map<Long, Double> = emptyMap(),
    defaultMonthlyRate: Double? = null,
    currencySymbol: String,
    isBangla: Boolean,
    isDarkTheme: Boolean,
    onConfirmPay: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    val palette = if (isDarkTheme) DarkSettingsPalette else LightSettingsPalette
    val primaryCrimson = if (isDarkTheme) Color(0xFFE0313D) else Color(0xFFC81E2B)
    val selectedCardBg = if (isDarkTheme) Color(0xFF331C22) else Color(0xFFFEF2F4)
    val discountBg = if (isDarkTheme) Color(0xFF173324) else Color(0xFFDCFCE7)
    val discountText = if (isDarkTheme) Color(0xFF86EFAC) else Color(0xFF15803D)

    val singleVehicle = vehicles.singleOrNull()
    val owedMonths = remember(vehicles) {
        if (singleVehicle != null) {
            GpswoxApiClient.computeDueBillMonths(singleVehicle.expirationDate)
        } else {
            null
        }
    }
    val currentBillSubtitle = remember(vehicles, owedMonths, isBangla) {
        when {
            singleVehicle == null && isBangla ->
                "${vehicles.size} টি গাড়ির বকেয়া ও ১ মাসের রিনিউয়াল"
            singleVehicle == null ->
                "Clears owed bills for ${vehicles.size} vehicles, renews 1 month"
            owedMonths != null && owedMonths >= 1L && isBangla ->
                "$owedMonths মাস বকেয়া, ১ মাসের জন্য রিনিউ হবে"
            owedMonths != null && owedMonths >= 1L ->
                "$owedMonths ${if (owedMonths == 1L) "month" else "months"} owed, renews for 1 month"
            isBangla -> "১ মাসের মেয়াদ রিনিউ হবে"
            else -> "Renews validity for 1 month"
        }
    }
    val currentBillAmount = remember(vehicles, deviceMonthlyRates, defaultMonthlyRate) {
        val rates = vehicles.map { vehicle ->
            (vehicle.monthlyBillAmount ?: deviceMonthlyRates[vehicle.id] ?: defaultMonthlyRate)
                ?.takeIf { it > 0.0 }
        }
        if (rates.any { it == null }) {
            null
        } else {
            vehicles.indices.sumOf { idx ->
                val v = vehicles[idx]
                val rate = rates[idx] ?: 0.0
                val months = GpswoxApiClient.computeDueBillMonths(v.expirationDate)?.coerceAtLeast(1L) ?: 1L
                rate * months
            }.takeIf { it > 0.0 }
        }
    }
    val yearlyAmount = remember(vehicles, deviceMonthlyRates, defaultMonthlyRate) {
        val rates = vehicles.map { vehicle ->
            (vehicle.monthlyBillAmount ?: deviceMonthlyRates[vehicle.id] ?: defaultMonthlyRate)
                ?.takeIf { it > 0.0 }
        }
        if (rates.any { it == null }) {
            null
        } else {
            rates.filterNotNull().sumOf { rate ->
                rate * 12.0 * 0.8
            }.takeIf { it > 0.0 }
        }
    }

    var selectedOption by remember { mutableStateOf(BillingDurationOption.CurrentBill) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBg,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = when {
                    singleVehicle != null && isBangla -> "বিল পরিশোধ: ${singleVehicle.name}"
                    singleVehicle != null -> "Pay for ${singleVehicle.name}"
                    isBangla -> "বিল পরিশোধ: ${vehicles.size} টি গাড়ি"
                    else -> "Pay for ${vehicles.size} vehicles"
                },
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("pay_for_vehicle_title")
            )

            // Option 1: Pay the bill
            val currentSelected = selectedOption == BillingDurationOption.CurrentBill
            Surface(
                onClick = { selectedOption = BillingDurationOption.CurrentBill },
                shape = RoundedCornerShape(14.dp),
                color = if (currentSelected) selectedCardBg else palette.bg,
                border = BorderStroke(
                    width = if (currentSelected) 1.8.dp else 1.dp,
                    color = if (currentSelected) primaryCrimson else palette.cardBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pay_option_current_bill")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (isBangla) "বকেয়া বিল পরিশোধ" else "Pay the bill",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            color = palette.textPrimary
                        )
                        Text(
                            text = currentBillSubtitle,
                            fontSize = 12.5.sp,
                            color = palette.textSecondary
                        )
                    }
                    if (currentBillAmount != null) {
                        Text(
                            text = "$currencySymbol${formatBillingAmount(currentBillAmount)}",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = palette.textPrimary
                        )
                    }
                }
            }

            // Option 2: A whole year (20% off)
            val yearlySelected = selectedOption == BillingDurationOption.WholeYear
            Surface(
                onClick = { selectedOption = BillingDurationOption.WholeYear },
                shape = RoundedCornerShape(14.dp),
                color = if (yearlySelected) selectedCardBg else palette.bg,
                border = BorderStroke(
                    width = if (yearlySelected) 1.8.dp else 1.dp,
                    color = if (yearlySelected) primaryCrimson else palette.cardBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pay_option_whole_year")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (isBangla) "পুরো এক বছর" else "A whole year",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            color = palette.textPrimary
                        )
                        Text(
                            text = if (isBangla) "একসাথে ১২ মাসের রিনিউয়াল" else "12 months at once",
                            fontSize = 12.5.sp,
                            color = palette.textSecondary
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (yearlyAmount != null) {
                            Text(
                                text = "$currencySymbol${formatBillingAmount(yearlyAmount)}",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = palette.textPrimary
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = discountBg
                        ) {
                            Text(
                                text = if (isBangla) "২০% ছাড়" else "20% off",
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = discountText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            val selectedAmount = if (selectedOption == BillingDurationOption.CurrentBill) {
                currentBillAmount
            } else {
                yearlyAmount
            }

            Button(
                onClick = { onConfirmPay(selectedOption.periodMonths) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryCrimson,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("pay_for_vehicle_confirm_button")
            ) {
                Icon(
                    imageVector = AppIcons.CreditCard,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        selectedAmount != null && isBangla ->
                            "পেমেন্ট করুন $currencySymbol${formatBillingAmount(selectedAmount)}"
                        selectedAmount != null ->
                            "Pay $currencySymbol${formatBillingAmount(selectedAmount)}"
                        isBangla -> "পেমেন্ট করুন"
                        else -> "Pay Now"
                    },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp
                )
            }

            Text(
                text = if (isBangla) {
                    "পেস্টেশনে গিয়ে বিকাশ, নগদ, ব্যাংক বা কার্ডের মাধ্যমে পেমেন্ট সম্পন্ন করবেন।"
                } else {
                    "You finish the payment on PayStation with bKash, Nagad, a bank or a card."
                },
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = palette.textSecondary,
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
            )
        }
    }
}

private fun formatBillingAmount(amount: Double): String {
    val rounded = amount.roundToLong()
    return if (kotlin.math.abs(amount - rounded.toDouble()) < 0.01) {
        rounded.toString()
    } else {
        String.format(Locale.US, "%.2f", amount)
    }
}
