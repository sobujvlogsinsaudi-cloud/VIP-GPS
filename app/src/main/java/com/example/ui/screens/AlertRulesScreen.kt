package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.FleetVehicle
import com.example.data.PortalPreferences
import com.example.data.ServerAlertRule
import com.example.data.VehicleMotionStatus
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.theme.AppIcons
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.util.Locale

private val RulePageBg = Color(0xFFF4F6FA)
private val RuleCardBorder = Color(0xFFE7ECF3)
private val RuleDivider = Color(0xFFEFF3F8)
private val RuleNavy = Color(0xFF0E2546)
private val RuleMuted = Color(0xFF64748B)
private val RuleRed = Color(0xFFD91E2A)
private val RuleSwitchOffTrack = Color(0xFFCBD5E1)
private val RuleTrashTint = Color(0xFF475569)

private val RuleTypes = listOf(
    "ignition" to "Ignition",
    "overspeed" to "Overspeed",
    "geofence_inout" to "Geofence",
    "offline" to "Offline"
)

@Composable
fun AlertRulesScreen(
    serverRules: List<ServerAlertRule>,
    vehicles: List<FleetVehicle>,
    preferences: PortalPreferences,
    isLoading: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onToggleServerRule: (ServerAlertRule) -> Unit,
    onDeleteServerRule: (ServerAlertRule) -> Unit,
    onCreateServerRule: (
        name: String,
        type: String,
        deviceIds: List<Long>,
        overspeedKmh: Int,
        onSuccess: () -> Unit
    ) -> Unit,
    onSetVehicleNotification: (FleetVehicle, Boolean) -> Unit,
    onSetAllVehicleNotifications: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBangla = preferences.appLanguage.contains("বাংলা")
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedRuleId by remember { mutableStateOf<Long?>(null) }
    var selectedVehicleId by remember { mutableStateOf<Long?>(null) }
    var pendingDeleteRule by remember { mutableStateOf<ServerAlertRule?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val vibrateAction = remember(context, haptic) {
        { triggerMapActionVibration(context, haptic) }
    }

    val selectedRule = remember(serverRules, selectedRuleId) {
        selectedRuleId?.let { id -> serverRules.firstOrNull { it.id == id } }
    }
    val selectedVehicle = remember(vehicles, selectedVehicleId) {
        selectedVehicleId?.let { id -> vehicles.firstOrNull { it.id == id } }
    }

    BackHandler {
        when {
            showCreateDialog -> showCreateDialog = false
            selectedRule != null -> selectedRuleId = null
            selectedVehicle != null -> selectedVehicleId = null
            else -> onDismiss()
        }
    }

    val filteredVehicles = remember(vehicles, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            vehicles
        } else {
            vehicles.filter { v ->
                v.name.contains(q, ignoreCase = true) ||
                    v.plateNumber.contains(q, ignoreCase = true) ||
                    v.imei.contains(q, ignoreCase = true)
            }
        }
    }

    Surface(
        color = RulePageBg,
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar matching reference screenshots (< | VIP GPS / Alert rules | Refresh & +)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        vibrateAction()
                        onDismiss()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("alert_rules_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = if (isBangla) "পেছনে যান" else "Back",
                        tint = RuleNavy
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "VIP GPS",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.9.sp,
                        color = RuleRed
                    )
                    Text(
                        text = stringResource(R.string.brand_scrutiny_subtitle),
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.35.sp,
                        color = RuleMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isBangla) "অ্যালার্ট রুলস" else "Alert rules",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = RuleNavy
                    )
                }

                IconButton(
                    onClick = {
                        vibrateAction()
                        onRefresh()
                    },
                    enabled = !isLoading,
                    modifier = Modifier.testTag("alert_rules_refresh_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = RuleRed,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = if (isBangla) "অ্যালার্ট রুলস রিফ্রেশ করুন" else "Refresh alert rules",
                            tint = RuleNavy
                        )
                    }
                }

                IconButton(
                    onClick = {
                        vibrateAction()
                        showCreateDialog = true
                    },
                    modifier = Modifier.testTag("alert_rules_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = if (isBangla) "নতুন অ্যালার্ট রুল" else "New alert rule",
                        tint = RuleNavy,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            AppPullToRefreshBox(
                isRefreshing = isLoading,
                onRefresh = onRefresh,
                contentAlignment = Alignment.TopCenter,
                testTag = "alert_rules_pull_refresh",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "alert_rules_subtitle") {
                        Text(
                            text = if (isBangla) {
                                "এর কোনো একটি ঘটনা ঘটলে এই ফোনে পুশ নোটিফিকেশন আসবে।"
                            } else {
                                "When one of these happens, a push notification comes to this phone."
                            },
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = RuleMuted,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        item(key = "alert_rule_error") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFEF2F2),
                                border = BorderStroke(1.dp, Color(0xFFFECACA)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = errorMessage,
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 13.sp,
                                        color = Color(0xFFB91C1C),
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = onRefresh) {
                                        Text(
                                            if (isBangla) "আবার চেষ্টা" else "Retry",
                                            color = RuleRed,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Server Alert Rules as individual rounded cards matching screenshot
                    if (isLoading && serverRules.isEmpty()) {
                        item(key = "server_rules_loading") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, RuleCardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = RuleRed,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = if (isBangla) "অ্যালার্ট রুলস লোড হচ্ছে..." else "Loading alert rules...",
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 14.sp,
                                        color = RuleMuted
                                    )
                                }
                            }
                        }
                    } else if (serverRules.isNotEmpty()) {
                        items(
                            items = serverRules,
                            key = { "server_rule_${it.id}" }
                        ) { rule ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, RuleCardBorder),
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("server_alert_rule_card_${rule.id}")
                            ) {
                                ServerAlertRuleRow(
                                    rule = rule,
                                    vehicles = vehicles,
                                    isBangla = isBangla,
                                    onClick = {
                                        vibrateAction()
                                        selectedRuleId = rule.id
                                    },
                                    onToggle = {
                                        vibrateAction()
                                        onToggleServerRule(rule)
                                    }
                                )
                            }
                        }
                    } else if (vehicles.isEmpty()) {
                        item(key = "server_rules_empty") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, RuleCardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isBangla) "এখনো কোনো সার্ভার অ্যালার্ট রুল নেই" else "No server alert rules yet",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            color = RuleNavy
                                        )
                                        Text(
                                            text = if (isBangla) {
                                                "ইগনিশন, ওভারস্পিড বা জিওফেন্স অ্যালার্ট যোগ করতে + চাপুন"
                                            } else {
                                                "Tap + to add ignition, overspeed, or geofence alerts"
                                            },
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontSize = 12.5.sp,
                                            color = RuleMuted
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Button(
                                        onClick = {
                                            vibrateAction()
                                            showCreateDialog = true
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = RuleRed,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            if (isBangla) "রুল যোগ" else "Add rule",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // All Vehicles Notification Control Card
                    if (vehicles.isNotEmpty()) {
                        item(key = "all_vehicles_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, start = 2.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isBangla) "সব গাড়ি (${vehicles.size})" else "All vehicles (${vehicles.size})",
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = RuleNavy
                                    )
                                    Text(
                                        text = if (isBangla) {
                                            "প্রতিটি গাড়ির জন্য পুশ ও ভয়েস নোটিফিকেশন চালু বা বন্ধ করুন"
                                        } else {
                                            "Turn push & voice notifications ON or OFF per vehicle"
                                        },
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 12.5.sp,
                                        color = RuleMuted
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        onClick = {
                                            vibrateAction()
                                            onSetAllVehicleNotifications(true)
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = RuleRed.copy(alpha = 0.1f),
                                        border = BorderStroke(1.dp, RuleRed.copy(alpha = 0.3f)),
                                        modifier = Modifier.testTag("alert_rules_all_on_button")
                                    ) {
                                        Text(
                                            text = if (isBangla) "সব চালু" else "All ON",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = RuleRed,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                    Surface(
                                        onClick = {
                                            vibrateAction()
                                            onSetAllVehicleNotifications(false)
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.White,
                                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                        modifier = Modifier.testTag("alert_rules_all_off_button")
                                    ) {
                                        Text(
                                            text = if (isBangla) "সব বন্ধ" else "All OFF",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = RuleMuted,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (vehicles.size > 6) {
                            item(key = "vehicle_search_bar") {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = {
                                        Text(
                                            text = if (isBangla) "গাড়ির নাম বা প্লেট দিয়ে খুঁজুন..." else "Search vehicle name or plate...",
                                            fontSize = 14.sp,
                                            color = RuleMuted
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Search,
                                            contentDescription = null,
                                            tint = RuleMuted,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = if (isBangla) "সার্চ মুছুন" else "Clear search",
                                                    tint = RuleMuted,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.White,
                                        unfocusedContainerColor = Color.White,
                                        focusedBorderColor = RuleRed,
                                        unfocusedBorderColor = RuleCardBorder,
                                        focusedTextColor = RuleNavy,
                                        unfocusedTextColor = RuleNavy
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("alert_rules_vehicle_search")
                                )
                            }
                        }

                        if (filteredVehicles.isEmpty()) {
                            item(key = "vehicles_empty") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, RuleCardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (isBangla) "মিল আছে এমন কোনো গাড়ি পাওয়া যায়নি।" else "No matching vehicles found.",
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 14.sp,
                                        color = RuleMuted,
                                        modifier = Modifier.padding(18.dp)
                                    )
                                }
                            }
                        } else {
                            items(
                                items = filteredVehicles,
                                key = { "vehicle_${it.id}" }
                            ) { vehicle ->
                                val notifEnabled = preferences.vehicleAlertRules[vehicle.id]
                                    ?.notificationsEnabled ?: true
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, RuleCardBorder),
                                    shadowElevation = 1.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("vehicle_alert_card_${vehicle.id}")
                                ) {
                                    VehicleNotificationRow(
                                        vehicle = vehicle,
                                        notificationsEnabled = notifEnabled,
                                        isBangla = isBangla,
                                        onClick = {
                                            vibrateAction()
                                            val matchingRule = serverRules.firstOrNull { rule ->
                                                rule.deviceIds.contains(vehicle.id) ||
                                                    rule.name.contains(vehicle.name, ignoreCase = true)
                                            }
                                            if (matchingRule != null) {
                                                selectedRuleId = matchingRule.id
                                            } else {
                                                selectedVehicleId = vehicle.id
                                            }
                                        },
                                        onToggle = { enabled ->
                                            vibrateAction()
                                            onSetVehicleNotification(vehicle, enabled)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }

    selectedRule?.let { rule ->
        AlertRuleDetailBottomSheet(
            rule = rule,
            vehicles = vehicles,
            isBangla = isBangla,
            onToggleState = {
                vibrateAction()
                onToggleServerRule(rule)
            },
            onRequestDelete = {
                vibrateAction()
                selectedRuleId = null
                pendingDeleteRule = rule
            },
            onDismiss = {
                vibrateAction()
                selectedRuleId = null
            }
        )
    }

    selectedVehicle?.let { vehicle ->
        val notifEnabled = preferences.vehicleAlertRules[vehicle.id]?.notificationsEnabled ?: true
        VehicleAlertDetailBottomSheet(
            vehicle = vehicle,
            notificationsEnabled = notifEnabled,
            isBangla = isBangla,
            onToggleState = {
                vibrateAction()
                onSetVehicleNotification(vehicle, !notifEnabled)
            },
            onDeleteAlert = {
                vibrateAction()
                onSetVehicleNotification(vehicle, false)
                selectedVehicleId = null
            },
            onDismiss = {
                vibrateAction()
                selectedVehicleId = null
            }
        )
    }

    pendingDeleteRule?.let { rule ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRule = null },
            title = {
                Text(
                    text = if (isBangla) "অ্যালার্ট রুল মুছবেন?" else "Delete alert rule?",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = RuleNavy
                )
            },
            text = {
                Text(
                    text = if (isBangla) {
                        "সার্ভার অ্যালার্ট রুলস থেকে \"${rule.name}\" মুছে ফেলতে চান?"
                    } else {
                        "Remove \"${rule.name}\" from server alert rules?"
                    },
                    fontFamily = PlusJakartaSansFontFamily,
                    color = RuleMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vibrateAction()
                        pendingDeleteRule = null
                        onDeleteServerRule(rule)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RuleRed,
                        contentColor = Color.White
                    )
                ) {
                    Text(if (isBangla) "মুছুন" else "Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRule = null }) {
                    Text(if (isBangla) "বাতিল" else "Cancel", color = RuleNavy)
                }
            }
        )
    }

    if (showCreateDialog) {
        CreateAlertRuleDialog(
            vehicles = vehicles,
            isSaving = isSaving,
            isBangla = isBangla,
            onCreate = { name, type, deviceIds, overspeedKmh ->
                onCreateServerRule(name, type, deviceIds, overspeedKmh) {
                    showCreateDialog = false
                }
            },
            onDismiss = { if (!isSaving) showCreateDialog = false }
        )
    }
}

private data class AlertRuleBadgeStyle(
    val icon: ImageVector,
    val tint: Color,
    val containerColor: Color
)

private fun resolveAlertRuleBadge(rule: ServerAlertRule): AlertRuleBadgeStyle {
    val t = rule.type.lowercase(Locale.US)
    val n = rule.name.lowercase(Locale.US)
    return when {
        t.contains("ignition") || t == "acc" || n.contains("ignition") -> AlertRuleBadgeStyle(
            icon = AppIcons.PowerSettingsNew,
            tint = Color(0xFF16A34A),
            containerColor = Color(0xFFE6F6EC)
        )
        t.contains("overspeed") || t.contains("speed") || n.contains("overspeed") || n.contains("speed") -> AlertRuleBadgeStyle(
            icon = AppIcons.Speed,
            tint = Color(0xFFD97706),
            containerColor = Color(0xFFFEF3C7)
        )
        t.contains("geofence") || t.contains("zone") -> AlertRuleBadgeStyle(
            icon = AppIcons.Fence,
            tint = Color(0xFF0284C7),
            containerColor = Color(0xFFE0F2FE)
        )
        t.contains("offline") || t.contains("disconnect") -> AlertRuleBadgeStyle(
            icon = AppIcons.CloudOff,
            tint = Color(0xFF475569),
            containerColor = Color(0xFFF1F5F9)
        )
        else -> AlertRuleBadgeStyle(
            icon = AppIcons.NotificationsActive,
            tint = RuleRed,
            containerColor = Color(0xFFFCE8EA)
        )
    }
}

private fun resolveWatchesLabel(rule: ServerAlertRule, isBangla: Boolean = false): String {
    val t = rule.type.lowercase(Locale.US)
    val n = rule.name.lowercase(Locale.US)
    return when {
        t.contains("ignition") || t == "acc" || n.contains("ignition") -> {
            if (isBangla) "ইঞ্জিন চালু বা বন্ধ" else "Engine on or off"
        }
        t.contains("overspeed") || t.contains("speed") || n.contains("overspeed") || n.contains("speed") -> {
            if (rule.overspeedSpeedKmh > 0) {
                if (isBangla) "গতি ${rule.overspeedSpeedKmh} km/h-এর বেশি" else "Speed over ${rule.overspeedSpeedKmh} km/h"
            } else {
                if (isBangla) "গতি সীমা অতিক্রম" else "Speed limit exceeded"
            }
        }
        t.contains("geofence") || t.contains("zone") -> {
            if (isBangla) "জিওফেন্স প্রবেশ বা প্রস্থান" else "Geofence entry or exit"
        }
        t.contains("offline") -> if (isBangla) "ডিভাইস অফলাইন" else "Device goes offline"
        t.contains("sos") -> if (isBangla) "এসওএস জরুরি বাটন" else "SOS emergency button"
        t.contains("power") || t.contains("battery") -> {
            if (isBangla) "পাওয়ার বা ব্যাটারি অ্যালার্ট" else "Power or battery alert"
        }
        else -> rule.type.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

private fun resolveRuleVehicleLabel(
    rule: ServerAlertRule,
    vehicles: List<FleetVehicle>,
    isBangla: Boolean = false
): String {
    val matchedNames = rule.deviceIds
        .mapNotNull { id -> vehicles.firstOrNull { it.id == id }?.name }
        .distinct()
    if (matchedNames.isNotEmpty()) {
        return when {
            vehicles.isNotEmpty() && matchedNames.size >= vehicles.size && vehicles.size > 1 -> {
                if (isBangla) "সব গাড়ি (${matchedNames.size})" else "All vehicles (${matchedNames.size})"
            }
            matchedNames.size == 1 -> matchedNames.first()
            matchedNames.size <= 2 -> matchedNames.joinToString(", ")
            else -> if (isBangla) "${matchedNames.first()} (+${matchedNames.size - 1}টি)" else "${matchedNames.first()} (+${matchedNames.size - 1} more)"
        }
    }
    val lowerName = rule.name.lowercase(Locale.US)
    val idx = listOf(" ignition", " overspeed", " speed", " geofence", " offline")
        .mapNotNull { marker -> lowerName.indexOf(marker).takeIf { it > 0 } }
        .minOrNull()
    if (idx != null) {
        val candidate = rule.name.substring(0, idx).trim()
        if (candidate.isNotBlank()) return candidate
    }
    val count = if (rule.deviceCount > 0) rule.deviceCount else rule.deviceIds.size
    return when {
        count == 1 -> if (isBangla) "১টি গাড়ি" else "1 vehicle"
        count > 1 -> if (isBangla) "${count}টি গাড়ি" else "$count vehicles"
        else -> if (isBangla) "সব গাড়ি" else "All vehicles"
    }
}

@Composable
private fun ServerAlertRuleRow(
    rule: ServerAlertRule,
    vehicles: List<FleetVehicle>,
    isBangla: Boolean = false,
    onClick: () -> Unit,
    onToggle: () -> Unit
) {
    val badge = remember(rule.id, rule.type, rule.name) { resolveAlertRuleBadge(rule) }
    val watches = remember(rule.type, rule.name, rule.overspeedSpeedKmh, isBangla) {
        resolveWatchesLabel(rule, isBangla)
    }
    val vehicleLabel = remember(rule.deviceIds, rule.deviceCount, rule.name, vehicles, isBangla) {
        resolveRuleVehicleLabel(rule, vehicles, isBangla)
    }
    val subtitle = "$watches · $vehicleLabel"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
            .testTag("alert_rule_row_${rule.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(badge.containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = badge.icon,
                contentDescription = null,
                tint = badge.tint,
                modifier = Modifier.size(21.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = rule.name,
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.5.sp,
                lineHeight = 20.sp,
                color = RuleNavy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 13.sp,
                color = RuleMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Switch(
            checked = rule.active,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = RuleRed,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = RuleSwitchOffTrack,
                uncheckedBorderColor = Color.Transparent
            ),
            modifier = Modifier.testTag("alert_rule_switch_${rule.id}")
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertRuleDetailBottomSheet(
    rule: ServerAlertRule,
    vehicles: List<FleetVehicle>,
    isBangla: Boolean = false,
    onToggleState: () -> Unit,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val badge = remember(rule.id, rule.type, rule.name) { resolveAlertRuleBadge(rule) }
    val watches = remember(rule.type, rule.name, rule.overspeedSpeedKmh, isBangla) {
        resolveWatchesLabel(rule, isBangla)
    }
    val vehicleLabel = remember(rule.deviceIds, rule.deviceCount, rule.name, vehicles, isBangla) {
        resolveRuleVehicleLabel(rule, vehicles, isBangla)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(badge.containerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = badge.icon,
                    contentDescription = null,
                    tint = badge.tint,
                    modifier = Modifier.size(26.dp)
                )
            }

            Text(
                text = rule.name,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                lineHeight = 27.sp,
                color = RuleNavy,
                modifier = Modifier.testTag("alert_rule_sheet_title")
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                AlertRuleSummaryRow(
                    label = if (isBangla) "নজর রাখবে" else "Watches",
                    value = watches
                )
                HorizontalDivider(color = RuleDivider, thickness = 1.dp)
                AlertRuleSummaryRow(
                    label = if (isBangla) "গাড়ি" else "Vehicle",
                    value = vehicleLabel
                )
                HorizontalDivider(color = RuleDivider, thickness = 1.dp)
                AlertRuleSummaryRow(
                    label = if (isBangla) "অবস্থা" else "State",
                    value = if (rule.active) {
                        if (isBangla) "চালু" else "On"
                    } else {
                        if (isBangla) "বন্ধ" else "Off"
                    },
                    valueColor = if (rule.active) Color(0xFF16A34A) else RuleMuted,
                    onClick = onToggleState,
                    modifier = Modifier.testTag("alert_rule_sheet_state")
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onRequestDelete)
                    .testTag("alert_rule_sheet_delete"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.DeleteOutline,
                        contentDescription = null,
                        tint = RuleRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isBangla) "এই অ্যালার্ট মুছুন" else "Delete this alert",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.5.sp,
                        color = RuleRed
                    )
                }
            }

            Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFEEF1F6),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("alert_rule_sheet_close")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (isBangla) "বন্ধ করুন" else "Close",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = RuleNavy,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertRuleSummaryRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = RuleNavy,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSansFontFamily,
            fontSize = 15.sp,
            color = RuleMuted
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = value,
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.5.sp,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VehicleAlertDetailBottomSheet(
    vehicle: FleetVehicle,
    notificationsEnabled: Boolean,
    isBangla: Boolean = false,
    onToggleState: () -> Unit,
    onDeleteAlert: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE6F6EC)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.PowerSettingsNew,
                    contentDescription = null,
                    tint = Color(0xFF16A34A),
                    modifier = Modifier.size(26.dp)
                )
            }

            Text(
                text = if (isBangla) "${vehicle.name} ইগনিশন: সব" else "${vehicle.name} ignition: All",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                lineHeight = 27.sp,
                color = RuleNavy,
                modifier = Modifier.testTag("vehicle_alert_sheet_title")
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                AlertRuleSummaryRow(
                    label = if (isBangla) "নজর রাখবে" else "Watches",
                    value = if (isBangla) "ইঞ্জিন চালু বা বন্ধ" else "Engine on or off"
                )
                HorizontalDivider(color = RuleDivider, thickness = 1.dp)
                AlertRuleSummaryRow(
                    label = if (isBangla) "গাড়ি" else "Vehicle",
                    value = vehicle.name
                )
                HorizontalDivider(color = RuleDivider, thickness = 1.dp)
                AlertRuleSummaryRow(
                    label = if (isBangla) "অবস্থা" else "State",
                    value = if (notificationsEnabled) {
                        if (isBangla) "চালু" else "On"
                    } else {
                        if (isBangla) "বন্ধ" else "Off"
                    },
                    valueColor = if (notificationsEnabled) Color(0xFF16A34A) else RuleMuted,
                    onClick = onToggleState,
                    modifier = Modifier.testTag("vehicle_alert_sheet_state")
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onDeleteAlert)
                    .testTag("vehicle_alert_sheet_delete"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.DeleteOutline,
                        contentDescription = null,
                        tint = RuleRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isBangla) "এই অ্যালার্ট মুছুন" else "Delete this alert",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.5.sp,
                        color = RuleRed
                    )
                }
            }

            Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFEEF1F6),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("vehicle_alert_sheet_close")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (isBangla) "বন্ধ করুন" else "Close",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = RuleNavy,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun VehicleNotificationRow(
    vehicle: FleetVehicle,
    notificationsEnabled: Boolean,
    isBangla: Boolean = false,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
            .testTag("vehicle_alert_row_${vehicle.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Color(0xFFE6F6EC)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.PowerSettingsNew,
                contentDescription = null,
                tint = Color(0xFF16A34A),
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = if (isBangla) "${vehicle.name} ইগনিশন: সব" else "${vehicle.name} ignition: All",
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.5.sp,
                lineHeight = 20.sp,
                color = RuleNavy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isBangla) "ইঞ্জিন চালু বা বন্ধ · ${vehicle.name}" else "Engine on or off · ${vehicle.name}",
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 13.sp,
                color = if (notificationsEnabled) RuleMuted else Color(0xFF94A3B8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Switch(
            checked = notificationsEnabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = RuleRed,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = RuleSwitchOffTrack,
                uncheckedBorderColor = Color.Transparent
            ),
            modifier = Modifier.testTag("vehicle_notif_switch_${vehicle.id}")
        )
    }
}

@Composable
private fun CreateAlertRuleDialog(
    vehicles: List<FleetVehicle>,
    isSaving: Boolean,
    isBangla: Boolean = false,
    onCreate: (name: String, type: String, deviceIds: List<Long>, overspeedKmh: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var ruleName by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("ignition") }
    var overspeedText by remember { mutableStateOf("80") }
    var selectAllVehicles by remember { mutableStateOf(true) }
    val selectedIds = remember { mutableStateListOf<Long>() }

    val resolvedDeviceIds = if (selectAllVehicles) {
        vehicles.map { it.id }
    } else {
        selectedIds.toList()
    }
    val canSubmit = !isSaving && ruleName.isNotBlank() && resolvedDeviceIds.isNotEmpty()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isBangla) "নতুন অ্যালার্ট রুল" else "New alert rule",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = RuleNavy
                    )
                    IconButton(onClick = onDismiss, enabled = !isSaving) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = if (isBangla) "বন্ধ করুন" else "Close",
                            tint = RuleMuted
                        )
                    }
                }

                OutlinedTextField(
                    value = ruleName,
                    onValueChange = { ruleName = it },
                    label = { Text(if (isBangla) "রুলের নাম (যেমন: ইগনিশন অ্যালার্ট)" else "Rule name (e.g. Ignition Alert)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RuleRed,
                        focusedLabelColor = RuleRed,
                        focusedTextColor = RuleNavy,
                        unfocusedTextColor = RuleNavy
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_alert_rule_name_input")
                )

                Text(
                    text = if (isBangla) "অ্যালার্টের ধরন" else "Alert type",
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = RuleNavy
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RuleTypes.forEach { (typeKey, label) ->
                        val selected = selectedType == typeKey
                        val displayTypeLabel = if (isBangla) {
                            when (typeKey) {
                                "ignition" -> "ইগনিশন"
                                "overspeed" -> "অতিরিক্ত গতি"
                                "geofence_inout" -> "জিওফেন্স"
                                "offline" -> "অফলাইন"
                                else -> label
                            }
                        } else {
                            label
                        }
                        Surface(
                            onClick = { selectedType = typeKey },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) RuleRed else Color(0xFFF1F5F9),
                            modifier = Modifier.testTag("rule_type_chip_$typeKey")
                        ) {
                            Text(
                                text = displayTypeLabel,
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = if (selected) Color.White else RuleNavy,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                if (selectedType == "overspeed") {
                    OutlinedTextField(
                        value = overspeedText,
                        onValueChange = { input ->
                            overspeedText = input.filter { it.isDigit() }.take(3)
                        },
                        label = { Text(if (isBangla) "গতি সীমা (km/h)" else "Speed limit (km/h)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RuleRed,
                            focusedLabelColor = RuleRed,
                            focusedTextColor = RuleNavy,
                            unfocusedTextColor = RuleNavy
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectAllVehicles = !selectAllVehicles }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = selectAllVehicles,
                        onCheckedChange = { selectAllVehicles = it },
                        colors = CheckboxDefaults.colors(checkedColor = RuleRed)
                    )
                    Text(
                        text = if (isBangla) "সব গাড়িতে প্রয়োগ করুন (${vehicles.size})" else "Apply to all vehicles (${vehicles.size})",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        color = RuleNavy
                    )
                }

                if (!selectAllVehicles && vehicles.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        vehicles.forEach { vehicle ->
                            val checked = selectedIds.contains(vehicle.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (checked) selectedIds.remove(vehicle.id)
                                        else selectedIds.add(vehicle.id)
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { nowChecked ->
                                        if (nowChecked) {
                                            if (!selectedIds.contains(vehicle.id)) selectedIds.add(vehicle.id)
                                        } else {
                                            selectedIds.remove(vehicle.id)
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = RuleRed)
                                )
                                Text(
                                    text = vehicle.name,
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 13.5.sp,
                                    color = RuleNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isBangla) "বাতিল" else "Cancel", color = RuleNavy)
                    }
                    Button(
                        onClick = {
                            val speed = overspeedText.toIntOrNull()?.coerceIn(10, 300) ?: 80
                            onCreate(ruleName.trim(), selectedType, resolvedDeviceIds, speed)
                        },
                        enabled = canSubmit,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RuleRed,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("create_alert_rule_submit")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(if (isBangla) "রুল তৈরি" else "Create rule", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
