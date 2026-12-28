package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FleetVehicle
import com.example.data.VehicleAlertRule
import com.example.data.VehicleFilter
import com.example.data.VehicleIconType
import com.example.data.VehicleMotionStatus
import com.example.ui.components.VehiclePhotoCropDialog
import com.example.ui.components.decodeCustomIconBitmap
import com.example.ui.components.decodePickedImageBitmap
import com.example.ui.components.isCustomPhotoDataUri
import com.example.ui.theme.AppIcons
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private val SheetTextDark = Color(0xFF131B26)
private val SheetMuted = Color(0xFF5A6577)
private val SheetCardBg = Color(0xFFF3F5F8)
private val SheetRed = Color(0xFFD91E2A)
private val SheetRedSoft = Color(0xFFF5E3E6)
private val SheetGreen = Color(0xFF1B9E4B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsForVehicleSheet(
    vehicle: FleetVehicle,
    currentRule: VehicleAlertRule,
    onUpdateRule: (VehicleAlertRule) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSpeedPicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val vibrateAction = remember(context, haptic) { { triggerMapActionVibration(context, haptic) } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (isBangla) "${vehicle.name}-এর জন্য অ্যালার্ট" else "Alerts for ${vehicle.name}",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                color = SheetTextDark
            )

            // 1. Speed limit row
            Surface(
                onClick = { vibrateAction(); showSpeedPicker = true },
                shape = RoundedCornerShape(16.dp),
                color = SheetCardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vehicle_alert_speed_limit")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isBangla) "গতি সীমা" else "Speed limit",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = SheetTextDark
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (isBangla) {
                                "গাড়ি এই গতির চেয়ে দ্রুত চললে সার্ভার থেকে অ্যালার্ট পাঠানো হবে।"
                            } else {
                                "The server sends an alert when the vehicle goes faster than this."
                            },
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            color = SheetMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    val speedActive = currentRule.speedLimitKmh > 0
                    Surface(
                        shape = CircleShape,
                        color = if (speedActive) Color(0xFFDCFCE7) else Color(0xFFE7ECF2)
                    ) {
                        Text(
                            text = if (speedActive) "${currentRule.speedLimitKmh} km/h" else if (isBangla) "বন্ধ" else "Off",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            color = if (speedActive) SheetGreen else SheetTextDark,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // 2. Engine on and off alert row
            Surface(
                onClick = {
                    vibrateAction()
                    onUpdateRule(currentRule.copy(engineOnOffAlert = !currentRule.engineOnOffAlert))
                },
                shape = RoundedCornerShape(16.dp),
                color = SheetCardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vehicle_alert_engine_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isBangla) "ইঞ্জিন চালু ও বন্ধ অ্যালার্ট" else "Engine on and off alert",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = SheetTextDark
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (isBangla) {
                                "ইঞ্জিন চালু বা বন্ধ হলে সার্ভার থেকে আপনাকে অ্যালার্ট পাঠানো হবে।"
                            } else {
                                "The server alerts you when the engine is switched on or off."
                            },
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            color = SheetMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Surface(
                        shape = CircleShape,
                        color = if (currentRule.engineOnOffAlert) Color(0xFFDCFCE7) else Color(0xFFE7ECF2)
                    ) {
                        Text(
                            text = if (currentRule.engineOnOffAlert) {
                                if (isBangla) "চালু" else "On"
                            } else {
                                if (isBangla) "বন্ধ" else "Off"
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            color = if (currentRule.engineOnOffAlert) SheetGreen else SheetTextDark,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // 3. Parking mode row
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SheetCardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isBangla) "পার্কিং মোড" else "Parking mode",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = SheetTextDark
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (isBangla) {
                                "গাড়ি পার্কিং স্থান থেকে সরে গেলে সাথে সাথে অ্যালার্ট পান।"
                            } else {
                                "Get an alert when this vehicle leaves where it is parked."
                            },
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            color = SheetMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = currentRule.parkingModeEnabled,
                        onCheckedChange = { enable ->
                            vibrateAction()
                            onUpdateRule(
                                currentRule.copy(
                                    parkingModeEnabled = enable,
                                    parkingAnchorLat = if (enable && (vehicle.latitude != 0.0 || vehicle.longitude != 0.0)) vehicle.latitude else null,
                                    parkingAnchorLng = if (enable && (vehicle.latitude != 0.0 || vehicle.longitude != 0.0)) vehicle.longitude else null
                                )
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = SheetGreen,
                            uncheckedThumbColor = Color(0xFF475569),
                            uncheckedTrackColor = Color(0xFFE2E8F0)
                        ),
                        modifier = Modifier.testTag("vehicle_alert_parking_switch")
                    )
                }
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("vehicle_alert_close")
            ) {
                Text(
                    text = if (isBangla) "বন্ধ করুন" else "Close",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = SheetTextDark
                )
            }
        }
    }

    if (showSpeedPicker) {
        var selectedSpeed by remember { mutableIntStateOf(currentRule.speedLimitKmh) }
        var customSpeedText by remember {
            mutableStateOf(if (currentRule.speedLimitKmh > 0) currentRule.speedLimitKmh.toString() else "")
        }
        AlertDialog(
            onDismissRequest = { showSpeedPicker = false },
            title = {
                Text(
                    text = if (isBangla) "গতি সীমা সেট (${vehicle.name})" else "Set Speed Limit (${vehicle.name})",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val presets = listOf(0, 40, 60, 80, 100, 120)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.take(3).forEach { speed ->
                            SpeedPresetChip(
                                speed = speed,
                                selected = selectedSpeed == speed,
                                onClick = {
                                    selectedSpeed = speed
                                    customSpeedText = if (speed > 0) speed.toString() else ""
                                },
                                isBangla = isBangla,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.drop(3).forEach { speed ->
                            SpeedPresetChip(
                                speed = speed,
                                selected = selectedSpeed == speed,
                                onClick = {
                                    selectedSpeed = speed
                                    customSpeedText = speed.toString()
                                },
                                isBangla = isBangla,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customSpeedText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(3)
                            customSpeedText = digits
                            selectedSpeed = digits.toIntOrNull() ?: 0
                        },
                        label = {
                            Text(if (isBangla) "কাস্টম সীমা (km/h, 0 = বন্ধ)" else "Custom limit (km/h, 0 = Off)")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateRule(currentRule.copy(speedLimitKmh = selectedSpeed.coerceIn(0, 260)))
                        showSpeedPicker = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SheetRed)
                ) {
                    Text(if (isBangla) "সংরক্ষণ" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSpeedPicker = false }) {
                    Text(if (isBangla) "বাতিল" else "Cancel")
                }
            }
        )
    }
}

@Composable
private fun SpeedPresetChip(
    speed: Int,
    selected: Boolean,
    onClick: () -> Unit,
    isBangla: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) SheetRed else SheetCardBg,
        modifier = modifier
    ) {
        Text(
            text = if (speed == 0) (if (isBangla) "বন্ধ" else "Off") else "$speed km/h",
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.5.sp,
            color = if (selected) Color.White else SheetTextDark,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 10.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineLockSheet(
    vehicle: FleetVehicle,
    onSendEngineCommand: (FleetVehicle, String, (Boolean, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sendingCommand by remember { mutableStateOf<String?>(null) }
    var lastFailedCommand by remember { mutableStateOf<String?>(null) }
    var statusFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var optimisticLocked by remember(vehicle.id, vehicle.engineLocked) {
        mutableStateOf(vehicle.engineLocked)
    }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val vibrateAction = remember(context, haptic) { { triggerMapActionVibration(context, haptic) } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isBangla) "${vehicle.name}-এর ইঞ্জিন লক" else "Engine lock for ${vehicle.name}",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    color = SheetTextDark,
                    modifier = Modifier.weight(1f)
                )
                optimisticLocked?.let { locked ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (locked) SheetRedSoft else Color(0xFFE7F7ED)
                    ) {
                        Text(
                            text = if (locked) (if (isBangla) "লকড" else "Locked") else (if (isBangla) "আনলকড" else "Unlocked"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (locked) Color(0xFF9F1D24) else SheetGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val isLockedActive = optimisticLocked == true
                Surface(
                    onClick = {
                        vibrateAction()
                        if (sendingCommand == null) {
                            sendingCommand = "engineStop"
                            lastFailedCommand = null
                            statusFeedback = null
                            onSendEngineCommand(vehicle, "engineStop") { ok, msg ->
                                sendingCommand = null
                                if (ok) {
                                    optimisticLocked = true
                                } else {
                                    lastFailedCommand = "engineStop"
                                }
                                statusFeedback = ok to msg
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = SheetRedSoft,
                    border = if (isLockedActive) BorderStroke(1.8.dp, Color(0xFFC81E27)) else null,
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                        .testTag("sheet_lock_engine")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (sendingCommand == "engineStop") {
                            CircularProgressIndicator(
                                color = Color(0xFFA82028),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = AppIcons.Lock,
                                contentDescription = null,
                                tint = Color(0xFFA82028),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isBangla) "ইঞ্জিন লক" else "Lock engine",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = Color(0xFF9F1D24)
                        )
                    }
                }

                val isUnlockedActive = optimisticLocked == false
                Surface(
                    onClick = {
                        vibrateAction()
                        if (sendingCommand == null) {
                            sendingCommand = "engineResume"
                            lastFailedCommand = null
                            statusFeedback = null
                            onSendEngineCommand(vehicle, "engineResume") { ok, msg ->
                                sendingCommand = null
                                if (ok) {
                                    optimisticLocked = false
                                } else {
                                    lastFailedCommand = "engineResume"
                                }
                                statusFeedback = ok to msg
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = if (isUnlockedActive) Color(0xFFEBF9F0) else SheetCardBg,
                    border = if (isUnlockedActive) BorderStroke(1.5.dp, Color(0xFF16A34A)) else null,
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                        .testTag("sheet_unlock_engine")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (sendingCommand == "engineResume") {
                            CircularProgressIndicator(
                                color = SheetTextDark,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = AppIcons.LockOpen,
                                contentDescription = null,
                                tint = if (isUnlockedActive) SheetGreen else SheetTextDark,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isBangla) "ইঞ্জিন\nআনলক" else "Unlock\nengine",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp,
                            lineHeight = 18.sp,
                            color = if (isUnlockedActive) SheetGreen else SheetTextDark
                        )
                    }
                }
            }

            statusFeedback?.let { (ok, msg) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (ok) Color(0xFFE7F7ED) else Color(0xFFFCECEC),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = msg,
                            color = if (ok) SheetGreen else SheetRed,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (!ok && vehicle.simNumber.isNotBlank() && lastFailedCommand != null) {
                            val cleanSim = vehicle.simNumber.replace(" ", "")
                            val defaultSmsCmd = if (lastFailedCommand == "engineStop") "RELAY,1#" else "RELAY,0#"
                            OutlinedButton(
                                onClick = {
                                    val smsIntent = Intent(
                                        Intent.ACTION_SENDTO,
                                        Uri.parse("smsto:$cleanSim")
                                    ).apply {
                                        putExtra("sms_body", defaultSmsCmd)
                                    }
                                    runCatching { context.startActivity(smsIntent) }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, SheetRed),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("sheet_engine_sms_backup")
                            ) {
                                Text(
                                    text = if (isBangla) "এসএমএসে পাঠান (${vehicle.simNumber})" else "Send via SMS (${vehicle.simNumber})",
                                    color = SheetRed,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = 48.dp)
                    .testTag("sheet_engine_lock_close")
            ) {
                Text(
                    text = if (isBangla) "বন্ধ করুন" else "Close",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = SheetTextDark
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedLimitSheet(
    vehicle: FleetVehicle,
    currentLimitKmh: Int,
    onSaveSpeedLimit: (FleetVehicle, Int, (Boolean, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var speedInput by remember(vehicle.id, currentLimitKmh) {
        mutableStateOf(if (currentLimitKmh > 0) currentLimitKmh.toString() else "")
    }
    var isSaving by remember { mutableStateOf(false) }
    var statusFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val vibrateAction = remember(context, haptic) { { triggerMapActionVibration(context, haptic) } }

    val parsedSpeed = speedInput.toIntOrNull()
    val canSave = !isSaving && parsedSpeed != null && parsedSpeed in 1..300

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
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
                text = if (isBangla) "${vehicle.name}-এর গতি সীমা" else "Speed limit for ${vehicle.name}",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = SheetTextDark
            )

            Text(
                text = if (currentLimitKmh > 0) {
                    if (isBangla) "বর্তমান গতি সীমা: $currentLimitKmh km/h" else "Current speed limit: $currentLimitKmh km/h"
                } else {
                    if (isBangla) "এই গাড়ির জন্য কোনো গতি সীমা সেট করা নেই।" else "No speed limit is set for this vehicle."
                },
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 15.sp,
                color = if (currentLimitKmh > 0) SheetTextDark else SheetMuted
            )

            Text(
                text = if (isBangla) "গতি সীমা (km/h)" else "Speed limit (km/h)",
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = SheetMuted,
                modifier = Modifier.padding(top = 2.dp)
            )

            OutlinedTextField(
                value = speedInput,
                onValueChange = { raw ->
                    speedInput = raw.filter { it.isDigit() }.take(3)
                    statusFeedback = null
                },
                singleLine = true,
                enabled = !isSaving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SheetRed,
                    unfocusedBorderColor = Color(0xFFD5DCE5),
                    focusedTextColor = SheetTextDark,
                    unfocusedTextColor = SheetTextDark,
                    cursorColor = SheetRed,
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("speed_limit_input")
            )

            Text(
                text = if (isBangla) {
                    "গাড়ি এই গতির চেয়ে দ্রুত চললে সার্ভার থেকে অ্যালার্ট পাঠানো হবে।"
                } else {
                    "The server sends an alert when the vehicle goes faster than this."
                },
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = SheetMuted
            )

            statusFeedback?.let { (ok, msg) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (ok) Color(0xFFE7F7ED) else Color(0xFFFCECEC),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        color = if (ok) SheetGreen else SheetRed,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            Button(
                onClick = {
                    vibrateAction()
                    val speed = parsedSpeed ?: return@Button
                    if (!isSaving && speed in 1..300) {
                        isSaving = true
                        statusFeedback = null
                        onSaveSpeedLimit(vehicle, speed) { ok, msg ->
                            isSaving = false
                            statusFeedback = ok to msg
                        }
                    }
                },
                enabled = canSave,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SheetRed,
                    disabledContainerColor = Color(0xFFE7A1A3),
                    contentColor = Color.White,
                    disabledContentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(top = 2.dp)
                    .testTag("speed_limit_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (isSaving) {
                        if (isBangla) "সংরক্ষণ হচ্ছে..." else "Saving..."
                    } else {
                        if (isBangla) "সংরক্ষণ করুন" else "Save"
                    },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
            }

            if (currentLimitKmh > 0) {
                OutlinedButton(
                    onClick = {
                        if (!isSaving) {
                            isSaving = true
                            statusFeedback = null
                            onSaveSpeedLimit(vehicle, 0) { ok, msg ->
                                isSaving = false
                                if (ok) {
                                    speedInput = ""
                                }
                                statusFeedback = ok to msg
                            }
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("speed_limit_remove_button")
                ) {
                    Text(
                        text = if (isBangla) "গতি সীমা মুছুন" else "Remove speed limit",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        color = SheetRed
                    )
                }
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = 48.dp)
                    .testTag("speed_limit_close_button")
            ) {
                Text(
                    text = if (isBangla) "বন্ধ করুন" else "Close",
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = SheetTextDark
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditVehicleSheet(
    vehicle: FleetVehicle,
    onSave: (String, VehicleIconType, String?) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var nameText by remember(vehicle.id, vehicle.name) { mutableStateOf(vehicle.name) }
    var selectedIcon by remember(vehicle.id, vehicle.iconTypeKey) {
        mutableStateOf(VehicleIconType.fromKey(vehicle.iconTypeKey))
    }
    var selectedCustomIconUri by remember(vehicle.id, vehicle.customIconDataUri) {
        mutableStateOf(vehicle.customIconDataUri?.takeIf { it.isNotBlank() })
    }
    var pendingCropBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoadingPickedPhoto by remember { mutableStateOf(false) }
    var photoPickError by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val vibrateAction = remember(context, haptic) { { triggerMapActionVibration(context, haptic) } }

    fun handlePickedUri(uri: Uri?) {
        if (uri == null) return
        photoPickError = null
        isLoadingPickedPhoto = true
        scope.launch {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val result = decodePickedImageBitmap(context, uri, maxLongEdgePx = 1024)
            isLoadingPickedPhoto = false
            result.onSuccess { bmp ->
                pendingCropBitmap = bmp
            }.onFailure { err ->
                photoPickError = if (err is SecurityException ||
                    err.message?.contains("permission", ignoreCase = true) == true
                ) {
                    if (isBangla) {
                        "গ্যালারির এই ছবিতে অ্যাক্সেস অনুমোদন পাওয়া যায়নি। নিচের 'ফাইল' বাটন দিয়ে আবার বাছাই করুন।"
                    } else {
                        "Photo access was denied. Please pick it again using the Files button below."
                    }
                } else {
                    err.message ?: if (isBangla) "ছবি পড়া যায়নি" else "Unable to read image"
                }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> handlePickedUri(uri) }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> handlePickedUri(uri) }

    fun launchDocumentPicker() {
        photoPickError = null
        runCatching {
            documentPickerLauncher.launch(arrayOf("image/*"))
        }.onFailure { err ->
            photoPickError = err.message ?: if (isBangla) "ফাইল পিকার খোলা যায়নি" else "Unable to open file picker"
        }
    }

    fun launchGalleryPicker() {
        photoPickError = null
        val pickerAvailable = runCatching {
            ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)
        }.getOrDefault(false)
        if (!pickerAvailable) {
            launchDocumentPicker()
            return
        }
        runCatching {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }.onFailure {
            launchDocumentPicker()
        }
    }

    val hasCustomPhoto = isCustomPhotoDataUri(selectedCustomIconUri)
    val customPhotoPreview = remember(selectedCustomIconUri) {
        if (isCustomPhotoDataUri(selectedCustomIconUri)) decodeCustomIconBitmap(selectedCustomIconUri) else null
    }
    val activeHighlightKey = remember(selectedCustomIconUri, selectedIcon) {
        when {
            isCustomPhotoDataUri(selectedCustomIconUri) -> null
            else -> (VehiclePresetSpriteCatalog.byPresetKey(selectedCustomIconUri)
                ?: VehiclePresetSpriteCatalog.defaultTileFor(selectedIcon)).presetKey
        }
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
                .heightIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Text(
                text = if (isBangla) "গাড়ি সম্পাদনা" else "Edit vehicle",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                color = SheetTextDark
            )

            Text(
                text = if (isBangla) "গাড়ির নাম" else "Vehicle name",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = SheetMuted
            )

            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF94A3B8),
                    unfocusedBorderColor = Color(0xFFCBD5E1),
                    focusedTextColor = SheetTextDark,
                    unfocusedTextColor = SheetTextDark
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_vehicle_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isBangla) "গাড়ির আইকন পরিবর্তন" else "Change icon",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SheetTextDark
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            vibrateAction()
                            launchGalleryPicker()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("icon_option_custom_photo")
                    ) {
                        Icon(
                            imageVector = AppIcons.AddPhotoAlternate,
                            contentDescription = if (isBangla) "গ্যালারি" else "Gallery",
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isBangla) "ছবি" else "Photo",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF2563EB)
                        )
                    }
                    TextButton(
                        onClick = {
                            vibrateAction()
                            runCatching { documentPickerLauncher.launch(arrayOf("image/*")) }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("custom_photo_files_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.FolderOpen,
                            contentDescription = null,
                            tint = SheetRed,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isBangla) "ফাইল" else "Files",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SheetRed
                        )
                    }
                }
            }

            // 3x5 realistic vehicle picker list (15 curated studio vehicle models; live map dynamically colors by status)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val rows = remember { VehiclePresetSpriteCatalog.presetTiles.chunked(3) }
                rows.forEach { rowTiles ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowTiles.forEach { tile ->
                            val isSelected = !hasCustomPhoto && activeHighlightKey == tile.presetKey
                            val cardBg = if (isSelected) Color(0xFFD2E2FA) else Color(0xFFEEF1F6)
                            val cardBorder = if (isSelected) {
                                BorderStroke(1.8.dp, Color(0xFF2563EB))
                            } else {
                                BorderStroke(0.8.dp, Color(0xFFE2E8F0))
                            }
                            Surface(
                                onClick = {
                                    vibrateAction()
                                    selectedIcon = tile.iconType
                                    selectedCustomIconUri = tile.presetKey
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = cardBg,
                                border = cardBorder,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(0.84f)
                                    .testTag("icon_option_${tile.presetKey}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 6.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(id = tile.drawableRes),
                                            contentDescription = tile.displayLabel,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 2.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = tile.displayLabel,
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color(0xFF1E3A8A) else Color(0xFF1E293B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        if (rowTiles.size < 3) {
                            repeat(3 - rowTiles.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (hasCustomPhoto && customPhotoPreview != null && !customPhotoPreview.isRecycled) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            bitmap = customPhotoPreview.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(34.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isBangla) "গ্যালারি থেকে গাড়ির ছবি যুক্ত হয়েছে" else "Custom cropped vehicle photo active",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SheetTextDark
                            )
                            Text(
                                text = if (isBangla) "ব্যাগরাউন্ড ছাড়া শুধু গাড়ি দেখাবে" else "Transparent vehicle cutout ready",
                                fontSize = 11.sp,
                                color = SheetMuted
                            )
                        }
                        IconButton(
                            onClick = { launchGalleryPicker() },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Crop,
                                contentDescription = if (isBangla) "আবার ক্রপ করুন" else "Recrop photo",
                                tint = SheetRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                selectedCustomIconUri = null
                            },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("clear_custom_vehicle_photo")
                        ) {
                            Icon(
                                imageVector = AppIcons.DeleteOutline,
                                contentDescription = if (isBangla) "ছবি মুছুন" else "Remove custom photo",
                                tint = SheetMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (!photoPickError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = photoPickError.orEmpty(),
                        fontSize = 12.sp,
                        color = Color(0xFFB91C1C),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            Text(
                text = if (isBangla) {
                    "সিলেক্ট করা গাড়িটি লাইভ লোকেশনে অবস্থান অনুযায়ী রঙ পরিবর্তন করবে (রানিং = সবুজ, থেমে থাকলে = লাল, আইডল = হলুদ)।"
                } else {
                    "Selected vehicle changes color automatically with live status (Running = Green, Stopped = Red, Idle = Amber)."
                },
                fontSize = 12.sp,
                lineHeight = 16.5.sp,
                color = SheetMuted
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isBangla) "বন্ধ করুন" else "Close", color = SheetTextDark)
                }
                Button(
                    onClick = {
                        vibrateAction()
                        val trimmed = nameText.trim().ifBlank { vehicle.name }
                        onSave(trimmed, selectedIcon, selectedCustomIconUri)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SheetRed),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("edit_vehicle_save_button")
                ) {
                    Text(if (isBangla) "সংরক্ষণ" else "Save", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    pendingCropBitmap?.let { cropSource ->
        VehiclePhotoCropDialog(
            sourceBitmap = cropSource,
            isBangla = isBangla,
            onApply = { cutoutDataUri ->
                selectedCustomIconUri = cutoutDataUri
                pendingCropBitmap = null
            },
            onDismiss = {
                pendingCropBitmap = null
            }
        )
    }
}

@Composable
fun EditOdometerDialog(
    vehicle: FleetVehicle,
    onSave: (Double) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    var input by remember(vehicle.id, vehicle.totalKm) {
        mutableStateOf(vehicle.totalKm?.toLong()?.toString() ?: "")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isBangla) "ওডোমিটার সম্পাদনা (${vehicle.name})" else "Edit Odometer (${vehicle.name})",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isBangla) "গাড়ির বর্তমান ওডোমিটার মাইলেজ (কিমি) লিখুন:" else "Set current vehicle odometer mileage in km:",
                    fontSize = 13.sp,
                    color = SheetMuted
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { raw ->
                        input = raw.filter { it.isDigit() || it == '.' }.take(10)
                    },
                    label = { Text(if (isBangla) "ওডোমিটার (km)" else "Odometer (km)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = input.toDoubleOrNull()
                    if (value != null && value >= 0.0) {
                        onSave(value)
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = SheetRed)
            ) {
                Text(if (isBangla) "সংরক্ষণ" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isBangla) "বাতিল" else "Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleQuickSearchSheet(
    vehicles: List<FleetVehicle>,
    onSelectVehicle: (FleetVehicle) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(vehicles, query) {
        val q = query.trim()
        if (q.isBlank()) vehicles
        else vehicles.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.plateNumber.contains(q, ignoreCase = true) ||
                it.address.contains(q, ignoreCase = true)
        }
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
                .heightIn(max = 560.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isBangla) "গাড়ি খুঁজুন" else "Find Vehicle",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = SheetTextDark
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = if (isBangla) "বন্ধ করুন" else "Close",
                        tint = SheetMuted
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text(if (isBangla) "গাড়ির নাম, প্লেট বা ঠিকানা লিখুন" else "Search vehicle name, plate, or address") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { v ->
                    val category = v.effectiveCategory
                    val statusColor = when (category) {
                        VehicleFilter.Expired -> Color(0xFF8B5CF6)
                        VehicleFilter.Inactive -> Color(0xFF727F8F)
                        VehicleFilter.Offline -> Color(0xFF838F9E)
                        VehicleFilter.Moving -> SheetGreen
                        VehicleFilter.Idle -> Color(0xFFF29915)
                        else -> SheetRed
                    }
                    Surface(
                        onClick = { onSelectVehicle(v) },
                        shape = RoundedCornerShape(14.dp),
                        color = SheetCardBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val statusSpriteKey = when (category) {
                            VehicleFilter.Expired -> "expired"
                            VehicleFilter.Inactive -> "inactive"
                            VehicleFilter.Offline -> "offline"
                            VehicleFilter.Moving -> "moving"
                            VehicleFilter.Idle -> "idle"
                            else -> "stopped"
                        }
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VehicleTypeTopDownIcon(
                                iconType = VehicleIconType.fromKey(v.iconTypeKey),
                                statusKey = statusSpriteKey,
                                customIconDataUri = v.customIconDataUri,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = v.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = SheetTextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = v.address,
                                    fontSize = 12.sp,
                                    color = SheetMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${v.speedKmh} km/h",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = statusColor
                            )
                        }
                    }
                }
            }
        }
    }
}

const val SUPPORT_WHATSAPP_NUMBER_LOCAL = com.example.data.DEFAULT_SUPPORT_CONTACT_LOCAL
const val SUPPORT_WHATSAPP_NUMBER_E164 = com.example.data.DEFAULT_SUPPORT_CONTACT_E164

internal fun resolveSupportNumberPair(rawPhone: String?): Pair<String, String> {
    val parsed = rawPhone?.let { com.example.data.normalizeSupportContactNumber(it) }
    return parsed ?: (SUPPORT_WHATSAPP_NUMBER_LOCAL to SUPPORT_WHATSAPP_NUMBER_E164)
}

internal fun extractSupportPhoneCandidate(vararg candidates: String?): String {
    val bdRegex = Regex("""(?:\+?88)?(01[3-9]\d{8})""")
    val genericRegex = Regex("""\+?\d[\d\-\s]{7,15}\d""")
    for (raw in candidates) {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) continue
        val compact = text.replace(" ", "").replace("-", "")
        bdRegex.find(compact)?.let { match ->
            return match.groupValues[1]
        }
        genericRegex.find(text)?.let { match ->
            return match.value.replace(" ", "").replace("-", "")
        }
    }
    return ""
}

internal fun buildWhatsAppSupportMessage(
    accountIdentifier: String,
    userPhoneNumber: String,
    vehicle: FleetVehicle
): String = buildString {
    val cleanAccount = accountIdentifier.trim().ifBlank { "Not provided" }
    val cleanPhone = userPhoneNumber.trim().ifBlank { "Not provided" }
    appendLine("VIP GPS Support Request")
    appendLine("User ID / Account: $cleanAccount")
    appendLine("Phone Number: $cleanPhone")
    appendLine("Vehicle ID: ${vehicle.id}")
    appendLine("Vehicle Name: ${vehicle.name}")
    if (vehicle.plateNumber.isNotBlank()) appendLine("Plate: ${vehicle.plateNumber}")
    if (vehicle.imei.isNotBlank()) appendLine("IMEI: ${vehicle.imei}")
    appendLine("Status: ${vehicle.status.name} (${vehicle.speedKmh} km/h)")
    if (!vehicle.expirationDate.isNullOrBlank()) {
        appendLine("Valid Until: ${vehicle.expirationDate}")
    }
    if (vehicle.address.isNotBlank()) {
        append("Location: ${vehicle.address}")
    }
}.trim()

internal fun buildWhatsAppSupportUrl(
    message: String,
    supportPhone: String = SUPPORT_WHATSAPP_NUMBER_LOCAL
): String {
    val (_, e164) = resolveSupportNumberPair(supportPhone)
    val encoded = URLEncoder.encode(message, StandardCharsets.UTF_8.name()).replace("+", "%20")
    return "https://wa.me/$e164?text=$encoded"
}

internal fun buildWhatsAppDirectSchemeUrl(
    message: String,
    supportPhone: String = SUPPORT_WHATSAPP_NUMBER_LOCAL
): String {
    val (_, e164) = resolveSupportNumberPair(supportPhone)
    val encoded = URLEncoder.encode(message, StandardCharsets.UTF_8.name()).replace("+", "%20")
    return "whatsapp://send?phone=$e164&text=$encoded"
}

internal fun buildDirectSupportSummary(
    accountIdentifier: String,
    vehicles: List<FleetVehicle>
): String = buildString {
    val firstVehicle = vehicles.firstOrNull()
    val detectedPhone = extractSupportPhoneCandidate(
        accountIdentifier,
        firstVehicle?.name,
        firstVehicle?.plateNumber
    )
    appendLine("VIP GPS Live Support")
    if (accountIdentifier.isNotBlank()) {
        appendLine("User ID / Account: ${accountIdentifier.trim()}")
    }
    if (detectedPhone.isNotBlank()) {
        appendLine("Phone Number: $detectedPhone")
    }
    if (vehicles.size == 1 && firstVehicle != null) {
        appendLine("Vehicle ID: ${firstVehicle.id}")
        append("Vehicle Name: ${firstVehicle.name}")
    } else if (vehicles.isNotEmpty()) {
        append("Total Vehicles: ${vehicles.size}")
    }
}.trim().ifBlank { "Hello VIP GPS Support, I need help with my tracking account." }

fun launchDirectWhatsAppSupport(
    context: Context,
    accountIdentifier: String,
    vehicles: List<FleetVehicle>,
    supportPhone: String = SUPPORT_WHATSAPP_NUMBER_LOCAL,
    onShowMessage: (String) -> Unit
) {
    val (displayLocal, _) = resolveSupportNumberPair(supportPhone)
    val message = buildDirectSupportSummary(accountIdentifier, vehicles)
    launchWhatsAppSupport(
        context = context,
        message = message,
        supportPhone = supportPhone,
        onFallbackCopy = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("VIP GPS Support", message))
            onShowMessage("WhatsApp not found; copied support details for $displayLocal")
        }
    )
}

internal fun launchWhatsAppSupport(
    context: Context,
    message: String,
    supportPhone: String = SUPPORT_WHATSAPP_NUMBER_LOCAL,
    onFallbackCopy: () -> Unit
) {
    val schemeUri = Uri.parse(buildWhatsAppDirectSchemeUrl(message, supportPhone))
    val webUri = Uri.parse(buildWhatsAppSupportUrl(message, supportPhone))
    val packageCandidates = listOf("com.whatsapp", "com.whatsapp.w4b")

    for (pkg in packageCandidates) {
        val schemeIntent = Intent(Intent.ACTION_VIEW, schemeUri).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(schemeIntent) }.isSuccess) {
            return
        }
        val webPkgIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(webPkgIntent) }.isSuccess) {
            return
        }
    }

    val genericSchemeIntent = Intent(Intent.ACTION_VIEW, schemeUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(genericSchemeIntent) }.isSuccess) {
        return
    }

    val genericWebIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(genericWebIntent) }.isFailure) {
        onFallbackCopy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleSupportSheet(
    vehicle: FleetVehicle,
    accountIdentifier: String = "",
    supportPhone: String = SUPPORT_WHATSAPP_NUMBER_LOCAL,
    onOpenSupportPortal: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    val (displaySupportPhone, _) = remember(supportPhone) {
        resolveSupportNumberPair(supportPhone)
    }
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var userPhoneNumber by remember(vehicle.id, accountIdentifier) {
        mutableStateOf(
            extractSupportPhoneCandidate(
                accountIdentifier,
                vehicle.name,
                vehicle.plateNumber
            )
        )
    }
    val supportSummary = remember(vehicle, accountIdentifier, userPhoneNumber) {
        buildWhatsAppSupportMessage(
            accountIdentifier = accountIdentifier,
            userPhoneNumber = userPhoneNumber,
            vehicle = vehicle
        )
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFE6F9EE),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.SupportAgent,
                            contentDescription = null,
                            tint = Color(0xFF128C7E),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBangla) "${vehicle.name}-এর সাপোর্ট" else "Support for ${vehicle.name}",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = SheetTextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isBangla) "সাপোর্ট হোয়াটসঅ্যাপ: $displaySupportPhone" else "Support WhatsApp: $displaySupportPhone",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF128C7E)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SheetCardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isBangla) "গাড়ি আইডি: ${vehicle.id}" else "Vehicle ID: ${vehicle.id}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SheetTextDark
                    )
                    if (accountIdentifier.isNotBlank()) {
                        Text(
                            text = if (isBangla) "ইউজার আইডি / অ্যাকাউন্ট: $accountIdentifier" else "User ID / Account: $accountIdentifier",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SheetTextDark
                        )
                    }
                    if (vehicle.imei.isNotBlank()) {
                        Text(
                            text = if (isBangla) "ডিভাইস IMEI: ${vehicle.imei}" else "Device IMEI: ${vehicle.imei}",
                            fontSize = 12.5.sp,
                            color = SheetMuted
                        )
                    }
                    val validStatus = vehicle.expirationDate?.takeIf { it.isNotBlank() } ?: if (isBangla) "সক্রিয়" else "Active"
                    Text(
                        text = if (isBangla) {
                            "মেয়াদ: $validStatus • সর্বশেষ সিঙ্ক: ${vehicle.lastTime}"
                        } else {
                            "Valid until: $validStatus • Last sync: ${vehicle.lastTime}"
                        },
                        fontSize = 12.sp,
                        color = SheetMuted
                    )
                }
            }

            OutlinedTextField(
                value = userPhoneNumber,
                onValueChange = { userPhoneNumber = it },
                label = { Text(if (isBangla) "আপনার ফোন নম্বর" else "Your Phone Number") },
                placeholder = { Text("01XXXXXXXXX") },
                supportingText = {
                    Text(
                        if (isBangla) {
                            "সাপোর্ট টিম হোয়াটসঅ্যাপে আপনার গাড়ি আইডির সাথে দেখাবে"
                        } else {
                            "Shown with your Vehicle ID in Support Team WhatsApp"
                        }
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF128C7E),
                    unfocusedBorderColor = Color(0xFFCBD5E1)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("support_phone_input")
            )

            Button(
                onClick = {
                    launchWhatsAppSupport(
                        context = context,
                        message = supportSummary,
                        supportPhone = displaySupportPhone,
                        onFallbackCopy = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("VIP GPS Support", supportSummary))
                            onShowMessage(
                                if (isBangla) {
                                    "হোয়াটসঅ্যাপ পাওয়া যায়নি; $displaySupportPhone এর জন্য সাপোর্ট তথ্য কপি হয়েছে"
                                } else {
                                    "WhatsApp not found; copied support details for $displaySupportPhone"
                                }
                            )
                        }
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF16A34A),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("support_whatsapp_button")
            ) {
                Icon(
                    imageVector = AppIcons.ChatBubble,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isBangla) "হোয়াটসঅ্যাপ সাপোর্ট ($displaySupportPhone)" else "WhatsApp Support ($displaySupportPhone)",
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenSupportPortal()
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("support_open_portal_button")
            ) {
                Icon(
                    imageVector = AppIcons.Public,
                    contentDescription = null,
                    tint = Color(0xFF0F766E),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (isBangla) "সাপোর্ট পোর্টাল খুলুন" else "Open Support Portal",
                    color = SheetTextDark,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("VIP GPS Support", supportSummary))
                    onShowMessage(
                        if (isBangla) "গাড়ি ও আইডি সাপোর্ট তথ্য কপি হয়েছে" else "Vehicle & ID support details copied"
                    )
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("support_copy_button")
            ) {
                Icon(
                    imageVector = AppIcons.ContentCopy,
                    contentDescription = null,
                    tint = SheetTextDark,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (isBangla) "সাপোর্ট তথ্য কপি করুন" else "Copy Support Details",
                    color = SheetTextDark,
                    fontWeight = FontWeight.SemiBold
                )
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(if (isBangla) "বন্ধ করুন" else "Close", color = SheetMuted, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun EditSimDialog(
    vehicle: FleetVehicle,
    initialSim: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    var simInput by remember(vehicle.id, initialSim) {
        mutableStateOf(initialSim)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isBangla) "ট্র্যাকার সিম (${vehicle.name})" else "Tracker SIM (${vehicle.name})",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isBangla) {
                        "জিপিএস ট্র্যাকারের সিম নম্বর দিন (IMEI: ${vehicle.imei.ifBlank { "—" }}):"
                    } else {
                        "Enter the GPS tracker SIM number (IMEI: ${vehicle.imei.ifBlank { "—" }}):"
                    },
                    fontSize = 13.sp,
                    color = SheetMuted
                )
                OutlinedTextField(
                    value = simInput,
                    onValueChange = { raw ->
                        simInput = raw.filter { it.isDigit() || it == '+' || it == '-' || it == ' ' }.take(20)
                    },
                    label = { Text(if (isBangla) "সিম নম্বর" else "SIM Number") },
                    placeholder = { Text("01XXXXXXXXX") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_sim_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(simInput.trim())
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = SheetRed),
                modifier = Modifier.testTag("edit_sim_save_button")
            ) {
                Text(if (isBangla) "সংরক্ষণ" else "Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("edit_sim_cancel_button")
            ) {
                Text(if (isBangla) "বাতিল" else "Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackerCommandsSheet(
    vehicle: FleetVehicle,
    onSendCommand: (FleetVehicle, String, (Boolean, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sendingCommand by remember { mutableStateOf<String?>(null) }
    var statusFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var customCommand by remember { mutableStateOf("") }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val vibrateAction = remember(context, haptic) { { triggerMapActionVibration(context, haptic) } }

    val quickCommands = remember(isBangla) {
        listOf(
            Triple(
                "engineStop",
                if (isBangla) "ইঞ্জিন বন্ধ (লক)" else "Cut Engine (Lock)",
                if (isBangla) "রিলে কাট / ইঞ্জিন লক কমান্ড পাঠান" else "Send relay cut / engine lock command"
            ),
            Triple(
                "engineResume",
                if (isBangla) "ইঞ্জিন চালু (আনলক)" else "Restore Engine (Unlock)",
                if (isBangla) "ইঞ্জিন পাওয়ার পুনরায় চালু ও আনলক করুন" else "Restore engine power & unlock"
            ),
            Triple(
                "positionSingle",
                if (isBangla) "তাৎক্ষণিক লোকেশন চান" else "Request Live Location",
                if (isBangla) "ট্র্যাকার থেকে সাথে সাথে জিপিএস অবস্থান চান" else "Ask tracker for immediate GPS fix"
            ),
            Triple(
                "deviceStatus",
                if (isBangla) "ডিভাইস স্ট্যাটাস চেক" else "Device Status Check",
                if (isBangla) "ট্র্যাকারের জিএসএম/জিপিএস অবস্থা যাচাই করুন" else "Query GSM/GPS status from tracker"
            )
        )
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isBangla) "ট্র্যাকার কমান্ড" else "Tracker commands",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                color = SheetTextDark
            )
            Text(
                text = "${vehicle.name} • IMEI ${vehicle.imei.ifBlank { "—" }}",
                fontSize = 13.sp,
                color = SheetMuted
            )

            quickCommands.forEach { (cmdType, title, subtitle) ->
                val isBusy = sendingCommand == cmdType
                val isLockCmd = cmdType == "engineStop"
                val accent = if (isLockCmd) SheetRed else if (cmdType == "engineResume") SheetGreen else SheetTextDark
                Surface(
                    onClick = {
                        vibrateAction()
                        if (sendingCommand == null) {
                            sendingCommand = cmdType
                            statusFeedback = null
                            onSendCommand(vehicle, cmdType) { ok, msg ->
                                sendingCommand = null
                                statusFeedback = ok to msg
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = SheetCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracker_cmd_$cmdType")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(accent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = accent,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = when (cmdType) {
                                        "engineStop" -> AppIcons.Lock
                                        "engineResume" -> AppIcons.LockOpen
                                        "positionSingle" -> AppIcons.MyLocation
                                        else -> AppIcons.Dns
                                    },
                                    contentDescription = title,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = title,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                color = SheetTextDark
                            )
                            Text(
                                text = subtitle,
                                fontSize = 12.sp,
                                color = SheetMuted
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = customCommand,
                onValueChange = { customCommand = it.take(120) },
                label = { Text(if (isBangla) "কাস্টম GPRS কমান্ড ধরন" else "Custom GPRS command type") },
                placeholder = { Text(if (isBangla) "যেমন: reboot, odometer, custom..." else "e.g. reboot, odometer, custom...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tracker_custom_command_input")
            )

            Button(
                onClick = {
                    vibrateAction()
                    val trimmed = customCommand.trim()
                    if (trimmed.isNotBlank() && sendingCommand == null) {
                        sendingCommand = "custom"
                        statusFeedback = null
                        onSendCommand(vehicle, trimmed) { ok, msg ->
                            sendingCommand = null
                            statusFeedback = ok to msg
                        }
                    }
                },
                enabled = customCommand.isNotBlank() && sendingCommand == null,
                colors = ButtonDefaults.buttonColors(containerColor = SheetRed),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("tracker_send_custom_command_button")
            ) {
                if (sendingCommand == "custom") {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(if (isBangla) "কমান্ড পাঠান" else "Send Command", fontWeight = FontWeight.SemiBold)
                }
            }

            statusFeedback?.let { (ok, message) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (ok) Color(0xFFECFDF3) else Color(0xFFFEE2E2),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = message,
                        color = if (ok) SheetGreen else SheetRed,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(if (isBangla) "বন্ধ করুন" else "Close", color = SheetMuted, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}


