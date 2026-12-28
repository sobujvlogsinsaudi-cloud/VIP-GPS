package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.FleetVehicle
import com.example.data.PortalPreferences
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.theme.AppIcons
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.util.Locale

private sealed interface FuelEditorTarget {
    data object DefaultAll : FuelEditorTarget
    data class Vehicle(val vehicle: FleetVehicle) : FuelEditorTarget
}

internal fun computeFuelCostPerKm(pricePerLitre: Double?, kmPerLitre: Double?): Double? {
    val cleanPrice = pricePerLitre?.takeIf { it > 0.0 } ?: return null
    val cleanMileage = kmPerLitre?.takeIf { it > 0.0 } ?: return null
    return cleanPrice / cleanMileage
}

internal fun resolveEffectiveFuelPair(
    vehiclePrice: Double?,
    vehicleMileage: Double?,
    defaultPrice: Double?,
    defaultMileage: Double?
): Pair<Double?, Double?> {
    val effPrice = vehiclePrice?.takeIf { it > 0.0 } ?: defaultPrice?.takeIf { it > 0.0 }
    val effMileage = vehicleMileage?.takeIf { it > 0.0 } ?: defaultMileage?.takeIf { it > 0.0 }
    return effPrice to effMileage
}

@Composable
fun SetFuelPriceScreen(
    preferences: PortalPreferences,
    vehicles: List<FleetVehicle>,
    onSaveDefaultFuel: (Double?, Double?) -> Unit,
    onSaveVehicleFuel: (FleetVehicle, Double?, Double?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isRefreshingFleet: Boolean = false,
    onRefreshFleet: () -> Unit = {}
) {
    BackHandler(onBack = onDismiss)
    val isDark = !preferences.themeMode.equals("Light", ignoreCase = true)
    val palette = if (isDark) DarkSettingsPalette else LightSettingsPalette
    val isBangla = preferences.appLanguage.contains("বাংলা")
    val currencySymbol = currencySymbolForCode(preferences.billingCurrency)
    var editorTarget by remember { mutableStateOf<FuelEditorTarget?>(null) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val orderedVehicles = remember(vehicles) {
        vehicles.sortedBy { it.name.lowercase(Locale.US) }
    }
    val filteredVehicles = remember(orderedVehicles, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) orderedVehicles
        else orderedVehicles.filter {
            it.name.lowercase(Locale.US).contains(q) ||
                it.plateNumber.lowercase(Locale.US).contains(q) ||
                it.imei.lowercase(Locale.US).contains(q)
        }
    }
    val configuredVehicles = remember(filteredVehicles, preferences.vehicleOverrides) {
        filteredVehicles.filter { v ->
            val ov = preferences.vehicleOverrides[v.id]
            (ov?.fuelPricePerLitre ?: 0.0) > 0.0 || (ov?.kmPerLitre ?: 0.0) > 0.0
        }
    }
    val needsPriceVehicles = remember(filteredVehicles, preferences.vehicleOverrides) {
        filteredVehicles.filter { v ->
            val ov = preferences.vehicleOverrides[v.id]
            (ov?.fuelPricePerLitre ?: 0.0) <= 0.0 && (ov?.kmPerLitre ?: 0.0) <= 0.0
        }
    }

    val defaultPrice = preferences.defaultFuelPrice?.takeIf { it > 0.0 }
    val defaultMileage = preferences.defaultKmPerLitre?.takeIf { it > 0.0 }
    val defaultCostPerKm = computeFuelCostPerKm(defaultPrice, defaultMileage)

    CompositionLocalProvider(LocalSettingsPalette provides palette) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(palette.bg),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top bar matching Screenshot 1
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("fuel_price_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isBangla) "পেছনে যান" else "Back",
                            tint = palette.textPrimary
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
                            color = SettingsCrimson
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
                            text = if (isBangla) "গাড়ির জ্বালানি মূল্য" else "Set fuel price",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            color = palette.textPrimary
                        )
                    }
                    if (orderedVehicles.size > 8) {
                        IconButton(
                            onClick = {
                                if (searchExpanded) {
                                    searchExpanded = false
                                    searchQuery = ""
                                } else {
                                    searchExpanded = true
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("fuel_price_search_toggle")
                        ) {
                            Icon(
                                imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = if (isBangla) "গাড়ি খুঁজুন" else "Search vehicles",
                                tint = palette.textPrimary
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = searchExpanded) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = if (isBangla) "গাড়ির নাম বা নম্বর দিয়ে খুঁজুন..." else "Search vehicle name or plate...",
                                color = palette.textSecondary
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = palette.textSecondary
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Clear",
                                        tint = palette.textSecondary
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SettingsCrimson,
                            unfocusedBorderColor = palette.cardBorder,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedContainerColor = palette.cardBg,
                            unfocusedContainerColor = palette.cardBg
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 10.dp)
                            .testTag("fuel_price_search_input")
                    )
                }

                AppPullToRefreshBox(
                    isRefreshing = isRefreshingFleet,
                    onRefresh = onRefreshFleet,
                    contentAlignment = Alignment.TopCenter,
                    testTag = "fuel_price_pull_refresh",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("set_fuel_price_list"),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp)
                    ) {
                    // Hero card: Default for all vehicles
                    item(key = "default_hero") {
                        val heroGradient = if (isDark) {
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF1F242E), Color(0xFF2B221B)),
                                start = Offset(0f, 300f),
                                end = Offset(900f, 0f)
                            )
                        } else {
                            Brush.linearGradient(
                                colors = listOf(Color(0xFFFFFFFF), Color(0xFFFAF0E4)),
                                start = Offset(0f, 300f),
                                end = Offset(900f, 0f)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, palette.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(heroGradient)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isDark) Color(0xFF3A2418) else Color(0xFFFDECE2)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.LocalGasStation,
                                            contentDescription = null,
                                            tint = Color(0xFFEA580C),
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = if (isBangla) "সব গাড়ির জন্য ডিফল্ট" else "Default for all vehicles",
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp,
                                            color = palette.textPrimary
                                        )
                                        Text(
                                            text = if (isBangla) {
                                                "যে গাড়ির নিজস্ব দাম নেই সেখানে এটি ব্যবহার হবে"
                                            } else {
                                                "Used when a vehicle has no price of its own"
                                            },
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontSize = 13.5.sp,
                                            lineHeight = 18.sp,
                                            color = palette.textSecondary
                                        )
                                    }
                                    TextButton(
                                        onClick = { editorTarget = FuelEditorTarget.DefaultAll },
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("fuel_default_edit_button")
                                    ) {
                                        Text(
                                            text = if (isBangla) "পরিবর্তন" else "Edit",
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            color = SettingsCrimson
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FuelSummaryMiniTile(
                                        label = if (isBangla) "জ্বালানি দাম" else "Fuel price",
                                        value = defaultPrice?.let { "$currencySymbol ${formatFuelValue(it)}/L" }
                                            ?: if (isBangla) "সেট নেই" else "Not set",
                                        isDark = isDark,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FuelSummaryMiniTile(
                                        label = if (isBangla) "মাইলেজ" else "Mileage",
                                        value = defaultMileage?.let { "${formatFuelValue(it)} km/l" }
                                            ?: if (isBangla) "সেট নেই" else "Not set",
                                        isDark = isDark,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FuelSummaryMiniTile(
                                        label = if (isBangla) "প্রতি কিমি খরচ" else "Cost per km",
                                        value = defaultCostPerKm?.let {
                                            "$currencySymbol ${String.format(Locale.US, "%.2f", it)}"
                                        } ?: if (isBangla) "সেট নেই" else "Not set",
                                        isDark = isDark,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                    }

                    // Configured vehicles section (virtualized grouped card)
                    if (configuredVehicles.isNotEmpty()) {
                        item(key = "configured_header") {
                            SettingsGroupHeader(
                                title = if (isBangla) {
                                    "কাস্টম মূল্য · ${configuredVehicles.size}"
                                } else {
                                    "CUSTOM PRICE · ${configuredVehicles.size}"
                                }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        itemsIndexed(
                            items = configuredVehicles,
                            key = { _, v -> "configured_${v.id}" }
                        ) { idx, vehicle ->
                            val ov = preferences.vehicleOverrides[vehicle.id]
                            val (effPrice, effMileage) = resolveEffectiveFuelPair(
                                vehiclePrice = ov?.fuelPricePerLitre,
                                vehicleMileage = ov?.kmPerLitre,
                                defaultPrice = defaultPrice,
                                defaultMileage = defaultMileage
                            )
                            val effCost = computeFuelCostPerKm(effPrice, effMileage)
                            val subtitle = buildString {
                                if (effPrice != null) {
                                    append("$currencySymbol ${formatFuelValue(effPrice)}/L")
                                }
                                if (effMileage != null) {
                                    if (isNotEmpty()) append(" · ")
                                    append("${formatFuelValue(effMileage)} km/l")
                                }
                                if (effCost != null) {
                                    append(" · $currencySymbol ${String.format(Locale.US, "%.2f", effCost)}/km")
                                }
                            }.ifBlank { "Custom setting saved" }

                            GroupedCardRowContainer(
                                isFirst = idx == 0,
                                isLast = idx == configuredVehicles.lastIndex,
                                cardBg = palette.cardBg,
                                borderColor = palette.cardBorder,
                                dividerColor = palette.divider
                            ) {
                                FuelVehicleRow(
                                    vehicle = vehicle,
                                    subtitle = subtitle,
                                    pillText = if (isBangla) "পরিবর্তন" else "Edit",
                                    pillBg = if (isDark) Color(0xFF173324) else Color(0xFFE7F7ED),
                                    pillTextColor = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D),
                                    onClick = { editorTarget = FuelEditorTarget.Vehicle(vehicle) }
                                )
                            }
                        }

                        item(key = "configured_spacer") {
                            Spacer(modifier = Modifier.height(18.dp))
                        }
                    }

                    // Needs a price section (virtualized grouped card matching Screenshot 1)
                    if (needsPriceVehicles.isNotEmpty()) {
                        item(key = "needs_price_header") {
                            SettingsGroupHeader(
                                title = if (isBangla) {
                                    "মূল্য সেট প্রয়োজন · ${needsPriceVehicles.size}"
                                } else {
                                    "NEEDS A PRICE · ${needsPriceVehicles.size}"
                                }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        itemsIndexed(
                            items = needsPriceVehicles,
                            key = { _, v -> "needs_${v.id}" }
                        ) { idx, vehicle ->
                            val subtitle = if (defaultCostPerKm != null) {
                                if (isBangla) {
                                    "ডিফল্ট ব্যবহৃত · $currencySymbol ${String.format(Locale.US, "%.2f", defaultCostPerKm)}/km"
                                } else {
                                    "Using default · $currencySymbol ${String.format(Locale.US, "%.2f", defaultCostPerKm)}/km"
                                }
                            } else {
                                if (isBangla) "এই গাড়ির জ্বালানি খরচ দেখানো হচ্ছে না"
                                else "No fuel cost shows for this vehicle"
                            }
                            GroupedCardRowContainer(
                                isFirst = idx == 0,
                                isLast = idx == needsPriceVehicles.lastIndex,
                                cardBg = palette.cardBg,
                                borderColor = palette.cardBorder,
                                dividerColor = palette.divider
                            ) {
                                FuelVehicleRow(
                                    vehicle = vehicle,
                                    subtitle = subtitle,
                                    pillText = if (isBangla) "দাম সেট করুন" else "Set price",
                                    pillBg = if (isDark) Color(0xFF3A2D18) else Color(0xFFFDF1DE),
                                    pillTextColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309),
                                    onClick = { editorTarget = FuelEditorTarget.Vehicle(vehicle) }
                                )
                            }
                        }
                    } else if (configuredVehicles.isEmpty()) {
                        item(key = "empty_vehicles") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = palette.cardBg,
                                border = BorderStroke(1.dp, palette.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.LocalGasStation,
                                        contentDescription = null,
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = if (searchQuery.isNotBlank()) {
                                            if (isBangla) "কোনো গাড়ি পাওয়া যায়নি" else "No matching vehicles"
                                        } else {
                                            if (isBangla) "গাড়ির তালিকা লোড হচ্ছে বা খালি" else "No vehicles loaded yet"
                                        },
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 14.sp,
                                        color = palette.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }

            editorTarget?.let { target ->
                when (target) {
                    is FuelEditorTarget.DefaultAll -> {
                        FuelPriceEditorBottomSheet(
                            title = if (isBangla) "সব গাড়ির জন্য ডিফল্ট" else "Default for all vehicles",
                            subtitle = if (isBangla) {
                                "যে গাড়ির নিজস্ব দাম বা মাইলেজ নেই সেখানে এটি ব্যবহার হবে।"
                            } else {
                                "Used when a vehicle has no price or mileage of its own."
                            },
                            initialPrice = defaultPrice,
                            initialMileage = defaultMileage,
                            fallbackPrice = null,
                            fallbackMileage = null,
                            currencySymbol = currencySymbol,
                            isBangla = isBangla,
                            onSave = { price, mileage ->
                                onSaveDefaultFuel(price, mileage)
                                editorTarget = null
                            },
                            onDismiss = { editorTarget = null }
                        )
                    }
                    is FuelEditorTarget.Vehicle -> {
                        val ov = preferences.vehicleOverrides[target.vehicle.id]
                        FuelPriceEditorBottomSheet(
                            title = target.vehicle.name,
                            subtitle = if (isBangla) {
                                "ডিফল্ট ব্যবহার করতে ঘর খালি রাখুন।"
                            } else {
                                "Leave a box empty to use the default."
                            },
                            initialPrice = ov?.fuelPricePerLitre?.takeIf { it > 0.0 },
                            initialMileage = ov?.kmPerLitre?.takeIf { it > 0.0 },
                            fallbackPrice = defaultPrice,
                            fallbackMileage = defaultMileage,
                            currencySymbol = currencySymbol,
                            isBangla = isBangla,
                            onSave = { price, mileage ->
                                onSaveVehicleFuel(target.vehicle, price, mileage)
                                editorTarget = null
                            },
                            onDismiss = { editorTarget = null }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupedCardRowContainer(
    isFirst: Boolean,
    isLast: Boolean,
    cardBg: Color,
    borderColor: Color,
    dividerColor: Color,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(
        topStart = if (isFirst) 18.dp else 0.dp,
        topEnd = if (isFirst) 18.dp else 0.dp,
        bottomStart = if (isLast) 18.dp else 0.dp,
        bottomEnd = if (isLast) 18.dp else 0.dp
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardBg)
            .drawBehind {
                if (size.width <= 1f || size.height <= 1f) return@drawBehind
                val strokePx = 1.dp.toPx()
                // Left & right card borders
                drawLine(
                    color = borderColor,
                    start = Offset(0f, 0f),
                    end = Offset(0f, size.height),
                    strokeWidth = strokePx
                )
                drawLine(
                    color = borderColor,
                    start = Offset(size.width, 0f),
                    end = Offset(size.width, size.height),
                    strokeWidth = strokePx
                )
                if (isFirst) {
                    drawLine(
                        color = borderColor,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, 0f),
                        strokeWidth = strokePx
                    )
                }
                if (isLast) {
                    drawLine(
                        color = borderColor,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = strokePx
                    )
                } else {
                    drawLine(
                        color = dividerColor,
                        start = Offset(16.dp.toPx(), size.height),
                        end = Offset(size.width - 16.dp.toPx(), size.height),
                        strokeWidth = 0.8.dp.toPx()
                    )
                }
            }
    ) {
        content()
    }
}

@Composable
private fun FuelSummaryMiniTile(
    label: String,
    value: String,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalSettingsPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) Color(0xFF282F3C) else Color(0xFFEDF0F5),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 12.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FuelVehicleRow(
    vehicle: FleetVehicle,
    subtitle: String,
    pillText: String,
    pillBg: Color,
    pillTextColor: Color,
    onClick: () -> Unit
) {
    val palette = LocalSettingsPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag("fuel_vehicle_row_${vehicle.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = vehicle.name,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.5.sp,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 13.5.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = pillBg
        ) {
            Text(
                text = pillText,
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = pillTextColor,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FuelPriceEditorBottomSheet(
    title: String,
    subtitle: String,
    initialPrice: Double?,
    initialMileage: Double?,
    fallbackPrice: Double?,
    fallbackMileage: Double?,
    currencySymbol: String,
    isBangla: Boolean,
    onSave: (Double?, Double?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSettingsPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var priceText by remember(title, initialPrice) {
        mutableStateOf(
            initialPrice?.takeIf { it > 0.0 }?.let { formatFuelValue(it) }.orEmpty()
        )
    }
    var mileageText by remember(title, initialMileage) {
        mutableStateOf(
            initialMileage?.takeIf { it > 0.0 }?.let { formatFuelValue(it) }.orEmpty()
        )
    }

    val parsedPrice = priceText.toDoubleOrNull()?.takeIf { it > 0.0 }
    val parsedMileage = mileageText.toDoubleOrNull()?.takeIf { it > 0.0 }
    val (effectivePrice, effectiveMileage) = resolveEffectiveFuelPair(
        vehiclePrice = parsedPrice,
        vehicleMileage = parsedMileage,
        defaultPrice = fallbackPrice,
        defaultMileage = fallbackMileage
    )
    val costPerKm = computeFuelCostPerKm(effectivePrice, effectiveMileage)
    val hasInitialValues = (initialPrice ?: 0.0) > 0.0 || (initialMileage ?: 0.0) > 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBg,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = palette.divider)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (hasInitialValues || priceText.isNotEmpty() || mileageText.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            priceText = ""
                            mileageText = ""
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("fuel_clear_button")
                    ) {
                        Text(
                            text = if (isBangla) "মুছুন" else "Clear",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = SettingsCrimson
                        )
                    }
                }
            }
            Text(
                text = subtitle,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 15.sp,
                color = palette.textSecondary
            )

            Text(
                text = if (isBangla) "জ্বালানি দাম" else "Fuel price",
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = 2.dp)
            )
            OutlinedTextField(
                value = priceText,
                onValueChange = { raw -> priceText = sanitizeDecimalInput(raw) },
                placeholder = {
                    Text(
                        text = fallbackPrice?.let { formatFuelValue(it) } ?: "0.00",
                        color = palette.textSecondary.copy(alpha = 0.7f)
                    )
                },
                trailingIcon = {
                    Text(
                        text = if (isBangla) "প্রতি লিটার" else "per litre",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 15.sp,
                        color = palette.textPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.padding(end = 14.dp)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SettingsCrimson,
                    unfocusedBorderColor = palette.cardBorder,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    cursorColor = SettingsCrimson,
                    focusedContainerColor = palette.cardBg,
                    unfocusedContainerColor = palette.cardBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fuel_price_input")
            )

            Text(
                text = if (isBangla) "মাইলেজ" else "Mileage",
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textSecondary
            )
            OutlinedTextField(
                value = mileageText,
                onValueChange = { raw -> mileageText = sanitizeDecimalInput(raw) },
                placeholder = {
                    Text(
                        text = fallbackMileage?.let { formatFuelValue(it) } ?: "0.00",
                        color = palette.textSecondary.copy(alpha = 0.7f)
                    )
                },
                trailingIcon = {
                    Text(
                        text = "km/l",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 15.sp,
                        color = palette.textPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.padding(end = 14.dp)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SettingsCrimson,
                    unfocusedBorderColor = palette.cardBorder,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    cursorColor = SettingsCrimson,
                    focusedContainerColor = palette.cardBg,
                    unfocusedContainerColor = palette.cardBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fuel_mileage_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isBangla) "প্রতি কিমি খরচ" else "Cost per km",
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 15.5.sp,
                    color = palette.textSecondary
                )
                Text(
                    text = costPerKm?.let {
                        "$currencySymbol ${String.format(Locale.US, "%.2f", it)}"
                    } ?: if (isBangla) "সেট নেই" else "Not set",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = if (costPerKm != null) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 15.5.sp,
                    color = if (costPerKm != null) palette.textPrimary else palette.textSecondary,
                    modifier = Modifier.testTag("fuel_cost_per_km_text")
                )
            }

            Button(
                onClick = { onSave(parsedPrice, parsedMileage) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SettingsCrimson,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("fuel_save_button")
            ) {
                Text(
                    text = if (isBangla) "সংরক্ষণ করুন" else "Save",
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
            }
        }
    }
}

private fun sanitizeDecimalInput(raw: String): String {
    val normalized = raw.replace(',', '.')
    val sb = StringBuilder()
    var seenDot = false
    for (ch in normalized) {
        if (ch.isDigit()) {
            sb.append(ch)
        } else if (ch == '.' && !seenDot) {
            seenDot = true
            sb.append(ch)
        }
        if (sb.length >= 8) break
    }
    return sb.toString()
}
