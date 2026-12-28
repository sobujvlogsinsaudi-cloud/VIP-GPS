package com.example.ui.components

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.data.GpswoxApiClient
import com.example.ui.theme.AppIcons
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.util.Locale

internal data class VehicleLiveShareTarget(
    val vehicleName: String,
    val plateNumber: String = "",
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Int = 0,
    val speedUnitLabel: String = "km/h",
    val address: String? = null,
    val statusLabel: String? = null,
    val timestampLabel: String? = null,
    val playbackSummaryText: String? = null
) {
    val hasValidCoordinates: Boolean
        get() = latitude != 0.0 || longitude != 0.0

    val googleMapsUrl: String
        get() = String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", latitude, longitude)
}

internal fun buildVehicleLiveShareMessage(
    target: VehicleLiveShareTarget,
    isBangla: Boolean
): String {
    val safeAddress = GpswoxApiClient.sanitizeAddressForDisplay(target.address).orEmpty()
    val statusPart = target.statusLabel?.takeIf { it.isNotBlank() }
    val speedPart = "${target.speedKmh} ${target.speedUnitLabel}"
    val motionSummary = if (statusPart != null) "$statusPart • $speedPart" else speedPart

    return buildString {
        if (isBangla) {
            append("VIP GPS লাইভ লোকেশন: ${target.vehicleName}")
        } else {
            append("VIP GPS Live Location: ${target.vehicleName}")
        }
        val cleanPlate = target.plateNumber.trim()
        if (cleanPlate.isNotEmpty() && !cleanPlate.equals(target.vehicleName.trim(), ignoreCase = true)) {
            append(" ($cleanPlate)")
        }
        append("\n")
        append(if (isBangla) "অবস্থা: $motionSummary" else "Status: $motionSummary")
        if (safeAddress.isNotEmpty()) {
            append("\n")
            append(if (isBangla) "লোকেশন: $safeAddress" else "Location: $safeAddress")
        }
        val cleanTime = target.timestampLabel?.trim().orEmpty()
        if (cleanTime.isNotEmpty()) {
            append("\n")
            append(if (isBangla) "সময়: $cleanTime" else "Updated: $cleanTime")
        }
        if (target.hasValidCoordinates) {
            append("\n")
            append(if (isBangla) "গুগল ম্যাপ: ${target.googleMapsUrl}" else "Google Maps: ${target.googleMapsUrl}")
        }
    }
}

internal fun copyShareTextToClipboard(
    context: Context,
    label: String,
    text: String,
    successMessage: String,
    onShowMessage: (String) -> Unit
): Boolean {
    return runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text)) ?: return@runCatching false
        onShowMessage(successMessage)
        true
    }.getOrDefault(false)
}

internal fun launchShareTextChooser(
    context: Context,
    subject: String,
    text: String,
    chooserTitle: String,
    isBangla: Boolean,
    onShowMessage: (String) -> Unit
) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
        if (context !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    val started = runCatching {
        context.startActivity(chooser)
        true
    }.getOrDefault(false)

    if (!started) {
        val copied = copyShareTextToClipboard(
            context = context,
            label = subject,
            text = text,
            successMessage = if (isBangla) {
                "শেয়ার করার অ্যাপ পাওয়া যায়নি — লোকেশন লিংক কপি হয়েছে"
            } else {
                "No share app found — location link copied"
            },
            onShowMessage = onShowMessage
        )
        if (!copied) {
            onShowMessage(if (isBangla) "শেয়ার করা সম্ভব হয়নি" else "Unable to share location")
        }
    }
}

internal fun launchWhatsAppShareText(
    context: Context,
    subject: String,
    text: String,
    chooserTitle: String,
    isBangla: Boolean,
    onShowMessage: (String) -> Unit
) {
    for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
        val waIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(pkg)
            putExtra(Intent.EXTRA_TEXT, text)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val launched = runCatching {
            if (waIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(waIntent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (launched) return
    }
    launchShareTextChooser(
        context = context,
        subject = subject,
        text = text,
        chooserTitle = chooserTitle,
        isBangla = isBangla,
        onShowMessage = onShowMessage
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareLiveLocationSheet(
    target: VehicleLiveShareTarget,
    isBangla: Boolean,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sanitizedAddress = remember(target.address) {
        GpswoxApiClient.sanitizeAddressForDisplay(target.address)
    }
    val shareMessage = remember(target, isBangla) {
        buildVehicleLiveShareMessage(target, isBangla)
    }
    val subject = remember(target.vehicleName, isBangla) {
        if (isBangla) "${target.vehicleName} লাইভ লোকেশন" else "${target.vehicleName} Live Location"
    }
    val chooserTitle = remember(isBangla) {
        if (isBangla) "গাড়ির লাইভ লোকেশন শেয়ার করুন" else "Share vehicle live location"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        contentColor = Color(0xFF0E2546)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .testTag("share_live_location_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE7F7EB)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = Color(0xFF15803D),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBangla) "লাইভ লোকেশন শেয়ার করুন" else "Share Live Location",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF0E2546)
                    )
                    Text(
                        text = buildString {
                            append(target.vehicleName)
                            if (target.statusLabel != null) {
                                append(" • ${target.statusLabel}")
                            }
                            append(" (${target.speedKmh} ${target.speedUnitLabel})")
                        },
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = sanitizedAddress ?: if (isBangla) {
                            "রোড ও এলাকার নাম আপডেট হচ্ছে"
                        } else {
                            "Live GPS location ready to share"
                        },
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!target.timestampLabel.isNullOrBlank()) {
                        Text(
                            text = if (isBangla) "সময়: ${target.timestampLabel}" else "Updated: ${target.timestampLabel}",
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    if (target.hasValidCoordinates) {
                        Text(
                            text = target.googleMapsUrl,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.5.sp,
                            color = Color(0xFF15803D),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("share_live_maps_url")
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onDismiss()
                    launchShareTextChooser(
                        context = context,
                        subject = subject,
                        text = shareMessage,
                        chooserTitle = chooserTitle,
                        isBangla = isBangla,
                        onShowMessage = onShowMessage
                    )
                },
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF16A34A),
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(vertical = 13.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("share_live_anyone_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isBangla) {
                        "যেকোনো অ্যাপে শেয়ার করুন"
                    } else {
                        "Share to Anyone (WhatsApp / SMS / Apps)"
                    },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        launchWhatsAppShareText(
                            context = context,
                            subject = subject,
                            text = shareMessage,
                            chooserTitle = chooserTitle,
                            isBangla = isBangla,
                            onShowMessage = onShowMessage
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFF22C55E)),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("share_live_whatsapp_button")
                ) {
                    Text(
                        text = "WhatsApp",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF15803D),
                        fontSize = 13.5.sp
                    )
                }

                OutlinedButton(
                    onClick = {
                        copyShareTextToClipboard(
                            context = context,
                            label = subject,
                            text = shareMessage,
                            successMessage = if (isBangla) {
                                "লাইভ লোকেশন কপি হয়েছে — যেকোনো জায়গায় পেস্ট করুন"
                            } else {
                                "Live location copied — paste anywhere to share"
                            },
                            onShowMessage = onShowMessage
                        )
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("share_live_copy_button")
                ) {
                    Icon(
                        imageVector = AppIcons.ContentCopy,
                        contentDescription = null,
                        tint = Color(0xFF0E2546),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isBangla) "লিংক কপি" else "Copy Link",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0E2546),
                        fontSize = 13.5.sp
                    )
                }
            }

            if (!target.playbackSummaryText.isNullOrBlank()) {
                OutlinedButton(
                    onClick = {
                        val summaryText = target.playbackSummaryText
                        onDismiss()
                        launchShareTextChooser(
                            context = context,
                            subject = if (isBangla) "${target.vehicleName} ট্রিপ সারসংক্ষেপ" else "${target.vehicleName} Trip Summary",
                            text = summaryText,
                            chooserTitle = if (isBangla) "ট্রিপ সারসংক্ষেপ শেয়ার করুন" else "Share trip summary",
                            isBangla = isBangla,
                            onShowMessage = onShowMessage
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 46.dp)
                        .testTag("share_playback_summary_button")
                ) {
                    Text(
                        text = if (isBangla) "রুট ও ট্রিপ সারসংক্ষেপ শেয়ার করুন" else "Share Route & Trip Summary",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF475569),
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
