package com.example.data

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val PRIMARY_PORTAL_URL = "https://moveongps.com"

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class CloudSyncHealth {
    Disconnected,
    Syncing,
    Synced,
    OfflineCached,
    Error
}

@Immutable
data class CloudSyncStatus(
    val health: CloudSyncHealth = CloudSyncHealth.Disconnected,
    val lastSyncedAtMillis: Long = 0L,
    val pendingWrites: Boolean = false,
    val isFromCache: Boolean = false,
    val syncedVehicleConfigsCount: Int = 0,
    val syncedBookmarksCount: Int = 0,
    val syncedLogsCount: Int = 0,
    val lastError: String? = null
)

@Keep
@IgnoreExtraProperties
data class UserTrackerConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gatewayUrl: String = PRIMARY_PORTAL_URL,
    val autoSyncGps: Boolean = false,
    val themeMode: String = "Dark",
    val appLanguage: String = "English",
    val distanceUnit: String = "Metric",
    val billingCurrency: String = "BDT",
    val pushAlertsEnabled: Boolean = true,
    val idleAlertsEnabled: Boolean = true,
    val overspeedWarningEnabled: Boolean = true,
    val voiceAlertsEnabled: Boolean = true,
    val voiceVolume: Double = 1.0,
    val voiceLanguage: String = "Auto",
    val fcmToken: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VehicleCloudConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: Long = 0L,
    val notificationsEnabled: Boolean = true,
    val speedLimitKmh: Int = 0,
    val engineOnOffAlert: Boolean = false,
    val parkingModeEnabled: Boolean = false,
    val customName: String? = null,
    val iconTypeKey: String? = null,
    val customOdometerKm: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedPortal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val url: String = "",
    val primary: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GpsTrackLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val speedKmh: Double = 0.0,
    val bearingDegrees: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val provider: String = "fused",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationHistoryCloudRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: Long = 0L,
    val vehicleName: String = "",
    val plateNumber: String = "",
    val eventType: String = "",
    val title: String = "",
    val message: String = "",
    val spokenText: String = "",
    val speedKmh: Int = 0,
    val address: String = "",
    val directionLabel: String = "",
    val engineLabel: String = "",
    val motionLabel: String = "",
    val eventTimeMillis: Long = 0L,
    val source: String = "local_monitor",
    val pushDelivered: Boolean = false,
    val voiceDelivered: Boolean = false,
    val retryCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GlobalNoticeConfig(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val headlineText: String = "",
    val headlineActive: Boolean = false,
    val slide1Image: String = "",
    val slide2Image: String = "",
    val slide3Image: String = "",
    val slide4Image: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toSliderImagesList(): List<String> =
        listOf(slide1Image, slide2Image, slide3Image, slide4Image).map { it.trim() }
}

enum class AlertEventType(
    val code: String,
    val englishTitle: String,
    val banglaTitle: String
) {
    EngineOn("ENGINE_ON", "Engine ON", "ইঞ্জিন চালু"),
    EngineOff("ENGINE_OFF", "Engine OFF", "ইঞ্জিন বন্ধ"),
    VehicleStarted("VEHICLE_STARTED", "Vehicle Started Moving", "গাড়ি চলা শুরু করেছে"),
    VehicleStopped("VEHICLE_STOPPED", "Vehicle Stopped", "গাড়ি থেমেছে"),
    VehicleMoving("VEHICLE_MOVING", "Vehicle Moving", "গাড়ি চলছে"),
    VehicleIdling("VEHICLE_IDLING", "Vehicle Idling", "গাড়ি আইডল অবস্থায়"),
    Overspeed("OVERSPEED", "Overspeed Alert", "অতিরিক্ত গতির সতর্কতা"),
    GeofenceEnter("GEOFENCE_ENTER", "Geofence Entered", "জিওফেন্সে প্রবেশ"),
    GeofenceExit("GEOFENCE_EXIT", "Geofence Exited", "জিওফেন্স থেকে প্রস্থান"),
    GpsLost("GPS_LOST", "GPS Signal Lost", "জিপিএস সিগন্যাল বিচ্ছিন্ন"),
    GpsRestored("GPS_RESTORED", "GPS Signal Restored", "জিপিএস সিগন্যাল পুনরুদ্ধার"),
    VehicleOnline("VEHICLE_ONLINE", "Vehicle Online", "গাড়ি অনলাইন হয়েছে"),
    VehicleOffline("VEHICLE_OFFLINE", "Vehicle Offline", "গাড়ি অফলাইন হয়েছে"),
    ParkingBreach("PARKING_BREACH", "Parking Movement Alert", "পার্কিং নিরাপত্তা সতর্কতা"),
    ServerAlert("SERVER_ALERT", "Server Alert", "সার্ভার অ্যালার্ট"),
    FcmRemoteAlert("FCM_ALERT", "Push Alert", "রিমোট পুশ অ্যালার্ট"),
    CommandAlert("COMMAND_ALERT", "System Alert", "সিস্টেম অ্যালার্ট");

    companion object {
        fun fromCode(code: String?): AlertEventType {
            if (code.isNullOrBlank()) return ServerAlert
            return entries.firstOrNull {
                it.code.equals(code, ignoreCase = true) || it.name.equals(code, ignoreCase = true)
            } ?: ServerAlert
        }
    }
}

@Immutable
data class NotificationHistoryItem(
    val id: String,
    val dedupKey: String,
    val vehicleId: Long,
    val vehicleName: String,
    val plateNumber: String,
    val eventType: AlertEventType,
    val title: String,
    val message: String,
    val spokenText: String,
    val speedKmh: Int,
    val address: String,
    val directionLabel: String,
    val engineLabel: String,
    val motionLabel: String,
    val timestampMillis: Long,
    val formattedDateTime: String,
    val source: String = "local_monitor",
    val pushDelivered: Boolean = false,
    val voiceDelivered: Boolean = false,
    val needsRetry: Boolean = false,
    val retryCount: Int = 0,
    val lastError: String? = null
)

enum class DashboardTab {
    Home,
    Map,
    Vehicles,
    Alerts,
    More
}

enum class VehicleFilter {
    All,
    Moving,
    Idle,
    Stopped,
    Offline,
    Expired,
    Inactive
}

enum class VehicleMotionStatus {
    Moving,
    Idle,
    Stopped
}

enum class MapViewMode {
    FleetMap,
    WebPortal
}

enum class VehicleIconType(val key: String, val label: String, val gpswoxIconId: Int) {
    Car("car", "Car", 1),
    SUV("suv", "SUV", 2),
    Microbus("microbus", "Microbus", 3),
    Pickup("pickup", "Pickup", 4),
    Bus("bus", "Bus", 5),
    Truck("truck", "Truck", 6),
    CoveredVan("covered_van", "Covered van", 7),
    Tanker("tanker", "Tanker", 8),
    Ambulance("ambulance", "Ambulance", 9),
    CNG("cng", "CNG / Auto", 10),
    EasyBike("easy_bike", "Easy bike", 11),
    Leguna("leguna", "Leguna", 12),
    Rickshaw("rickshaw", "Rickshaw", 13),
    Tractor("tractor", "Tractor", 14),
    Motorcycle("motorcycle", "Bike", 15),
    SportsBike("sports_bike", "Bike", 16),
    Scooter("scooter", "Scooty", 17),
    Boat("boat", "Boat", 18),
    Person("person", "Person", 19),
    Cycle("cycle", "Cycle", 20),
    Police("police", "Police", 21);

    companion object {
        fun fromKey(key: String?): VehicleIconType {
            val clean = key?.trim().orEmpty()
            entries.firstOrNull { it.key.equals(clean, ignoreCase = true) }?.let { return it }
            return when (clean.lowercase()) {
                "bike" -> Motorcycle
                "scooty" -> Scooter
                "cng_auto", "cng / auto", "auto" -> CNG
                "veh:car" -> Car
                "veh:suv" -> SUV
                "veh:pickup" -> Pickup
                "veh:microbus" -> Microbus
                "veh:bike" -> Motorcycle
                "veh:scooty" -> Scooter
                "veh:cycle" -> Cycle
                "veh:cng_auto" -> CNG
                "veh:bus" -> Bus
                "veh:truck" -> Truck
                "veh:tanker" -> Tanker
                "veh:ambulance" -> Ambulance
                "veh:police" -> Police
                "veh:tractor" -> Tractor
                "veh:boat" -> Boat
                else -> Car
            }
        }
    }
}

@Immutable
data class VehicleAlertRule(
    val speedLimitKmh: Int = 0,
    val engineOnOffAlert: Boolean = false,
    val parkingModeEnabled: Boolean = false,
    val parkingAnchorLat: Double? = null,
    val parkingAnchorLng: Double? = null,
    val notificationsEnabled: Boolean = true
)

@Immutable
data class ServerAlertRule(
    val id: Long,
    val name: String,
    val type: String,
    val active: Boolean,
    val deviceIds: List<Long> = emptyList(),
    val deviceCount: Int = 0,
    val overspeedSpeedKmh: Int = 0
)

@Immutable
data class VehicleCustomOverride(
    val customName: String? = null,
    val iconTypeKey: String? = null,
    val customIconDataUri: String? = null,
    val customOdometerKm: Double? = null,
    val engineLocked: Boolean? = null,
    val fuelPricePerLitre: Double? = null,
    val kmPerLitre: Double? = null,
    val simNumber: String? = null
)

@Immutable
data class VehicleSensor(
    val name: String,
    val type: String,
    val formattedValue: String,
    val rawValue: String = "",
    val tagName: String = ""
)

@Immutable
data class FleetVehicle(
    val id: Long,
    val name: String,
    val imei: String,
    val plateNumber: String,
    val status: VehicleMotionStatus,
    val speedKmh: Int,
    val latitude: Double,
    val longitude: Double,
    val courseDegrees: Float,
    val address: String,
    val stopDuration: String,
    val ignitionOn: Boolean?,
    val todayMileageKm: Double?,
    val totalKm: Double?,
    val expirationDate: String?,
    val lastTime: String,
    val serverTime: String = "",
    val simNumber: String = "",
    val sensors: List<VehicleSensor> = emptyList(),
    val onlineStatus: String = "",
    val isActive: Boolean = true,
    val isExpired: Boolean = false,
    val groupName: String = "Ungrouped",
    val iconTypeKey: String = VehicleIconType.Car.key,
    val customIconDataUri: String? = null,
    val carBatteryLabel: String = "",
    val deviceBatteryPercent: String = "",
    val engineLocked: Boolean? = null,
    val paymentUrl: String? = null,
    val monthlyBillAmount: Double? = null
) {
    val isInactive: Boolean
        get() = !isActive || (
            latitude == 0.0 &&
                longitude == 0.0 &&
                (lastTime == "—" ||
                    lastTime.contains("not connected", ignoreCase = true) ||
                    lastTime.contains("never", ignoreCase = true))
            )

    val isOffline: Boolean
        get() = !isExpired && !isInactive && onlineStatus.equals("offline", ignoreCase = true)

    val effectiveCategory: VehicleFilter
        get() = when {
            isExpired -> VehicleFilter.Expired
            isInactive -> VehicleFilter.Inactive
            isOffline -> VehicleFilter.Offline
            status == VehicleMotionStatus.Moving -> VehicleFilter.Moving
            status == VehicleMotionStatus.Idle -> VehicleFilter.Idle
            else -> VehicleFilter.Stopped
        }
}

@Immutable
data class FleetAlert(
    val id: String,
    val deviceName: String,
    val message: String,
    val time: String,
    val address: String?,
    val type: String,
    val deviceId: Long? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val speedKmh: Int? = null
)

@Immutable
data class PlaybackPoint(
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Int,
    val time: String,
    val engineOn: Boolean? = null
)

@Immutable
sealed interface PlaybackTimelineSegment {
    val startTime: String
    val endTime: String
    val durationLabel: String
    val startIndex: Int
    val endIndex: Int
}

@Immutable
data class PlaybackTripSegment(
    val distanceKm: Double,
    val maxSpeedKmh: Int,
    override val startTime: String,
    override val endTime: String,
    override val durationLabel: String,
    override val startIndex: Int,
    override val endIndex: Int
) : PlaybackTimelineSegment

@Immutable
data class PlaybackStopSegment(
    val stopNumber: Int,
    val latitude: Double,
    val longitude: Double,
    override val startTime: String,
    override val endTime: String,
    override val durationLabel: String,
    val engineOnLabel: String? = null,
    override val startIndex: Int,
    override val endIndex: Int
) : PlaybackTimelineSegment

@Immutable
data class VehiclePlaybackSummary(
    val deviceId: Long,
    val deviceName: String,
    val distanceLabel: String,
    val topSpeedKmh: Int,
    val moveDuration: String,
    val stopDuration: String,
    val points: List<PlaybackPoint>,
    val idleDuration: String = "0m",
    val segments: List<PlaybackTimelineSegment> = emptyList()
)

@Immutable
data class EngineOnOffSession(
    val index: Int,
    val isOn: Boolean,
    val startTimeLabel: String,
    val endTimeLabel: String,
    val durationLabel: String,
    val durationMillis: Long,
    val distanceKm: Double,
    val maxSpeedKmh: Int,
    val startLat: Double,
    val startLng: Double,
    val stillActive: Boolean = false,
    val vehicleName: String = "",
    val placeLabel: String? = null
)

@Immutable
data class EngineOnOffReport(
    val vehicleId: Long?,
    val vehicleName: String,
    val fromDate: String,
    val toDate: String,
    val totalOnCount: Int,
    val totalOffCount: Int,
    val totalOnDurationLabel: String,
    val totalOffDurationLabel: String,
    val totalDistanceKm: Double,
    val moveDurationLabel: String,
    val idleDurationLabel: String,
    val stopDurationLabel: String,
    val sessions: List<EngineOnOffSession>,
    val isAllVehicles: Boolean = false
)

@Immutable
data class MileageReportDay(
    val dateIso: String,
    val dayLabel: String,
    val distanceKm: Double,
    val topSpeedKmh: Int,
    val estimatedFuelCost: Double? = null
)

@Immutable
data class MileageReportVehicleRow(
    val vehicleId: Long,
    val vehicleName: String,
    val distanceKm: Double,
    val topSpeedKmh: Int,
    val moveDurationLabel: String,
    val estimatedFuelLitres: Double? = null,
    val estimatedFuelCost: Double? = null
)

@Immutable
data class MileageReportResult(
    val vehicleId: Long?,
    val vehicleName: String,
    val fromDate: String,
    val toDate: String,
    val totalDistanceKm: Double,
    val topSpeedKmh: Int,
    val moveDurationLabel: String,
    val stopDurationLabel: String,
    val idleDurationLabel: String,
    val dailyBreakdown: List<MileageReportDay>,
    val summary: VehiclePlaybackSummary?,
    val isAllVehicles: Boolean = false,
    val estimatedFuelLitres: Double? = null,
    val estimatedFuelCost: Double? = null,
    val currencyCode: String = "BDT",
    val vehicleBreakdown: List<MileageReportVehicleRow> = emptyList(),
    val isDefaultFuelEstimate: Boolean = false
)

@Immutable
data class TripHistoryItem(
    val tripNumber: Int,
    val dateIso: String,
    val vehicleId: Long,
    val vehicleName: String,
    val startTimeLabel: String,
    val endTimeLabel: String,
    val durationLabel: String,
    val durationMillis: Long,
    val distanceKm: Double,
    val topSpeedKmh: Int,
    val startLat: Double,
    val startLng: Double,
    val endLat: Double,
    val endLng: Double,
    val startPlaceLabel: String? = null,
    val endPlaceLabel: String? = null
)

@Immutable
data class TripHistoryDaySummary(
    val dateIso: String,
    val dayLabel: String,
    val tripCount: Int,
    val totalDistanceKm: Double,
    val totalMoveMillis: Long,
    val totalMoveLabel: String,
    val topSpeedKmh: Int,
    val trips: List<TripHistoryItem>
)

@Immutable
data class TripHistoryVehicleRow(
    val vehicleId: Long,
    val vehicleName: String,
    val tripCount: Int,
    val totalDistanceKm: Double,
    val totalMoveLabel: String,
    val topSpeedKmh: Int
)

@Immutable
data class TripHistoryReportResult(
    val vehicleId: Long?,
    val vehicleName: String,
    val fromDate: String,
    val toDate: String,
    val totalTrips: Int,
    val activeDays: Int,
    val averageTripsPerDay: Double,
    val totalDistanceKm: Double,
    val totalMoveLabel: String,
    val topSpeedKmh: Int,
    val dailyBreakdown: List<TripHistoryDaySummary>,
    val vehicleBreakdown: List<TripHistoryVehicleRow> = emptyList(),
    val isAllVehicles: Boolean = false
)

@Immutable
data class EngineHoursDay(
    val dateIso: String,
    val dayLabel: String,
    val drivingMillis: Long,
    val idleMillis: Long,
    val stoppedMillis: Long,
    val totalEngineMillis: Long
)

@Immutable
data class EngineHoursVehicleRow(
    val vehicleId: Long,
    val vehicleName: String,
    val drivingMillis: Long,
    val idleMillis: Long,
    val totalEngineMillis: Long,
    val stoppedMillis: Long
)

@Immutable
data class EngineHoursReportResult(
    val vehicleId: Long?,
    val vehicleName: String,
    val fromDate: String,
    val toDate: String,
    val totalEngineMillis: Long,
    val drivingMillis: Long,
    val idleMillis: Long,
    val stoppedMillis: Long,
    val totalEngineLabel: String,
    val drivingLabel: String,
    val idleLabel: String,
    val stoppedLabel: String,
    val dailyBreakdown: List<EngineHoursDay>,
    val vehicleBreakdown: List<EngineHoursVehicleRow> = emptyList(),
    val isAllVehicles: Boolean = false
)

@Immutable
data class ReportTypeOption(
    val id: Int,
    val title: String,
    val banglaTitle: String
)

enum class ReportFileFormat(
    val label: String,
    val apiCode: String,
    val extension: String,
    val mimeType: String
) {
    HTML("HTML", "html", "html", "text/html"),
    JSON("JSON", "json", "json", "application/json"),
    XLS("XLS", "xls", "xls", "application/vnd.ms-excel"),
    XLSX("XLSX", "xlsx", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    PDF("PDF", "pdf", "pdf", "application/pdf"),
    PDF_LAND("PDF Land", "pdf_land", "pdf", "application/pdf")
}

fun defaultReportTypes(): List<ReportTypeOption> = listOf(
    ReportTypeOption(1, "General information", "সাধারণ তথ্য (General information)"),
    ReportTypeOption(3, "Drives and stops", "ড্রাইভ ও স্টপ রিপোর্ট"),
    ReportTypeOption(4, "Travel sheet", "ভ্রমণ তালিকা (Travel sheet)"),
    ReportTypeOption(5, "Overspeeds", "অতিরিক্ত গতি (Overspeeds)"),
    ReportTypeOption(7, "Geofence in/out", "জিওফেন্স ইন/আউট"),
    ReportTypeOption(8, "Events", "ইভেন্ট ও অ্যালার্ট"),
    ReportTypeOption(11, "Work hours", "ইঞ্জিন ওয়ার্ক আওয়ার্স"),
    ReportTypeOption(16, "Engine on/off", "ইঞ্জিন অন/অফ")
)

@Immutable
data class DailyFleetMileage(
    val dateIso: String,
    val dayLabel: String,
    val totalKm: Double,
    val isToday: Boolean
)

@Immutable
data class GeoPoint(
    val lat: Double,
    val lng: Double
)

@Immutable
data class FleetGeofence(
    val id: Long,
    val name: String,
    val active: Boolean,
    val colorHex: String,
    val centerLat: Double?,
    val centerLng: Double?,
    val type: String = "polygon",
    val radiusMeters: Double? = null,
    val coordinates: List<GeoPoint> = emptyList(),
    val groupId: Long? = null
)

@Immutable
data class PortalBookmark(
    val id: String,
    val name: String,
    val url: String,
    val isPrimary: Boolean = false
)

@Immutable
data class SavedLoginAccount(
    val email: String,
    val password: String,
    val gatewayUrl: String = PRIMARY_PORTAL_URL,
    val lastUsedMillis: Long = 0L
)

@Immutable
data class PortalPreferences(
    val gatewayUrl: String = PRIMARY_PORTAL_URL,
    val savedEmail: String = "",
    val savedAccounts: List<SavedLoginAccount> = emptyList(),
    val rememberMe: Boolean = true,
    val userApiHash: String? = null,
    val desktopMode: Boolean = false,
    val persistentCookies: Boolean = true,
    val fullscreenPortal: Boolean = false,
    val keepScreenOn: Boolean = false,
    val activePortalUrl: String = PRIMARY_PORTAL_URL,
    val bookmarks: List<PortalBookmark> = defaultBookmarks(),
    val themeMode: String = "Light",
    val appLanguage: String = "English",
    val distanceUnit: String = "Metric",
    val billingCurrency: String = "BDT",
    val pushAlertsEnabled: Boolean = true,
    val idleAlertsEnabled: Boolean = true,
    val overspeedWarningEnabled: Boolean = true,
    val voiceAlertsEnabled: Boolean = true,
    val voiceVolume: Float = 1.0f,
    val voiceLanguage: String = "Auto",
    val fcmToken: String? = null,
    val alarmSoundEnabled: Boolean = true,
    val vibrateOnTapEnabled: Boolean = true,
    val use24HourFormat: Boolean = false,
    val defaultFuelPrice: Double? = null,
    val defaultKmPerLitre: Double? = null,
    val appLockEnabled: Boolean = false,
    val vehicleAlertRules: Map<Long, VehicleAlertRule> = emptyMap(),
    val vehicleOverrides: Map<Long, VehicleCustomOverride> = emptyMap(),
    val supportContactNumber: String = DEFAULT_SUPPORT_CONTACT_LOCAL,
    val adminPinSalt: String = "",
    val adminPinHash: String = "",
    val adminHeadlineText: String = "",
    val adminHeadlineEnabled: Boolean = false,
    val customSliderImages: List<String> = defaultCustomSliderSlots()
) {
    val hasAdminPin: Boolean
        get() = adminPinSalt.isNotBlank() && adminPinHash.isNotBlank()

    val activeAdminHeadline: String?
        get() = adminHeadlineText.trim().takeIf { adminHeadlineEnabled && it.isNotEmpty() }
}

const val OWNER_SLIDER_SLOT_COUNT = 4
const val MAIN_OWNER_PHONE_LOCAL = "01721197073"
const val SECONDARY_OWNER_PHONE_LOCAL = "01721197000"
private val OWNER_PHONE_LOCALS = listOf(MAIN_OWNER_PHONE_LOCAL, SECONDARY_OWNER_PHONE_LOCAL)
const val DEFAULT_SUPPORT_CONTACT_LOCAL = "01721197074"
const val DEFAULT_SUPPORT_CONTACT_E164 = "8801721197074"

fun defaultCustomSliderSlots(): List<String> = List(OWNER_SLIDER_SLOT_COUNT) { "" }

fun normalizeCustomSliderSlots(raw: List<String>): List<String> =
    List(OWNER_SLIDER_SLOT_COUNT) { index -> raw.getOrNull(index)?.trim().orEmpty() }

fun isValidSliderImageSource(raw: String): Boolean {
    val clean = raw.trim()
    if (clean.isEmpty()) return true
    if (clean.startsWith("https://", ignoreCase = false) && clean.length in 10..2000) return true
    if (clean.length in 30..180_000 && (
            clean.startsWith("data:image/jpeg;base64,") ||
                clean.startsWith("data:image/png;base64,") ||
                clean.startsWith("data:image/webp;base64,")
            )
    ) {
        return true
    }
    return false
}

fun isMainOwnerAccount(identifier: String?): Boolean {
    val trimmed = identifier?.trim()?.lowercase().orEmpty()
    if (trimmed.isEmpty()) return false
    if (OWNER_PHONE_LOCALS.any { owner -> trimmed == owner || trimmed.startsWith("$owner@") }) {
        return true
    }
    val digits = trimmed.filter { it.isDigit() }
    return OWNER_PHONE_LOCALS.any { owner -> digits == owner || digits == "88$owner" }
}

fun normalizeSupportContactNumber(raw: String): Pair<String, String>? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    val digits = trimmed.filter { it.isDigit() }
    if (digits.length !in 7..15) return null
    return when {
        digits.length == 13 && digits.startsWith("8801") && digits[4] in '3'..'9' -> {
            val local = digits.removePrefix("88")
            local to digits
        }
        digits.length == 11 && digits.startsWith("01") && digits[2] in '3'..'9' -> {
            digits to "88$digits"
        }
        digits.startsWith("0") -> digits to digits
        trimmed.startsWith("+") -> "+$digits" to digits
        else -> digits to digits
    }
}

fun defaultBookmarks(): List<PortalBookmark> = listOf(
    PortalBookmark(
        id = "primary_moveon",
        name = "VIP GPS Portal",
        url = PRIMARY_PORTAL_URL,
        isPrimary = true
    )
)

@Immutable
data class WebViewStatus(
    val currentUrl: String = PRIMARY_PORTAL_URL,
    val pageTitle: String = "VIP GPS",
    val progress: Int = 0,
    val isLoading: Boolean = true,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val errorMessage: String? = null
) {
    val isSecure: Boolean
        get() = currentUrl.startsWith("https://", ignoreCase = true)

    val hostLabel: String
        get() = if (currentUrl.contains("moveongps.com", ignoreCase = true)) {
            "VIP GPS Secure Gateway"
        } else {
            runCatching {
                android.net.Uri.parse(currentUrl).host?.removePrefix("www.") ?: "VIP GPS Portal"
            }.getOrDefault("VIP GPS Portal")
        }
}

fun sanitizePortalTitle(rawTitle: String?): String {
    val trimmed = rawTitle?.trim().orEmpty()
    if (trimmed.isBlank()) return "VIP GPS Portal"
    val lower = trimmed.lowercase()
    return if (lower.contains("global") || lower.contains("moveon") || lower.contains("vts")) {
        "VIP GPS Portal"
    } else {
        trimmed
    }
}

sealed interface DeviceTelemetryState {
    data object PermissionRequired : DeviceTelemetryState
    data object PermissionDenied : DeviceTelemetryState
    data object GpsDisabled : DeviceTelemetryState
    data object Paused : DeviceTelemetryState
    data object WaitingForFix : DeviceTelemetryState
    data class Active(
        val latitude: Double,
        val longitude: Double,
        val altitudeMeters: Double?,
        val speedMps: Float?,
        val bearingDegrees: Float?,
        val accuracyMeters: Float?,
        val timestampMillis: Long,
        val provider: String
    ) : DeviceTelemetryState
}
