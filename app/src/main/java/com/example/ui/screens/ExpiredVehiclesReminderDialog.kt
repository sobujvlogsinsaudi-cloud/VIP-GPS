package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.FleetVehicle
import com.example.data.GpswoxApiClient
import com.example.ui.theme.AppIcons
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.launch

/**
 * Groups expired vehicles into balanced cards of 3-4 IDs each (except 1-2 when total <= 2 or 5 -> 3+2).
 */
internal fun buildExpiredVehicleCardPages(expiredVehicles: List<FleetVehicle>): List<List<FleetVehicle>> {
    val n = expiredVehicles.size
    if (n == 0) return emptyList()
    if (n <= 4) return listOf(expiredVehicles)
    if (n == 5) {
        return listOf(
            expiredVehicles.subList(0, 3),
            expiredVehicles.subList(3, 5)
        )
    }
    val rem = n % 4
    val (fours, threes) = when (rem) {
        0 -> (n / 4) to 0
        3 -> (n / 4) to 1
        2 -> ((n / 4) - 1) to 2
        else -> ((n / 4) - 2) to 3
    }
    val pages = ArrayList<List<FleetVehicle>>(fours + threes)
    var index = 0
    repeat(fours) {
        pages += expiredVehicles.subList(index, index + 4)
        index += 4
    }
    repeat(threes) {
        pages += expiredVehicles.subList(index, index + 3)
        index += 3
    }
    return pages
}

@Composable
internal fun ExpiredVehiclesReminderDialog(
    expiredVehicles: List<FleetVehicle>,
    isBangla: Boolean,
    isDarkTheme: Boolean,
    onPayVehicle: (FleetVehicle) -> Unit,
    onOpenRenewalBilling: () -> Unit,
    onOpenExpiredListTab: () -> Unit,
    onDismiss: () -> Unit
) {
    if (expiredVehicles.isEmpty()) return

    val cardPages = remember(expiredVehicles) {
        buildExpiredVehicleCardPages(expiredVehicles)
    }
    val pagerState = rememberPagerState(pageCount = { cardPages.size })
    val scope = rememberCoroutineScope()

    val surfaceBg = if (isDarkTheme) Color(0xFF1A1E26) else Color(0xFFFFFFFF)
    val surfaceBorder = if (isDarkTheme) Color(0xFF333B4A) else Color(0xFFE3E9F3)
    val innerCardBg = if (isDarkTheme) Color(0xFF222834) else Color(0xFFF8FAFE)
    val innerCardBorder = if (isDarkTheme) Color(0xFF384152) else Color(0xFFDCE4F0)
    val dividerColor = if (isDarkTheme) Color(0xFF2F3746) else Color(0xFFE7EDF6)
    val textPrimary = if (isDarkTheme) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val textSecondary = if (isDarkTheme) Color(0xFFA8B3C5) else Color(0xFF526075)
    val headerBrush = if (isDarkTheme) {
        Brush.horizontalGradient(listOf(Color(0xFF3A1621), Color(0xFF271B36)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFFFFF1F2), Color(0xFFF5F3FF)))
    }
    val crimsonAccent = if (isDarkTheme) Color(0xFFF43F5E) else Color(0xFFD91E2A)
    val violetAccent = if (isDarkTheme) Color(0xFFA78BFA) else Color(0xFF7C3AED)
    val idBadgeBg = if (isDarkTheme) Color(0xFF35234A) else Color(0xFFEDE9FE)
    val idBadgeText = if (isDarkTheme) Color(0xFFDDD6FE) else Color(0xFF5B21B6)
    val renewPillBg = if (isDarkTheme) Color(0xFF3E1922) else Color(0xFFFEE2E2)
    val renewPillText = if (isDarkTheme) Color(0xFFFDA4AF) else Color(0xFFB91C1C)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = surfaceBg,
            border = BorderStroke(1.dp, surfaceBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .testTag("expired_reminder_dialog")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Hero Gradient Reminder Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBrush)
                        .padding(start = 16.dp, top = 14.dp, end = 6.dp, bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(crimsonAccent, violetAccent)
                                    )
                                )
                        ) {
                            Icon(
                                imageVector = AppIcons.NotificationsActive,
                                contentDescription = if (isBangla) "মেয়াদ শেষ রিমাইন্ডার" else "Expired reminder",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (isBangla) "মেয়াদ শেষ গাড়ির রিমাইন্ডার" else "Expired Vehicles Reminder",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                lineHeight = 21.sp,
                                color = textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("expired_reminder_title")
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = crimsonAccent.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = if (isBangla) {
                                            "মোট ${expiredVehicles.size}টি গাড়ি এক্সপায়ার"
                                        } else {
                                            "${expiredVehicles.size} expired"
                                        },
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        color = crimsonAccent,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = if (isBangla) "রিনিউ করতে ট্যাপ করুন" else "Tap any ID to renew",
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 11.5.sp,
                                    color = textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("expired_reminder_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = if (isBangla) "বন্ধ করুন" else "Close",
                                tint = textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = dividerColor, thickness = 1.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Card System: 3-4 expired vehicle IDs per swipeable card
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        pageSpacing = 10.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("expired_reminder_pager")
                    ) { pageIndex ->
                        val pageVehicles = cardPages[pageIndex]
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = innerCardBg,
                            border = BorderStroke(1.dp, innerCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("expired_reminder_card_$pageIndex")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // Card Header Bar
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (cardPages.size > 1) {
                                            if (isBangla) {
                                                "কার্ড ${pageIndex + 1} / ${cardPages.size}"
                                            } else {
                                                "Card ${pageIndex + 1} of ${cardPages.size}"
                                            }
                                        } else {
                                            if (isBangla) "এক্সপায়ার গাড়ির আইডি" else "Expired Vehicle IDs"
                                        },
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = textSecondary
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = violetAccent.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = if (isBangla) {
                                                "${pageVehicles.size}টি আইডি"
                                            } else {
                                                "${pageVehicles.size} IDs"
                                            },
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = violetAccent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                HorizontalDivider(color = dividerColor, thickness = 1.dp)

                                // 3-4 Vehicle ID Rows inside this Card
                                pageVehicles.forEachIndexed { idx, vehicle ->
                                    val dateLabel = remember(vehicle.expirationDate) {
                                        GpswoxApiClient.formatExpiredDateDdMmmYyyy(vehicle.expirationDate)
                                    }
                                    val plateOrImei = remember(vehicle.plateNumber, vehicle.imei, vehicle.name) {
                                        vehicle.plateNumber
                                            .takeIf { it.isNotBlank() && !it.equals(vehicle.name, ignoreCase = true) }
                                            ?: vehicle.imei.takeIf { it.isNotBlank() && !it.equals(vehicle.name, ignoreCase = true) }
                                                ?.let { "IMEI •${it.takeLast(6)}" }
                                    }
                                    val subtitleText = buildString {
                                        if (!plateOrImei.isNullOrBlank()) {
                                            append(plateOrImei)
                                            append(" • ")
                                        }
                                        if (dateLabel != null) {
                                            append(if (isBangla) "মেয়াদ শেষ: $dateLabel" else "Exp: $dateLabel")
                                        } else {
                                            append(if (isBangla) "মেয়াদ শেষ" else "Expired")
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .clickable { onPayVehicle(vehicle) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                            .testTag("expired_reminder_item_${vehicle.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        // Prominent ID Pill
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = idBadgeBg,
                                            border = BorderStroke(1.dp, violetAccent.copy(alpha = 0.25f)),
                                            modifier = Modifier.testTag("expired_reminder_id_${vehicle.id}")
                                        ) {
                                            Text(
                                                text = "ID: ${vehicle.id}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.5.sp,
                                                color = idBadgeText,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = vehicle.name,
                                                fontFamily = PlusJakartaSansFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = subtitleText,
                                                fontFamily = PlusJakartaSansFontFamily,
                                                fontSize = 11.5.sp,
                                                color = textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Surface(
                                            shape = CircleShape,
                                            color = renewPillBg
                                        ) {
                                            Text(
                                                text = if (isBangla) "রিনিউ" else "Renew",
                                                fontFamily = PlusJakartaSansFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = renewPillText,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    if (idx < pageVehicles.lastIndex) {
                                        HorizontalDivider(
                                            color = dividerColor,
                                            thickness = 1.dp,
                                            modifier = Modifier.padding(horizontal = 12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Card Pagination Strip when more than 4 expired vehicles exist
                    if (cardPages.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                                    scope.launch { pagerState.animateScrollToPage(prev) }
                                },
                                enabled = pagerState.currentPage > 0,
                                modifier = Modifier.testTag("expired_reminder_prev_card")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = if (isBangla) "আগের কার্ড" else "Previous card",
                                    tint = if (pagerState.currentPage > 0) textPrimary else textSecondary.copy(alpha = 0.35f)
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(cardPages.size) { index ->
                                    val selected = pagerState.currentPage == index
                                    Box(
                                        modifier = Modifier
                                            .height(7.dp)
                                            .width(if (selected) 20.dp else 7.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) crimsonAccent else textSecondary.copy(alpha = 0.35f)
                                            )
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    val next = (pagerState.currentPage + 1).coerceAtMost(cardPages.lastIndex)
                                    scope.launch { pagerState.animateScrollToPage(next) }
                                },
                                enabled = pagerState.currentPage < cardPages.lastIndex,
                                modifier = Modifier.testTag("expired_reminder_next_card")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = if (isBangla) "পরের কার্ড" else "Next card",
                                    tint = if (pagerState.currentPage < cardPages.lastIndex) textPrimary else textSecondary.copy(alpha = 0.35f)
                                )
                            }
                        }
                    }

                    // Bottom Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onOpenExpiredListTab,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, innerCardBorder),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("expired_reminder_view_list_btn")
                        ) {
                            Text(
                                text = if (isBangla) "তালিকা দেখুন" else "View List",
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                                color = textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = {
                                if (expiredVehicles.size == 1) {
                                    onPayVehicle(expiredVehicles.first())
                                } else {
                                    onOpenRenewalBilling()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = crimsonAccent,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("expired_reminder_pay_btn")
                        ) {
                            Icon(
                                imageVector = AppIcons.CreditCard,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (expiredVehicles.size == 1) {
                                    if (isBangla) "বিল পরিশোধ" else "Pay Bill"
                                } else {
                                    if (isBangla) "সব বিল দিন" else "Pay All (${expiredVehicles.size})"
                                },
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
