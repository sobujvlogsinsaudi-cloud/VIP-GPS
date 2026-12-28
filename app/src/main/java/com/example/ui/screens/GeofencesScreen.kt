package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.FleetGeofence
import com.example.data.FleetVehicle
import com.example.data.GeoPoint
import com.example.ui.components.AppPullToRefreshBox
import com.example.ui.theme.AppIcons
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private val GeoRed = Color(0xFFD91E2A)
private val GeoNavy = Color(0xFF0E2546)
private val GeoMuted = Color(0xFF64748B)
private val GeoBorder = Color(0xFFE2E8F0)
private val GeoIndigo = Color(0xFF4F46E5)

private val ZoneColorSwatches = listOf(
    "#D91E2A",
    "#16A34A",
    "#2563EB",
    "#F59E0B",
    "#7C3AED"
)

@Composable
fun GeofencesScreen(
    geofences: List<FleetGeofence>,
    vehicles: List<FleetVehicle>,
    isLoading: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onCreateGeofence: (
        name: String,
        colorHex: String,
        type: String,
        centerLat: Double?,
        centerLng: Double?,
        radiusMeters: Double?,
        polygonPoints: List<GeoPoint>,
        onSuccess: () -> Unit
    ) -> Unit,
    onToggleActive: (FleetGeofence) -> Unit,
    onDeleteGeofence: (FleetGeofence) -> Unit,
    onDismiss: () -> Unit,
    isBangla: Boolean = false,
    modifier: Modifier = Modifier
) {
    var isCreating by remember { mutableStateOf(false) }
    var zoneName by remember { mutableStateOf("") }
    var shapeType by remember { mutableStateOf("circle") } // "circle" | "polygon"
    var selectedColorHex by remember { mutableStateOf("#D91E2A") }
    var radiusMeters by remember { mutableDoubleStateOf(500.0) }

    val defaultCenter = remember(vehicles, geofences) {
        val v = vehicles.firstOrNull { it.latitude != 0.0 || it.longitude != 0.0 }
        val g = geofences.firstOrNull { it.centerLat != null && it.centerLng != null }
        val gLat = g?.centerLat
        val gLng = g?.centerLng
        when {
            v != null -> GeoPoint(v.latitude, v.longitude)
            gLat != null && gLng != null -> GeoPoint(gLat, gLng)
            else -> GeoPoint(23.7805, 90.4125)
        }
    }

    var draftCenter by remember { mutableStateOf<GeoPoint?>(null) }
    var draftPolygon by remember { mutableStateOf<List<GeoPoint>>(emptyList()) }
    var layerIndex by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingDeleteZone by remember { mutableStateOf<FleetGeofence?>(null) }

    fun enterCreateMode() {
        zoneName = ""
        shapeType = "circle"
        selectedColorHex = "#D91E2A"
        radiusMeters = 500.0
        draftCenter = defaultCenter
        draftPolygon = emptyList()
        isCreating = true
    }

    BackHandler {
        if (isCreating) {
            isCreating = false
        } else {
            onDismiss()
        }
    }

    Surface(
        color = Color(0xFFF4F6FA),
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header matching screenshot: Back arrow | Geofences | + button
            Surface(
                color = Color.White,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (isCreating) isCreating = false else onDismiss()
                        },
                        modifier = Modifier.testTag("geofences_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isBangla) "পিছনে" else "Back",
                            tint = GeoNavy
                        )
                    }

                    Text(
                        text = if (isBangla) "জিওফেন্স" else "Geofences",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = GeoNavy,
                        modifier = Modifier.weight(1f)
                    )

                    if (!isCreating) {
                        IconButton(
                            onClick = { enterCreateMode() },
                            modifier = Modifier.testTag("geofences_top_add_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = if (isBangla) "নতুন জিওফেন্স" else "New geofence",
                                tint = GeoNavy,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { isCreating = false },
                            modifier = Modifier.testTag("geofences_top_close_create_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = if (isBangla) "তৈরি বাতিল" else "Cancel creation",
                                tint = GeoNavy
                            )
                        }
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val sheetHeightDp = if (isCreating) {
                    minOf(390.dp, maxHeight * 0.52f)
                } else {
                    minOf(325.dp, maxHeight * 0.45f)
                }
                val mapBottomPaddingDp = (sheetHeightDp - 20.dp).coerceAtLeast(0.dp)

                // Upper interactive map viewport strictly above the white bottom sheet
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = mapBottomPaddingDp)
                ) {
                    GeofencesLeafletWebView(
                        geofences = geofences,
                        vehicles = vehicles,
                        isCreating = isCreating,
                        shapeType = shapeType,
                        draftCenter = draftCenter,
                        draftRadiusMeters = radiusMeters,
                        draftPolygon = draftPolygon,
                        draftColorHex = selectedColorHex,
                        layerIndex = layerIndex,
                        defaultCenter = defaultCenter,
                        onMapTap = { lat, lng ->
                            if (isCreating) {
                                val tapped = GeoPoint(lat, lng)
                                if (shapeType == "circle") {
                                    draftCenter = tapped
                                } else {
                                    draftPolygon = draftPolygon + tapped
                                }
                            }
                        },
                        onWebViewReady = { webViewRef = it },
                        isBangla = isBangla,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top-left map layer & fit controls
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 12.dp, top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { layerIndex = (layerIndex + 1) % 4 },
                            shape = CircleShape,
                            color = GeoIndigo,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("geofences_layer_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = AppIcons.Layers,
                                    contentDescription = if (isBangla) "ম্যাপ লেয়ার পরিবর্তন" else "Switch map layer",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                webViewRef?.evaluateJavascript(
                                    "if (window.fitGeofenceMap) { window.fitGeofenceMap(); }",
                                    null
                                )
                            },
                            shape = CircleShape,
                            color = Color.White,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("geofences_fit_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = AppIcons.CenterFocusStrong,
                                    contentDescription = if (isBangla) "সব জিওফেন্স ফিট করুন" else "Fit geofences",
                                    tint = GeoNavy,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    // Creation guide & undo/clear pill when drawing on map
                    if (isCreating) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xF5FFFFFF),
                            shadowElevation = 5.dp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 12.dp, end = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (shapeType == "circle") {
                                        if (isBangla) "বৃত্ত বসাতে ম্যাপে ট্যাপ করুন" else "Tap map to place circle"
                                    } else {
                                        if (isBangla) "কোণা ট্যাপ করুন (${draftPolygon.size})" else "Tap corners (${draftPolygon.size})"
                                    },
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = GeoNavy
                                )
                                if (shapeType == "polygon" && draftPolygon.isNotEmpty()) {
                                    Text(
                                        text = if (isBangla) "আনডু" else "Undo",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = GeoRed,
                                        modifier = Modifier
                                            .clickable {
                                                draftPolygon = draftPolygon.dropLast(1)
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                    Text(
                                        text = if (isBangla) "মুছুন" else "Clear",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = GeoMuted,
                                        modifier = Modifier
                                            .clickable { draftPolygon = emptyList() }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom white rounded sheet matching screenshot
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(sheetHeightDp)
                ) {
                    if (!isCreating) {
                        GeofenceBrowseSheetContent(
                            geofences = geofences,
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            onRefresh = onRefresh,
                            onFocusZone = { gf ->
                                val lat = gf.centerLat
                                val lng = gf.centerLng
                                if (lat != null && lng != null) {
                                    webViewRef?.evaluateJavascript(
                                        "if (window.focusGeofenceZone) { window.focusGeofenceZone(${gf.id}, $lat, $lng); }",
                                        null
                                    )
                                }
                            },
                            onToggleActive = onToggleActive,
                            onRequestDelete = { pendingDeleteZone = it },
                            onNewGeofence = { enterCreateMode() },
                            isBangla = isBangla
                        )
                    } else {
                        GeofenceCreateSheetContent(
                            zoneName = zoneName,
                            onZoneNameChange = { zoneName = it },
                            shapeType = shapeType,
                            onShapeTypeChange = { newShape ->
                                shapeType = newShape
                                if (newShape == "circle" && draftCenter == null) {
                                    draftCenter = defaultCenter
                                }
                            },
                            radiusMeters = radiusMeters,
                            onRadiusChange = { radiusMeters = it },
                            selectedColorHex = selectedColorHex,
                            onSelectColor = { selectedColorHex = it },
                            polygonPointCount = draftPolygon.size,
                            vehicles = vehicles,
                            isSaving = isSaving,
                            errorMessage = errorMessage,
                            onCenterNearVehicle = { v ->
                                val pt = GeoPoint(v.latitude, v.longitude)
                                if (shapeType == "circle") {
                                    draftCenter = pt
                                }
                                webViewRef?.evaluateJavascript(
                                    "if (window.focusLatLng) { window.focusLatLng(${v.latitude}, ${v.longitude}); }",
                                    null
                                )
                            },
                            onSave = {
                                onCreateGeofence(
                                    zoneName,
                                    selectedColorHex,
                                    shapeType,
                                    draftCenter?.lat,
                                    draftCenter?.lng,
                                    radiusMeters,
                                    draftPolygon
                                ) {
                                    isCreating = false
                                }
                            },
                            onCancel = { isCreating = false },
                            isBangla = isBangla
                        )
                    }
                }
            }
        }
    }

    pendingDeleteZone?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteZone = null },
            title = {
                Text(
                    text = if (isBangla) "জিওফেন্স মুছবেন?" else "Delete geofence?",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = GeoNavy
                )
            },
            text = {
                Text(
                    text = if (isBangla) {
                        "আপনার মনিটর করা জিওফেন্স থেকে \"${target.name}\" মুছে ফেলতে চান?"
                    } else {
                        "Remove \"${target.name}\" from your monitored geofences?"
                    },
                    color = GeoMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteZone = null
                        onDeleteGeofence(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GeoRed)
                ) {
                    Text(if (isBangla) "মুছুন" else "Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteZone = null }) {
                    Text(if (isBangla) "বাতিল" else "Cancel", color = GeoMuted)
                }
            }
        )
    }
}

@Composable
private fun GeofenceBrowseSheetContent(
    geofences: List<FleetGeofence>,
    isLoading: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onFocusZone: (FleetGeofence) -> Unit,
    onToggleActive: (FleetGeofence) -> Unit,
    onRequestDelete: (FleetGeofence) -> Unit,
    onNewGeofence: () -> Unit,
    isBangla: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        AppPullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            contentAlignment = Alignment.TopCenter,
            testTag = "geofences_pull_refresh",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (isLoading && geofences.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(color = GeoRed, modifier = Modifier.size(32.dp))
                        Text(
                            text = if (isBangla) "জিওফেন্স লোড হচ্ছে..." else "Loading geofences...",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 14.sp,
                            color = GeoMuted
                        )
                    }
                }
            } else if (geofences.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isBangla) "এখনো কোনো জিওফেন্স নেই।" else "No geofences yet.",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp,
                            color = GeoMuted
                        )
                        if (!errorMessage.isNullOrBlank()) {
                            Text(
                                text = errorMessage,
                                fontSize = 12.sp,
                                color = GeoRed
                            )
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBangla) "সেভ করা জিওফেন্স (${geofences.size})" else "Saved geofences (${geofences.size})",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = GeoNavy
                        )
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = if (isBangla) "রিফ্রেশ করুন" else "Refresh geofences",
                                tint = GeoNavy,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                items(geofences, key = { it.id }) { zone ->
                    val zoneColor = parseHexColorOrDefault(zone.colorHex, GeoRed)
                    val subtitle = when {
                        zone.type == "circle" && zone.radiusMeters != null -> {
                            val r = zone.radiusMeters.roundToInt()
                            if (isBangla) {
                                if (r >= 1000) String.format("%.1f কিমি ব্যাসার্ধ", r / 1000.0) else "$r মি ব্যাসার্ধ"
                            } else {
                                if (r >= 1000) String.format("%.1f km radius", r / 1000.0) else "$r m radius"
                            }
                        }
                        zone.coordinates.isNotEmpty() ->
                            if (isBangla) "পলিগন • ${zone.coordinates.size} পয়েন্ট"
                            else "Polygon • ${zone.coordinates.size} points"
                        else -> if (zone.active) {
                            if (isBangla) "সক্রিয় জোন" else "Active zone"
                        } else {
                            if (isBangla) "বিরতিতে থাকা জোন" else "Paused zone"
                        }
                    }

                    Surface(
                        onClick = { onFocusZone(zone) },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, GeoBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("geofence_item_${zone.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(zoneColor)
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = zone.name,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = GeoNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subtitle,
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 12.sp,
                                    color = GeoMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Switch(
                                checked = zone.active,
                                onCheckedChange = { onToggleActive(zone) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF16A34A)
                                )
                            )

                            IconButton(
                                onClick = { onRequestDelete(zone) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.DeleteOutline,
                                    contentDescription = if (isBangla) "${zone.name} মুছুন" else "Delete ${zone.name}",
                                    tint = GeoMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
                }
            }
        }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = onNewGeofence,
            shape = RoundedCornerShape(26.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = GeoRed,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("new_geofence_button")
        ) {
            Text(
                text = if (isBangla) "নতুন জিওফেন্স" else "New geofence",
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp
            )
        }
    }
}

@Composable
private fun GeofenceCreateSheetContent(
    zoneName: String,
    onZoneNameChange: (String) -> Unit,
    shapeType: String,
    onShapeTypeChange: (String) -> Unit,
    radiusMeters: Double,
    onRadiusChange: (Double) -> Unit,
    selectedColorHex: String,
    onSelectColor: (String) -> Unit,
    polygonPointCount: Int,
    vehicles: List<FleetVehicle>,
    isSaving: Boolean,
    errorMessage: String?,
    onCenterNearVehicle: (FleetVehicle) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    isBangla: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isBangla) "নতুন জিওফেন্স" else "New geofence",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = GeoNavy
            )
            TextButton(onClick = onCancel) {
                Text(if (isBangla) "বাতিল" else "Cancel", color = GeoMuted, fontWeight = FontWeight.SemiBold)
            }
        }

        OutlinedTextField(
            value = zoneName,
            onValueChange = onZoneNameChange,
            label = { Text(if (isBangla) "জিওফেন্সের নাম" else "Geofence name") },
            placeholder = { Text(if (isBangla) "যেমন: ঢাকা গ্যারেজ বা অফিস" else "e.g. Dhaka Garage or Office") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = GeoRed,
                unfocusedBorderColor = GeoBorder,
                focusedLabelColor = GeoRed
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("geofence_name_input")
        )

        // Shape selector: Circle | Polygon
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(
                "circle" to if (isBangla) "বৃত্তাকার জোন" else "Circle zone",
                "polygon" to if (isBangla) "পলিগন জোন" else "Polygon zone"
            ).forEach { (key, label) ->
                val selected = shapeType == key
                Surface(
                    onClick = { onShapeTypeChange(key) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) Color(0xFFFEE2E2) else Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, if (selected) GeoRed else GeoBorder),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("geofence_shape_$key")
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (selected) GeoRed else GeoNavy
                        )
                    }
                }
            }
        }

        if (shapeType == "circle") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val radiusLabel = if (radiusMeters >= 1000) {
                    String.format("%.1f km", radiusMeters / 1000.0)
                } else {
                    "${radiusMeters.roundToInt()} m"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isBangla) "ব্যাসার্ধ" else "Radius",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GeoNavy
                    )
                    Text(
                        text = radiusLabel,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = GeoRed
                    )
                }
                Slider(
                    value = radiusMeters.toFloat(),
                    onValueChange = { onRadiusChange(it.toDouble()) },
                    valueRange = 100f..5000f,
                    colors = SliderDefaults.colors(
                        thumbColor = GeoRed,
                        activeTrackColor = GeoRed
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(200.0 to "200 m", 500.0 to "500 m", 1000.0 to "1 km", 2000.0 to "2 km").forEach { (valM, lbl) ->
                        val active = kotlin.math.abs(radiusMeters - valM) < 40.0
                        Surface(
                            onClick = { onRadiusChange(valM) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) GeoRed else Color(0xFFF1F5F9),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lbl,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = if (active) Color.White else GeoNavy
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, GeoBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (polygonPointCount < 3) {
                        if (isBangla) "কমপক্ষে ৩টি কোণা যোগ করতে উপরের ম্যাপে ট্যাপ করুন ($polygonPointCount/৩ যোগ হয়েছে)।"
                        else "Tap on the map above to add at least 3 corners ($polygonPointCount/3 added)."
                    } else {
                        if (isBangla) "$polygonPointCount টি কোণা দিয়ে পলিগন প্রস্তুত। আরও যোগ করতে ম্যাপে ট্যাপ করুন বা সেভ করুন।"
                        else "Polygon ready with $polygonPointCount corners. Tap map to add more or Save."
                    },
                    fontSize = 12.5.sp,
                    color = GeoNavy,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Zone color picker + quick vehicle focus chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isBangla) "জোনের রঙ" else "Zone color",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = GeoNavy
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ZoneColorSwatches.forEach { hex ->
                    val swatchColor = parseHexColorOrDefault(hex, GeoRed)
                    val selected = selectedColorHex.equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) GeoNavy else Color.White,
                                shape = CircleShape
                            )
                            .clickable { onSelectColor(hex) }
                    )
                }
            }
        }

        val locatedVehicles = remember(vehicles) {
            vehicles.filter { it.latitude != 0.0 || it.longitude != 0.0 }.take(8)
        }
        if (locatedVehicles.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isBangla) "যানবাহনে যান:" else "Jump to:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GeoMuted
                )
                locatedVehicles.forEach { v ->
                    OutlinedButton(
                        onClick = { onCenterNearVehicle(v) },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, GeoBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = v.name,
                            fontSize = 11.5.sp,
                            color = GeoNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                fontSize = 12.5.sp,
                color = GeoRed,
                fontWeight = FontWeight.SemiBold
            )
        }

        val canSave = !isSaving &&
            zoneName.isNotBlank() &&
            (shapeType == "circle" || polygonPointCount >= 3)

        Button(
            onClick = onSave,
            enabled = canSave,
            shape = RoundedCornerShape(26.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = GeoRed,
                contentColor = Color.White,
                disabledContainerColor = Color(0xFFE2E8F0),
                disabledContentColor = GeoMuted
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("save_geofence_button")
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = if (isSaving) {
                    if (isBangla) "সেভ হচ্ছে..." else "Saving..."
                } else {
                    if (isBangla) "জিওফেন্স সেভ করুন" else "Save geofence"
                },
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
    }
}

private fun parseHexColorOrDefault(hex: String, fallback: Color): Color {
    return runCatching {
        val cleaned = if (hex.startsWith("#")) hex else "#$hex"
        Color(android.graphics.Color.parseColor(cleaned))
    }.getOrDefault(fallback)
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun GeofencesLeafletWebView(
    geofences: List<FleetGeofence>,
    vehicles: List<FleetVehicle>,
    isCreating: Boolean,
    shapeType: String,
    draftCenter: GeoPoint?,
    draftRadiusMeters: Double,
    draftPolygon: List<GeoPoint>,
    draftColorHex: String,
    layerIndex: Int,
    defaultCenter: GeoPoint,
    onMapTap: (Double, Double) -> Unit,
    onWebViewReady: (WebView) -> Unit,
    isBangla: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pageFinished by remember { mutableStateOf(false) }
    var webViewRecreateKey by remember { mutableIntStateOf(0) }
    var webViewAlive by remember(webViewRecreateKey) { mutableStateOf(true) }
    val currentOnMapTap by rememberUpdatedState(onMapTap)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val mapWebView = remember(webViewRecreateKey) {
        runCatching {
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                com.example.ui.components.WebViewSecurityHelper.hardenWebSettings(settings, allowGeolocation = false)
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onTap(lat: Double, lng: Double) {
                            if (lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0) {
                                mainHandler.post { currentOnMapTap(lat, lng) }
                            }
                        }
                    },
                    "GeoBridge"
                )
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?
                    ): Boolean {
                        val scheme = request?.url?.scheme?.lowercase().orEmpty()
                        return scheme != "http" && scheme != "https"
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        pageFinished = true
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: android.webkit.RenderProcessGoneDetail?
                    ): Boolean {
                        webViewAlive = false
                        runCatching {
                            view?.stopLoading()
                            view?.removeAllViews()
                            (view?.parent as? ViewGroup)?.removeView(view)
                            view?.destroy()
                        }
                        pageFinished = false
                        webViewRecreateKey += 1
                        return true
                    }
                }
                loadDataWithBaseURL(
                    "https://moveongps.com",
                    buildGeofencesLeafletHtml(defaultCenter.lat, defaultCenter.lng),
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }.getOrNull()
    }

    if (mapWebView == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFFE8EEF5)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isBangla) "এই ডিভাইসে ম্যাপ উপলব্ধ নয়।" else "Map unavailable on this device.",
                color = GeoMuted
            )
        }
        return
    }

    LaunchedEffect(mapWebView, webViewAlive) {
        if (webViewAlive) {
            onWebViewReady(mapWebView)
        }
    }

    DisposableEffect(mapWebView) {
        onDispose {
            val wasAlive = webViewAlive
            webViewAlive = false
            if (wasAlive) {
                runCatching {
                    mapWebView.onPause()
                    mapWebView.stopLoading()
                    mapWebView.loadUrl("about:blank")
                    mapWebView.clearHistory()
                    mapWebView.removeAllViews()
                    (mapWebView.parent as? ViewGroup)?.removeView(mapWebView)
                    mapWebView.destroy()
                }
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, layerIndex) {
        if (pageFinished && webViewAlive) {
            runCatching {
                mapWebView.evaluateJavascript("if (window.setGeoLayer) { window.setGeoLayer($layerIndex); }", null)
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, geofences, vehicles) {
        if (!pageFinished || !webViewAlive) return@LaunchedEffect
        val zonesJson = JSONArray().apply {
            geofences.forEach { gf ->
                put(JSONObject().apply {
                    put("id", gf.id)
                    put("name", gf.name)
                    put("active", gf.active)
                    put("color", gf.colorHex.ifBlank { "#D91E2A" })
                    put("type", gf.type)
                    if (gf.centerLat != null && gf.centerLng != null) {
                        put("lat", gf.centerLat)
                        put("lng", gf.centerLng)
                    }
                    if (gf.radiusMeters != null) {
                        put("radius", gf.radiusMeters)
                    }
                    put("coords", JSONArray().apply {
                        gf.coordinates.forEach { pt ->
                            put(JSONArray().put(pt.lat).put(pt.lng))
                        }
                    })
                })
            }
        }
        val vehJson = JSONArray().apply {
            vehicles.filter { it.latitude != 0.0 || it.longitude != 0.0 }.forEach { v ->
                put(JSONObject().apply {
                    put("name", v.name)
                    put("lat", v.latitude)
                    put("lng", v.longitude)
                })
            }
        }
        val payload = JSONObject().apply {
            put("zones", zonesJson)
            put("vehicles", vehJson)
        }
        val quoted = JSONObject.quote(payload.toString())
        if (webViewAlive) {
            runCatching {
                mapWebView.evaluateJavascript("if (window.updateGeofenceScene) { window.updateGeofenceScene($quoted); }", null)
            }
        }
    }

    LaunchedEffect(pageFinished, webViewAlive, isCreating, shapeType, draftCenter, draftRadiusMeters, draftPolygon, draftColorHex) {
        if (!pageFinished || !webViewAlive) return@LaunchedEffect
        val draftJson = JSONObject().apply {
            put("creating", isCreating)
            put("shape", shapeType)
            put("color", draftColorHex)
            put("radius", draftRadiusMeters)
            if (draftCenter != null) {
                put("centerLat", draftCenter.lat)
                put("centerLng", draftCenter.lng)
            }
            put("polygon", JSONArray().apply {
                draftPolygon.forEach { pt ->
                    put(JSONArray().put(pt.lat).put(pt.lng))
                }
            })
        }
        val quoted = JSONObject.quote(draftJson.toString())
        if (webViewAlive) {
            runCatching {
                mapWebView.evaluateJavascript("if (window.updateDraftGeofence) { window.updateDraftGeofence($quoted); }", null)
            }
        }
    }

    if (webViewAlive) {
        AndroidView(factory = { mapWebView }, modifier = modifier)
    }
}

private fun buildGeofencesLeafletHtml(initLat: Double, initLng: Double): String = """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<style>
  html, body, #map { height: 100%; width: 100%; margin: 0; padding: 0; background: #e8eef5; }
  .draft-pin {
    width: 18px; height: 18px; border-radius: 50%;
    background: #D91E2A; border: 3px solid #FFFFFF;
    box-shadow: 0 2px 6px rgba(0,0,0,0.4);
  }
  .vertex-pin {
    width: 16px; height: 16px; border-radius: 50%;
    background: #FFFFFF; border: 2.5px solid #D91E2A;
    color: #0E2546; font-size: 9px; font-weight: 800;
    display: flex; align-items: center; justify-content: center;
  }
</style>
</head>
<body>
<div id="map"></div>
<script>
  var map = L.map('map', { zoomControl: false }).setView([$initLat, $initLng], 13);
  var layers = [
    L.tileLayer('https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}', { maxZoom: 20 }),
    L.tileLayer('https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}', { maxZoom: 20 }),
    L.tileLayer('https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}', { maxZoom: 20 }),
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19 })
  ];
  var currentTile = layers[0].addTo(map);
  window.setGeoLayer = function(idx) {
    if (currentTile) map.removeLayer(currentTile);
    currentTile = layers[idx % layers.length].addTo(map);
  };

  var zonesLayer = L.layerGroup().addTo(map);
  var vehiclesLayer = L.layerGroup().addTo(map);
  var draftLayer = L.layerGroup().addTo(map);
  var zoneLayersById = {};
  var zoneBounds = [];
  var didInitialFit = false;

  var geoResizeObserver = null;
  if (typeof ResizeObserver !== 'undefined') {
    try {
      geoResizeObserver = new ResizeObserver(function() {
        map.invalidateSize(false);
      });
      var geoMapEl = document.getElementById('map');
      if (geoMapEl) geoResizeObserver.observe(geoMapEl);
    } catch (e) {}
  }
  window.addEventListener('pagehide', function() {
    try { if (geoResizeObserver) geoResizeObserver.disconnect(); } catch (e) {}
  });

  map.on('click', function(e) {
    try {
      if (window.GeoBridge && window.GeoBridge.onTap) {
        window.GeoBridge.onTap(e.latlng.lat, e.latlng.lng);
      }
    } catch (err) {}
  });

  window.updateGeofenceScene = function(jsonStr) {
    try {
      var data = JSON.parse(jsonStr);
      zonesLayer.clearLayers();
      vehiclesLayer.clearLayers();
      zoneLayersById = {};
      zoneBounds = [];

      (data.zones || []).forEach(function(z) {
        var col = z.color || '#D91E2A';
        var opacity = z.active ? 0.18 : 0.06;
        var weight = z.active ? 2.5 : 1.5;
        var layer = null;
        if (z.coords && z.coords.length >= 3) {
          layer = L.polygon(z.coords, {
            color: col, weight: weight, fillColor: col, fillOpacity: opacity
          });
          z.coords.forEach(function(pt) { zoneBounds.push(pt); });
        } else if (typeof z.lat === 'number' && typeof z.lng === 'number') {
          layer = L.circle([z.lat, z.lng], {
            radius: z.radius || 250,
            color: col, weight: weight, fillColor: col, fillOpacity: opacity
          });
          zoneBounds.push([z.lat, z.lng]);
        }
        if (layer) {
          layer.bindPopup('<b>' + (z.name || 'Geofence') + '</b>').addTo(zonesLayer);
          zoneLayersById[String(z.id)] = layer;
        }
      });

      (data.vehicles || []).forEach(function(v) {
        L.circleMarker([v.lat, v.lng], {
          radius: 5, color: '#FFFFFF', weight: 2, fillColor: '#0E2546', fillOpacity: 0.9
        }).bindPopup(v.name || 'Vehicle').addTo(vehiclesLayer);
      });

      if (!didInitialFit) {
        didInitialFit = true;
        if (zoneBounds.length > 0) {
          map.fitBounds(zoneBounds, { padding: [36, 36], maxZoom: 15 });
        }
      }
    } catch (e) {}
  };

  window.updateDraftGeofence = function(jsonStr) {
    try {
      var d = JSON.parse(jsonStr);
      draftLayer.clearLayers();
      if (!d.creating) return;
      var col = d.color || '#D91E2A';
      if (d.shape === 'circle' && typeof d.centerLat === 'number' && typeof d.centerLng === 'number') {
        L.circle([d.centerLat, d.centerLng], {
          radius: d.radius || 500,
          color: col, weight: 2.5, dashArray: '6 4', fillColor: col, fillOpacity: 0.22
        }).addTo(draftLayer);
        var pin = L.divIcon({
          className: '',
          html: '<div class="draft-pin" style="background:' + col + ';"></div>',
          iconSize: [18, 18],
          iconAnchor: [9, 9]
        });
        L.marker([d.centerLat, d.centerLng], { icon: pin }).addTo(draftLayer);
      } else if (d.polygon && d.polygon.length > 0) {
        if (d.polygon.length >= 3) {
          L.polygon(d.polygon, {
            color: col, weight: 2.5, dashArray: '6 4', fillColor: col, fillOpacity: 0.22
          }).addTo(draftLayer);
        } else if (d.polygon.length === 2) {
          L.polyline(d.polygon, { color: col, weight: 2.5, dashArray: '6 4' }).addTo(draftLayer);
        }
        d.polygon.forEach(function(pt, idx) {
          var vIcon = L.divIcon({
            className: '',
            html: '<div class="vertex-pin" style="border-color:' + col + ';">' + (idx + 1) + '</div>',
            iconSize: [16, 16],
            iconAnchor: [8, 8]
          });
          L.marker(pt, { icon: vIcon }).addTo(draftLayer);
        });
      }
    } catch (e) {}
  };

  window.fitGeofenceMap = function() {
    if (zoneBounds.length > 0) {
      map.fitBounds(zoneBounds, { padding: [36, 36], maxZoom: 15 });
    } else {
      map.setView([$initLat, $initLng], 13, { animate: true });
    }
  };

  window.focusGeofenceZone = function(id, lat, lng) {
    var layer = zoneLayersById[String(id)];
    if (layer && layer.getBounds) {
      map.fitBounds(layer.getBounds(), { padding: [44, 44], maxZoom: 16 });
      if (layer.openPopup) layer.openPopup();
    } else {
      map.setView([lat, lng], 15, { animate: true });
    }
  };

  window.focusLatLng = function(lat, lng) {
    map.setView([lat, lng], Math.max(map.getZoom(), 15), { animate: true });
  };
</script>
</body>
</html>
""".trimIndent()
