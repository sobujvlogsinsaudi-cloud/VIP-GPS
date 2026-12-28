package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import com.example.R
import com.example.data.CrashLogEntry
import com.example.data.DEFAULT_SUPPORT_CONTACT_LOCAL
import com.example.data.FleetVehicle
import com.example.data.GpswoxApiClient
import com.example.data.MAIN_OWNER_PHONE_LOCAL
import com.example.data.OWNER_SLIDER_SLOT_COUNT
import com.example.data.PerformanceSnapshot
import com.example.data.PortalPreferences
import com.example.data.VehicleIconType
import com.example.data.VehicleMotionStatus
import com.example.data.defaultCustomSliderSlots
import com.example.data.isValidSliderImageSource
import com.example.data.normalizeCustomSliderSlots
import com.example.data.normalizeSupportContactNumber
import com.example.ui.components.encodePickedBannerToDataUri
import com.example.ui.components.rememberCustomBannerImageBitmap
import com.example.ui.theme.AppIcons
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val SettingsCrimson = Color(0xFFD91E2A)
internal val SettingsAmberGold = Color(0xFFF59E0B)
internal val SettingsEmeraldGreen = Color(0xFF16A34A)

internal data class SettingsPalette(
    val isDark: Boolean,
    val bg: Color,
    val headerBg: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val sectionTitle: Color,
    val pillBg: Color,
    val pillBorder: Color,
    val segmentBg: Color,
    val switchUncheckedTrack: Color
)

internal val DarkSettingsPalette = SettingsPalette(
    isDark = true,
    bg = Color(0xFF131418),
    headerBg = Color(0xFF181A21),
    cardBg = Color(0xFF1E222B),
    cardBorder = Color(0xFF2B313F),
    divider = Color(0xFF292F3C),
    textPrimary = Color(0xFFF3F4F6),
    textSecondary = Color(0xFF94A3B8),
    sectionTitle = Color(0xFF9DA7B8),
    pillBg = Color(0xFF222836),
    pillBorder = Color(0xFF333C4F),
    segmentBg = Color(0xFF282E3B),
    switchUncheckedTrack = Color(0xFF3F4756)
)

internal val LightSettingsPalette = SettingsPalette(
    isDark = false,
    bg = Color(0xFFF3F5F9),
    headerBg = Color(0xFFFFFFFF),
    cardBg = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE6EAF0),
    divider = Color(0xFFEEF1F6),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF5A6577),
    sectionTitle = Color(0xFF475569),
    pillBg = Color(0xFFEEF3FB),
    pillBorder = Color(0xFFD5DFEE),
    segmentBg = Color(0xFFEBEEF3),
    switchUncheckedTrack = Color(0xFF525A65)
)

internal val LocalSettingsPalette = compositionLocalOf { LightSettingsPalette }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PayBillVehiclesBottomSheet(
    vehicles: List<FleetVehicle>,
    isBangla: Boolean,
    isDarkTheme: Boolean = LocalSettingsPalette.current.isDark,
    onPayVehicle: (FleetVehicle) -> Unit,
    onOpenServerPayment: () -> Unit,
    onPayVehicles: (List<FleetVehicle>) -> Unit = { selected ->
        if (selected.isEmpty()) onOpenServerPayment() else onPayVehicle(selected.first())
    },
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    val palette = if (isDarkTheme) DarkSettingsPalette else LightSettingsPalette
    CompositionLocalProvider(LocalSettingsPalette provides palette) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val expiredVehicles = remember(vehicles) {
            vehicles.filter { it.isExpired }
        }
        val allOrderedVehicles = remember(vehicles) {
            vehicles.sortedWith(
                compareByDescending<FleetVehicle> { it.isExpired }
                    .thenByDescending { com.example.data.GpswoxApiClient.isWithinPayBillWindow(it) }
                    .thenBy { it.name.lowercase() }
            )
        }
        var showAllVehicles by remember(expiredVehicles.size) {
            mutableStateOf(false)
        }
        val displayedVehicles = if (showAllVehicles) allOrderedVehicles else expiredVehicles
        var selectedIds by remember(vehicles) { mutableStateOf(emptySet<Long>()) }
        val selectedDisplayedVehicles = remember(displayedVehicles, selectedIds) {
            displayedVehicles.filter { it.id in selectedIds }
        }
        val allDisplayedSelected = displayedVehicles.isNotEmpty() &&
            selectedDisplayedVehicles.size == displayedVehicles.size

        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = palette.bg,
            contentColor = palette.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (palette.isDark) Color(0xFF3A1E24) else Color(0xFFFCECEC)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.AccountBalanceWallet,
                                contentDescription = null,
                                tint = SettingsCrimson,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isBangla) "মেয়াদোত্তীর্ণ গাড়ি ও বিল পরিশোধ" else "Pay Bill & Renew Validity",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = palette.textPrimary
                            )
                            Text(
                                text = if (isBangla) {
                                    "মোট ${expiredVehicles.size} টি গাড়ির মেয়াদ এক্সপায়ার হয়েছে"
                                } else {
                                    "${expiredVehicles.size} expired vehicles ready for renewal"
                                },
                                fontSize = 12.5.sp,
                                color = if (expiredVehicles.isNotEmpty()) SettingsCrimson else palette.textSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("pay_bill_sheet_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = palette.textSecondary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { showAllVehicles = false },
                        shape = RoundedCornerShape(10.dp),
                        color = if (!showAllVehicles) SettingsCrimson else palette.bg,
                        border = BorderStroke(1.dp, if (!showAllVehicles) SettingsCrimson else palette.cardBorder),
                        modifier = Modifier.testTag("pay_bill_filter_expired")
                    ) {
                        Text(
                            text = if (isBangla) "মেয়াদ শেষ (${expiredVehicles.size})" else "Expired (${expiredVehicles.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!showAllVehicles) Color.White else palette.textPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    Surface(
                        onClick = { showAllVehicles = true },
                        shape = RoundedCornerShape(10.dp),
                        color = if (showAllVehicles) Color(0xFF2563EB) else palette.bg,
                        border = BorderStroke(1.dp, if (showAllVehicles) Color(0xFF2563EB) else palette.cardBorder),
                        modifier = Modifier.testTag("pay_bill_filter_all")
                    ) {
                        Text(
                            text = if (isBangla) "সব গাড়ি (${vehicles.size})" else "All Vehicles (${vehicles.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showAllVehicles) Color.White else palette.textPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                if (displayedVehicles.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.bg,
                        border = BorderStroke(1.dp, palette.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (isBangla) {
                                    "বর্তমানে কোনো গাড়ির মেয়াদ এক্সপায়ার হয়নি।"
                                } else {
                                    "No expired vehicles right now."
                                },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                color = palette.textPrimary
                            )
                            if (vehicles.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { showAllVehicles = true },
                                    border = BorderStroke(1.dp, Color(0xFF2563EB)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = if (isBangla) "সব গাড়ি দেখুন ও মেয়াদ বাড়ান" else "View All Vehicles to Extend",
                                        color = Color(0xFF2563EB),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(min = 120.dp, max = 440.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(displayedVehicles, key = { _, v -> v.id }) { _, vehicle ->
                            val isSelected = vehicle.id in selectedIds
                            val toggleVehicleSelection = {
                                selectedIds = if (isSelected) {
                                    selectedIds - vehicle.id
                                } else {
                                    selectedIds + vehicle.id
                                }
                            }
                            if (vehicle.isExpired) {
                                ExpiredFleetVehicleCard(
                                    vehicle = vehicle,
                                    onPayBill = { onPayVehicle(vehicle) },
                                    isBangla = isBangla,
                                    isDarkTheme = palette.isDark,
                                    showSelectionBox = true,
                                    isSelected = isSelected,
                                    onToggleSelect = toggleVehicleSelection,
                                    cardTestTag = "pay_bill_card_${vehicle.id}",
                                    payTestTag = "pay_bill_vehicle_${vehicle.id}",
                                    checkboxTestTag = "pay_bill_checkbox_${vehicle.id}"
                                )
                            } else {
                                ActiveBillingVehicleCard(
                                    vehicle = vehicle,
                                    isBangla = isBangla,
                                    isDarkTheme = palette.isDark,
                                    showSelectionBox = true,
                                    isSelected = isSelected,
                                    onToggleSelect = toggleVehicleSelection,
                                    onPayBill = { onPayVehicle(vehicle) }
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.cardBg,
                        border = BorderStroke(
                            1.dp,
                            if (selectedDisplayedVehicles.isNotEmpty()) SettingsCrimson else palette.cardBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val displayedIdSet = displayedVehicles.map { it.id }.toSet()
                                        selectedIds = if (allDisplayedSelected) {
                                            selectedIds - displayedIdSet
                                        } else {
                                            selectedIds + displayedIdSet
                                        }
                                    }
                                    .padding(end = 10.dp)
                                    .testTag("pay_bill_all_select")
                            ) {
                                Checkbox(
                                    checked = allDisplayedSelected,
                                    onCheckedChange = { checked ->
                                        val displayedIdSet = displayedVehicles.map { it.id }.toSet()
                                        selectedIds = if (checked) {
                                            selectedIds + displayedIdSet
                                        } else {
                                            selectedIds - displayedIdSet
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = SettingsCrimson,
                                        uncheckedColor = palette.textSecondary,
                                        checkmarkColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("pay_bill_all_select_checkbox")
                                )
                                Column {
                                    Text(
                                        text = if (isBangla) "সব নির্বাচন" else "All Select",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = if (isBangla) {
                                            "${selectedDisplayedVehicles.size}/${displayedVehicles.size} সিলেক্টেড"
                                        } else {
                                            "${selectedDisplayedVehicles.size}/${displayedVehicles.size} selected"
                                        },
                                        fontSize = 11.5.sp,
                                        color = palette.textSecondary
                                    )
                                }
                            }

                            Button(
                                onClick = { onPayVehicles(selectedDisplayedVehicles) },
                                enabled = selectedDisplayedVehicles.isNotEmpty(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SettingsCrimson,
                                    contentColor = Color.White,
                                    disabledContainerColor = palette.segmentBg,
                                    disabledContentColor = palette.textSecondary
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("pay_bill_selected_button")
                            ) {
                                Text(
                                    text = if (isBangla) {
                                        if (selectedDisplayedVehicles.isNotEmpty()) {
                                            "পেমেন্ট (${selectedDisplayedVehicles.size})"
                                        } else {
                                            "পেমেন্ট করুন"
                                        }
                                    } else {
                                        if (selectedDisplayedVehicles.isNotEmpty()) {
                                            "Pay Now (${selectedDisplayedVehicles.size})"
                                        } else {
                                            "Pay Selected"
                                        }
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onOpenServerPayment,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("settings_pay_bill_open_portal")
                ) {
                    Icon(
                        imageVector = AppIcons.OpenInNew,
                        contentDescription = null,
                        tint = palette.textPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isBangla) "সার্ভারের সব পেমেন্ট অপশন খুলুন" else "Open All Server Payment Options",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveBillingVehicleCard(
    vehicle: FleetVehicle,
    isBangla: Boolean,
    isDarkTheme: Boolean,
    showSelectionBox: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onPayBill: () -> Unit
) {
    val vehicleType = VehicleIconType.fromKey(vehicle.iconTypeKey)
    val isDueSoon = remember(vehicle.id, vehicle.expirationDate) {
        GpswoxApiClient.isWithinPayBillWindow(vehicle)
    }
    val validDate = remember(vehicle.expirationDate) {
        GpswoxApiClient.formatExpiredDateDdMmYyyy(vehicle.expirationDate)
    }
    val badgeText = remember(validDate, isDueSoon, isBangla) {
        when {
            validDate != null && isDueSoon -> if (isBangla) "মেয়াদ শেষ হচ্ছে $validDate" else "EXPIRING $validDate"
            validDate != null -> if (isBangla) "বৈধ $validDate" else "VALID $validDate"
            else -> if (isBangla) "সক্রিয়" else "ACTIVE"
        }
    }
    val cardBg = if (isDarkTheme) Color(0xFF1E222B) else Color.White
    val actionColor = if (isDarkTheme) Color(0xFFF87171) else Color(0xFFD93025)
    val cardBorder = if (showSelectionBox && isSelected) {
        actionColor
    } else if (isDarkTheme) {
        Color(0xFF2B313F)
    } else {
        Color(0xFFD5DCE6)
    }
    val thumbBg = if (isDarkTheme) Color(0xFF282E3B) else Color(0xFFF1F4F9)
    val titleColor = if (isDarkTheme) Color(0xFFF3F4F6) else Color(0xFF0F172A)
    val pillBg = if (isDueSoon) {
        if (isDarkTheme) Color(0xFF362B14) else Color(0xFFFEF3C7)
    } else {
        if (isDarkTheme) Color(0xFF173324) else Color(0xFFE7F7ED)
    }
    val pillText = if (isDueSoon) Color(0xFFD97706) else Color(0xFF15803D)
    val mutedIcon = if (isDarkTheme) Color(0xFF94A3B8) else Color(0xFF64748B)
    val dividerColor = if (isDarkTheme) Color(0xFF292F3C) else Color(0xFFE5EAF0)
    val isMutedVehicle = vehicle.isInactive || vehicle.isOffline || vehicle.isExpired
    val statusSpriteKey = when {
        vehicle.isExpired -> "expired"
        vehicle.isInactive -> "inactive"
        vehicle.isOffline -> "offline"
        vehicle.status == VehicleMotionStatus.Moving -> "moving"
        vehicle.status == VehicleMotionStatus.Idle -> "idle"
        else -> "stopped"
    }
    val carDrawableRes = when {
        isMutedVehicle -> R.drawable.img_car_angle_stopped
        vehicle.status == VehicleMotionStatus.Moving -> R.drawable.img_car_angle_moving
        vehicle.status == VehicleMotionStatus.Idle -> R.drawable.img_car_angle_idle
        else -> R.drawable.img_car_angle_stopped
    }
    val inactiveCarFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.213f * 0.92f, 0.715f * 0.92f, 0.072f * 0.92f, 0f, 8f,
                    0.213f * 0.98f, 0.715f * 0.98f, 0.072f * 0.98f, 0f, 14f,
                    0.213f * 1.06f, 0.715f * 1.06f, 0.072f * 1.06f, 0f, 22f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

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
            .testTag("pay_bill_card_${vehicle.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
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
                            painter = painterResource(id = carDrawableRes),
                            contentDescription = vehicle.name,
                            contentScale = ContentScale.Fit,
                            colorFilter = if (isMutedVehicle) inactiveCarFilter else null,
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
                                text = badgeText,
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.5.sp,
                                color = pillText,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (isDueSoon) {
                            Text(
                                text = if (isBangla) "মেয়াদ শীঘ্রই শেষ" else "Expiring soon",
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                                color = Color(0xFFD97706),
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
                            checkedColor = actionColor,
                            uncheckedColor = mutedIcon,
                            checkmarkColor = Color.White
                        ),
                        modifier = Modifier.testTag("pay_bill_checkbox_${vehicle.id}")
                    )
                } else {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = mutedIcon,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = dividerColor)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPayBill)
                    .padding(vertical = 12.dp)
                    .testTag("pay_bill_vehicle_${vehicle.id}"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.CreditCard,
                    contentDescription = null,
                    tint = actionColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isBangla) "এখনই বিল দিন" else "Pay bill now",
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = actionColor
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsVehiclePickerSheet(
    title: String,
    subtitle: String,
    vehicles: List<FleetVehicle>,
    trailingForVehicle: (FleetVehicle) -> String?,
    onSelect: (FleetVehicle) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    BackHandler(onBack = onDismiss)
    val palette = LocalSettingsPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(vehicles, query) {
        val q = query.trim()
        if (q.isEmpty()) vehicles else vehicles.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.plateNumber.contains(q, ignoreCase = true) ||
                it.imei.contains(q, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBg,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = palette.textPrimary
                    )
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        color = palette.textSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = if (isBangla) "বন্ধ করুন" else "Close",
                        tint = palette.textSecondary
                    )
                }
            }

            if (vehicles.size > 4) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(if (isBangla) "গাড়ি খুঁজুন..." else "Search vehicle...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = palette.textSecondary
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = SettingsCrimson,
                        unfocusedBorderColor = palette.cardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filtered.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.bg,
                    border = BorderStroke(1.dp, palette.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isBangla) "মিল আছে এমন কোনো গাড়ি পাওয়া যায়নি।" else "No matching vehicles found.",
                        color = palette.textSecondary,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { vehicle ->
                        val statusColor = when {
                            vehicle.isExpired -> Color(0xFF8B5CF6)
                            vehicle.isInactive -> Color(0xFF727F8F)
                            vehicle.isOffline -> Color(0xFF838F9E)
                            vehicle.status == VehicleMotionStatus.Moving -> Color(0xFF16A34A)
                            vehicle.status == VehicleMotionStatus.Idle -> Color(0xFFD97706)
                            else -> Color(0xFFDC2626)
                        }
                        val trailing = trailingForVehicle(vehicle)
                        Surface(
                            onClick = { onSelect(vehicle) },
                            shape = RoundedCornerShape(14.dp),
                            color = palette.bg,
                            border = BorderStroke(1.dp, palette.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .testTag("settings_pick_vehicle_${vehicle.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = vehicle.name,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = vehicle.plateNumber.ifBlank { vehicle.imei }
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 12.sp,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (!trailing.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = palette.pillBg
                                    ) {
                                        Text(
                                            text = trailing,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.textPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = palette.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedLimitVehiclesSheet(
    vehicles: List<FleetVehicle>,
    speedLimitsByVehicle: Map<Long, Int> = emptyMap(),
    onSelect: (FleetVehicle) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    BackHandler(onBack = onDismiss)
    val palette = LocalSettingsPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val orderedVehicles = remember(vehicles) {
        vehicles.sortedBy { it.name.lowercase(Locale.US) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBg,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isBangla) "গতি সীমা" else "Speed limit",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = palette.textPrimary
            )
            Text(
                text = if (isBangla) "একটি গাড়ি নির্বাচন করুন" else "Choose a vehicle",
                fontSize = 15.sp,
                color = palette.textSecondary,
                modifier = Modifier.padding(bottom = 6.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 520.dp)
                    .testTag("speed_limit_vehicle_list")
            ) {
                items(orderedVehicles, key = { it.id }) { vehicle ->
                    val configuredLimit = speedLimitsByVehicle[vehicle.id] ?: 0
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .clickable { onSelect(vehicle) }
                                .padding(horizontal = 6.dp, vertical = 14.dp)
                                .testTag("speed_limit_vehicle_${vehicle.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = vehicle.name,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (configuredLimit > 0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$configuredLimit km/h",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = if (isBangla) "${vehicle.name}-এর গতি সীমা সেট করুন" else "Set speed limit for ${vehicle.name}",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        HorizontalDivider(color = palette.divider)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReportTypeChooserDialog(
    isBangla: Boolean,
    onOpenMileageReports: () -> Unit,
    onOpenEngineReports: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSettingsPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBg,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Text(
                text = if (isBangla) "রিপোর্ট নির্বাচন করুন" else "Choose Report",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ReportChooserOptionCard(
                    icon = AppIcons.Description,
                    iconTint = Color(0xFFD97706),
                    iconBg = if (palette.isDark) Color(0xFF362B14) else Color(0xFFFEF3C7),
                    title = if (isBangla) "মাইলেজ ও ফাইল রিপোর্ট" else "Mileage & Export Reports",
                    subtitle = if (isBangla) "দৈনিক দূরত্ব, টপ স্পিড ও PDF/Excel রিপোর্ট" else "Daily distance, top speed & PDF/XLS files",
                    onClick = onOpenMileageReports,
                    testTag = "chooser_mileage_reports"
                )
                ReportChooserOptionCard(
                    icon = AppIcons.PowerSettingsNew,
                    iconTint = Color(0xFF16A34A),
                    iconBg = if (palette.isDark) Color(0xFF173324) else Color(0xFFDCFCE7),
                    title = if (isBangla) "ইঞ্জিন অন/অফ রিপোর্ট" else "Engine On / Off Report",
                    subtitle = if (isBangla) "প্রতিটি ট্রিপের ইগনিশন চালু ও বন্ধের সময়" else "Every ignition session timeline & duration",
                    onClick = onOpenEngineReports,
                    testTag = "chooser_engine_reports"
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isBangla) "বাতিল" else "Cancel", color = palette.textSecondary)
            }
        }
    )
}

@Composable
private fun ReportChooserOptionCard(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalSettingsPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = palette.bg,
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp,
                    color = palette.textPrimary
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textSecondary
            )
        }
    }
}

@Composable
internal fun FuelNumberInputDialog(
    title: String,
    fieldLabel: String,
    initialValue: Double?,
    helperText: String,
    onSave: (Double?) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    val palette = LocalSettingsPalette.current
    var text by remember(initialValue) {
        mutableStateOf(
            initialValue?.takeIf { it > 0.0 }?.let { v ->
                if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)
            }.orEmpty()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBg,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Text(
                text = title,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = helperText, fontSize = 13.sp, color = palette.textSecondary)
                OutlinedTextField(
                    value = text,
                    onValueChange = { raw ->
                        text = raw.filter { it.isDigit() || it == '.' }.take(8)
                    },
                    label = { Text(fieldLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = SettingsCrimson,
                        unfocusedBorderColor = palette.cardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = text.toDoubleOrNull()?.takeIf { it > 0.0 }
                    onSave(parsed)
                },
                colors = ButtonDefaults.buttonColors(containerColor = SettingsCrimson)
            ) {
                Text(if (isBangla) "সংরক্ষণ" else "Save", color = Color.White)
            }
        },
        dismissButton = {
            Row {
                if (initialValue != null) {
                    TextButton(onClick = { onSave(null) }) {
                        Text(if (isBangla) "মুছুন" else "Clear", color = SettingsCrimson)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(if (isBangla) "বাতিল" else "Cancel", color = palette.textSecondary)
                }
            }
        }
    )
}

@Composable
internal fun VehicleFuelSettingsDialog(
    vehicle: FleetVehicle,
    currencySymbol: String,
    initialPrice: Double?,
    initialKmPerLitre: Double?,
    onSave: (Double?, Double?) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    val palette = LocalSettingsPalette.current
    var priceText by remember(vehicle.id, initialPrice) {
        mutableStateOf(
            initialPrice?.takeIf { it > 0.0 }?.let { v ->
                if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)
            }.orEmpty()
        )
    }
    var mileageText by remember(vehicle.id, initialKmPerLitre) {
        mutableStateOf(
            initialKmPerLitre?.takeIf { it > 0.0 }?.let { v ->
                if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)
            }.orEmpty()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBg,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Text(
                text = if (isBangla) "${vehicle.name}-এর জ্বালানি সেটিংস" else "Fuel for ${vehicle.name}",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isBangla) {
                        "হোম স্ক্রিনে আজকের জ্বালানি খরচ হিসাব করতে প্রতি লিটার জ্বালানির দাম এবং মাইলেজ (km/L) সেট করুন।"
                    } else {
                        "Set fuel price per litre and mileage (km/L) for this vehicle to calculate today's fuel cost on Home."
                    },
                    fontSize = 13.sp,
                    color = palette.textSecondary
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { raw -> priceText = raw.filter { it.isDigit() || it == '.' }.take(8) },
                    label = { Text(if (isBangla) "প্রতি লিটার জ্বালানির দাম ($currencySymbol)" else "Fuel price per litre ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = SettingsCrimson,
                        unfocusedBorderColor = palette.cardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mileageText,
                    onValueChange = { raw -> mileageText = raw.filter { it.isDigit() || it == '.' }.take(8) },
                    label = { Text(if (isBangla) "প্রতি লিটারে কিলোমিটার (km/L)" else "Kilometres per litre (km/L)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = SettingsCrimson,
                        unfocusedBorderColor = palette.cardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        priceText.toDoubleOrNull()?.takeIf { it > 0.0 },
                        mileageText.toDoubleOrNull()?.takeIf { it > 0.0 }
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = SettingsCrimson)
            ) {
                Text(if (isBangla) "সংরক্ষণ" else "Save", color = Color.White)
            }
        },
        dismissButton = {
            Row {
                if (initialPrice != null || initialKmPerLitre != null) {
                    TextButton(onClick = { onSave(null, null) }) {
                        Text(if (isBangla) "রিসেট" else "Reset", color = SettingsCrimson)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(if (isBangla) "বাতিল" else "Cancel", color = palette.textSecondary)
                }
            }
        }
    )
}

@Composable
internal fun ChangePasswordDialog(
    accountEmail: String,
    gatewayUrl: String,
    isBangla: Boolean,
    onChangePassword: (currentPassword: String, newPassword: String, onResult: (Boolean, String) -> Unit) -> Unit = { _, _, cb ->
        cb(false, "Portal required")
    },
    onOpenResetInPortal: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSettingsPalette.current
    val context = LocalContext.current
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showCurrent by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isSuccessStatus by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SettingsCrimson,
        unfocusedBorderColor = palette.cardBorder,
        focusedLabelColor = SettingsCrimson,
        unfocusedLabelColor = palette.textSecondary,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedContainerColor = palette.bg,
        unfocusedContainerColor = palette.bg
    )

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = palette.cardBg,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Text(
                text = if (isBangla) "পাসওয়ার্ড পরিবর্তন করুন" else "Change Password",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (accountEmail.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.bg,
                        border = BorderStroke(1.dp, palette.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (isBangla) "অ্যাকাউন্ট" else "Account",
                                    fontSize = 11.sp,
                                    color = palette.textSecondary
                                )
                                Text(
                                    text = accountEmail,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Account", accountEmail))
                                    onShowMessage(if (isBangla) "অ্যাকাউন্ট আইডি কপি হয়েছে" else "Account ID copied")
                                }
                            ) {
                                Icon(
                                    imageVector = AppIcons.ContentCopy,
                                    contentDescription = if (isBangla) "কপি" else "Copy",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = {
                        currentPassword = it
                        statusMessage = null
                    },
                    label = {
                        Text(if (isBangla) "বর্তমান পাসওয়ার্ড" else "Current password")
                    },
                    placeholder = {
                        Text(if (isBangla) "বর্তমান পাসওয়ার্ড লিখুন" else "Enter current password")
                    },
                    singleLine = true,
                    enabled = !isSubmitting,
                    visualTransformation = if (showCurrent) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showCurrent = !showCurrent }) {
                            Icon(
                                imageVector = if (showCurrent) AppIcons.VisibilityOff else AppIcons.Visibility,
                                contentDescription = if (isBangla) "পাসওয়ার্ড দেখুন" else "Toggle password visibility",
                                tint = palette.textSecondary
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_password_current_input")
                )

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        statusMessage = null
                    },
                    label = {
                        Text(if (isBangla) "নতুন পাসওয়ার্ড" else "New password")
                    },
                    placeholder = {
                        Text(if (isBangla) "কমপক্ষে ৬ অক্ষর" else "At least 6 characters")
                    },
                    singleLine = true,
                    enabled = !isSubmitting,
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showNew = !showNew }) {
                            Icon(
                                imageVector = if (showNew) AppIcons.VisibilityOff else AppIcons.Visibility,
                                contentDescription = if (isBangla) "পাসওয়ার্ড দেখুন" else "Toggle password visibility",
                                tint = palette.textSecondary
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_password_new_input")
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        statusMessage = null
                    },
                    label = {
                        Text(if (isBangla) "নতুন পাসওয়ার্ড নিশ্চিত করুন" else "Confirm new password")
                    },
                    singleLine = true,
                    enabled = !isSubmitting,
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_password_confirm_input")
                )

                statusMessage?.let { msg ->
                    val statusTint = if (isSuccessStatus) Color(0xFF16A34A) else SettingsCrimson
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = statusTint.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, statusTint.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("change_password_status_banner")
                    ) {
                        Text(
                            text = msg,
                            fontSize = 12.5.sp,
                            color = statusTint,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }

                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenResetInPortal()
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("change_password_portal_button")
                ) {
                    Icon(
                        imageVector = AppIcons.OpenInNew,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isBangla) "অথবা সিকিউরিটি পোর্টাল খুলুন" else "Or open Security Portal",
                        color = palette.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedNew = newPassword.trim()
                    val trimmedConfirm = confirmPassword.trim()
                    when {
                        trimmedNew.length < 6 -> {
                            isSuccessStatus = false
                            statusMessage = if (isBangla) {
                                "নতুন পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।"
                            } else {
                                "New password must be at least 6 characters."
                            }
                        }
                        trimmedNew != trimmedConfirm -> {
                            isSuccessStatus = false
                            statusMessage = if (isBangla) {
                                "নতুন পাসওয়ার্ড ও কনফার্ম পাসওয়ার্ড মেলেনি।"
                            } else {
                                "New passwords do not match."
                            }
                        }
                        else -> {
                            isSubmitting = true
                            statusMessage = null
                            onChangePassword(currentPassword, trimmedNew) { success, msg ->
                                isSubmitting = false
                                isSuccessStatus = success
                                statusMessage = msg
                                if (success) {
                                    currentPassword = ""
                                    newPassword = ""
                                    confirmPassword = ""
                                }
                            }
                        }
                    }
                },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = SettingsCrimson),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("change_password_submit_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (isBangla) {
                        if (isSubmitting) "আপডেট হচ্ছে..." else "পাসওয়ার্ড আপডেট করুন"
                    } else {
                        if (isSubmitting) "Updating..." else "Update Password"
                    },
                    color = Color.White
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(if (isBangla) "বন্ধ করুন" else "Close", color = palette.textSecondary)
            }
        }
    )
}

@Composable
internal fun AdminPanelDialog(
    preferences: PortalPreferences,
    isBangla: Boolean,
    onVerifyPin: (String) -> Boolean,
    onSetPin: (newPin: String, currentPin: String?, onResult: (Boolean, String) -> Unit) -> Unit,
    onUpdateSupportNumber: (String, (Boolean, String) -> Unit) -> Unit,
    onResetSupportNumber: ((Boolean, String) -> Unit) -> Unit,
    googleEmail: String? = null,
    onGoogleSignIn: () -> Unit = {},
    onUpdateHeadline: (text: String, enabled: Boolean, onResult: (Boolean, String) -> Unit) -> Unit = { _, _, cb ->
        cb(true, if (isBangla) "হেডলাইন আপডেট হয়েছে" else "Headline updated")
    },
    onClearHeadline: (onResult: (Boolean, String) -> Unit) -> Unit = { cb ->
        cb(true, if (isBangla) "হেডলাইন বন্ধ করা হয়েছে" else "Headline cleared")
    },
    onDismiss: () -> Unit
) {
    val palette = LocalSettingsPalette.current
    var isUnlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var setupPin by remember { mutableStateOf("") }
    var setupPinConfirm by remember { mutableStateOf("") }
    var supportInput by remember(preferences.supportContactNumber) {
        mutableStateOf(preferences.supportContactNumber)
    }
    var headlineInput by remember(preferences.adminHeadlineText) {
        mutableStateOf(preferences.adminHeadlineText)
    }
    var headlineEnabledInput by remember(preferences.adminHeadlineEnabled) {
        mutableStateOf(preferences.adminHeadlineEnabled)
    }
    var showChangePinSection by remember { mutableStateOf(false) }
    var currentPinForChange by remember { mutableStateOf("") }
    var newPinForChange by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsSuccess by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SettingsCrimson,
        unfocusedBorderColor = palette.cardBorder,
        focusedLabelColor = SettingsCrimson,
        unfocusedLabelColor = palette.textSecondary,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedContainerColor = palette.bg,
        unfocusedContainerColor = palette.bg
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBg,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Shield,
                    contentDescription = null,
                    tint = SettingsCrimson,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (isBangla) "অ্যাডমিন প্যানেল" else "Admin Panel",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when {
                    !preferences.hasAdminPin && !isUnlocked -> {
                        Text(
                            text = if (isBangla) {
                                "প্রথমবার অ্যাডমিন প্যানেল সুরক্ষিত রাখতে একটি অ্যাডমিন পিন সেট করুন। এরপর সাপোর্ট কন্টাক্ট নম্বর পরিবর্তন করতে পারবেন।"
                            } else {
                                "Set a local Admin PIN to protect Support Contact settings. Once created, you can update the app support number anytime."
                            },
                            fontSize = 13.sp,
                            color = palette.textSecondary
                        )
                        OutlinedTextField(
                            value = setupPin,
                            onValueChange = {
                                setupPin = it
                                statusText = null
                            },
                            label = { Text(if (isBangla) "নতুন অ্যাডমিন পিন (৪-১২ অক্ষর)" else "New Admin PIN (4-12 chars)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_pin_setup_input")
                        )
                        OutlinedTextField(
                            value = setupPinConfirm,
                            onValueChange = {
                                setupPinConfirm = it
                                statusText = null
                            },
                            label = { Text(if (isBangla) "পিন নিশ্চিত করুন" else "Confirm Admin PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_pin_setup_confirm_input")
                        )
                    }

                    !isUnlocked -> {
                        Text(
                            text = if (isBangla) {
                                "সাপোর্ট কন্টাক্ট নম্বর পরিবর্তন করতে অ্যাডমিন পিন দিন।"
                            } else {
                                "Enter your Admin PIN to manage the app Support Contact number."
                            },
                            fontSize = 13.sp,
                            color = palette.textSecondary
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                pinInput = it
                                statusText = null
                            },
                            label = { Text(if (isBangla) "অ্যাডমিন পিন" else "Admin PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_pin_unlock_input")
                        )
                    }

                    else -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.bg,
                            border = BorderStroke(1.dp, palette.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.NotificationsActive,
                                            contentDescription = null,
                                            tint = SettingsCrimson,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (isBangla) "হোমপেজ হেডলাইন নোটিশ" else "Homepage Headline Notice",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = palette.textPrimary
                                        )
                                        val isLive = headlineEnabledInput && headlineInput.isNotBlank()
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (isLive) Color(0xFF16A34A).copy(alpha = 0.14f)
                                            else palette.textSecondary.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = if (isLive) {
                                                    if (isBangla) "চালু" else "LIVE"
                                                } else {
                                                    if (isBangla) "বন্ধ" else "OFF"
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isLive) Color(0xFF16A34A) else palette.textSecondary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = headlineEnabledInput,
                                        onCheckedChange = { checked ->
                                            headlineEnabledInput = checked
                                            statusText = null
                                            if (!checked) {
                                                onUpdateHeadline(headlineInput, false) { ok, msg ->
                                                    statusIsSuccess = ok
                                                    statusText = msg
                                                }
                                            } else if (headlineInput.isNotBlank()) {
                                                onUpdateHeadline(headlineInput, true) { ok, msg ->
                                                    statusIsSuccess = ok
                                                    statusText = msg
                                                }
                                            }
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = SettingsCrimson
                                        ),
                                        modifier = Modifier.testTag("admin_headline_enabled_switch")
                                    )
                                }

                                if (!googleEmail.isNullOrBlank()) {
                                    Text(
                                        text = if (isBangla) {
                                            "ক্লাউড ব্রডকাস্ট সক্রিয় ($googleEmail) • সকল ইউজারের আইডিতে দেখাবে"
                                        } else {
                                            "Cloud broadcast active ($googleEmail) • Syncs to all user IDs"
                                        },
                                        fontSize = 11.sp,
                                        color = Color(0xFF16A34A)
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = SettingsAmberGold.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, SettingsAmberGold.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = if (isBangla) {
                                                    "সব ইউজারের আইডিতে পাঠাতে Google সাইন-ইন করুন"
                                                } else {
                                                    "Sign in with Google to broadcast to all user IDs"
                                                },
                                                fontSize = 11.sp,
                                                color = SettingsAmberGold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = onGoogleSignIn,
                                                modifier = Modifier.testTag("admin_headline_google_signin_btn")
                                            ) {
                                                Text(
                                                    text = if (isBangla) "সাইন-ইন" else "Sign in",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = SettingsCrimson
                                                )
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = headlineInput,
                                    onValueChange = {
                                        if (it.length <= 300) {
                                            headlineInput = it
                                            statusText = null
                                        }
                                    },
                                    label = {
                                        Text(
                                            if (isBangla) "হেডলাইন / সার্ভার মেইনট্যানেন্স মেসেজ"
                                            else "Headline / Maintenance Message"
                                        )
                                    },
                                    placeholder = {
                                        Text(
                                            if (isBangla) "যেমন: আজ রাত ১২টা থেকে ১টা পর্যন্ত সার্ভার মেইনট্যানেন্স চলবে।"
                                            else "e.g. Server maintenance tonight 12:00 AM - 1:00 AM."
                                        )
                                    },
                                    supportingText = {
                                        Text("${headlineInput.length}/300 • ${if (isBangla) "স্লাইডারের ঠিক উপরে দেখাবে" else "Shown right above the slider"}")
                                    },
                                    minLines = 2,
                                    maxLines = 4,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_headline_input")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            headlineInput = ""
                                            headlineEnabledInput = false
                                            onClearHeadline { ok, msg ->
                                                statusIsSuccess = ok
                                                statusText = msg
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, palette.cardBorder),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("admin_headline_clear_button")
                                    ) {
                                        Text(
                                            text = if (isBangla) "বন্ধ / মুছুন" else "Hide / Clear",
                                            color = palette.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            if (headlineInput.trim().isEmpty()) {
                                                statusIsSuccess = false
                                                statusText = if (isBangla) {
                                                    "হেডলাইন চালু করতে আগে মেসেজ লিখুন।"
                                                } else {
                                                    "Enter a message before publishing the headline."
                                                }
                                            } else {
                                                headlineEnabledInput = true
                                                onUpdateHeadline(headlineInput, true) { ok, msg ->
                                                    statusIsSuccess = ok
                                                    statusText = msg
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = SettingsCrimson),
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("admin_headline_save_button")
                                    ) {
                                        Text(
                                            text = if (isBangla) "হেডলাইন পাবলিশ" else "Publish Headline",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = palette.divider)

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.bg,
                            border = BorderStroke(1.dp, palette.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isBangla) "বর্তমান সাপোর্ট নম্বর" else "Active Support Number",
                                    fontSize = 11.sp,
                                    color = palette.textSecondary
                                )
                                Text(
                                    text = preferences.supportContactNumber,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = palette.textPrimary
                                )
                            }
                        }

                        OutlinedTextField(
                            value = supportInput,
                            onValueChange = {
                                supportInput = it
                                statusText = null
                            },
                            label = {
                                Text(if (isBangla) "সাপোর্ট / হোয়াটসঅ্যাপ নম্বর" else "Support / WhatsApp Number")
                            },
                            placeholder = { Text(DEFAULT_SUPPORT_CONTACT_LOCAL) },
                            supportingText = {
                                Text(
                                    if (isBangla) {
                                        "লাইভ সাপোর্ট ও প্রতিটি গাড়ির সাপোর্ট শিট এই নম্বর ব্যবহার করবে।"
                                    } else {
                                        "Used across Live Support and every Vehicle Support sheet."
                                    }
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_support_phone_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onResetSupportNumber { ok, msg ->
                                        statusIsSuccess = ok
                                        statusText = msg
                                        if (ok) {
                                            supportInput = DEFAULT_SUPPORT_CONTACT_LOCAL
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, palette.cardBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("admin_reset_support_button")
                            ) {
                                Text(
                                    text = if (isBangla) "ডিফল্ট রিসেট" else "Reset Default",
                                    color = palette.textSecondary,
                                    fontSize = 12.5.sp
                                )
                            }
                            OutlinedButton(
                                onClick = { showChangePinSection = !showChangePinSection },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, palette.cardBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("admin_toggle_pin_change_button")
                            ) {
                                Text(
                                    text = if (isBangla) "পিন বদলান" else "Change PIN",
                                    color = palette.textPrimary,
                                    fontSize = 12.5.sp
                                )
                            }
                        }

                        if (showChangePinSection) {
                            HorizontalDivider(color = palette.divider)
                            OutlinedTextField(
                                value = currentPinForChange,
                                onValueChange = { currentPinForChange = it },
                                label = { Text(if (isBangla) "বর্তমান পিন" else "Current PIN") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = newPinForChange,
                                onValueChange = { newPinForChange = it },
                                label = { Text(if (isBangla) "নতুন পিন (৪-১২ অক্ষর)" else "New PIN (4-12 chars)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    onSetPin(newPinForChange, currentPinForChange) { ok, msg ->
                                        statusIsSuccess = ok
                                        statusText = msg
                                        if (ok) {
                                            currentPinForChange = ""
                                            newPinForChange = ""
                                            showChangePinSection = false
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(if (isBangla) "নতুন পিন সেভ করুন" else "Update Admin PIN", color = Color.White)
                            }
                        }
                    }
                }

                statusText?.let { msg ->
                    val tint = if (statusIsSuccess) Color(0xFF16A34A) else SettingsCrimson
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tint.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_panel_status_banner")
                    ) {
                        Text(
                            text = msg,
                            fontSize = 12.5.sp,
                            color = tint,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            when {
                !preferences.hasAdminPin && !isUnlocked -> {
                    Button(
                        onClick = {
                            if (setupPin.trim() != setupPinConfirm.trim()) {
                                statusIsSuccess = false
                                statusText = if (isBangla) "দুটি পিন মেলেনি।" else "PINs do not match."
                            } else {
                                onSetPin(setupPin, null) { ok, msg ->
                                    statusIsSuccess = ok
                                    statusText = msg
                                    if (ok) {
                                        isUnlocked = true
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SettingsCrimson),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("admin_pin_save_button")
                    ) {
                        Text(if (isBangla) "পিন সেট করুন" else "Set Admin PIN", color = Color.White)
                    }
                }

                !isUnlocked -> {
                    Button(
                        onClick = {
                            if (onVerifyPin(pinInput)) {
                                isUnlocked = true
                                pinInput = ""
                                statusText = null
                            } else {
                                statusIsSuccess = false
                                statusText = if (isBangla) "অ্যাডমিন পিন সঠিক নয়।" else "Incorrect Admin PIN."
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SettingsCrimson),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("admin_pin_unlock_button")
                    ) {
                        Text(if (isBangla) "আনলক করুন" else "Unlock", color = Color.White)
                    }
                }

                else -> {
                    Button(
                        onClick = {
                            if (normalizeSupportContactNumber(supportInput) == null) {
                                statusIsSuccess = false
                                statusText = if (isBangla) {
                                    "সঠিক মোবাইল নম্বর লিখুন (যেমন: 017XXXXXXXX)।"
                                } else {
                                    "Enter a valid phone number (e.g. 017XXXXXXXX)."
                                }
                            } else {
                                onUpdateSupportNumber(supportInput) { ok, msg ->
                                    statusIsSuccess = ok
                                    statusText = msg
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SettingsCrimson),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("admin_save_support_button")
                    ) {
                        Text(if (isBangla) "নম্বর সেভ করুন" else "Save Number", color = Color.White)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(if (isBangla) "বন্ধ করুন" else "Close", color = palette.textSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PortalBrowserPreferencesSheet(
    preferences: PortalPreferences,
    isBangla: Boolean,
    onSetDesktopMode: (Boolean) -> Unit,
    onSetPersistentCookies: (Boolean) -> Unit,
    onSetFullscreenPortal: (Boolean) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onOpenWebPortal: () -> Unit,
    onClearCacheAndCookies: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val palette = LocalSettingsPalette.current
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
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isBangla) "পোর্টাল ব্রাউজার ও ক্যাশ" else "Portal Browser & Cache",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = palette.textPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = if (isBangla) "বন্ধ করুন" else "Close",
                        tint = palette.textSecondary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.bg,
                border = BorderStroke(1.dp, palette.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    PortalSwitchRow(
                        title = if (isBangla) "ডেস্কটপ মোড" else stringResource(R.string.settings_pref_desktop),
                        subtitle = if (isBangla) "ফোনের বদলে সম্পূর্ণ ওয়েব ড্যাশবোর্ড লোড করুন" else stringResource(R.string.settings_pref_desktop_desc),
                        checked = preferences.desktopMode,
                        onCheckedChange = onSetDesktopMode,
                        testTag = "pref_desktop_switch"
                    )
                    HorizontalDivider(color = palette.divider)
                    PortalSwitchRow(
                        title = if (isBangla) "সেশন ও কুকি সংরক্ষণ" else stringResource(R.string.settings_pref_cookies),
                        subtitle = if (isBangla) "সার্ভার ওয়েব পোর্টালে লগইন অবস্থা ধরে রাখুন" else stringResource(R.string.settings_pref_cookies_desc),
                        checked = preferences.persistentCookies,
                        onCheckedChange = onSetPersistentCookies,
                        testTag = "pref_cookies_switch"
                    )
                    HorizontalDivider(color = palette.divider)
                    PortalSwitchRow(
                        title = if (isBangla) "ফুলস্ক্রিন পোর্টাল" else stringResource(R.string.settings_pref_fullscreen),
                        subtitle = if (isBangla) "সার্ভার পোর্টাল ব্রাউজার ফুলস্ক্রিনে দেখান" else stringResource(R.string.settings_pref_fullscreen_desc),
                        checked = preferences.fullscreenPortal,
                        onCheckedChange = onSetFullscreenPortal,
                        testTag = "pref_fullscreen_switch"
                    )
                    HorizontalDivider(color = palette.divider)
                    PortalSwitchRow(
                        title = if (isBangla) "স্ক্রিন চালু রাখুন" else stringResource(R.string.settings_pref_keep_screen_on),
                        subtitle = if (isBangla) "ম্যাপ দেখার সময় ডিসপ্লে চালু থাকবে" else stringResource(R.string.settings_pref_keep_screen_on_desc),
                        checked = preferences.keepScreenOn,
                        onCheckedChange = onSetKeepScreenOn,
                        testTag = "pref_keep_screen_on_switch"
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onClearCacheAndCookies,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SettingsCrimson.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("clear_cache_button")
                ) {
                    Text(
                        text = if (isBangla) "ক্যাশ ও কুকি মুছুন" else stringResource(R.string.settings_clear_cache),
                        color = SettingsCrimson,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onOpenWebPortal,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SettingsCrimson),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = if (isBangla) "ওয়েব পোর্টাল" else "Open Portal",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun PortalSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val palette = LocalSettingsPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp,
                color = palette.textPrimary
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = palette.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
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
internal fun SingleChoiceSettingsDialog(
    title: String,
    options: List<String>,
    selectedOption: String,
    labelForOption: (String) -> String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    tagForOption: (String) -> String = { "" },
    cancelLabel: String = "Cancel"
) {
    val palette = LocalSettingsPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBg,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Text(
                text = title,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { option ->
                    val selected = option.equals(selectedOption, ignoreCase = true)
                    val optTag = tagForOption(option)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(option) }
                            .then(if (optTag.isNotBlank()) Modifier.testTag(optTag) else Modifier)
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelect(option) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = SettingsCrimson,
                                unselectedColor = palette.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = labelForOption(option),
                            color = palette.textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = SettingsCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelLabel, color = palette.textSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PerformanceDiagnosticsSheet(
    snapshot: PerformanceSnapshot,
    crashLogs: List<CrashLogEntry>,
    isBangla: Boolean,
    onRefresh: () -> Unit,
    onClearLogs: () -> Unit,
    onBuildReportText: () -> String,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val palette = LocalSettingsPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val logFmt = remember { SimpleDateFormat("dd MMM, hh:mm:ss a", Locale.US) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBg,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBangla) "পারফরম্যান্স ও ক্র্যাশ ডায়াগনস্টিকস" else "Performance & Crash Diagnostics",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = palette.textPrimary
                    )
                    Text(
                        text = if (isBangla) "রিয়েল-টাইম অ্যাপ গতি, মেমোরি ও এরর লগ" else "Live startup, memory, API latency & crash logs",
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = if (isBangla) "বন্ধ করুন" else "Close",
                        tint = palette.textSecondary
                    )
                }
            }

            // Network & Fleet Live Status Banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (snapshot.isWeakNetwork) {
                    SettingsAmberGold.copy(alpha = 0.14f)
                } else {
                    SettingsEmeraldGreen.copy(alpha = 0.12f)
                },
                border = BorderStroke(
                    1.dp,
                    if (snapshot.isWeakNetwork) SettingsAmberGold.copy(alpha = 0.45f)
                    else SettingsEmeraldGreen.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (snapshot.isWeakNetwork) SettingsAmberGold else SettingsEmeraldGreen)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (snapshot.isWeakNetwork) {
                                if (isBangla) "দুর্বল নেটওয়ার্ক — অ্যাডাপ্টিভ ব্যাকঅফ সক্রিয় (${snapshot.backoffDelayMs} ms)"
                                else "Weak Network — Adaptive Backoff (${snapshot.backoffDelayMs} ms)"
                            } else {
                                if (isBangla) "নেটওয়ার্ক ও লাইভ সিঙ্ক স্থিতিশীল"
                                else "Network & Live Sync Healthy"
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = palette.textPrimary
                        )
                        Text(
                            text = if (isBangla) {
                                "ট্র্যাকড গাড়ি: ${snapshot.trackedVehicleCount} (${snapshot.movingVehicleCount} চলমান) • স্ক্রিন: ${snapshot.activeScreen}"
                            } else {
                                "Tracked: ${snapshot.trackedVehicleCount} vehicles (${snapshot.movingVehicleCount} moving) • Screen: ${snapshot.activeScreen}"
                            },
                            fontSize = 11.5.sp,
                            color = palette.textSecondary
                        )
                    }
                }
            }

            // Metrics Grid (2 columns)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiagnosticMetricCard(
                        label = if (isBangla) "কোল্ড স্টার্ট" else "Cold Start",
                        value = if (snapshot.coldStartDurationMs > 0L) "${snapshot.coldStartDurationMs} ms" else "—",
                        sub = if (snapshot.initialFleetLoadMs > 0L) {
                            if (isBangla) "ফ্লিট ${snapshot.initialFleetLoadMs} ms" else "Fleet ${snapshot.initialFleetLoadMs} ms"
                        } else {
                            if (isBangla) "প্রস্তুত" else "Ready"
                        },
                        modifier = Modifier.weight(1f)
                    )
                    DiagnosticMetricCard(
                        label = if (isBangla) "হিপ র‍্যাম (RAM)" else "Heap RAM",
                        value = "${snapshot.heapUsedMb} / ${snapshot.heapMaxMb} MB",
                        sub = if (isBangla) "স্লো ফ্রেম: ${snapshot.slowFrameCount}" else "Slow frames: ${snapshot.slowFrameCount}",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiagnosticMetricCard(
                        label = if (isBangla) "সার্ভার API গতি" else "API Latency",
                        value = "${snapshot.avgApiLatencyMs} ms",
                        sub = if (isBangla) {
                            "শেষ ${snapshot.lastApiLatencyMs} ms • কল ${snapshot.totalApiCalls}"
                        } else {
                            "Last ${snapshot.lastApiLatencyMs} ms • Calls ${snapshot.totalApiCalls}"
                        },
                        modifier = Modifier.weight(1f)
                    )
                    DiagnosticMetricCard(
                        label = if (isBangla) "ক্যাশ ও ডি-ডুপ" else "Cache & Dedup",
                        value = if (isBangla) {
                            "${snapshot.cacheHits + snapshot.coalescedCallsSaved} সংরক্ষিত"
                        } else {
                            "${snapshot.cacheHits + snapshot.coalescedCallsSaved} saved"
                        },
                        sub = if (isBangla) {
                            "ক্যাশ ${snapshot.cacheHits} • ব্যর্থ ${snapshot.failedApiCalls}"
                        } else {
                            "Cache ${snapshot.cacheHits} • Fail ${snapshot.failedApiCalls}"
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Crash & Error Logs Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isBangla) "ক্র্যাশ ও এরর লগ (${crashLogs.size})" else "Crash & Error Logs (${crashLogs.size})",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = palette.textPrimary
                )
                if (crashLogs.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            onClearLogs()
                            onShowMessage(if (isBangla) "ডায়াগনস্টিক লগ মুছে ফেলা হয়েছে" else "Diagnostic logs cleared")
                        },
                        modifier = Modifier.testTag("clear_crash_logs_button")
                    ) {
                        Text(
                            text = if (isBangla) "সব মুছুন" else "Clear Logs",
                            color = SettingsCrimson,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }

            if (crashLogs.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.bg,
                    border = BorderStroke(1.dp, palette.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.CheckCircleOutline,
                            contentDescription = null,
                            tint = SettingsEmeraldGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isBangla) "কোনো ক্র্যাশ বা মারাত্মক এরর পাওয়া যায়নি।" else "No crashes or unhandled errors recorded.",
                            fontSize = 13.sp,
                            color = palette.textSecondary
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    crashLogs.take(8).forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.bg,
                            border = BorderStroke(
                                1.dp,
                                if (entry.isFatal) SettingsCrimson.copy(alpha = 0.45f) else palette.cardBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (entry.isFatal) {
                                            if (isBangla) "গুরুতর ক্র্যাশ" else "FATAL CRASH"
                                        } else {
                                            if (isBangla) "সাধারণ এরর" else "NON-FATAL"
                                        },
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (entry.isFatal) SettingsCrimson else SettingsAmberGold
                                    )
                                    Text(
                                        text = "${logFmt.format(Date(entry.timestampMillis))} • ${entry.memorySummary}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        color = palette.textSecondary
                                    )
                                }
                                Text(
                                    text = "${entry.source} (${entry.screenContext}): ${entry.message}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary
                                )
                                if (entry.stackTrace.isNotBlank()) {
                                    Text(
                                        text = entry.stackTrace.lines().take(3).joinToString("\n"),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = palette.textSecondary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onRefresh()
                        onShowMessage(if (isBangla) "রিফ্রেশ সম্পন্ন" else "Metrics refreshed")
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("refresh_diagnostics_button")
                ) {
                    Text(
                        text = if (isBangla) "রিফ্রেশ" else "Refresh",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Button(
                    onClick = {
                        val report = onBuildReportText()
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("VIP GPS Diagnostics", report))
                        onShowMessage(if (isBangla) "ডায়াগনস্টিক রিপোর্ট কপি হয়েছে" else "Diagnostics report copied")
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SettingsCrimson),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("copy_diagnostics_button")
                ) {
                    Icon(
                        imageVector = AppIcons.ContentCopy,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isBangla) "রিপোর্ট কপি" else "Copy Report",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticMetricCard(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalSettingsPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.bg,
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                color = palette.textSecondary
            )
            Text(
                text = value,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                fontSize = 10.5.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OwnerSliderAndHeadlineSheet(
    preferences: PortalPreferences,
    isBangla: Boolean,
    googleEmail: String? = null,
    onGoogleSignIn: () -> Unit = {},
    onUpdateSliderImages: (slides: List<String>, onResult: (Boolean, String) -> Unit) -> Unit,
    onResetSliderImages: (onResult: (Boolean, String) -> Unit) -> Unit,
    onUpdateHeadline: (text: String, enabled: Boolean, onResult: (Boolean, String) -> Unit) -> Unit,
    onClearHeadline: (onResult: (Boolean, String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val palette = LocalSettingsPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var slideSlots by remember(preferences.customSliderImages) {
        mutableStateOf(normalizeCustomSliderSlots(preferences.customSliderImages))
    }
    var urlExpandedSlot by remember { mutableIntStateOf(-1) }
    var pendingPickSlot by rememberSaveable { mutableIntStateOf(-1) }
    var lastDeniedSlot by rememberSaveable { mutableIntStateOf(-1) }
    var isProcessingImage by remember { mutableStateOf(false) }

    var headlineInput by remember(preferences.adminHeadlineText) {
        mutableStateOf(preferences.adminHeadlineText)
    }
    var headlineEnabledInput by remember(preferences.adminHeadlineEnabled) {
        mutableStateOf(preferences.adminHeadlineEnabled)
    }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsSuccess by remember { mutableStateOf(false) }

    val defaultBannerDrawables = remember {
        listOf(
            R.drawable.img_gps_banner_live_tracking,
            R.drawable.img_gps_banner_engine_lock,
            R.drawable.img_gps_banner_fleet_analytics
        )
    }

    fun processPickedImageUri(pickedUri: Uri?, slot: Int) {
        if (pickedUri == null || slot !in 0 until OWNER_SLIDER_SLOT_COUNT) return
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                pickedUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        isProcessingImage = true
        lastDeniedSlot = -1
        statusText = null
        scope.launch {
            val encoded = encodePickedBannerToDataUri(context, pickedUri)
            isProcessingImage = false
            encoded.onSuccess { dataUri ->
                val next = slideSlots.toMutableList()
                next[slot] = dataUri
                slideSlots = next
                statusIsSuccess = true
                statusText = if (isBangla) {
                    "স্লাইড ${slot + 1}-এর ছবি প্রস্তুত হয়েছে — সেভ করতে 'স্লাইডার সেভ করুন' চাপুন।"
                } else {
                    "Slide ${slot + 1} image ready — tap 'Save Slider' to publish."
                }
            }.onFailure { err ->
                statusIsSuccess = false
                val isPermissionFailure = err is SecurityException ||
                    err.message?.contains("permission", ignoreCase = true) == true
                if (isPermissionFailure) {
                    lastDeniedSlot = slot
                    statusText = if (isBangla) {
                        "গ্যালারি অ্যাপ থেকে ছবিতে পার্মিশন পাওয়া যায়নি — নিচের 'ফাইল থেকে নিন' দিয়ে ছবি বাছুন।"
                    } else {
                        "Gallery denied access to that file — tap 'Pick via Files' below."
                    }
                } else {
                    statusText = if (isBangla) {
                        "ছবি প্রসেস করা যায়নি: ${err.localizedMessage ?: "অন্য ছবি দিন"}"
                    } else {
                        "Could not prepare image: ${err.localizedMessage ?: "Try another photo"}"
                    }
                }
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        val slot = pendingPickSlot
        pendingPickSlot = -1
        processPickedImageUri(pickedUri, slot)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { pickedUri ->
        val slot = pendingPickSlot
        pendingPickSlot = -1
        processPickedImageUri(pickedUri, slot)
    }

    fun launchDocumentPickerForSlot(slot: Int) {
        pendingPickSlot = slot
        runCatching {
            openDocumentLauncher.launch(arrayOf("image/*"))
        }.onFailure { err ->
            pendingPickSlot = -1
            statusIsSuccess = false
            statusText = if (isBangla) {
                "ফাইল পিকার খোলা যায়নি: ${err.localizedMessage ?: "আবার চেষ্টা করুন"}"
            } else {
                "Could not open file picker: ${err.localizedMessage ?: "Try again"}"
            }
        }
    }

    fun launchGalleryPickerForSlot(slot: Int) {
        pendingPickSlot = slot
        val pickerAvailable = runCatching {
            ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)
        }.getOrDefault(false)
        if (!pickerAvailable) {
            launchDocumentPickerForSlot(slot)
            return
        }
        runCatching {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }.onFailure {
            launchDocumentPickerForSlot(slot)
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SettingsCrimson,
        unfocusedBorderColor = palette.cardBorder,
        focusedLabelColor = SettingsCrimson,
        unfocusedLabelColor = palette.textSecondary,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedContainerColor = palette.cardBg,
        unfocusedContainerColor = palette.cardBg
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBg,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
                .testTag("owner_slider_headline_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isBangla) "স্লাইডার ও হেডলাইন সেটিংস" else "Slider & Headline Setup",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = palette.textPrimary
                        )
                        Surface(
                            shape = CircleShape,
                            color = SettingsCrimson.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, SettingsCrimson.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "OWNER",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = SettingsCrimson,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    val ownerIdLabel = preferences.savedEmail.trim().ifBlank { MAIN_OWNER_PHONE_LOCAL }
                    Text(
                        text = if (isBangla) {
                            "মালিকের আইডি ($ownerIdLabel) • হোমপেজ স্লাইডার ছবি ও হেডলাইন পরিবর্তন করুন"
                        } else {
                            "Owner ($ownerIdLabel) • Customize homepage banners & headline"
                        },
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("owner_editor_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = if (isBangla) "বন্ধ করুন" else "Close",
                        tint = palette.textSecondary
                    )
                }
            }

            if (!googleEmail.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SettingsEmeraldGreen.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, SettingsEmeraldGreen.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isBangla) {
                            "ক্লাউড সিঙ্ক সক্রিয় ($googleEmail) • সকল ইউজারের অ্যাপে অটো আপডেট হবে"
                        } else {
                            "Cloud sync active ($googleEmail) • Updates sync live to all users"
                        },
                        fontSize = 12.sp,
                        color = SettingsEmeraldGreen,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SettingsAmberGold.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, SettingsAmberGold.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isBangla) {
                                "সব ইউজারের আইডিতে স্লাইডার ও হেডলাইন পাঠাতে Google সাইন-ইন করুন"
                            } else {
                                "Sign in with Google to broadcast changes to all user accounts"
                            },
                            fontSize = 11.5.sp,
                            color = SettingsAmberGold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onGoogleSignIn,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("owner_editor_google_signin_btn")
                        ) {
                            Text(
                                text = if (isBangla) "সাইন-ইন" else "Sign in",
                                fontWeight = FontWeight.Bold,
                                color = SettingsCrimson
                            )
                        }
                    }
                }
            }

            statusText?.let { msg ->
                val tint = if (statusIsSuccess) SettingsEmeraldGreen else SettingsCrimson
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tint.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_editor_status_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = msg,
                            fontSize = 12.5.sp,
                            color = tint
                        )
                        if (lastDeniedSlot in 0 until OWNER_SLIDER_SLOT_COUNT && !statusIsSuccess) {
                            OutlinedButton(
                                onClick = { launchDocumentPickerForSlot(lastDeniedSlot) },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, SettingsCrimson),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 40.dp)
                                    .testTag("owner_editor_fallback_files_btn")
                            ) {
                                Text(
                                    text = if (isBangla) "ফাইল থেকে ছবি বাছুন" else "Pick via Files",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SettingsCrimson
                                )
                            }
                        }
                    }
                }
            }

            // SECTION 1: HOMEPAGE SLIDER IMAGES
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.bg,
                border = BorderStroke(1.dp, palette.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isBangla) "হোমপেজ স্লাইডার ছবি" else "Homepage Slider Images",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                color = palette.textPrimary
                            )
                            Text(
                                text = if (isBangla) {
                                    "গ্যালারি থেকে ছবি বাছুন অথবা https:// ইমেজ লিংক দিন (৪টি স্লাইড)"
                                } else {
                                    "Pick gallery photos or paste https:// image URLs (up to 4 slides)"
                                },
                                fontSize = 11.5.sp,
                                color = palette.textSecondary
                            )
                        }
                        if (isProcessingImage) {
                            CircularProgressIndicator(
                                color = SettingsCrimson,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    slideSlots.forEachIndexed { index, rawSource ->
                        val isCustom = rawSource.isNotBlank()
                        val customBitmap = rememberCustomBannerImageBitmap(rawSource)
                        val defaultRes = defaultBannerDrawables.getOrNull(index)

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.cardBg,
                            border = BorderStroke(
                                1.dp,
                                if (isCustom) SettingsCrimson.copy(alpha = 0.45f) else palette.cardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("owner_slide_card_$index")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                        Text(
                                            text = if (isBangla) "স্লাইড ${index + 1}" else "Slide ${index + 1}",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.5.sp,
                                            color = palette.textPrimary
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (isCustom) SettingsCrimson.copy(alpha = 0.14f)
                                            else palette.textSecondary.copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                text = when {
                                                    isCustom -> if (isBangla) "কাস্টম ছবি" else "CUSTOM"
                                                    defaultRes != null -> if (isBangla) "ডিফল্ট ব্যানার" else "DEFAULT"
                                                    else -> if (isBangla) "ঐচ্ছিক" else "OPTIONAL"
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isCustom) SettingsCrimson else palette.textSecondary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (isCustom) {
                                        TextButton(
                                            onClick = {
                                                val next = slideSlots.toMutableList()
                                                next[index] = ""
                                                slideSlots = next
                                                if (urlExpandedSlot == index) urlExpandedSlot = -1
                                            },
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 40.dp)
                                                .testTag("owner_slide_clear_$index")
                                        ) {
                                            Text(
                                                text = if (isBangla) "মুছুন" else "Clear",
                                                fontSize = 12.sp,
                                                color = SettingsCrimson
                                            )
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(88.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF0E1726)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        customBitmap != null -> {
                                            Image(
                                                bitmap = customBitmap,
                                                contentDescription = if (isBangla) "স্লাইড ${index + 1} ছবি" else "Slide ${index + 1} image",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .testTag("owner_slide_preview_custom_$index")
                                            )
                                        }
                                        isCustom -> {
                                            Text(
                                                text = if (isBangla) "ছবি লোড হচ্ছে / লিংক সেট করা হয়েছে" else "Image URL configured",
                                                fontSize = 12.sp,
                                                color = Color(0xFFCBD5E1),
                                                modifier = Modifier.padding(horizontal = 12.dp)
                                            )
                                        }
                                        defaultRes != null -> {
                                            Image(
                                                painter = painterResource(id = defaultRes),
                                                contentDescription = if (isBangla) "ডিফল্ট স্লাইড ${index + 1}" else "Default slide ${index + 1}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .alpha(0.75f)
                                            )
                                        }
                                        else -> {
                                            Text(
                                                text = if (isBangla) "৪র্থ ব্যানার যোগ করতে ছবি বাছুন" else "Pick an image to add a 4th banner",
                                                fontSize = 12.sp,
                                                color = Color(0xFF94A3B8)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { launchGalleryPickerForSlot(index) },
                                        enabled = !isProcessingImage,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, SettingsCrimson.copy(alpha = 0.55f)),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1.1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("owner_slide_pick_$index")
                                    ) {
                                        Text(
                                            text = if (isBangla) "গ্যালারি" else "Gallery",
                                            color = SettingsCrimson,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { launchDocumentPickerForSlot(index) },
                                        enabled = !isProcessingImage,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, SettingsCrimson.copy(alpha = 0.35f)),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("owner_slide_doc_pick_$index")
                                    ) {
                                        Text(
                                            text = if (isBangla) "ফাইল" else "Files",
                                            color = SettingsCrimson,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            urlExpandedSlot = if (urlExpandedSlot == index) -1 else index
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, palette.cardBorder),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("owner_slide_url_toggle_$index")
                                    ) {
                                        Text(
                                            text = if (isBangla) "লিংক" else "URL",
                                            color = palette.textPrimary,
                                            fontSize = 12.sp,
                                            maxLines = 1
                                        )
                                    }
                                }

                                if (urlExpandedSlot == index) {
                                    val displayedUrl = if (rawSource.startsWith("data:image/")) "" else rawSource
                                    OutlinedTextField(
                                        value = displayedUrl,
                                        onValueChange = { typed ->
                                            val next = slideSlots.toMutableList()
                                            next[index] = typed.trim()
                                            slideSlots = next
                                            statusText = null
                                        },
                                        label = {
                                            Text(if (isBangla) "ছবির https:// লিংক" else "Image https:// URL")
                                        },
                                        placeholder = { Text("https://example.com/banner.jpg") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        colors = fieldColors,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("owner_slide_url_input_$index")
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                slideSlots = defaultCustomSliderSlots()
                                urlExpandedSlot = -1
                                onResetSliderImages { ok, msg ->
                                    statusIsSuccess = ok
                                    statusText = msg
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, palette.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("owner_slider_reset_btn")
                        ) {
                            Text(
                                text = if (isBangla) "ডিফল্ট রিসেট" else "Reset Default",
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Button(
                            onClick = {
                                val invalidIdx = slideSlots.indexOfFirst { !isValidSliderImageSource(it) }
                                if (invalidIdx >= 0) {
                                    statusIsSuccess = false
                                    statusText = if (isBangla) {
                                        "স্লাইড ${invalidIdx + 1}-এর লিংক অবশ্যই https:// দিয়ে শুরু হতে হবে।"
                                    } else {
                                        "Slide ${invalidIdx + 1} URL must start with https://"
                                    }
                                } else {
                                    onUpdateSliderImages(slideSlots) { ok, msg ->
                                        statusIsSuccess = ok
                                        statusText = msg
                                    }
                                }
                            },
                            enabled = !isProcessingImage,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SettingsCrimson),
                            modifier = Modifier
                                .weight(1.3f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("owner_slider_save_btn")
                        ) {
                            Text(
                                text = if (isBangla) "স্লাইডার সেভ করুন" else "Save Slider",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // SECTION 2: HOMEPAGE HEADLINE NOTICE
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.bg,
                border = BorderStroke(1.dp, palette.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = AppIcons.NotificationsActive,
                                contentDescription = null,
                                tint = SettingsCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isBangla) "হোমপেজ হেডলাইন নোটিশ" else "Homepage Headline Notice",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = palette.textPrimary
                            )
                            val isLive = headlineEnabledInput && headlineInput.isNotBlank()
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isLive) SettingsEmeraldGreen.copy(alpha = 0.14f)
                                else palette.textSecondary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = if (isLive) {
                                        if (isBangla) "চালু" else "LIVE"
                                    } else {
                                        if (isBangla) "বন্ধ" else "OFF"
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLive) SettingsEmeraldGreen else palette.textSecondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Switch(
                            checked = headlineEnabledInput,
                            onCheckedChange = { checked ->
                                headlineEnabledInput = checked
                                statusText = null
                                if (!checked) {
                                    onUpdateHeadline(headlineInput, false) { ok, msg ->
                                        statusIsSuccess = ok
                                        statusText = msg
                                    }
                                } else if (headlineInput.isNotBlank()) {
                                    onUpdateHeadline(headlineInput, true) { ok, msg ->
                                        statusIsSuccess = ok
                                        statusText = msg
                                    }
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = SettingsCrimson
                            ),
                            modifier = Modifier.testTag("owner_headline_enabled_switch")
                        )
                    }

                    OutlinedTextField(
                        value = headlineInput,
                        onValueChange = {
                            if (it.length <= 300) {
                                headlineInput = it
                                statusText = null
                            }
                        },
                        label = {
                            Text(
                                if (isBangla) "হেডলাইন / সার্ভার মেইনট্যানেন্স মেসেজ"
                                else "Headline / Maintenance Message"
                            )
                        },
                        placeholder = {
                            Text(
                                if (isBangla) "যেমন: আজ রাত ১২টা থেকে ১টা পর্যন্ত সার্ভার মেইনট্যানেন্স চলবে।"
                                else "e.g. Server maintenance tonight 12:00 AM - 1:00 AM."
                            )
                        },
                        supportingText = {
                            Text("${headlineInput.length}/300 • ${if (isBangla) "স্লাইডারের ঠিক উপরে দেখাবে" else "Shown right above the slider"}")
                        },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_headline_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                headlineInput = ""
                                headlineEnabledInput = false
                                onClearHeadline { ok, msg ->
                                    statusIsSuccess = ok
                                    statusText = msg
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, palette.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("owner_headline_clear_btn")
                        ) {
                            Text(
                                text = if (isBangla) "বন্ধ / মুছুন" else "Hide / Clear",
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Button(
                            onClick = {
                                if (headlineInput.trim().isEmpty()) {
                                    statusIsSuccess = false
                                    statusText = if (isBangla) {
                                        "হেডলাইন চালু করতে আগে মেসেজ লিখুন।"
                                    } else {
                                        "Enter a message before publishing the headline."
                                    }
                                } else {
                                    headlineEnabledInput = true
                                    onUpdateHeadline(headlineInput, true) { ok, msg ->
                                        statusIsSuccess = ok
                                        statusText = msg
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SettingsCrimson),
                            modifier = Modifier
                                .weight(1.3f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("owner_headline_save_btn")
                        ) {
                            Text(
                                text = if (isBangla) "হেডলাইন পাবলিশ" else "Publish Headline",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

