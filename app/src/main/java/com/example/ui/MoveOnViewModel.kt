package com.example.ui

import android.app.Application
import android.location.Location
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppTelemetryMonitor
import com.example.data.CloudSyncStatus
import com.example.data.CrashLogEntry
import com.example.data.DEFAULT_SUPPORT_CONTACT_LOCAL
import com.example.data.DailyFleetMileage
import com.example.data.DashboardTab
import com.example.data.DemoFleetProvider
import com.example.data.DeviceLocationTracker
import com.example.data.DeviceTelemetryState
import com.example.data.EngineHoursReportResult
import com.example.data.EngineOnOffReport
import com.example.data.EngineOnOffSession
import com.example.data.FirebaseTrackerRepository
import com.example.data.FleetAlert
import com.example.data.FleetGeofence
import com.example.data.FleetMonitorCoordinator
import com.example.data.FleetMonitorService
import com.example.data.FleetVehicle
import com.example.data.GeoPoint
import com.example.data.GpsTrackLog
import com.example.data.GpswoxApiClient
import com.example.data.MapViewMode
import com.example.data.MileageReportResult
import com.example.data.NetworkStatusMonitor
import com.example.data.NotificationHistoryItem
import com.example.data.PRIMARY_PORTAL_URL
import com.example.data.PerformanceSnapshot
import com.example.data.PerformanceUtils
import com.example.data.PortalBookmark
import com.example.data.PortalPreferences
import com.example.data.PortalPreferencesRepository
import com.example.data.ReportFileFormat
import com.example.data.ReportFileGenerator
import com.example.data.ReportPdfPrinter
import com.example.data.ReportTypeOption
import com.example.data.ReportVehicleRow
import com.example.data.SavedLoginAccount
import com.example.data.SavedPortal
import com.example.data.ServerAlertRule
import com.example.data.TripHistoryReportResult
import com.example.data.UiState
import com.example.data.VehicleAlertRule
import com.example.data.VehicleCustomOverride
import com.example.data.VehicleFilter
import com.example.data.VehicleIconType
import com.example.data.VehicleMotionStatus
import com.example.data.VehiclePlaybackSummary
import com.example.data.WebViewStatus
import com.example.data.defaultBookmarks
import com.example.data.defaultCustomSliderSlots
import com.example.data.isValidSliderImageSource
import com.example.data.normalizeCustomSliderSlots
import com.example.data.normalizeSupportContactNumber
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

sealed interface WebViewCommand {
    data class LoadUrl(val url: String) : WebViewCommand
    data object Reload : WebViewCommand
    data object GoBack : WebViewCommand
    data object GoForward : WebViewCommand
    data object ClearCacheAndCookies : WebViewCommand
}

data class PortalAutoLoginPayload(
    val requestSeq: Long,
    val portalUrl: String,
    val identifier: String,
    val password: String,
    val rememberMe: Boolean
)

sealed interface AppSessionMode {
    data object Checking : AppSessionMode
    data object LoginRequired : AppSessionMode
    data class Authenticated(val apiHash: String, val gatewayUrl: String) : AppSessionMode
    data object Demo : AppSessionMode
    data class WebPortalOnly(val portalUrl: String) : AppSessionMode
}

sealed interface PlaybackUiState {
    data object Hidden : PlaybackUiState
    data class Loading(val vehicleName: String) : PlaybackUiState
    data class Ready(val summary: VehiclePlaybackSummary) : PlaybackUiState
    data class Error(val vehicleName: String, val message: String) : PlaybackUiState
}

enum class ReportsSection {
    Hub,
    Mileage,
    TripHistory,
    EngineHours,
    ReportFile
}

sealed interface EngineOnOffReportUiState {
    data object Idle : EngineOnOffReportUiState
    data class Loading(val vehicleName: String) : EngineOnOffReportUiState
    data class Ready(val report: EngineOnOffReport) : EngineOnOffReportUiState
    data class Error(val vehicleName: String, val message: String) : EngineOnOffReportUiState
}

sealed interface MileageReportUiState {
    data object Idle : MileageReportUiState
    data class Loading(val vehicleName: String) : MileageReportUiState
    data class Ready(val report: MileageReportResult) : MileageReportUiState
    data class Error(val vehicleName: String, val message: String) : MileageReportUiState
}

sealed interface TripHistoryReportUiState {
    data object Idle : TripHistoryReportUiState
    data class Loading(val vehicleName: String) : TripHistoryReportUiState
    data class Ready(val report: TripHistoryReportResult) : TripHistoryReportUiState
    data class Error(val vehicleName: String, val message: String) : TripHistoryReportUiState
}

sealed interface EngineHoursReportUiState {
    data object Idle : EngineHoursReportUiState
    data class Loading(val vehicleName: String) : EngineHoursReportUiState
    data class Ready(val report: EngineHoursReportResult) : EngineHoursReportUiState
    data class Error(val vehicleName: String, val message: String) : EngineHoursReportUiState
}

sealed interface ReportFileUiState {
    data object Idle : ReportFileUiState
    data object Generating : ReportFileUiState
    data class Ready(
        val file: java.io.File? = null,
        val url: String? = null,
        val mimeType: String,
        val fileName: String,
        val eventId: Long
    ) : ReportFileUiState
    data class Error(val message: String) : ReportFileUiState
}

sealed interface PaymentCheckoutState {
    data object Idle : PaymentCheckoutState
    data class Resolving(val label: String) : PaymentCheckoutState
    data class Ready(
        val checkoutUrl: String,
        val label: String,
        val sessionCookies: List<String> = emptyList(),
        val cookieBaseUrl: String = PRIMARY_PORTAL_URL,
        val vehicles: List<FleetVehicle> = emptyList(),
        val periodMonths: Int? = null,
        val autoLoginIdentifier: String = "",
        val autoLoginPassword: String = "",
        val expectedMonthlyTotal: Double? = null,
        val usedWebFallback: Boolean = false,
        val lastWinningAttemptKey: String? = null,
        val excludedAttemptKeys: Set<String> = emptySet(),
        val mismatchRetryCount: Int = 0,
        val fallbackMonthlyUrl: String? = null
    ) : PaymentCheckoutState
    data class Unavailable(
        val message: String,
        val vehicles: List<FleetVehicle>,
        val periodMonths: Int?,
        val fallbackMonthlyUrl: String? = null
    ) : PaymentCheckoutState
}

class MoveOnViewModel(
    private val app: Application,
    private val firebaseRepository: FirebaseTrackerRepository,
    private val repository: PortalPreferencesRepository,
    private val locationTracker: DeviceLocationTracker,
    private val networkMonitor: NetworkStatusMonitor,
    private val firebaseAuth: FirebaseAuth? = runCatching { Firebase.auth }.getOrNull(),
    private val monitorCoordinator: FleetMonitorCoordinator = FleetMonitorCoordinator.getInstance(app),
    private val apiClient: GpswoxApiClient = monitorCoordinator.apiClient
) : ViewModel() {

    private val vmExceptionHandler = AppTelemetryMonitor.coroutineExceptionHandler("MoveOnViewModel")
    private var pollingJob: Job? = null
    private var demoTickerJob: Job? = null
    private var weeklyHistoryJob: Job? = null
    private var selectedWeeklyHistoryJob: Job? = null
    private var dashboardSummaryJob: Job? = null
    private var engineReportJob: Job? = null
    private var mileageReportJob: Job? = null
    private var tripHistoryReportJob: Job? = null
    private var engineHoursReportJob: Job? = null
    private var reportFileJob: Job? = null
    private var voiceToggleJob: Job? = null
    private var syncPrefsToCloudJob: Job? = null
    private var billingJob: Job? = null
    private var inFlightRatesJob: Job? = null
    @Volatile
    private var sessionPasswordInMemory: String? = null
    @Volatile
    private var initialCloudSyncDoneForUid: String? = null
    @Volatile
    private var isApplyingCloudConfig: Boolean = false
    @Volatile
    private var lastSeriesCacheKey: String = ""
    @Volatile
    private var weeklyHistoryFetchedDate: String = ""
    private val pastDaysMileageCache = ConcurrentHashMap<String, Double>()
    private val todaySummaryCache = ConcurrentHashMap<String, Pair<Long, VehiclePlaybackSummary>>()
    private val selectedWeeklyCache = ConcurrentHashMap<String, Pair<Long, List<DailyFleetMileage>>>()
    @Volatile
    private var _isUiForeground: Boolean = false
    private var lastAutoSyncTimeMillis: Long = 0L
    private var lastAutoSyncLat: Double? = null
    private var lastAutoSyncLng: Double? = null

    private val startupCache = monitorCoordinator.startupCache
    private val initialCachedPrefs: PortalPreferences = runCatching {
        startupCache.loadInitialPreferences()
    }.getOrDefault(PortalPreferences())

    private val _sessionMode = MutableStateFlow<AppSessionMode>(
        initialCachedPrefs.userApiHash?.let { hash ->
            AppSessionMode.Authenticated(
                apiHash = hash,
                gatewayUrl = initialCachedPrefs.gatewayUrl
            )
        } ?: AppSessionMode.Checking
    )
    val sessionMode: StateFlow<AppSessionMode> = _sessionMode.asStateFlow()

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    private val _webPortalFallbackUrl = MutableStateFlow<String?>(null)
    val webPortalFallbackUrl: StateFlow<String?> = _webPortalFallbackUrl.asStateFlow()

    private val _selectedTab = MutableStateFlow(DashboardTab.Home)
    val selectedTab: StateFlow<DashboardTab> = _selectedTab.asStateFlow()

    private val _mapViewMode = MutableStateFlow(MapViewMode.FleetMap)
    val mapViewMode: StateFlow<MapViewMode> = _mapViewMode.asStateFlow()

    private val _demoVehicles = MutableStateFlow<List<FleetVehicle>>(emptyList())
    private val _demoAlerts = MutableStateFlow<List<FleetAlert>>(emptyList())
    private val _demoGeofences = MutableStateFlow<List<FleetGeofence>>(emptyList())
    private val _demoLastSyncMillis = MutableStateFlow(0L)

    private val _vehicles: StateFlow<List<FleetVehicle>> = combine(
        _sessionMode,
        monitorCoordinator.vehicles,
        _demoVehicles
    ) { mode, realList, demoList ->
        if (mode is AppSessionMode.Demo) demoList else realList
    }.stateIn(viewModelScope, SharingStarted.Eagerly, monitorCoordinator.vehicles.value)
    val vehicles: StateFlow<List<FleetVehicle>> = _vehicles

    private val _isLoadingFleet = MutableStateFlow(false)
    val isLoadingFleet: StateFlow<Boolean> = _isLoadingFleet.asStateFlow()

    val fleetError: StateFlow<String?> = combine(
        _sessionMode,
        monitorCoordinator.fleetError
    ) { mode, err ->
        if (mode is AppSessionMode.Demo) null else err
    }.stateIn(viewModelScope, SharingStarted.Eagerly, monitorCoordinator.fleetError.value)

    val lastFleetSyncMillis: StateFlow<Long> = combine(
        _sessionMode,
        monitorCoordinator.lastFleetSyncMillis,
        _demoLastSyncMillis
    ) { mode, realSync, demoSync ->
        if (mode is AppSessionMode.Demo) demoSync else realSync
    }.stateIn(viewModelScope, SharingStarted.Eagerly, monitorCoordinator.lastFleetSyncMillis.value)

    val alerts: StateFlow<List<FleetAlert>> = combine(
        _sessionMode,
        monitorCoordinator.alerts,
        _demoAlerts
    ) { mode, realAlerts, demoAlerts ->
        if (mode is AppSessionMode.Demo) demoAlerts else realAlerts
    }.stateIn(viewModelScope, SharingStarted.Eagerly, monitorCoordinator.alerts.value)

    val geofences: StateFlow<List<FleetGeofence>> = combine(
        _sessionMode,
        monitorCoordinator.geofences,
        _demoGeofences
    ) { mode, realGeofences, demoGeofences ->
        if (mode is AppSessionMode.Demo) demoGeofences else realGeofences
    }.stateIn(viewModelScope, SharingStarted.Eagerly, monitorCoordinator.geofences.value)

    val notificationHistory: StateFlow<List<NotificationHistoryItem>> = monitorCoordinator.notificationHistory

    private val _weeklyMileage = MutableStateFlow<List<DailyFleetMileage>>(buildEmptySevenDays())
    val weeklyMileage: StateFlow<List<DailyFleetMileage>> = _weeklyMileage.asStateFlow()

    private val _selectedVehicleWeeklyMileage = MutableStateFlow<List<DailyFleetMileage>>(emptyList())
    val selectedVehicleWeeklyMileage: StateFlow<List<DailyFleetMileage>> = _selectedVehicleWeeklyMileage.asStateFlow()

    private val _selectedAlertTopicName = MutableStateFlow<String?>(null)
    val selectedAlertTopicName: StateFlow<String?> = _selectedAlertTopicName.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(VehicleFilter.All)
    val selectedFilter: StateFlow<VehicleFilter> = _selectedFilter.asStateFlow()

    private val _focusedVehicleId = MutableStateFlow<Long?>(null)
    val focusedVehicleId: StateFlow<Long?> = _focusedVehicleId.asStateFlow()

    private val _pendingMapEngineLockVehicleId = MutableStateFlow<Long?>(null)
    val pendingMapEngineLockVehicleId: StateFlow<Long?> = _pendingMapEngineLockVehicleId.asStateFlow()

    private val _pendingMapSpeedLimitVehicleId = MutableStateFlow<Long?>(null)
    val pendingMapSpeedLimitVehicleId: StateFlow<Long?> = _pendingMapSpeedLimitVehicleId.asStateFlow()

    private val _deviceMonthlyRates = MutableStateFlow<Map<Long, Double>>(emptyMap())
    val deviceMonthlyRates: StateFlow<Map<Long, Double>> = _deviceMonthlyRates.asStateFlow()

    private val _defaultMonthlyRate = MutableStateFlow<Double?>(null)
    val defaultMonthlyRate: StateFlow<Double?> = _defaultMonthlyRate.asStateFlow()

    private val _payBillPlanVehicle = MutableStateFlow<FleetVehicle?>(null)
    val payBillPlanVehicle: StateFlow<FleetVehicle?> = _payBillPlanVehicle.asStateFlow()

    private val _playbackState = MutableStateFlow<PlaybackUiState>(PlaybackUiState.Hidden)
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private val _playbackVehicle = MutableStateFlow<FleetVehicle?>(null)
    val playbackVehicle: StateFlow<FleetVehicle?> = _playbackVehicle.asStateFlow()

    private val _playbackDateLabel = MutableStateFlow("Today")
    val playbackDateLabel: StateFlow<String> = _playbackDateLabel.asStateFlow()

    private var lastPlaybackFromDate: String = ""
    private var lastPlaybackToDate: String = ""

    private val _selectedVehicleDetail = MutableStateFlow<FleetVehicle?>(null)
    val selectedVehicleDetail: StateFlow<FleetVehicle?> = _selectedVehicleDetail.asStateFlow()

    private val _selectedDashboardVehicleId = MutableStateFlow<Long?>(null)
    val selectedDashboardVehicleId: StateFlow<Long?> = _selectedDashboardVehicleId.asStateFlow()

    private val _dashboardTodaySummary = MutableStateFlow<VehiclePlaybackSummary?>(null)
    val dashboardTodaySummary: StateFlow<VehiclePlaybackSummary?> = _dashboardTodaySummary.asStateFlow()

    private val _isLoadingDashboardSummary = MutableStateFlow(false)
    val isLoadingDashboardSummary: StateFlow<Boolean> = _isLoadingDashboardSummary.asStateFlow()

    private val _isEngineReportScreenOpen = MutableStateFlow(false)
    val isEngineReportScreenOpen: StateFlow<Boolean> = _isEngineReportScreenOpen.asStateFlow()

    private val _engineReportVehicleId = MutableStateFlow<Long?>(null)
    val engineReportVehicleId: StateFlow<Long?> = _engineReportVehicleId.asStateFlow()

    private val _engineReportState = MutableStateFlow<EngineOnOffReportUiState>(EngineOnOffReportUiState.Idle)
    val engineReportState: StateFlow<EngineOnOffReportUiState> = _engineReportState.asStateFlow()

    private val _isReportsScreenOpen = MutableStateFlow(false)
    val isReportsScreenOpen: StateFlow<Boolean> = _isReportsScreenOpen.asStateFlow()

    private val _reportsSection = MutableStateFlow(ReportsSection.Hub)
    val reportsSection: StateFlow<ReportsSection> = _reportsSection.asStateFlow()

    private val _reportsVehicleId = MutableStateFlow<Long?>(null)
    val reportsVehicleId: StateFlow<Long?> = _reportsVehicleId.asStateFlow()

    private val _mileageReportState = MutableStateFlow<MileageReportUiState>(MileageReportUiState.Idle)
    val mileageReportState: StateFlow<MileageReportUiState> = _mileageReportState.asStateFlow()

    private val _tripHistoryReportState = MutableStateFlow<TripHistoryReportUiState>(TripHistoryReportUiState.Idle)
    val tripHistoryReportState: StateFlow<TripHistoryReportUiState> = _tripHistoryReportState.asStateFlow()

    private val _engineHoursReportState = MutableStateFlow<EngineHoursReportUiState>(EngineHoursReportUiState.Idle)
    val engineHoursReportState: StateFlow<EngineHoursReportUiState> = _engineHoursReportState.asStateFlow()

    private val _reportFileState = MutableStateFlow<ReportFileUiState>(ReportFileUiState.Idle)
    val reportFileState: StateFlow<ReportFileUiState> = _reportFileState.asStateFlow()

    private val _isGeofencesScreenOpen = MutableStateFlow(false)
    val isGeofencesScreenOpen: StateFlow<Boolean> = _isGeofencesScreenOpen.asStateFlow()

    private val _isLoadingGeofences = MutableStateFlow(false)
    val isLoadingGeofences: StateFlow<Boolean> = _isLoadingGeofences.asStateFlow()

    private val _isSavingGeofence = MutableStateFlow(false)
    val isSavingGeofence: StateFlow<Boolean> = _isSavingGeofence.asStateFlow()

    private val _geofenceError = MutableStateFlow<String?>(null)
    val geofenceError: StateFlow<String?> = _geofenceError.asStateFlow()

    private val _isAlertRulesScreenOpen = MutableStateFlow(false)
    val isAlertRulesScreenOpen: StateFlow<Boolean> = _isAlertRulesScreenOpen.asStateFlow()

    private val _serverAlertRules = MutableStateFlow<List<ServerAlertRule>>(emptyList())
    val serverAlertRules: StateFlow<List<ServerAlertRule>> = _serverAlertRules.asStateFlow()

    private val _isLoadingAlertRules = MutableStateFlow(false)
    val isLoadingAlertRules: StateFlow<Boolean> = _isLoadingAlertRules.asStateFlow()

    private val _isSavingAlertRule = MutableStateFlow(false)
    val isSavingAlertRule: StateFlow<Boolean> = _isSavingAlertRule.asStateFlow()

    private val _alertRuleError = MutableStateFlow<String?>(null)
    val alertRuleError: StateFlow<String?> = _alertRuleError.asStateFlow()

    private val _webViewStatus = MutableStateFlow(WebViewStatus())
    val webViewStatus: StateFlow<WebViewStatus> = _webViewStatus.asStateFlow()

    private val _isGpsTrackingEnabled = MutableStateFlow(true)
    val isGpsTrackingEnabled: StateFlow<Boolean> = _isGpsTrackingEnabled.asStateFlow()

    private val _autoSyncGps = MutableStateFlow(false)
    val autoSyncGps: StateFlow<Boolean> = _autoSyncGps.asStateFlow()

    private val _isSavingGpsLog = MutableStateFlow(false)
    val isSavingGpsLog: StateFlow<Boolean> = _isSavingGpsLog.asStateFlow()

    private val _hasLocationPermission = MutableStateFlow(locationTracker.hasLocationPermission())
    private val _permissionDeniedOnce = MutableStateFlow(false)
    private val _gpsRetryTrigger = MutableStateFlow(0)

    private val _webCommands = MutableSharedFlow<WebViewCommand>(extraBufferCapacity = 8)
    val webCommands: SharedFlow<WebViewCommand> = _webCommands.asSharedFlow()

    private val _pendingPortalUrl = MutableStateFlow<Pair<Long, String>?>(null)
    val pendingPortalUrl: StateFlow<Pair<Long, String>?> = _pendingPortalUrl.asStateFlow()

    private val _pendingPortalAutoLogin = MutableStateFlow<PortalAutoLoginPayload?>(null)
    val pendingPortalAutoLogin: StateFlow<PortalAutoLoginPayload?> = _pendingPortalAutoLogin.asStateFlow()

    private val _paymentCheckoutState = MutableStateFlow<PaymentCheckoutState>(PaymentCheckoutState.Idle)
    val paymentCheckoutState: StateFlow<PaymentCheckoutState> = _paymentCheckoutState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val firebaseUserFlow: Flow<FirebaseUser?> = if (firebaseAuth == null) {
        flowOf(null)
    } else {
        callbackFlow {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                trySend(auth.currentUser)
            }
            firebaseAuth.addAuthStateListener(listener)
            awaitClose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    val currentFirebaseUser: StateFlow<FirebaseUser?> = firebaseUserFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = firebaseAuth?.currentUser
    )

    val cloudSyncStatus: StateFlow<CloudSyncStatus> = firebaseRepository.syncStatus
    val performanceSnapshot: StateFlow<PerformanceSnapshot> = AppTelemetryMonitor.snapshot
    val crashLogs: StateFlow<List<CrashLogEntry>> = AppTelemetryMonitor.crashLogs

    @OptIn(ExperimentalCoroutinesApi::class)
    val gpsLogsState: StateFlow<UiState<List<GpsTrackLog>>> = currentFirebaseUser
        .flatMapLatest { user ->
            if (user == null) {
                repository.localGpsLogsFlow.map<List<GpsTrackLog>, UiState<List<GpsTrackLog>>> {
                    UiState.Success(it)
                }
            } else {
                firebaseRepository.observeGpsLogs(user.uid)
                    .map<List<GpsTrackLog>, UiState<List<GpsTrackLog>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing GPS logs", rootError)
                        emit(
                            UiState.Error(
                                rootError.message
                                    ?: if (isBanglaMode()) "ক্লাউড জিপিএস লগ সিঙ্ক করা যায়নি"
                                    else "Unable to sync cloud GPS logs"
                            )
                        )
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val cloudBookmarksFlow = currentFirebaseUser
        .flatMapLatest { user ->
            if (user == null) {
                flowOf(emptyList())
            } else {
                firebaseRepository.observeBookmarks(user.uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing cloud bookmarks", firestoreError ?: error)
                        emit(emptyList())
                    }
            }
        }

    val preferences: StateFlow<PortalPreferences> = combine(
        repository.preferencesFlow,
        cloudBookmarksFlow
    ) { localPrefs, cloudPortals ->
        val mergedBookmarks = mergeBookmarks(localPrefs.bookmarks, cloudPortals)
        localPrefs.copy(bookmarks = mergedBookmarks)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = initialCachedPrefs
    )

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    val filteredVehicles: StateFlow<List<FleetVehicle>> = combine(
        _vehicles,
        _searchQuery,
        _selectedFilter
    ) { all, query, filter ->
        val trimmed = query.trim()
        all.filter { vehicle ->
            val matchesFilter = filter == VehicleFilter.All || vehicle.effectiveCategory == filter
            val matchesQuery = trimmed.isEmpty() ||
                vehicle.name.contains(trimmed, ignoreCase = true) ||
                vehicle.plateNumber.contains(trimmed, ignoreCase = true) ||
                vehicle.imei.contains(trimmed, ignoreCase = true) ||
                vehicle.address.contains(trimmed, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val deviceTelemetry: StateFlow<DeviceTelemetryState> = combine(
        _hasLocationPermission,
        _permissionDeniedOnce,
        _isGpsTrackingEnabled,
        _gpsRetryTrigger
    ) { granted, deniedOnce, trackingEnabled, _ ->
        Triple(granted, deniedOnce, trackingEnabled)
    }.flatMapLatest { (granted, deniedOnce, trackingEnabled) ->
        when {
            !granted && deniedOnce -> flowOf(DeviceTelemetryState.PermissionDenied)
            !granted -> flowOf(DeviceTelemetryState.PermissionRequired)
            !trackingEnabled -> flowOf(DeviceTelemetryState.Paused)
            !locationTracker.isLocationEnabled() -> flowOf(DeviceTelemetryState.GpsDisabled)
            else -> locationTracker.locationUpdates()
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = when {
            !locationTracker.hasLocationPermission() -> DeviceTelemetryState.PermissionRequired
            !locationTracker.isLocationEnabled() -> DeviceTelemetryState.GpsDisabled
            else -> DeviceTelemetryState.WaitingForFix
        }
    )

    val liveVoiceBanner: StateFlow<String?> = monitorCoordinator.liveVoiceBanner
    val vehicleTrails: StateFlow<Map<Long, List<Pair<Double, Double>>>> = monitorCoordinator.vehicleTrails

    init {
        runCatching { syncCoordinatorVisibility() }

        val cachedHash = initialCachedPrefs.userApiHash
        if (!cachedHash.isNullOrBlank()) {
            runCatching {
                monitorCoordinator.setActiveSession(initialCachedPrefs.gatewayUrl, cachedHash)
            }
            viewModelScope.launch(vmExceptionHandler) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        monitorCoordinator.seedCachedVehiclesIfEmpty(initialCachedPrefs.gatewayUrl)
                        val cachedDays = startupCache.loadPastDaysMileage(initialCachedPrefs.gatewayUrl)
                        if (cachedDays.isNotEmpty()) {
                            pastDaysMileageCache.putAll(cachedDays)
                            PerformanceUtils.enforceMapCapacity(pastDaysMileageCache, 200)
                        }
                    }
                }
                refreshSevenDaySeriesToday(_vehicles.value)
                runCatching {
                    startFleetPolling(initialCachedPrefs.gatewayUrl, cachedHash)
                }
                delay(850L)
                runCatching { refreshDeviceMonthlyRates() }
                delay(550L)
                runCatching { syncServerSpeedLimitsIfNeeded() }
            }
        }

        viewModelScope.launch(vmExceptionHandler) {
            withContext(Dispatchers.IO) { runCatching { startupCache.purgeRemovedServerData() } }
            runCatching { repository.purgeRemovedServerData() }
            val prefs = runCatching { repository.preferencesFlow.first() }.getOrDefault(initialCachedPrefs)
            withContext(Dispatchers.IO) { runCatching { startupCache.syncPreferencesSnapshot(prefs) } }
            val currentMode = _sessionMode.value
            val stillWaitingInitialSession =
                currentMode is AppSessionMode.Checking || currentMode is AppSessionMode.LoginRequired
            if (!stillWaitingInitialSession) {
                if (!prefs.userApiHash.isNullOrBlank()) {
                    runCatching { FleetMonitorService.sync(app, prefs) }
                }
                return@launch
            }
            val savedHash = prefs.userApiHash
            if (!savedHash.isNullOrBlank()) {
                if (savedHash != cachedHash || prefs.gatewayUrl != initialCachedPrefs.gatewayUrl) {
                    runCatching { monitorCoordinator.setActiveSession(prefs.gatewayUrl, savedHash) }
                    withContext(Dispatchers.IO) {
                        runCatching {
                            monitorCoordinator.seedCachedVehiclesIfEmpty(prefs.gatewayUrl)
                            val cachedDays = startupCache.loadPastDaysMileage(prefs.gatewayUrl)
                            if (cachedDays.isNotEmpty()) {
                                pastDaysMileageCache.putAll(cachedDays)
                                PerformanceUtils.enforceMapCapacity(pastDaysMileageCache, 200)
                            }
                        }
                    }
                    if (_sessionMode.value !is AppSessionMode.Checking &&
                        _sessionMode.value !is AppSessionMode.LoginRequired
                    ) {
                        return@launch
                    }
                    runCatching { refreshSevenDaySeriesToday(_vehicles.value) }
                    _sessionMode.value = AppSessionMode.Authenticated(
                        apiHash = savedHash,
                        gatewayUrl = prefs.gatewayUrl
                    )
                    _selectedTab.value = DashboardTab.Home
                    runCatching { startFleetPolling(prefs.gatewayUrl, savedHash) }
                }
                runCatching { FleetMonitorService.sync(app, prefs) }
            } else {
                withContext(Dispatchers.IO) { runCatching { startupCache.clearSessionAndFleet() } }
                if (_sessionMode.value is AppSessionMode.Checking ||
                    _sessionMode.value is AppSessionMode.LoginRequired
                ) {
                    pollingJob?.cancel()
                    pollingJob = null
                    runCatching { monitorCoordinator.clearSession() }
                    _sessionMode.value = AppSessionMode.LoginRequired
                    runCatching { FleetMonitorService.stop(app) }
                }
            }
        }

        // Keep weekly chart and selected detail sheet synchronized with live coordinator updates
        viewModelScope.launch(vmExceptionHandler) {
            _vehicles.collect { list ->
                _selectedVehicleDetail.value?.let { current ->
                    list.firstOrNull { it.id == current.id }?.let { fresh ->
                        _selectedVehicleDetail.value = fresh
                    }
                }
                if (_selectedTab.value == DashboardTab.Home || _weeklyMileage.value.isEmpty()) {
                    refreshSevenDaySeriesToday(list)
                }
                val session = _sessionMode.value as? AppSessionMode.Authenticated
                if (session != null && list.isNotEmpty() && _selectedTab.value == DashboardTab.Home) {
                    launchWeeklyHistoryIfNeeded(session.gatewayUrl, session.apiHash, list)
                    refreshDashboardSummaryIfNeeded(list)
                    refreshSelectedVehicleWeeklyHistoryIfNeeded(session.gatewayUrl, session.apiHash, list)
                }
            }
        }

        // Keep foreground background-alert service synced whenever alert preferences change
        viewModelScope.launch(vmExceptionHandler) {
            repository.preferencesFlow
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(initialCachedPrefs)
                }
                .collect { prefs ->
                    withContext(Dispatchers.IO) { runCatching { startupCache.syncPreferencesSnapshot(prefs) } }
                    if (_sessionMode.value is AppSessionMode.Authenticated) {
                        runCatching { FleetMonitorService.sync(app, prefs) }
                    }
                }
        }

        // Prewarm persistent Firestore cache & observe UserTrackerConfig whenever signed in with Google
        viewModelScope.launch(vmExceptionHandler) {
            @OptIn(ExperimentalCoroutinesApi::class)
            currentFirebaseUser
                .flatMapLatest { user ->
                    if (user == null) {
                        initialCloudSyncDoneForUid = null
                        flowOf(null)
                    } else {
                        val uid = user.uid
                        launch { firebaseRepository.prewarmUserCache(uid) }
                        if (initialCloudSyncDoneForUid != uid) {
                            initialCloudSyncDoneForUid = uid
                            launch {
                                delay(1_200L)
                                if (firebaseAuth?.currentUser?.uid == uid) {
                                    val snapshotPrefs = runCatching {
                                        repository.preferencesFlow.first()
                                    }.getOrDefault(preferences.value)
                                    val sig = computeCloudSyncSignature(snapshotPrefs, _autoSyncGps.value)
                                    val lastSig = withContext(Dispatchers.IO) {
                                        startupCache.getLastCloudSyncSignature(uid)
                                    }
                                    if (sig != lastSig) {
                                        val res = firebaseRepository.syncFullBackup(uid, snapshotPrefs, _autoSyncGps.value)
                                        if (res.isSuccess) {
                                            withContext(Dispatchers.IO) {
                                                startupCache.saveLastCloudSyncSignature(uid, sig)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        firebaseRepository.observeTrackerConfig(uid)
                            .catch { error ->
                                val firestoreError = generateSequence(error) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>()
                                    .firstOrNull()
                                if (firestoreError == null && error is CancellationException) throw error
                                Log.w(TAG, "Error observing tracker config", firestoreError ?: error)
                                emit(null)
                            }
                    }
                }
                .collect { config ->
                    if (config != null) {
                        _autoSyncGps.value = config.autoSyncGps
                        isApplyingCloudConfig = true
                        runCatching { repository.applyCloudTrackerConfig(config) }
                        isApplyingCloudConfig = false
                    }
                }
        }

        // Observe per-vehicle rules & overrides synced from Firestore
        viewModelScope.launch(vmExceptionHandler) {
            @OptIn(ExperimentalCoroutinesApi::class)
            currentFirebaseUser
                .flatMapLatest { user ->
                    if (user == null) {
                        flowOf(emptyList())
                    } else {
                        firebaseRepository.observeVehicleConfigs(user.uid)
                            .catch { error ->
                                val firestoreError = generateSequence(error) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>()
                                    .firstOrNull()
                                if (firestoreError == null && error is CancellationException) throw error
                                Log.w(TAG, "Error observing vehicle configs", firestoreError ?: error)
                                emit(emptyList())
                            }
                    }
                }
                .collect { cloudVehicleConfigs ->
                    if (cloudVehicleConfigs.isNotEmpty()) {
                        repository.mergeCloudVehicleConfigs(cloudVehicleConfigs)
                    }
                }
        }

        // Observe global admin maintenance/announcement headline synced across all users' accounts
        viewModelScope.launch(vmExceptionHandler) {
            firebaseRepository.observeGlobalNotice()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing global headline notice", firestoreError ?: error)
                    emit(null)
                }
                .collect { notice ->
                    if (notice != null) {
                        runCatching {
                            repository.setAdminHeadline(
                                text = notice.headlineText,
                                enabled = notice.headlineActive
                            )
                            repository.setCustomSliderImages(notice.toSliderImagesList())
                        }
                    }
                }
        }

        // Auto-save live GPS telemetry checkpoints ONLY when _autoSyncGps is actively enabled
        viewModelScope.launch(vmExceptionHandler) {
            @OptIn(ExperimentalCoroutinesApi::class)
            _autoSyncGps
                .flatMapLatest { enabled ->
                    if (enabled) deviceTelemetry else flowOf(null)
                }
                .collect { state ->
                    if (state is DeviceTelemetryState.Active && _autoSyncGps.value) {
                        val now = System.currentTimeMillis()
                        val movedEnough = isDistanceAtLeast(
                            lastAutoSyncLat,
                            lastAutoSyncLng,
                            state.latitude,
                            state.longitude,
                            minMeters = 25f
                        )
                        val elapsedEnough = now - lastAutoSyncTimeMillis >= 30_000L
                        if (lastAutoSyncTimeMillis == 0L || (elapsedEnough && movedEnough)) {
                            lastAutoSyncTimeMillis = now
                            lastAutoSyncLat = state.latitude
                            lastAutoSyncLng = state.longitude
                            val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now))
                            val label = "Auto Track $timeLabel"
                            val uid = firebaseAuth?.currentUser?.uid
                            if (uid != null) {
                                firebaseRepository.addGpsLog(
                                    userId = uid,
                                    label = label,
                                    telemetry = state
                                )
                            } else {
                                repository.addLocalGpsLog(label = label, telemetry = state)
                            }
                        }
                    }
                }
        }
    }

    private fun isDistanceAtLeast(
        lat1: Double?,
        lng1: Double?,
        lat2: Double,
        lng2: Double,
        minMeters: Float
    ): Boolean {
        if (lat1 == null || lng1 == null) return true
        return PerformanceUtils.fastDistanceMeters(lat1, lng1, lat2, lng2) >= minMeters
    }

    private fun mergeBookmarks(
        localBookmarks: List<PortalBookmark>,
        cloudPortals: List<SavedPortal>
    ): List<PortalBookmark> {
        val merged = mutableListOf<PortalBookmark>()
        val seenUrls = mutableSetOf<String>()
        defaultBookmarks().forEach {
            merged.add(it)
            seenUrls.add(it.url.lowercase(Locale.US))
        }
        cloudPortals.forEach { portal ->
            val key = portal.url.lowercase(Locale.US)
            if (seenUrls.add(key)) {
                merged.add(
                    PortalBookmark(
                        id = portal.id,
                        name = portal.name,
                        url = portal.url,
                        isPrimary = portal.primary
                    )
                )
            }
        }
        localBookmarks.filterNot { it.isPrimary }.forEach { local ->
            val key = local.url.lowercase(Locale.US)
            if (seenUrls.add(key)) {
                merged.add(local)
            }
        }
        return merged
    }

    fun signIn(gatewayUrl: String, email: String, password: String, rememberMe: Boolean) {
        val rawGateway = gatewayUrl.trim()
        if (PortalPreferencesRepository.isRemovedServerUrl(rawGateway)) {
            _webPortalFallbackUrl.value = null
            _loginError.value = if (isBanglaMode()) {
                "এই সার্ভার লিংকটি অ্যাপ থেকে বাদ দেওয়া হয়েছে। আগের ডিফল্ট সার্ভারে লগইন করুন।"
            } else {
                "This server link has been removed from the app. Please sign in with the default server."
            }
            return
        }
        val normalizedGateway = if (rawGateway.isEmpty()) {
            PRIMARY_PORTAL_URL
        } else {
            PortalPreferencesRepository.normalizeUrl(rawGateway) ?: run {
                _webPortalFallbackUrl.value = null
                _loginError.value = if (isBanglaMode()) {
                    "সঠিক সার্ভার লিংক দিন (যেমন: https://track.example.com) অথবা খালি রাখুন।"
                } else {
                    "Enter a valid Server Link (e.g. https://track.example.com) or leave it blank."
                }
                return
            }
        }
        if (email.isBlank() || password.isBlank()) {
            _webPortalFallbackUrl.value = null
            _loginError.value = if (isBanglaMode()) {
                "সাইন ইন করতে আপনার ইউজার আইডি / ফোন নম্বর / জিমেইল এবং পাসওয়ার্ড দিন।"
            } else {
                "Enter your User ID / Phone Number / Gmail and Password to sign in."
            }
            return
        }

        _loginError.value = null
        _webPortalFallbackUrl.value = null
        _isSigningIn.value = true

        // Prevent a new user ID from inheriting an older user's cached WebView/OkHttp session cookie
        pollingJob?.cancel()
        pollingJob = null
        monitorCoordinator.clearSession(clearApiSession = true)
        runCatching {
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            android.webkit.CookieManager.getInstance().flush()
        }

        viewModelScope.launch {
            val result = apiClient.loginWithResolvedGateway(
                gatewayUrl = normalizedGateway,
                identifier = email,
                password = password,
                allowHttpFallback = true
            )
            _isSigningIn.value = false
            result.onSuccess { loginResult ->
                val resolvedGateway = loginResult.resolvedGatewayUrl.ifBlank { normalizedGateway }
                val apiHash = loginResult.apiHash
                demoTickerJob?.cancel()
                demoTickerJob = null
                _demoVehicles.value = emptyList()
                _demoAlerts.value = emptyList()
                _demoGeofences.value = emptyList()
                _demoLastSyncMillis.value = 0L
                sessionPasswordInMemory = password
                monitorCoordinator.clearSession(clearApiSession = false)
                startupCache.saveSessionSnapshot(
                    gatewayUrl = resolvedGateway,
                    email = email,
                    rememberMe = rememberMe,
                    apiHash = apiHash,
                    password = password
                )
                repository.saveAuthSession(
                    gatewayUrl = resolvedGateway,
                    email = email,
                    rememberMe = rememberMe,
                    apiHash = apiHash,
                    password = password
                )
                firebaseAuth?.currentUser?.uid?.let { uid ->
                    launch {
                        firebaseRepository.saveTrackerConfig(
                            userId = uid,
                            gatewayUrl = resolvedGateway,
                            autoSyncGps = _autoSyncGps.value
                        )
                    }
                }
                monitorCoordinator.setActiveSession(resolvedGateway, apiHash)
                _sessionMode.value = AppSessionMode.Authenticated(
                    apiHash = apiHash,
                    gatewayUrl = resolvedGateway
                )
                _selectedTab.value = DashboardTab.Home
                syncCoordinatorVisibility()
                val latestPrefs = runCatching { repository.preferencesFlow.first() }.getOrDefault(PortalPreferences())
                FleetMonitorService.sync(
                    app,
                    latestPrefs.copy(
                        userApiHash = apiHash,
                        gatewayUrl = resolvedGateway
                    )
                )
                startFleetPolling(resolvedGateway, apiHash)
                refreshDeviceMonthlyRates()
                syncServerSpeedLimitsIfNeeded()
            }.onFailure { error ->
                if (error is GpswoxApiClient.WebPortalRequiredException) {
                    val portalTarget = error.portalUrl.ifBlank { normalizedGateway }
                    _loginError.value = null
                    _webPortalFallbackUrl.value = null
                    demoTickerJob?.cancel()
                    demoTickerJob = null
                    _demoVehicles.value = emptyList()
                    _demoAlerts.value = emptyList()
                    _demoGeofences.value = emptyList()
                    _demoLastSyncMillis.value = 0L
                    sessionPasswordInMemory = password
                    monitorCoordinator.clearSession(clearApiSession = false)
                    repository.saveWebPortalSelection(
                        gatewayUrl = normalizedGateway,
                        portalUrl = portalTarget,
                        email = email,
                        rememberMe = rememberMe,
                        password = password
                    )
                    firebaseAuth?.currentUser?.uid?.let { uid ->
                        launch {
                            firebaseRepository.saveTrackerConfig(
                                userId = uid,
                                gatewayUrl = normalizedGateway,
                                autoSyncGps = _autoSyncGps.value
                            )
                        }
                    }
                    _pendingPortalAutoLogin.value = PortalAutoLoginPayload(
                        requestSeq = System.nanoTime(),
                        portalUrl = portalTarget,
                        identifier = email.trim(),
                        password = password,
                        rememberMe = rememberMe
                    )
                    _pendingPortalUrl.value = System.nanoTime() to portalTarget
                    _sessionMode.value = AppSessionMode.WebPortalOnly(portalTarget)
                    _selectedTab.value = DashboardTab.Map
                    _mapViewMode.value = MapViewMode.WebPortal
                    syncCoordinatorVisibility()
                    _webCommands.emit(WebViewCommand.LoadUrl(portalTarget))
                } else {
                    _webPortalFallbackUrl.value = null
                    _loginError.value = error.message ?: if (isBanglaMode()) {
                        "$normalizedGateway-এ সাইন ইন করা যাচ্ছে না"
                    } else {
                        "Unable to sign in to $normalizedGateway"
                    }
                }
            }
        }
    }

    fun openWebPortalDirectly(gatewayUrl: String) {
        val raw = gatewayUrl.trim()
        if (PortalPreferencesRepository.isRemovedServerUrl(raw)) {
            _webPortalFallbackUrl.value = null
            _loginError.value = if (isBanglaMode()) {
                "এই সার্ভার লিংকটি অ্যাপ থেকে বাদ দেওয়া হয়েছে। আগের ডিফল্ট সার্ভারে লগইন করুন।"
            } else {
                "This server link has been removed from the app. Please sign in with the default server."
            }
            return
        }
        val normalized = if (raw.isEmpty()) {
            PRIMARY_PORTAL_URL
        } else {
            PortalPreferencesRepository.normalizeUrl(raw) ?: run {
                _webPortalFallbackUrl.value = null
                _loginError.value = if (isBanglaMode()) {
                    "সঠিক সার্ভার লিংক দিন (যেমন: https://track.example.com)"
                } else {
                    "Enter a valid Server Link (e.g. https://track.example.com)"
                }
                return
            }
        }
        val portalTarget = if (raw.startsWith("http://", ignoreCase = true) ||
            raw.startsWith("https://", ignoreCase = true)
        ) {
            raw.trimEnd('/')
        } else {
            normalized
        }
        _loginError.value = null
        _webPortalFallbackUrl.value = null
        _pendingPortalAutoLogin.value = null
        pollingJob?.cancel()
        pollingJob = null
        monitorCoordinator.clearSession(clearApiSession = true)
        demoTickerJob?.cancel()
        demoTickerJob = null
        _demoVehicles.value = emptyList()
        _demoAlerts.value = emptyList()
        _demoGeofences.value = emptyList()
        _demoLastSyncMillis.value = 0L
        viewModelScope.launch {
            repository.setGatewayUrl(normalized)
            repository.setActivePortalUrl(portalTarget)
            firebaseAuth?.currentUser?.uid?.let { uid ->
                launch {
                    firebaseRepository.saveTrackerConfig(
                        userId = uid,
                        gatewayUrl = normalized,
                        autoSyncGps = _autoSyncGps.value
                    )
                }
            }
            _pendingPortalUrl.value = System.nanoTime() to portalTarget
            _sessionMode.value = AppSessionMode.WebPortalOnly(portalTarget)
            _selectedTab.value = DashboardTab.Map
            _mapViewMode.value = MapViewMode.WebPortal
            syncCoordinatorVisibility()
            _webCommands.emit(WebViewCommand.LoadUrl(portalTarget))
        }
    }

    fun startDemoSession(gatewayUrl: String = PRIMARY_PORTAL_URL) {
        pollingJob?.cancel()
        pollingJob = null
        weeklyHistoryJob?.cancel()
        weeklyHistoryJob = null
        selectedWeeklyHistoryJob?.cancel()
        selectedWeeklyHistoryJob = null
        dashboardSummaryJob?.cancel()
        dashboardSummaryJob = null
        billingJob?.cancel()
        billingJob = null
        demoTickerJob?.cancel()

        _loginError.value = null
        _isSigningIn.value = false
        _searchQuery.value = ""
        _selectedFilter.value = VehicleFilter.All
        _selectedAlertTopicName.value = null
        _focusedVehicleId.value = null
        _selectedVehicleDetail.value = null
        _playbackVehicle.value = null
        _playbackState.value = PlaybackUiState.Hidden
        _deviceMonthlyRates.value = emptyMap()
        _defaultMonthlyRate.value = 500.0
        _payBillPlanVehicle.value = null

        val now = System.currentTimeMillis()
        val demoList = DemoFleetProvider.buildDemoVehicles(now)
        val demoPrimary = demoList.first()
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
        _demoVehicles.value = demoList
        _demoAlerts.value = DemoFleetProvider.buildDemoAlerts(now)
        _demoGeofences.value = DemoFleetProvider.buildDemoGeofences()
        _demoLastSyncMillis.value = now
        _serverAlertRules.value = DemoFleetProvider.buildDemoServerAlertRules(demoList)
        _selectedDashboardVehicleId.value = demoPrimary.id
        _weeklyMileage.value = DemoFleetProvider.buildDemoWeeklyMileage(demoList, null)
        _selectedVehicleWeeklyMileage.value = DemoFleetProvider.buildDemoWeeklyMileage(demoList, demoPrimary.id)
        _dashboardTodaySummary.value = DemoFleetProvider.buildDemoPlaybackSummary(demoPrimary, todayIso, todayIso)
        _isLoadingDashboardSummary.value = false
        _mapViewMode.value = MapViewMode.FleetMap
        _sessionMode.value = AppSessionMode.Demo
        _selectedTab.value = DashboardTab.Home
        syncCoordinatorVisibility()

        demoTickerJob = viewModelScope.launch {
            var tick = 1
            while (isActive && _sessionMode.value is AppSessionMode.Demo) {
                delay(1_000L)
                if (_sessionMode.value !is AppSessionMode.Demo) break
                val tickNow = System.currentTimeMillis()
                val next = DemoFleetProvider.advanceDemoVehicles(_demoVehicles.value, tick, tickNow)
                _demoVehicles.value = next
                _demoLastSyncMillis.value = tickNow
                tick++
            }
        }
    }

    fun clearLoginError() {
        _loginError.value = null
        _webPortalFallbackUrl.value = null
    }

    fun deleteSavedAccount(account: SavedLoginAccount) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { startupCache.removeSavedAccount(account) }
            repository.removeSavedAccount(account)
        }
    }

    fun signOut() {
        val wasDemo = _sessionMode.value is AppSessionMode.Demo
        pollingJob?.cancel()
        pollingJob = null
        demoTickerJob?.cancel()
        demoTickerJob = null
        weeklyHistoryJob?.cancel()
        weeklyHistoryJob = null
        selectedWeeklyHistoryJob?.cancel()
        selectedWeeklyHistoryJob = null
        dashboardSummaryJob?.cancel()
        dashboardSummaryJob = null
        billingJob?.cancel()
        billingJob = null
        _demoVehicles.value = emptyList()
        _demoAlerts.value = emptyList()
        _demoGeofences.value = emptyList()
        _demoLastSyncMillis.value = 0L
        sessionPasswordInMemory = null
        _pendingPortalAutoLogin.value = null
        apiClient.clearPaymentUrlCache()
        if (!wasDemo) {
            runCatching {
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.CookieManager.getInstance().flush()
            }
        }
        _paymentCheckoutState.value = PaymentCheckoutState.Idle
        weeklyHistoryFetchedDate = ""
        pastDaysMileageCache.clear()
        todaySummaryCache.clear()
        selectedWeeklyCache.clear()
        if (!wasDemo) {
            FleetMonitorService.stop(app)
            monitorCoordinator.clearSession()
        }
        viewModelScope.launch {
            if (!wasDemo) {
                repository.clearAuthSession()
            }
            _weeklyMileage.value = buildEmptySevenDays()
            _selectedVehicleWeeklyMileage.value = emptyList()
            _selectedDashboardVehicleId.value = null
            _dashboardTodaySummary.value = null
            _isLoadingDashboardSummary.value = false
            _selectedAlertTopicName.value = null
            _focusedVehicleId.value = null
            _selectedVehicleDetail.value = null
            _playbackVehicle.value = null
            _playbackState.value = PlaybackUiState.Hidden
            _deviceMonthlyRates.value = emptyMap()
            _defaultMonthlyRate.value = null
            _payBillPlanVehicle.value = null
            _sessionMode.value = AppSessionMode.LoginRequired
        }
    }

    private fun syncCoordinatorVisibility() {
        val isLive = _selectedTab.value == DashboardTab.Vehicles ||
            (_selectedTab.value == DashboardTab.Map && _mapViewMode.value == MapViewMode.FleetMap)
        monitorCoordinator.updateUiVisibility(foreground = _isUiForeground, liveTracking = isLive)
    }

    fun setAppForeground(foreground: Boolean) {
        _isUiForeground = foreground
        val isLive = foreground && (
            _selectedTab.value == DashboardTab.Vehicles ||
                (_selectedTab.value == DashboardTab.Map && _mapViewMode.value == MapViewMode.FleetMap)
            )
        monitorCoordinator.updateUiVisibility(foreground = foreground, liveTracking = isLive)
        if (foreground && preferences.value.voiceAlertsEnabled) {
            monitorCoordinator.voiceNotifier.warmUpTts()
        }
        if (_sessionMode.value is AppSessionMode.Authenticated) {
            syncBackgroundMonitorService()
        }
    }

    private fun startFleetPolling(gatewayUrl: String, apiHash: String) {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch(Dispatchers.Default + vmExceptionHandler) {
            var lastEventsFetchMillis = 0L
            while (isActive) {
                val pollStartedMs = System.currentTimeMillis()
                try {
                    val backgroundServiceActive = FleetMonitorService.isActivelyPolling() &&
                        !monitorCoordinator.backgroundPausedByUser
                    val syncedVeryRecently = (pollStartedMs - monitorCoordinator.lastFleetSyncMillis.value) < 200L
                    val shouldPollHere = !syncedVeryRecently &&
                        (!backgroundServiceActive || monitorCoordinator.isUiForeground || _vehicles.value.isEmpty())
                    if (shouldPollHere) {
                        val shouldFetchEvents = (pollStartedMs - lastEventsFetchMillis) >= 3_000L || alerts.value.isEmpty()
                        fetchFleetOnce(
                            gatewayUrl = gatewayUrl,
                            apiHash = apiHash,
                            showLoading = _vehicles.value.isEmpty(),
                            fetchEvents = shouldFetchEvents
                        )
                        if (shouldFetchEvents) {
                            lastEventsFetchMillis = System.currentTimeMillis()
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    AppTelemetryMonitor.recordNonFatalError("FleetPollingLoop", t)
                    _isLoadingFleet.value = false
                }
                val elapsedMs = System.currentTimeMillis() - pollStartedMs
                val targetDelay = monitorCoordinator.recommendedDelayMillis()
                delay((targetDelay - elapsedMs).coerceAtLeast(40L))
            }
        }
    }

    fun refreshFleet() {
        if (_sessionMode.value is AppSessionMode.Demo) {
            val now = System.currentTimeMillis()
            val updated = DemoFleetProvider.advanceDemoVehicles(_demoVehicles.value, (now / 1000L).toInt(), now)
            _demoVehicles.value = updated
            _demoLastSyncMillis.value = now
            _weeklyMileage.value = DemoFleetProvider.buildDemoWeeklyMileage(updated, null)
            val selId = _selectedDashboardVehicleId.value
            if (selId != null && selId != -1L) {
                _selectedVehicleWeeklyMileage.value = DemoFleetProvider.buildDemoWeeklyMileage(updated, selId)
            }
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated ?: return
        viewModelScope.launch(vmExceptionHandler) {
            fetchFleetOnce(
                gatewayUrl = session.gatewayUrl,
                apiHash = session.apiHash,
                showLoading = true,
                fetchEvents = true,
                forceFullSync = true
            )
            if (_selectedTab.value == DashboardTab.Home && _vehicles.value.isNotEmpty()) {
                refreshDashboardSummaryIfNeeded(_vehicles.value, forceFetch = true)
                refreshSelectedVehicleWeeklyHistoryIfNeeded(
                    gatewayUrl = session.gatewayUrl,
                    apiHash = session.apiHash,
                    vehiclesList = _vehicles.value,
                    forceFetch = true
                )
            }
        }
    }

    fun ensureVehicleAddress(vehicle: FleetVehicle) {
        if (_sessionMode.value is AppSessionMode.Demo) return
        if (_sessionMode.value !is AppSessionMode.Authenticated) return
        monitorCoordinator.requestPriorityAddressResolution(vehicle)
    }

    private suspend fun fetchFleetOnce(
        gatewayUrl: String,
        apiHash: String,
        showLoading: Boolean,
        fetchEvents: Boolean = true,
        forceFullSync: Boolean = false
    ) {
        if (showLoading) _isLoadingFleet.value = true
        try {
            monitorCoordinator.pollOnce(
                gatewayUrl = gatewayUrl,
                apiHash = apiHash,
                fetchEvents = fetchEvents,
                forceFullSync = forceFullSync
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppTelemetryMonitor.recordNonFatalError("FetchFleetOnce", t)
        } finally {
            _isLoadingFleet.value = false
        }
    }

    private fun distanceMetersBetween(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        return PerformanceUtils.fastDistanceMeters(lat1, lng1, lat2, lng2)
    }

    private fun buildEmptySevenDays(): List<DailyFleetMileage> {
        val cal = java.util.Calendar.getInstance()
        val isoFmt = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd")
        val dayFmt = GpswoxApiClient.getThreadLocalDateFormat("EEE")
        val list = mutableListOf<DailyFleetMileage>()
        for (offset in -6..0) {
            val c = (cal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, offset) }
            val iso = isoFmt.format(c.time)
            list.add(
                DailyFleetMileage(
                    dateIso = iso,
                    dayLabel = dayFmt.format(c.time),
                    totalKm = pastDaysMileageCache[iso] ?: 0.0,
                    isToday = offset == 0
                )
            )
        }
        return list
    }

    private fun refreshSevenDaySeriesToday(vehiclesList: List<FleetVehicle>) {
        val todayKm = vehiclesList.sumOf { it.todayMileageKm ?: 0.0 }
        val todayIso = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd").format(Date())
        val pastSumTenths = pastDaysMileageCache.values.sumOf { (it * 10.0).roundToInt() }
        val cacheKey = "$todayIso:${(todayKm * 10.0).roundToInt()}:${pastDaysMileageCache.size}:$pastSumTenths"
        if (cacheKey == lastSeriesCacheKey && _weeklyMileage.value.isNotEmpty()) {
            return
        }
        lastSeriesCacheKey = cacheKey

        val cal = java.util.Calendar.getInstance()
        val isoFmt = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd")
        val dayFmt = GpswoxApiClient.getThreadLocalDateFormat("EEE")
        val list = mutableListOf<DailyFleetMileage>()
        for (offset in -6..0) {
            val c = (cal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, offset) }
            val iso = isoFmt.format(c.time)
            val km = if (offset == 0) todayKm else (pastDaysMileageCache[iso] ?: 0.0)
            list.add(
                DailyFleetMileage(
                    dateIso = iso,
                    dayLabel = dayFmt.format(c.time),
                    totalKm = km,
                    isToday = offset == 0
                )
            )
        }
        if (_weeklyMileage.value != list) {
            _weeklyMileage.value = list
        }
    }

    private fun launchWeeklyHistoryIfNeeded(
        gatewayUrl: String,
        apiHash: String,
        vehiclesList: List<FleetVehicle>
    ) {
        if (vehiclesList.isEmpty()) return
        val todayIso = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd").format(Date())
        if (weeklyHistoryFetchedDate == todayIso || weeklyHistoryJob?.isActive == true) return
        weeklyHistoryFetchedDate = todayIso

        weeklyHistoryJob = viewModelScope.launch(vmExceptionHandler) {
            if (pastDaysMileageCache.isEmpty()) {
                pastDaysMileageCache.putAll(withContext(Dispatchers.IO) { startupCache.loadPastDaysMileage(gatewayUrl) })
                PerformanceUtils.enforceMapCapacity(pastDaysMileageCache, 200)
            }
            val cal = java.util.Calendar.getInstance()
            val isoFmt = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd")
            val missingDates = (-6..-1).mapNotNull { offset ->
                val c = (cal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, offset) }
                val dateIso = isoFmt.format(c.time)
                if (pastDaysMileageCache.containsKey(dateIso)) null else dateIso
            }
            if (missingDates.isEmpty()) {
                refreshSevenDaySeriesToday(_vehicles.value)
                return@launch
            }

            // Let initial 1-second GPS live updates + selected vehicle chart complete before background weekly sync
            delay(3_000L)
            val activeFleet = vehiclesList
                .filter { !it.isExpired && !it.isInactive }
                .ifEmpty { vehiclesList }
                .sortedWith(
                    compareByDescending<FleetVehicle> { it.status == VehicleMotionStatus.Moving }
                        .thenByDescending { !it.isOffline }
                        .thenByDescending { it.todayMileageKm ?: 0.0 }
                )
            // Prevent flooding GPSWOX with hundreds of get_history calls on large fleets (e.g. 300+ vehicles)
            val sampledFleet = activeFleet.take(16)
            val scaleFactor = if (sampledFleet.isNotEmpty() && activeFleet.size > sampledFleet.size) {
                (activeFleet.size.toDouble() / sampledFleet.size.toDouble()).coerceAtMost(8.0)
            } else {
                1.0
            }
            val minDate = missingDates.first()
            val maxDate = missingDates.last()
            val gate = Semaphore(2)
            val perDayTotals = linkedMapOf<String, Double>()
            missingDates.forEach { perDayTotals[it] = 0.0 }
            var successCount = 0

            val perVehicleDays = withContext(Dispatchers.IO) {
                sampledFleet.map { v ->
                    async {
                        gate.withPermit {
                            apiClient.getHistory(
                                gatewayUrl = gatewayUrl,
                                apiHash = apiHash,
                                vehicle = v,
                                fromDate = minDate,
                                toDate = maxDate
                            ).getOrNull()?.let { summary ->
                                apiClient.buildMileageReport(
                                    vehicle = v,
                                    summary = summary,
                                    fromDate = minDate,
                                    toDate = maxDate
                                ).dailyBreakdown
                            }
                        }
                    }
                }.awaitAll()
            }

            for (breakdown in perVehicleDays) {
                if (breakdown != null) {
                    successCount++
                    for (day in breakdown) {
                        if (perDayTotals.containsKey(day.dateIso)) {
                            perDayTotals[day.dateIso] = (perDayTotals[day.dateIso] ?: 0.0) + day.distanceKm
                        }
                    }
                }
            }

            if (successCount == 0) {
                weeklyHistoryFetchedDate = ""
                return@launch
            }

            missingDates.forEach { dateIso ->
                pastDaysMileageCache[dateIso] = (perDayTotals[dateIso] ?: 0.0) * scaleFactor
            }
            PerformanceUtils.enforceMapCapacity(pastDaysMileageCache, 200)
            withContext(Dispatchers.IO) {
                startupCache.savePastDaysMileage(gatewayUrl, pastDaysMileageCache)
            }
            refreshSevenDaySeriesToday(_vehicles.value)
        }
    }

    private fun refreshSelectedVehicleWeeklyHistoryIfNeeded(
        gatewayUrl: String,
        apiHash: String,
        vehiclesList: List<FleetVehicle>,
        forceFetch: Boolean = false
    ) {
        val target = resolveDashboardVehicle(vehiclesList, _selectedDashboardVehicleId.value)
        if (target == null) {
            selectedWeeklyHistoryJob?.cancel()
            _selectedVehicleWeeklyMileage.value = emptyList()
            return
        }
        val cal = java.util.Calendar.getInstance()
        val isoFmt = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd")
        val dayFmt = GpswoxApiClient.getThreadLocalDateFormat("EEE")
        val todayIso = isoFmt.format(cal.time)
        val startCal = (cal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, -6) }
        val minDate = isoFmt.format(startCal.time)
        val cacheKey = "${target.id}:$todayIso"
        val now = System.currentTimeMillis()
        val cached = selectedWeeklyCache[cacheKey]
        if (!forceFetch && cached != null) {
            val todayKm = target.todayMileageKm
            val syncedCached = cached.second.map { day ->
                if (day.isToday && todayKm != null && day.totalKm <= 0.05) {
                    day.copy(totalKm = todayKm)
                } else {
                    day
                }
            }
            if (_selectedVehicleWeeklyMileage.value != syncedCached) {
                _selectedVehicleWeeklyMileage.value = syncedCached
            }
            if ((now - cached.first) < 45_000L) {
                return
            }
        }
        if (!forceFetch && selectedWeeklyHistoryJob?.isActive == true &&
            _selectedVehicleWeeklyMileage.value.isNotEmpty()
        ) {
            return
        }

        selectedWeeklyHistoryJob?.cancel()
        selectedWeeklyHistoryJob = viewModelScope.launch(vmExceptionHandler) {
            val result = apiClient.getHistory(
                gatewayUrl = gatewayUrl,
                apiHash = apiHash,
                vehicle = target,
                fromDate = minDate,
                toDate = todayIso,
                forceRefresh = forceFetch
            )
            result.onSuccess { summary ->
                val report = apiClient.buildMileageReport(
                    vehicle = target,
                    summary = summary,
                    fromDate = minDate,
                    toDate = todayIso
                )
                val byIso = report.dailyBreakdown.associateBy { it.dateIso }
                val series = (-6..0).map { offset ->
                    val c = (java.util.Calendar.getInstance().clone() as java.util.Calendar).apply {
                        add(java.util.Calendar.DAY_OF_YEAR, offset)
                    }
                    val iso = isoFmt.format(c.time)
                    val label = dayFmt.format(c.time)
                    val km = byIso[iso]?.distanceKm ?: 0.0
                    DailyFleetMileage(
                        dateIso = iso,
                        dayLabel = label,
                        totalKm = km,
                        isToday = iso == todayIso
                    )
                }
                selectedWeeklyCache[cacheKey] = System.currentTimeMillis() to series
                PerformanceUtils.enforceMapCapacity(selectedWeeklyCache, 40)
                val currentTarget = resolveDashboardVehicle(_vehicles.value, _selectedDashboardVehicleId.value)
                if (currentTarget?.id == target.id) {
                    _selectedVehicleWeeklyMileage.value = series
                }
            }
        }
    }

    fun selectTab(tab: DashboardTab) {
        if (tab == DashboardTab.Alerts) {
            _selectedAlertTopicName.value = null
        }
        _selectedTab.value = tab
        AppTelemetryMonitor.updateActiveScreen(tab.name)
        syncCoordinatorVisibility()
        if (tab == DashboardTab.Home) {
            val list = _vehicles.value
            refreshSevenDaySeriesToday(list)
            val session = _sessionMode.value as? AppSessionMode.Authenticated
            if (session != null && list.isNotEmpty()) {
                launchWeeklyHistoryIfNeeded(session.gatewayUrl, session.apiHash, list)
                refreshDashboardSummaryIfNeeded(list)
                refreshSelectedVehicleWeeklyHistoryIfNeeded(session.gatewayUrl, session.apiHash, list)
            }
        }
    }

    fun selectAlertTopic(topicName: String?) {
        _selectedAlertTopicName.value = topicName
    }

    fun openAlertsReport(topicName: String? = null) {
        _selectedAlertTopicName.value = topicName
        _selectedTab.value = DashboardTab.Alerts
        syncCoordinatorVisibility()
    }

    fun selectDashboardVehicle(vehicleId: Long) {
        _selectedDashboardVehicleId.value = vehicleId
        if (vehicleId == -1L) {
            dashboardSummaryJob?.cancel()
            selectedWeeklyHistoryJob?.cancel()
            _isLoadingDashboardSummary.value = false
            _dashboardTodaySummary.value = null
            _selectedVehicleWeeklyMileage.value = emptyList()
            return
        }
        refreshDashboardSummaryIfNeeded(_vehicles.value, forceFetch = true)
        if (_sessionMode.value is AppSessionMode.Demo) {
            _selectedVehicleWeeklyMileage.value = DemoFleetProvider.buildDemoWeeklyMileage(_vehicles.value, vehicleId)
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (session != null) {
            refreshSelectedVehicleWeeklyHistoryIfNeeded(
                gatewayUrl = session.gatewayUrl,
                apiHash = session.apiHash,
                vehiclesList = _vehicles.value,
                forceFetch = true
            )
        }
    }

    private fun resolveDashboardVehicle(
        vehiclesList: List<FleetVehicle>,
        selectedId: Long?
    ): FleetVehicle? {
        if (vehiclesList.isEmpty()) return null
        if (selectedId == -1L) return null
        if (selectedId != null) {
            vehiclesList.firstOrNull { it.id == selectedId }?.let { return it }
        }
        return vehiclesList.firstOrNull {
            it.effectiveCategory == VehicleFilter.Moving
        } ?: vehiclesList.maxByOrNull { it.todayMileageKm ?: -1.0 }
            ?: vehiclesList.firstOrNull()
    }

    private fun refreshDashboardSummaryIfNeeded(
        vehiclesList: List<FleetVehicle>,
        forceFetch: Boolean = false
    ) {
        if (_sessionMode.value is AppSessionMode.Demo) {
            val target = resolveDashboardVehicle(vehiclesList, _selectedDashboardVehicleId.value)
            val todayIso = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd").format(Date())
            _dashboardTodaySummary.value = target?.let {
                DemoFleetProvider.buildDemoPlaybackSummary(it, todayIso, todayIso)
            }
            _isLoadingDashboardSummary.value = false
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated ?: return
        val target = resolveDashboardVehicle(vehiclesList, _selectedDashboardVehicleId.value)
        if (target == null) {
            _dashboardTodaySummary.value = null
            _isLoadingDashboardSummary.value = false
            return
        }
        val todayIso = GpswoxApiClient.getThreadLocalDateFormat("yyyy-MM-dd").format(Date())
        val cacheKey = "${target.id}:$todayIso"
        val now = System.currentTimeMillis()
        val cached = todaySummaryCache[cacheKey]
        if (cached != null && (now - cached.first) < 45_000L) {
            if (_dashboardTodaySummary.value != cached.second) {
                _dashboardTodaySummary.value = cached.second
            }
            _isLoadingDashboardSummary.value = false
            if (!forceFetch) return
        }
        if (!forceFetch && dashboardSummaryJob?.isActive == true && _dashboardTodaySummary.value?.deviceId == target.id) {
            return
        }
        dashboardSummaryJob?.cancel()
        dashboardSummaryJob = viewModelScope.launch(vmExceptionHandler) {
            _isLoadingDashboardSummary.value = true
            try {
                val result = apiClient.getHistory(
                    gatewayUrl = session.gatewayUrl,
                    apiHash = session.apiHash,
                    vehicle = target,
                    fromDate = todayIso,
                    toDate = todayIso,
                    forceRefresh = forceFetch
                )
                result.onSuccess { summary ->
                    todaySummaryCache[cacheKey] = System.currentTimeMillis() to summary
                    PerformanceUtils.enforceMapCapacity(todaySummaryCache, 40)
                    val currentTarget = resolveDashboardVehicle(_vehicles.value, _selectedDashboardVehicleId.value)
                    if (currentTarget?.id == target.id) {
                        _dashboardTodaySummary.value = summary
                    }
                }
            } finally {
                _isLoadingDashboardSummary.value = false
            }
        }
    }

    fun sendVehicleCommand(
        vehicle: FleetVehicle,
        commandType: String,
        onResult: (Boolean, String) -> Unit
    ) {
        if (commandType.equals("engineStop", ignoreCase = true) ||
            commandType.equals("engineResume", ignoreCase = true)
        ) {
            lockOrUnlockVehicleEngine(vehicle, commandType, onResult)
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (session == null) {
            onResult(
                false,
                if (isBanglaMode()) "কমান্ড পাঠাতে VIP GPS অ্যাকাউন্টে সাইন ইন করুন।"
                else "Sign in with VIP GPS credentials to send commands."
            )
            return
        }
        viewModelScope.launch {
            val res = apiClient.sendGprsCommand(session.gatewayUrl, session.apiHash, vehicle.id, commandType)
            val bangla = isBanglaMode()
            val speakBangla = monitorCoordinator.shouldSpeakBangla(preferences.value)
            res.onSuccess { msg ->
                val spoken = if (speakBangla) {
                    monitorCoordinator.formatActionVehicleContext(
                        vehicle = vehicle,
                        eventPrefixBangla = "কমান্ড সফলভাবে পাঠানো হয়েছে।"
                    )
                } else {
                    "Command sent successfully for ${vehicle.name}."
                }
                monitorCoordinator.announceActionNotification(
                    title = if (bangla) "${vehicle.name} • কমান্ড পাঠানো হয়েছে" else "${vehicle.name} • Command Sent",
                    body = msg,
                    spokenBangla = spoken,
                    prefs = preferences.value
                )
                _snackbarEvents.emit("${vehicle.name}: $msg")
                onResult(true, msg)
            }.onFailure { err ->
                val message = err.message ?: if (bangla) "সার্ভার কমান্ড গ্রহণ করেনি" else "Command rejected by server"
                monitorCoordinator.announceActionNotification(
                    title = if (bangla) "${vehicle.name} • কমান্ড অ্যালার্ট" else "${vehicle.name} • Command Alert",
                    body = message,
                    spokenBangla = if (speakBangla) {
                        "${vehicle.name} গাড়িতে কমান্ড পাঠানো যায়নি। $message"
                    } else {
                        "Unable to send command to ${vehicle.name}. $message"
                    },
                    prefs = preferences.value
                )
                _snackbarEvents.emit("${vehicle.name}: $message")
                onResult(false, message)
            }
        }
    }

    fun setMapViewMode(mode: MapViewMode) {
        _mapViewMode.value = mode
        syncCoordinatorVisibility()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectFilter(filter: VehicleFilter) {
        _selectedFilter.value = filter
    }

    fun openVehiclesWithFilter(filter: VehicleFilter) {
        _searchQuery.value = ""
        _selectedFilter.value = filter
        _selectedTab.value = DashboardTab.Vehicles
        syncCoordinatorVisibility()
    }

    fun liveTrackVehicle(vehicle: FleetVehicle) {
        _focusedVehicleId.value = vehicle.id
        _mapViewMode.value = MapViewMode.FleetMap
        _selectedTab.value = DashboardTab.Map
        syncCoordinatorVisibility()
    }

    fun liveTrackVehicleForEngineLock(vehicle: FleetVehicle) {
        _focusedVehicleId.value = vehicle.id
        _pendingMapEngineLockVehicleId.value = vehicle.id
        _mapViewMode.value = MapViewMode.FleetMap
        _selectedTab.value = DashboardTab.Map
        syncCoordinatorVisibility()
    }

    fun consumePendingMapEngineLock() {
        _pendingMapEngineLockVehicleId.value = null
    }

    fun liveTrackVehicleForSpeedLimit(vehicle: FleetVehicle) {
        _focusedVehicleId.value = vehicle.id
        _pendingMapSpeedLimitVehicleId.value = vehicle.id
        _mapViewMode.value = MapViewMode.FleetMap
        _selectedTab.value = DashboardTab.Map
        syncCoordinatorVisibility()
        syncServerSpeedLimitsIfNeeded()
    }

    fun consumePendingMapSpeedLimit() {
        _pendingMapSpeedLimitVehicleId.value = null
    }

    fun clearFocusedVehicle() {
        _focusedVehicleId.value = null
    }

    fun openVehiclePlayback(
        vehicle: FleetVehicle,
        label: String = "Today",
        fromDate: String? = null,
        toDate: String? = null
    ) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val effectiveFrom = fromDate ?: today
        val effectiveTo = toDate ?: today
        lastPlaybackFromDate = effectiveFrom
        lastPlaybackToDate = effectiveTo
        _playbackVehicle.value = vehicle
        _playbackDateLabel.value = label
        if (_sessionMode.value is AppSessionMode.Demo) {
            _playbackState.value = PlaybackUiState.Ready(
                DemoFleetProvider.buildDemoPlaybackSummary(vehicle, effectiveFrom, effectiveTo)
            )
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated ?: return
        _playbackState.value = PlaybackUiState.Loading(vehicle.name)
        viewModelScope.launch {
            val result = apiClient.getHistory(
                gatewayUrl = session.gatewayUrl,
                apiHash = session.apiHash,
                vehicle = vehicle,
                fromDate = effectiveFrom,
                toDate = effectiveTo
            )
            result.onSuccess { summary ->
                _playbackState.value = PlaybackUiState.Ready(summary)
            }.onFailure { err ->
                _playbackState.value = PlaybackUiState.Error(
                    vehicleName = vehicle.name,
                    message = err.message ?: if (isBanglaMode()) "রুট প্লেব্যাক লোড করা যায়নি" else "Unable to load route playback"
                )
            }
        }
    }

    fun reloadPlaybackDateRange(label: String, fromDate: String, toDate: String) {
        val vehicle = _playbackVehicle.value ?: return
        openVehiclePlayback(vehicle, label = label, fromDate = fromDate, toDate = toDate)
    }

    fun retryPlayback() {
        val vehicle = _playbackVehicle.value ?: return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        openVehiclePlayback(
            vehicle = vehicle,
            label = _playbackDateLabel.value,
            fromDate = lastPlaybackFromDate.ifBlank { today },
            toDate = lastPlaybackToDate.ifBlank { today }
        )
    }

    fun dismissPlayback() {
        _playbackState.value = PlaybackUiState.Hidden
        _playbackVehicle.value = null
    }

    fun openEngineOnOffReport(vehicle: FleetVehicle?) {
        val chosen = vehicle ?: resolveDashboardVehicle(_vehicles.value, _selectedDashboardVehicleId.value)
            ?: _vehicles.value.firstOrNull { !it.isExpired && !it.isInactive }
            ?: _vehicles.value.firstOrNull()
        _engineReportVehicleId.value = chosen?.id
        _engineReportState.value = EngineOnOffReportUiState.Idle
        _isEngineReportScreenOpen.value = true
    }

    fun selectEngineReportVehicle(vehicleId: Long?) {
        _engineReportVehicleId.value = vehicleId
        _engineReportState.value = EngineOnOffReportUiState.Idle
    }

    private fun resolveActiveFleetTargets(vehicle: FleetVehicle?): List<FleetVehicle> {
        if (vehicle != null) return listOf(vehicle)
        val all = _vehicles.value
        val active = all.filter { !it.isExpired && !it.isInactive }
        return (active.ifEmpty { all }).sortedWith(
            compareByDescending<FleetVehicle> { it.status == VehicleMotionStatus.Moving }
                .thenByDescending { !it.isOffline }
                .thenByDescending { it.todayMileageKm ?: 0.0 }
        )
    }

    fun loadEngineOnOffReport(vehicle: FleetVehicle?, fromDate: String, toDate: String) {
        val bangla = isBanglaMode()
        val targets = resolveActiveFleetTargets(vehicle)
        val targetLabel = vehicle?.name ?: if (bangla) "সব গাড়ি (${targets.size})" else "All vehicles (${targets.size})"
        if (_sessionMode.value is AppSessionMode.Demo) {
            if (targets.isEmpty()) return
            _engineReportVehicleId.value = vehicle?.id
            val rawReport = if (vehicle != null) {
                val summary = DemoFleetProvider.buildDemoPlaybackSummary(vehicle, fromDate, toDate)
                apiClient.buildEngineOnOffReport(vehicle, summary, fromDate, toDate)
            } else {
                val pairs = targets.map { v -> v to DemoFleetProvider.buildDemoPlaybackSummary(v, fromDate, toDate) }
                apiClient.buildFleetEngineOnOffReport(pairs, fromDate, toDate)
            }
            val demoPlace = vehicle?.address ?: "Dhaka Demo Route"
            _engineReportState.value = EngineOnOffReportUiState.Ready(
                rawReport.copy(sessions = rawReport.sessions.map { it.copy(placeLabel = demoPlace) })
            )
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (session == null) {
            _engineReportState.value = EngineOnOffReportUiState.Error(
                vehicleName = targetLabel,
                message = if (bangla) "ইঞ্জিন অন/অফ ইতিহাস দেখতে সাইন ইন করুন।" else "Sign in to load engine on/off history."
            )
            return
        }
        if (targets.isEmpty()) {
            _engineReportState.value = EngineOnOffReportUiState.Error(
                vehicleName = targetLabel,
                message = if (bangla) "কোনো গাড়ি পাওয়া যায়নি।" else "No vehicles available."
            )
            return
        }
        engineReportJob?.cancel()
        _engineReportVehicleId.value = vehicle?.id
        _engineReportState.value = EngineOnOffReportUiState.Loading(targetLabel)
        engineReportJob = viewModelScope.launch {
            if (vehicle != null) {
                val result = apiClient.getHistory(
                    gatewayUrl = session.gatewayUrl,
                    apiHash = session.apiHash,
                    vehicle = vehicle,
                    fromDate = fromDate,
                    toDate = toDate
                )
                result.onSuccess { summary ->
                    val rawReport = apiClient.buildEngineOnOffReport(
                        vehicle = vehicle,
                        summary = summary,
                        fromDate = fromDate,
                        toDate = toDate
                    )
                    val resolvedReport = resolveEngineReportPlaces(session, rawReport)
                    _engineReportState.value = EngineOnOffReportUiState.Ready(resolvedReport)
                }.onFailure { err ->
                    _engineReportState.value = EngineOnOffReportUiState.Error(
                        vehicleName = targetLabel,
                        message = err.message ?: if (bangla) "ইঞ্জিন অন/অফ রিপোর্ট পাওয়া যায়নি।" else "Unable to fetch engine on/off report."
                    )
                }
            } else {
                val pairs = withContext(Dispatchers.IO) {
                    val gate = Semaphore(8)
                    targets.map { v ->
                        async {
                            gate.withPermit {
                                apiClient.getHistory(
                                    gatewayUrl = session.gatewayUrl,
                                    apiHash = session.apiHash,
                                    vehicle = v,
                                    fromDate = fromDate,
                                    toDate = toDate
                                ).getOrNull()?.let { v to it }
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
                if (pairs.isEmpty()) {
                    _engineReportState.value = EngineOnOffReportUiState.Error(
                        vehicleName = targetLabel,
                        message = if (bangla) "গাড়িগুলোর ইঞ্জিন অন/অফ ইতিহাস পাওয়া যায়নি।" else "Unable to fetch engine on/off history for vehicles."
                    )
                } else {
                    val rawReport = apiClient.buildFleetEngineOnOffReport(pairs, fromDate, toDate)
                    val resolvedReport = resolveEngineReportPlaces(session, rawReport)
                    _engineReportState.value = EngineOnOffReportUiState.Ready(resolvedReport)
                }
            }
        }
    }

    private suspend fun resolveEngineReportPlaces(
        session: AppSessionMode.Authenticated,
        report: EngineOnOffReport
    ): EngineOnOffReport {
        if (report.sessions.isEmpty()) return report
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            val placeCache = mutableMapOf<String, String?>()
            var lookupBudget = 16
            val enrichedSessions = report.sessions.map { s ->
                val lat = s.startLat
                val lng = s.startLng
                val coordKey = String.format(Locale.US, "%.3f,%.3f", lat, lng)
                val resolved = if (placeCache.containsKey(coordKey)) {
                    placeCache[coordKey]
                } else if (lookupBudget > 0 && (lat != 0.0 || lng != 0.0)) {
                    lookupBudget--
                    val addr = runCatching {
                        locationTracker.reverseGeocode(lat, lng)
                            ?: apiClient.reverseGeocodeServer(session.gatewayUrl, session.apiHash, lat, lng)
                    }.getOrNull()
                    val cleanAddr = addr?.takeIf { GpswoxApiClient.isValidAddressString(it) }
                        ?: String.format(Locale.US, "%.4f, %.4f", lat, lng)
                    placeCache[coordKey] = cleanAddr
                    cleanAddr
                } else if (lat != 0.0 || lng != 0.0) {
                    String.format(Locale.US, "%.4f, %.4f", lat, lng)
                } else {
                    null
                }
                s.copy(placeLabel = resolved)
            }
            report.copy(sessions = enrichedSessions)
        }
    }

    fun dismissEngineOnOffReport() {
        engineReportJob?.cancel()
        _isEngineReportScreenOpen.value = false
    }

    fun openReportsScreen(
        vehicle: FleetVehicle?,
        initialSection: ReportsSection = ReportsSection.Hub
    ) {
        val chosen = vehicle ?: resolveDashboardVehicle(_vehicles.value, _selectedDashboardVehicleId.value)
            ?: _vehicles.value.firstOrNull { !it.isExpired && !it.isInactive }
            ?: _vehicles.value.firstOrNull()
        _reportsVehicleId.value = chosen?.id
        _reportsSection.value = initialSection
        _mileageReportState.value = MileageReportUiState.Idle
        _tripHistoryReportState.value = TripHistoryReportUiState.Idle
        _engineHoursReportState.value = EngineHoursReportUiState.Idle
        _reportFileState.value = ReportFileUiState.Idle
        _isReportsScreenOpen.value = true
    }

    fun selectReportsSection(section: ReportsSection) {
        _reportsSection.value = section
    }

    fun selectReportsVehicle(vehicleId: Long?) {
        _reportsVehicleId.value = vehicleId
        _mileageReportState.value = MileageReportUiState.Idle
        _tripHistoryReportState.value = TripHistoryReportUiState.Idle
        _engineHoursReportState.value = EngineHoursReportUiState.Idle
    }

    fun switchFromReportsToEngineReport(vehicle: FleetVehicle?) {
        openEngineOnOffReport(vehicle)
    }

    fun dismissReportsScreen() {
        mileageReportJob?.cancel()
        tripHistoryReportJob?.cancel()
        engineHoursReportJob?.cancel()
        reportFileJob?.cancel()
        _isReportsScreenOpen.value = false
    }

    fun openGeofencesScreen() {
        _geofenceError.value = null
        _isGeofencesScreenOpen.value = true
        refreshGeofences()
    }

    fun dismissGeofencesScreen() {
        _isGeofencesScreenOpen.value = false
        _geofenceError.value = null
    }

    fun refreshGeofences() {
        val session = _sessionMode.value as? AppSessionMode.Authenticated ?: return
        viewModelScope.launch {
            _isLoadingGeofences.value = true
            _geofenceError.value = null
            monitorCoordinator.refreshGeofences(session.gatewayUrl, session.apiHash)
                .onFailure { err ->
                    _geofenceError.value = err.message ?: if (isBanglaMode()) "জিওফেন্স লোড করা যায়নি" else "Unable to fetch geofences"
                }
            _isLoadingGeofences.value = false
        }
    }

    fun createGeofence(
        name: String,
        colorHex: String,
        type: String,
        centerLat: Double?,
        centerLng: Double?,
        radiusMeters: Double?,
        polygonPoints: List<GeoPoint>,
        onSuccess: () -> Unit
    ) {
        val bangla = isBanglaMode()
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (session == null) {
            _geofenceError.value = if (bangla) "জিওফেন্স তৈরি করতে সাইন ইন করুন।" else "Sign in to create geofences."
            return
        }
        viewModelScope.launch {
            _isSavingGeofence.value = true
            _geofenceError.value = null
            apiClient.createGeofence(
                gatewayUrl = session.gatewayUrl,
                apiHash = session.apiHash,
                name = name,
                colorHex = colorHex,
                type = type,
                centerLat = centerLat,
                centerLng = centerLng,
                radiusMeters = radiusMeters,
                polygonPoints = polygonPoints
            ).onSuccess { msg ->
                monitorCoordinator.refreshGeofences(session.gatewayUrl, session.apiHash)
                _snackbarEvents.emit(msg)
                onSuccess()
            }.onFailure { err ->
                val msg = err.message ?: if (bangla) "জিওফেন্স সেভ করা যায়নি" else "Unable to save geofence"
                _geofenceError.value = msg
                _snackbarEvents.emit(msg)
            }
            _isSavingGeofence.value = false
        }
    }

    fun toggleGeofenceActive(geofence: FleetGeofence) {
        if (_sessionMode.value is AppSessionMode.Demo) {
            _demoGeofences.value = _demoGeofences.value.map {
                if (it.id == geofence.id) it.copy(active = !it.active) else it
            }
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated ?: return
        viewModelScope.launch {
            apiClient.setGeofenceActive(
                gatewayUrl = session.gatewayUrl,
                apiHash = session.apiHash,
                geofenceId = geofence.id,
                active = !geofence.active
            ).onSuccess {
                monitorCoordinator.refreshGeofences(session.gatewayUrl, session.apiHash)
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: if (isBanglaMode()) "জিওফেন্স আপডেট করা যায়নি" else "Unable to update geofence")
            }
        }
    }

    fun deleteGeofence(geofence: FleetGeofence) {
        val bangla = isBanglaMode()
        if (_sessionMode.value is AppSessionMode.Demo) {
            _demoGeofences.value = _demoGeofences.value.filterNot { it.id == geofence.id }
            viewModelScope.launch {
                _snackbarEvents.emit(if (bangla) "ডেমো জিওফেন্স সরানো হয়েছে" else "Demo geofence removed")
            }
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated ?: return
        viewModelScope.launch {
            apiClient.deleteGeofence(
                gatewayUrl = session.gatewayUrl,
                apiHash = session.apiHash,
                geofenceId = geofence.id
            ).onSuccess {
                monitorCoordinator.refreshGeofences(session.gatewayUrl, session.apiHash)
                _snackbarEvents.emit(if (bangla) "জিওফেন্স মুছে ফেলা হয়েছে" else "Geofence removed")
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: if (bangla) "জিওফেন্স মুছে ফেলা যায়নি" else "Unable to remove geofence")
            }
        }
    }

    fun openAlertRulesScreen() {
        _alertRuleError.value = null
        _isAlertRulesScreenOpen.value = true
        refreshAlertRules()
    }

    fun dismissAlertRulesScreen() {
        _isAlertRulesScreenOpen.value = false
        _alertRuleError.value = null
    }

    fun refreshAlertRules() {
        val session = _sessionMode.value as? AppSessionMode.Authenticated ?: return
        viewModelScope.launch {
            _isLoadingAlertRules.value = true
            _alertRuleError.value = null
            apiClient.getAlertRules(session.gatewayUrl, session.apiHash)
                .onSuccess { rules ->
                    _serverAlertRules.value = rules
                }
                .onFailure { err ->
                    _alertRuleError.value = err.message ?: if (isBanglaMode()) "অ্যালার্ট রুল লোড করা যায়নি" else "Unable to fetch alert rules"
                }
            _isLoadingAlertRules.value = false
        }
    }

    fun toggleServerAlertRule(rule: ServerAlertRule) {
        val targetActive = !rule.active
        _serverAlertRules.value = _serverAlertRules.value.map { current ->
            if (current.id == rule.id) current.copy(active = targetActive) else current
        }
        if (_sessionMode.value is AppSessionMode.Demo) return
        val session = _sessionMode.value as? AppSessionMode.Authenticated ?: return
        viewModelScope.launch {
            apiClient.setAlertRuleActive(
                gatewayUrl = session.gatewayUrl,
                apiHash = session.apiHash,
                alertId = rule.id,
                active = targetActive
            ).onSuccess {
                if (rule.deviceIds.size == 1) {
                    repository.setVehicleNotificationEnabled(rule.deviceIds.first(), targetActive)
                }
            }.onFailure { err ->
                _serverAlertRules.value = _serverAlertRules.value.map { current ->
                    if (current.id == rule.id) current.copy(active = rule.active) else current
                }
                _snackbarEvents.emit(err.message ?: if (isBanglaMode()) "অ্যালার্ট রুল আপডেট করা যায়নি" else "Unable to update alert rule")
            }
        }
    }

    fun deleteServerAlertRule(rule: ServerAlertRule) {
        val bangla = isBanglaMode()
        if (_sessionMode.value is AppSessionMode.Demo) {
            _serverAlertRules.value = _serverAlertRules.value.filterNot { it.id == rule.id }
            viewModelScope.launch {
                _snackbarEvents.emit(if (bangla) "ডেমো অ্যালার্ট রুল মুছে ফেলা হয়েছে" else "Demo alert rule removed")
            }
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated ?: return
        viewModelScope.launch {
            apiClient.deleteAlertRule(
                gatewayUrl = session.gatewayUrl,
                apiHash = session.apiHash,
                alertId = rule.id
            ).onSuccess {
                _serverAlertRules.value = _serverAlertRules.value.filterNot { it.id == rule.id }
                _snackbarEvents.emit(if (bangla) "অ্যালার্ট রুল মুছে ফেলা হয়েছে" else "Alert rule deleted")
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: if (bangla) "অ্যালার্ট রুল মুছে ফেলা যায়নি" else "Unable to delete alert rule")
            }
        }
    }

    fun createServerAlertRule(
        name: String,
        type: String,
        deviceIds: List<Long>,
        overspeedKmh: Int = 80,
        onSuccess: () -> Unit
    ) {
        val bangla = isBanglaMode()
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (session == null) {
            _alertRuleError.value = if (bangla) "অ্যালার্ট রুল তৈরি করতে সাইন ইন করুন।" else "Sign in to create alert rules."
            return
        }
        viewModelScope.launch {
            _isSavingAlertRule.value = true
            _alertRuleError.value = null
            apiClient.createAlertRule(
                gatewayUrl = session.gatewayUrl,
                apiHash = session.apiHash,
                name = name,
                type = type,
                deviceIds = deviceIds,
                overspeedKmh = overspeedKmh
            ).onSuccess { msg ->
                refreshAlertRules()
                _snackbarEvents.emit(msg)
                onSuccess()
            }.onFailure { err ->
                val msg = err.message ?: if (bangla) "অ্যালার্ট রুল তৈরি করা যায়নি" else "Unable to create alert rule"
                _alertRuleError.value = msg
                _snackbarEvents.emit(msg)
            }
            _isSavingAlertRule.value = false
        }
    }

    fun setVehicleNotificationEnabled(vehicle: FleetVehicle, enabled: Boolean) {
        viewModelScope.launch {
            repository.setVehicleNotificationEnabled(vehicle.id, enabled)
            firebaseAuth?.currentUser?.uid?.let { uid ->
                val latest = runCatching { repository.preferencesFlow.first() }.getOrDefault(preferences.value)
                firebaseRepository.saveVehicleConfig(
                    userId = uid,
                    deviceId = vehicle.id,
                    rule = latest.vehicleAlertRules[vehicle.id] ?: VehicleAlertRule(notificationsEnabled = enabled),
                    override = latest.vehicleOverrides[vehicle.id]
                )
            }
            val bangla = isBanglaMode()
            _snackbarEvents.emit(
                if (enabled) {
                    if (bangla) "${vehicle.name} এর নোটিফিকেশন চালু করা হয়েছে"
                    else "Notifications turned ON for ${vehicle.name}"
                } else {
                    if (bangla) "${vehicle.name} এর নোটিফিকেশন বন্ধ করা হয়েছে"
                    else "Notifications turned OFF for ${vehicle.name}"
                }
            )
        }
    }

    fun setAllVehicleNotificationsEnabled(enabled: Boolean) {
        val allIds = _vehicles.value.map { it.id }
        if (allIds.isEmpty()) return
        viewModelScope.launch {
            repository.setAllVehicleNotificationsEnabled(allIds, enabled)
            firebaseAuth?.currentUser?.uid?.let { uid ->
                val latest = runCatching { repository.preferencesFlow.first() }.getOrDefault(preferences.value)
                firebaseRepository.syncFullBackup(uid, latest, _autoSyncGps.value)
            }
            val bangla = isBanglaMode()
            _snackbarEvents.emit(
                if (enabled) {
                    if (bangla) "সব ${allIds.size}টি গাড়ির নোটিফিকেশন চালু করা হয়েছে"
                    else "Notifications turned ON for all ${allIds.size} vehicles"
                } else {
                    if (bangla) "সব ${allIds.size}টি গাড়ির নোটিফিকেশন বন্ধ করা হয়েছে"
                    else "Notifications turned OFF for all ${allIds.size} vehicles"
                }
            )
        }
    }

    fun loadMileageReport(vehicle: FleetVehicle?, fromDate: String, toDate: String) {
        val bangla = isBanglaMode()
        val targets = resolveActiveFleetTargets(vehicle)
        val targetLabel = vehicle?.name ?: if (bangla) "সব গাড়ি (${targets.size})" else "All vehicles (${targets.size})"
        val prefs = preferences.value
        val currencyCode = prefs.billingCurrency
        val defaultPriceByCurrency = when (currencyCode.uppercase(Locale.US)) {
            "USD" -> 1.15
            "INR" -> 100.0
            "SAR" -> 2.33
            else -> 135.0
        }
        fun resolveFuelConfig(v: FleetVehicle): Triple<Double, Double, Boolean> {
            val ov = prefs.vehicleOverrides[v.id]
            val configuredPrice = ov?.fuelPricePerLitre?.takeIf { it > 0.0 } ?: prefs.defaultFuelPrice?.takeIf { it > 0.0 }
            val configuredKmPerL = ov?.kmPerLitre?.takeIf { it > 0.0 } ?: prefs.defaultKmPerLitre?.takeIf { it > 0.0 }
            val defaultKmPerL = when {
                v.iconTypeKey.contains("bike", ignoreCase = true) ||
                    v.iconTypeKey.contains("motor", ignoreCase = true) ||
                    v.iconTypeKey.contains("scooter", ignoreCase = true) -> 40.0
                v.iconTypeKey.contains("truck", ignoreCase = true) ||
                    v.iconTypeKey.contains("bus", ignoreCase = true) -> 5.5
                else -> 12.5
            }
            val isDefault = configuredPrice == null || configuredKmPerL == null
            return Triple(configuredPrice ?: defaultPriceByCurrency, configuredKmPerL ?: defaultKmPerL, isDefault)
        }
        if (_sessionMode.value is AppSessionMode.Demo) {
            if (targets.isEmpty()) return
            _reportsVehicleId.value = vehicle?.id
            val report = if (vehicle != null) {
                val summary = DemoFleetProvider.buildDemoPlaybackSummary(vehicle, fromDate, toDate)
                val (price, kmPerL, isDefault) = resolveFuelConfig(vehicle)
                apiClient.buildMileageReport(vehicle, summary, fromDate, toDate, price, kmPerL, currencyCode, isDefault)
            } else {
                var anyDefault = false
                val inputs = targets.map { v ->
                    val (price, kmPerL, isDefault) = resolveFuelConfig(v)
                    if (isDefault) anyDefault = true
                    Triple(v, DemoFleetProvider.buildDemoPlaybackSummary(v, fromDate, toDate), price to kmPerL)
                }
                apiClient.buildFleetMileageReport(inputs, fromDate, toDate, currencyCode, anyDefault)
            }
            _mileageReportState.value = MileageReportUiState.Ready(report)
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (session == null) {
            _mileageReportState.value = MileageReportUiState.Error(
                vehicleName = targetLabel,
                message = if (bangla) "মাইলেজ রিপোর্ট দেখতে সাইন ইন করুন।" else "Sign in to load mileage report."
            )
            return
        }
        if (targets.isEmpty()) {
            _mileageReportState.value = MileageReportUiState.Error(
                vehicleName = targetLabel,
                message = if (bangla) "কোনো গাড়ি পাওয়া যায়নি।" else "No vehicles available."
            )
            return
        }
        mileageReportJob?.cancel()
        _reportsVehicleId.value = vehicle?.id
        _mileageReportState.value = MileageReportUiState.Loading(targetLabel)

        mileageReportJob = viewModelScope.launch {
            if (vehicle != null) {
                val result = apiClient.getHistory(
                    gatewayUrl = session.gatewayUrl,
                    apiHash = session.apiHash,
                    vehicle = vehicle,
                    fromDate = fromDate,
                    toDate = toDate
                )
                result.onSuccess { summary ->
                    val (price, kmPerL, isDefault) = resolveFuelConfig(vehicle)
                    val report = apiClient.buildMileageReport(
                        vehicle = vehicle,
                        summary = summary,
                        fromDate = fromDate,
                        toDate = toDate,
                        fuelPricePerLitre = price,
                        kmPerLitre = kmPerL,
                        currencyCode = currencyCode,
                        isDefaultFuelEstimate = isDefault
                    )
                    _mileageReportState.value = MileageReportUiState.Ready(report)
                }.onFailure { err ->
                    val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val fallbackKm = vehicle.todayMileageKm
                    if (fromDate == todayIso && toDate == todayIso && fallbackKm != null) {
                        val (price, kmPerL, isDefault) = resolveFuelConfig(vehicle)
                        val fallbackSummary = VehiclePlaybackSummary(
                            deviceId = vehicle.id,
                            deviceName = vehicle.name,
                            distanceLabel = String.format(Locale.US, "%.1f km", fallbackKm),
                            topSpeedKmh = vehicle.speedKmh,
                            moveDuration = "0m",
                            stopDuration = vehicle.stopDuration.ifBlank { "0m" },
                            points = emptyList(),
                            idleDuration = "0m"
                        )
                        val report = apiClient.buildMileageReport(
                            vehicle = vehicle,
                            summary = fallbackSummary,
                            fromDate = fromDate,
                            toDate = toDate,
                            fuelPricePerLitre = price,
                            kmPerLitre = kmPerL,
                            currencyCode = currencyCode,
                            isDefaultFuelEstimate = isDefault
                        )
                        _mileageReportState.value = MileageReportUiState.Ready(report)
                    } else {
                        _mileageReportState.value = MileageReportUiState.Error(
                            vehicleName = targetLabel,
                            message = err.message ?: if (bangla) "মাইলেজ রিপোর্ট লোড করা যায়নি।" else "Unable to load mileage report."
                        )
                    }
                }
            } else {
                var anyDefault = false
                val inputs = withContext(Dispatchers.IO) {
                    val gate = Semaphore(8)
                    targets.map { v ->
                        async {
                            gate.withPermit {
                                apiClient.getHistory(
                                    gatewayUrl = session.gatewayUrl,
                                    apiHash = session.apiHash,
                                    vehicle = v,
                                    fromDate = fromDate,
                                    toDate = toDate
                                ).getOrNull()?.let { summary ->
                                    val (price, kmPerL, isDefault) = resolveFuelConfig(v)
                                    if (isDefault) anyDefault = true
                                    Triple(v, summary, price to kmPerL)
                                }
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
                if (inputs.isEmpty()) {
                    _mileageReportState.value = MileageReportUiState.Error(
                        vehicleName = targetLabel,
                        message = if (bangla) "গাড়িগুলোর মাইলেজ ইতিহাস লোড করা যায়নি।" else "Unable to load mileage history for vehicles."
                    )
                } else {
                    val report = apiClient.buildFleetMileageReport(
                        vehicleInputs = inputs,
                        fromDate = fromDate,
                        toDate = toDate,
                        currencyCode = currencyCode,
                        isDefaultFuelEstimate = anyDefault
                    )
                    _mileageReportState.value = MileageReportUiState.Ready(report)
                }
            }
        }
    }

    fun loadTripHistoryReport(vehicle: FleetVehicle?, fromDate: String, toDate: String) {
        val bangla = isBanglaMode()
        val targets = resolveActiveFleetTargets(vehicle)
        val targetLabel = vehicle?.name ?: if (bangla) "সব গাড়ি (${targets.size})" else "All vehicles (${targets.size})"
        if (_sessionMode.value is AppSessionMode.Demo) {
            if (targets.isEmpty()) return
            _reportsVehicleId.value = vehicle?.id
            val rawReport = if (vehicle != null) {
                val summary = DemoFleetProvider.buildDemoPlaybackSummary(vehicle, fromDate, toDate)
                apiClient.buildTripHistoryReport(vehicle, summary, fromDate, toDate)
            } else {
                val pairs = targets.map { v -> v to DemoFleetProvider.buildDemoPlaybackSummary(v, fromDate, toDate) }
                apiClient.buildFleetTripHistoryReport(pairs, fromDate, toDate)
            }
            val demoPlace = vehicle?.address ?: "Dhaka Demo Route"
            _tripHistoryReportState.value = TripHistoryReportUiState.Ready(
                rawReport.copy(
                    dailyBreakdown = rawReport.dailyBreakdown.map { day ->
                        day.copy(
                            trips = day.trips.map { t ->
                                t.copy(startPlaceLabel = demoPlace, endPlaceLabel = demoPlace)
                            }
                        )
                    }
                )
            )
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (session == null) {
            _tripHistoryReportState.value = TripHistoryReportUiState.Error(
                vehicleName = targetLabel,
                message = if (bangla) "ট্রিপ হিস্টোরি দেখতে সাইন ইন করুন।" else "Sign in to load trip history report."
            )
            return
        }
        if (targets.isEmpty()) {
            _tripHistoryReportState.value = TripHistoryReportUiState.Error(
                vehicleName = targetLabel,
                message = if (bangla) "কোনো গাড়ি পাওয়া যায়নি।" else "No vehicles available."
            )
            return
        }
        tripHistoryReportJob?.cancel()
        _reportsVehicleId.value = vehicle?.id
        _tripHistoryReportState.value = TripHistoryReportUiState.Loading(targetLabel)

        tripHistoryReportJob = viewModelScope.launch {
            if (vehicle != null) {
                val result = apiClient.getHistory(
                    gatewayUrl = session.gatewayUrl,
                    apiHash = session.apiHash,
                    vehicle = vehicle,
                    fromDate = fromDate,
                    toDate = toDate
                )
                result.onSuccess { summary ->
                    val raw = apiClient.buildTripHistoryReport(vehicle, summary, fromDate, toDate)
                    val resolved = resolveTripHistoryPlaces(session, raw)
                    _tripHistoryReportState.value = TripHistoryReportUiState.Ready(resolved)
                }.onFailure { err ->
                    _tripHistoryReportState.value = TripHistoryReportUiState.Error(
                        vehicleName = targetLabel,
                        message = err.message ?: if (bangla) "ট্রিপ হিস্টোরি লোড করা যায়নি।" else "Unable to load trip history report."
                    )
                }
            } else {
                val pairs = withContext(Dispatchers.IO) {
                    val gate = Semaphore(8)
                    targets.map { v ->
                        async {
                            gate.withPermit {
                                apiClient.getHistory(
                                    gatewayUrl = session.gatewayUrl,
                                    apiHash = session.apiHash,
                                    vehicle = v,
                                    fromDate = fromDate,
                                    toDate = toDate
                                ).getOrNull()?.let { v to it }
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
                if (pairs.isEmpty()) {
                    _tripHistoryReportState.value = TripHistoryReportUiState.Error(
                        vehicleName = targetLabel,
                        message = if (bangla) "গাড়িগুলোর ট্রিপ হিস্টোরি লোড করা যায়নি।" else "Unable to load trip history for vehicles."
                    )
                } else {
                    val raw = apiClient.buildFleetTripHistoryReport(pairs, fromDate, toDate)
                    val resolved = resolveTripHistoryPlaces(session, raw)
                    _tripHistoryReportState.value = TripHistoryReportUiState.Ready(resolved)
                }
            }
        }
    }

    private suspend fun resolveTripHistoryPlaces(
        session: AppSessionMode.Authenticated,
        report: TripHistoryReportResult
    ): TripHistoryReportResult {
        if (report.totalTrips == 0) return report
        return withContext(Dispatchers.IO) {
            val cache = mutableMapOf<String, String?>()
            var budget = 16
            suspend fun lookup(lat: Double, lng: Double): String? {
                if (lat == 0.0 && lng == 0.0) return null
                val key = String.format(Locale.US, "%.3f,%.3f", lat, lng)
                if (cache.containsKey(key)) return cache[key]
                val resolved = if (budget > 0) {
                    budget--
                    val addr = runCatching {
                        locationTracker.reverseGeocode(lat, lng)
                            ?: apiClient.reverseGeocodeServer(session.gatewayUrl, session.apiHash, lat, lng)
                    }.getOrNull()
                    addr?.takeIf { GpswoxApiClient.isValidAddressString(it) }
                        ?: String.format(Locale.US, "%.4f, %.4f", lat, lng)
                } else {
                    String.format(Locale.US, "%.4f, %.4f", lat, lng)
                }
                cache[key] = resolved
                return resolved
            }
            val enrichedDays = report.dailyBreakdown.map { day ->
                day.copy(
                    trips = day.trips.map { t ->
                        t.copy(
                            startPlaceLabel = lookup(t.startLat, t.startLng),
                            endPlaceLabel = lookup(t.endLat, t.endLng)
                        )
                    }
                )
            }
            report.copy(dailyBreakdown = enrichedDays)
        }
    }

    fun loadEngineHoursReport(vehicle: FleetVehicle?, fromDate: String, toDate: String) {
        val bangla = isBanglaMode()
        val targets = resolveActiveFleetTargets(vehicle)
        val targetLabel = vehicle?.name ?: if (bangla) "সব গাড়ি (${targets.size})" else "All vehicles (${targets.size})"
        if (_sessionMode.value is AppSessionMode.Demo) {
            if (targets.isEmpty()) return
            _reportsVehicleId.value = vehicle?.id
            val report = if (vehicle != null) {
                val summary = DemoFleetProvider.buildDemoPlaybackSummary(vehicle, fromDate, toDate)
                apiClient.buildEngineHoursReport(vehicle, summary, fromDate, toDate)
            } else {
                val pairs = targets.map { v -> v to DemoFleetProvider.buildDemoPlaybackSummary(v, fromDate, toDate) }
                apiClient.buildFleetEngineHoursReport(pairs, fromDate, toDate)
            }
            _engineHoursReportState.value = EngineHoursReportUiState.Ready(report)
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (session == null) {
            _engineHoursReportState.value = EngineHoursReportUiState.Error(
                vehicleName = targetLabel,
                message = if (bangla) "ইঞ্জিন আওয়ার্স রিপোর্ট দেখতে সাইন ইন করুন।" else "Sign in to load engine hours report."
            )
            return
        }
        if (targets.isEmpty()) {
            _engineHoursReportState.value = EngineHoursReportUiState.Error(
                vehicleName = targetLabel,
                message = if (bangla) "কোনো গাড়ি পাওয়া যায়নি।" else "No vehicles available."
            )
            return
        }
        engineHoursReportJob?.cancel()
        _reportsVehicleId.value = vehicle?.id
        _engineHoursReportState.value = EngineHoursReportUiState.Loading(targetLabel)
        engineHoursReportJob = viewModelScope.launch {
            if (vehicle != null) {
                val result = apiClient.getHistory(
                    gatewayUrl = session.gatewayUrl,
                    apiHash = session.apiHash,
                    vehicle = vehicle,
                    fromDate = fromDate,
                    toDate = toDate
                )
                result.onSuccess { summary ->
                    val report = apiClient.buildEngineHoursReport(
                        vehicle = vehicle,
                        summary = summary,
                        fromDate = fromDate,
                        toDate = toDate
                    )
                    _engineHoursReportState.value = EngineHoursReportUiState.Ready(report)
                }.onFailure { err ->
                    _engineHoursReportState.value = EngineHoursReportUiState.Error(
                        vehicleName = targetLabel,
                        message = err.message ?: if (bangla) "ইঞ্জিন আওয়ার্স রিপোর্ট লোড করা যায়নি।" else "Unable to load engine hours report."
                    )
                }
            } else {
                val pairs = withContext(Dispatchers.IO) {
                    val gate = Semaphore(8)
                    targets.map { v ->
                        async {
                            gate.withPermit {
                                apiClient.getHistory(
                                    gatewayUrl = session.gatewayUrl,
                                    apiHash = session.apiHash,
                                    vehicle = v,
                                    fromDate = fromDate,
                                    toDate = toDate
                                ).getOrNull()?.let { v to it }
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
                if (pairs.isEmpty()) {
                    _engineHoursReportState.value = EngineHoursReportUiState.Error(
                        vehicleName = targetLabel,
                        message = if (bangla) "গাড়িগুলোর ইঞ্জিন আওয়ার্স ইতিহাস লোড করা যায়নি।" else "Unable to load engine hours history for vehicles."
                    )
                } else {
                    val report = apiClient.buildFleetEngineHoursReport(pairs, fromDate, toDate)
                    _engineHoursReportState.value = EngineHoursReportUiState.Ready(report)
                }
            }
        }
    }

    fun createAndOpenReportFile(
        selectedVehicle: FleetVehicle?,
        allVehiclesSelected: Boolean,
        reportType: ReportTypeOption,
        format: ReportFileFormat,
        fromDate: String,
        toDate: String
    ) {
        val bangla = isBanglaMode()
        val isDemo = _sessionMode.value is AppSessionMode.Demo
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (!isDemo && session == null) {
            _reportFileState.value = ReportFileUiState.Error(
                if (bangla) "রিপোর্ট ফাইল তৈরি করতে সাইন ইন করুন।" else "Sign in to create report files."
            )
            return
        }
        val targetVehicles = if (allVehiclesSelected) {
            _vehicles.value
        } else {
            listOfNotNull(selectedVehicle ?: _vehicles.value.firstOrNull())
        }
        if (targetVehicles.isEmpty()) {
            _reportFileState.value = ReportFileUiState.Error(
                if (bangla) "এই রিপোর্টের জন্য কোনো গাড়ি পাওয়া যায়নি।" else "No vehicles available for this report."
            )
            return
        }

        reportFileJob?.cancel()
        _reportFileState.value = ReportFileUiState.Generating
        reportFileJob = viewModelScope.launch {
            val reportTitle = if (allVehiclesSelected) {
                "${reportType.title} (${if (bangla) "সব গাড়ি" else "All Vehicles"})"
            } else {
                "${reportType.title} - ${targetVehicles.first().name}"
            }
            val payload = if (session != null) {
                apiClient.requestServerReportFile(
                    gatewayUrl = session.gatewayUrl,
                    apiHash = session.apiHash,
                    reportTypeId = reportType.id,
                    format = format,
                    fromDate = fromDate,
                    toDate = toDate,
                    deviceIds = targetVehicles.map { it.id },
                    title = reportTitle
                ).getOrNull()
            } else null
            if (payload != null) {
                if (!payload.url.isNullOrBlank()) {
                    _reportFileState.value = ReportFileUiState.Ready(
                        url = payload.url,
                        mimeType = format.mimeType,
                        fileName = "${reportType.title}.${format.extension}",
                        eventId = System.currentTimeMillis()
                    )
                    return@launch
                }
                if (payload.bytes != null && payload.bytes.isNotEmpty()) {
                    val fileName = "${reportType.title.replace(" ", "_")}_${System.currentTimeMillis()}.${format.extension}"
                    val savedFile = ReportFileGenerator.writeServerBytes(app, payload.bytes, fileName)
                    _reportFileState.value = ReportFileUiState.Ready(
                        file = savedFile,
                        mimeType = payload.contentType?.ifBlank { format.mimeType } ?: format.mimeType,
                        fileName = savedFile.name,
                        eventId = System.currentTimeMillis()
                    )
                    return@launch
                }
            }

            // Build local real-data report file from GPSWOX history & fleet telemetry
            val isImperial = preferences.value.distanceUnit.equals("Imperial", ignoreCase = true)
            val unitSuffix = if (isImperial) "mi" else "km"
            val speedUnit = if (isImperial) "mph" else "km/h"
            val factor = if (isImperial) 0.621371 else 1.0

            val rows = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val sampleVehicles = if (targetVehicles.size <= 15) targetVehicles else targetVehicles.take(15)
                val historyMap = sampleVehicles.map { v ->
                    async {
                        val summary = if (session != null) {
                            apiClient.getHistory(
                                gatewayUrl = session.gatewayUrl,
                                apiHash = session.apiHash,
                                vehicle = v,
                                fromDate = fromDate,
                                toDate = toDate
                            ).getOrNull()
                        } else {
                            DemoFleetProvider.buildDemoPlaybackSummary(v, fromDate, toDate)
                        }
                        v.id to summary
                    }
                }.awaitAll().toMap()

                targetVehicles.map { v ->
                    val hist = historyMap[v.id]
                    val distKm = if (hist != null) {
                        val parsed = GpswoxApiClient.parseDistanceStringKm(hist.distanceLabel)
                        when {
                            parsed != null && parsed > 0.0 -> parsed
                            hist.points.size >= 2 -> GpswoxApiClient.computePathDistanceKm(hist.points)
                            else -> v.todayMileageKm ?: 0.0
                        }
                    } else {
                        v.todayMileageKm ?: 0.0
                    }
                    ReportVehicleRow(
                        vehicleName = v.name,
                        plateNumber = v.plateNumber,
                        status = v.status.name,
                        distanceKm = distKm,
                        topSpeedKmh = hist?.topSpeedKmh ?: v.speedKmh,
                        moveDuration = hist?.moveDuration?.ifBlank { "0m" } ?: "—",
                        stopDuration = hist?.stopDuration?.ifBlank { v.stopDuration } ?: v.stopDuration,
                        idleDuration = hist?.idleDuration?.ifBlank { "0m" } ?: "—",
                        address = v.address
                    )
                }
            }

            val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ReportFileGenerator.generateLocalReportFile(
                    context = app,
                    reportTitle = reportTitle,
                    reportType = reportType,
                    format = format,
                    fromDate = fromDate,
                    toDate = toDate,
                    rows = rows,
                    unitSuffix = unitSuffix,
                    speedUnit = speedUnit,
                    factor = factor
                )
            }
            _reportFileState.value = ReportFileUiState.Ready(
                file = file,
                mimeType = format.mimeType,
                fileName = file.name,
                eventId = System.currentTimeMillis()
            )
        }
    }

    fun consumeReportFileReady() {
        _reportFileState.value = ReportFileUiState.Idle
    }

    fun printReportFileAsPdf(
        context: android.content.Context,
        selectedVehicle: FleetVehicle?,
        allVehiclesSelected: Boolean,
        reportType: ReportTypeOption,
        fromDate: String,
        toDate: String
    ) {
        val bangla = isBanglaMode()
        val isDemo = _sessionMode.value is AppSessionMode.Demo
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (!isDemo && session == null) {
            showMessage(if (bangla) "PDF প্রিন্ট করতে সাইন ইন করুন।" else "Sign in to print PDF report.")
            return
        }
        val targetVehicles = if (allVehiclesSelected) {
            _vehicles.value
        } else {
            listOfNotNull(selectedVehicle ?: _vehicles.value.firstOrNull())
        }
        if (targetVehicles.isEmpty()) {
            showMessage(if (bangla) "কোনো গাড়ি পাওয়া যায়নি।" else "No vehicles available.")
            return
        }
        reportFileJob?.cancel()
        _reportFileState.value = ReportFileUiState.Generating
        reportFileJob = viewModelScope.launch {
            val isImperial = preferences.value.distanceUnit.equals("Imperial", ignoreCase = true)
            val unitSuffix = if (isImperial) "mi" else "km"
            val speedUnit = if (isImperial) "mph" else "km/h"
            val factor = if (isImperial) 0.621371 else 1.0
            val rows = withContext(Dispatchers.IO) {
                val sampleVehicles = if (targetVehicles.size <= 15) targetVehicles else targetVehicles.take(15)
                val historyMap = sampleVehicles.map { v ->
                    async {
                        val summary = if (session != null) {
                            apiClient.getHistory(
                                gatewayUrl = session.gatewayUrl,
                                apiHash = session.apiHash,
                                vehicle = v,
                                fromDate = fromDate,
                                toDate = toDate
                            ).getOrNull()
                        } else {
                            DemoFleetProvider.buildDemoPlaybackSummary(v, fromDate, toDate)
                        }
                        v.id to summary
                    }
                }.awaitAll().toMap()
                targetVehicles.map { v ->
                    val hist = historyMap[v.id]
                    val distKm = if (hist != null) {
                        val parsed = GpswoxApiClient.parseDistanceStringKm(hist.distanceLabel)
                        when {
                            parsed != null && parsed > 0.0 -> parsed
                            hist.points.size >= 2 -> GpswoxApiClient.computePathDistanceKm(hist.points)
                            else -> v.todayMileageKm ?: 0.0
                        }
                    } else {
                        v.todayMileageKm ?: 0.0
                    }
                    ReportVehicleRow(
                        vehicleName = v.name,
                        plateNumber = v.plateNumber,
                        status = v.status.name,
                        distanceKm = distKm,
                        topSpeedKmh = hist?.topSpeedKmh ?: v.speedKmh,
                        moveDuration = hist?.moveDuration?.ifBlank { "0m" } ?: "—",
                        stopDuration = hist?.stopDuration?.ifBlank { v.stopDuration } ?: v.stopDuration,
                        idleDuration = hist?.idleDuration?.ifBlank { "0m" } ?: "—",
                        address = v.address
                    )
                }
            }
            val targetLabel = if (allVehiclesSelected) {
                if (bangla) "সকল গাড়ি (${targetVehicles.size})" else "All Vehicles (${targetVehicles.size})"
            } else {
                targetVehicles.first().name
            }
            val printableDoc = ReportPdfPrinter.fromVehicleRows(
                reportTypeTitle = reportType.title,
                targetLabel = targetLabel,
                fromDate = fromDate,
                toDate = toDate,
                rows = rows,
                factor = factor,
                unitSuffix = unitSuffix,
                speedUnit = speedUnit
            )
            _reportFileState.value = ReportFileUiState.Idle
            ReportPdfPrinter.printOrSharePdf(context, printableDoc) { startedDialog, detail ->
                if (!startedDialog) {
                    showMessage(if (bangla) "PDF তৈরি হয়েছে: $detail" else "PDF ready: $detail")
                }
            }
        }
    }

    fun updateVehicleAlertRule(vehicle: FleetVehicle, rule: VehicleAlertRule) {
        viewModelScope.launch {
            repository.saveVehicleAlertRule(vehicle.id, rule)
            val session = _sessionMode.value as? AppSessionMode.Authenticated
            if (session != null) {
                apiClient.syncVehicleAlertRule(session.gatewayUrl, session.apiHash, vehicle, rule)
            }
            firebaseAuth?.currentUser?.uid?.let { uid ->
                launch {
                    firebaseRepository.saveVehicleConfig(
                        userId = uid,
                        deviceId = vehicle.id,
                        rule = rule,
                        override = preferences.value.vehicleOverrides[vehicle.id]
                    )
                }
            }
            val bangla = isBanglaMode()
            monitorCoordinator.announceActionNotification(
                title = if (bangla) "${vehicle.name} • অ্যালার্ট রুল সেভ হয়েছে" else "${vehicle.name} • Alert Rule Saved",
                body = if (bangla) "${vehicle.name} গাড়ির অ্যালার্ট সেটিংস আপডেট হয়েছে" else "Alert settings updated for ${vehicle.name}",
                spokenBangla = if (monitorCoordinator.shouldSpeakBangla(preferences.value)) {
                    "${vehicle.name} গাড়ির অ্যালার্ট সেটিংস সফলভাবে আপডেট করা হয়েছে।"
                } else {
                    "Alert settings updated successfully for ${vehicle.name}."
                },
                prefs = preferences.value
            )
            _snackbarEvents.emit(
                if (bangla) "${vehicle.name} এর অ্যালার্ট সেটিংস আপডেট হয়েছে"
                else "Alert settings updated for ${vehicle.name}"
            )
        }
    }

    fun syncServerSpeedLimitsIfNeeded() {
        val session = _sessionMode.value as? AppSessionMode.Authenticated ?: return
        viewModelScope.launch {
            apiClient.getAlertRules(session.gatewayUrl, session.apiHash)
                .onSuccess { rules ->
                    _serverAlertRules.value = rules
                    val serverLimits = apiClient.parseVehicleSpeedLimitsFromAlerts(rules)
                    if (serverLimits.isNotEmpty()) {
                        val existingRules = preferences.value.vehicleAlertRules
                        serverLimits.forEach { (deviceId, limitKmh) ->
                            val local = existingRules[deviceId]
                            if (local == null || local.speedLimitKmh == 0) {
                                val updated = (local ?: VehicleAlertRule()).copy(speedLimitKmh = limitKmh)
                                repository.saveVehicleAlertRule(deviceId, updated)
                            }
                        }
                    }
                }
        }
    }

    fun saveVehicleSpeedLimit(
        vehicle: FleetVehicle,
        speedLimitKmh: Int,
        onResult: (Boolean, String) -> Unit
    ) {
        val sanitized = speedLimitKmh.coerceIn(0, 300)
        val existingRule = preferences.value.vehicleAlertRules[vehicle.id] ?: VehicleAlertRule()
        val updatedRule = existingRule.copy(speedLimitKmh = sanitized)
        val session = _sessionMode.value as? AppSessionMode.Authenticated

        viewModelScope.launch {
            if (session == null) {
                repository.saveVehicleAlertRule(vehicle.id, updatedRule)
                val bangla = isBanglaMode()
                val msg = if (sanitized > 0) {
                    if (bangla) "গতির সীমা সেভ হয়েছে ($sanitized km/h)" else "Speed limit saved ($sanitized km/h)"
                } else {
                    if (bangla) "গতির সীমা সরানো হয়েছে" else "Speed limit removed"
                }
                _snackbarEvents.emit(msg)
                onResult(true, msg)
                return@launch
            }

            val serverResult = apiClient.saveVehicleSpeedLimit(
                gatewayUrl = session.gatewayUrl,
                apiHash = session.apiHash,
                vehicle = vehicle,
                speedLimitKmh = sanitized
            )
            serverResult.onSuccess { msg ->
                repository.saveVehicleAlertRule(vehicle.id, updatedRule)
                firebaseAuth?.currentUser?.uid?.let { uid ->
                    launch {
                        firebaseRepository.saveVehicleConfig(
                            userId = uid,
                            deviceId = vehicle.id,
                            rule = updatedRule,
                            override = preferences.value.vehicleOverrides[vehicle.id]
                        )
                    }
                }
                refreshAlertRules()
                val bangla = isBanglaMode()
                val speakBangla = monitorCoordinator.shouldSpeakBangla(preferences.value)
                monitorCoordinator.announceActionNotification(
                    title = if (bangla) {
                        if (sanitized > 0) "${vehicle.name} • গতির সীমা ${sanitized} কিমি/ঘণ্টা" else "${vehicle.name} • গতির সীমা বন্ধ"
                    } else {
                        if (sanitized > 0) "${vehicle.name} • Speed Limit ${sanitized} km/h" else "${vehicle.name} • Speed Limit Off"
                    },
                    body = msg,
                    spokenBangla = if (speakBangla) {
                        if (sanitized > 0) {
                            "${vehicle.name} গাড়ির গতির সীমা ঘণ্টায় $sanitized কিলোমিটার নির্ধারণ করা হয়েছে।"
                        } else {
                            "${vehicle.name} গাড়ির গতির সীমা বন্ধ করা হয়েছে।"
                        }
                    } else {
                        if (sanitized > 0) {
                            "Speed limit set to $sanitized kilometres per hour for ${vehicle.name}."
                        } else {
                            "Speed limit disabled for ${vehicle.name}."
                        }
                    },
                    prefs = preferences.value
                )
                _snackbarEvents.emit(msg)
                onResult(true, msg)
            }.onFailure { err ->
                val msg = err.message ?: if (isBanglaMode()) "গতির সীমা সেভ করা যায়নি" else "Unable to save speed limit"
                _snackbarEvents.emit(msg)
                onResult(false, msg)
            }
        }
    }

    fun updateVehicleDetails(
        vehicle: FleetVehicle,
        newName: String,
        iconType: VehicleIconType,
        customIconDataUri: String? = null
    ) {
        val cleanName = newName.trim().ifBlank { vehicle.name }
        val cleanCustomIcon = customIconDataUri?.trim()?.takeIf { it.isNotEmpty() }
        val existingOverride = preferences.value.vehicleOverrides[vehicle.id] ?: VehicleCustomOverride()
        val updatedOverride = existingOverride.copy(
            customName = cleanName,
            iconTypeKey = iconType.key,
            customIconDataUri = cleanCustomIcon
        )
        monitorCoordinator.applyLocalVehicleOverride(vehicle.id, updatedOverride)
        viewModelScope.launch {
            repository.saveVehicleOverride(vehicle.id) { current ->
                (current ?: VehicleCustomOverride()).copy(
                    customName = cleanName,
                    iconTypeKey = iconType.key,
                    customIconDataUri = cleanCustomIcon
                )
            }
            val session = _sessionMode.value as? AppSessionMode.Authenticated
            val serverResult = if (session != null) {
                apiClient.updateDeviceDetails(session.gatewayUrl, session.apiHash, vehicle, cleanName, iconType)
            } else null
            firebaseAuth?.currentUser?.uid?.let { uid ->
                launch {
                    firebaseRepository.saveVehicleConfig(
                        userId = uid,
                        deviceId = vehicle.id,
                        rule = preferences.value.vehicleAlertRules[vehicle.id],
                        override = updatedOverride
                    )
                }
            }
            val bangla = isBanglaMode()
            if (serverResult?.isSuccess == true) {
                _snackbarEvents.emit(
                    if (bangla) "সার্ভার ও অ্যাপে $cleanName সেভ হয়েছে"
                    else "Saved $cleanName on server & app"
                )
            } else {
                _snackbarEvents.emit(
                    if (bangla) "আপডেট হয়েছে: $cleanName (${iconType.label})"
                    else "Updated $cleanName (${iconType.label})"
                )
            }
        }
    }

    fun updateVehicleOdometer(vehicle: FleetVehicle, odometerKm: Double) {
        val existingOverride = preferences.value.vehicleOverrides[vehicle.id] ?: VehicleCustomOverride()
        val updatedOverride = existingOverride.copy(customOdometerKm = odometerKm)
        monitorCoordinator.applyLocalVehicleOverride(vehicle.id, updatedOverride)
        viewModelScope.launch {
            repository.saveVehicleOverride(vehicle.id) { current ->
                (current ?: VehicleCustomOverride()).copy(customOdometerKm = odometerKm)
            }
            val session = _sessionMode.value as? AppSessionMode.Authenticated
            if (session != null) {
                apiClient.updateVehicleOdometer(session.gatewayUrl, session.apiHash, vehicle, odometerKm)
            }
            firebaseAuth?.currentUser?.uid?.let { uid ->
                launch {
                    firebaseRepository.saveVehicleConfig(
                        userId = uid,
                        deviceId = vehicle.id,
                        rule = preferences.value.vehicleAlertRules[vehicle.id],
                        override = updatedOverride
                    )
                }
            }
            val bangla = isBanglaMode()
            val speakBangla = monitorCoordinator.shouldSpeakBangla(preferences.value)
            monitorCoordinator.announceActionNotification(
                title = if (bangla) "${vehicle.name} • ওডোমিটার আপডেট হয়েছে" else "${vehicle.name} • Odometer Updated",
                body = if (bangla) "ওডোমিটার ${odometerKm.toLong()} কিমিতে আপডেট করা হয়েছে" else "Odometer updated to ${odometerKm.toLong()} km",
                spokenBangla = if (speakBangla) {
                    "${vehicle.name} গাড়ির ওডোমিটার ${odometerKm.toLong()} কিলোমিটারে আপডেট করা হয়েছে।"
                } else {
                    "Odometer updated to ${odometerKm.toLong()} kilometres for ${vehicle.name}."
                },
                prefs = preferences.value
            )
            _snackbarEvents.emit(
                if (bangla) "ওডোমিটার ${odometerKm.toLong()} কিমিতে আপডেট হয়েছে"
                else "Odometer updated to ${odometerKm.toLong()} km"
            )
        }
    }

    fun updateVehicleSimNumber(vehicle: FleetVehicle, simNumber: String) {
        val cleanSim = simNumber.trim()
        val existingOverride = preferences.value.vehicleOverrides[vehicle.id] ?: VehicleCustomOverride()
        val updatedOverride = existingOverride.copy(simNumber = cleanSim.takeIf { it.isNotBlank() })
        monitorCoordinator.applyLocalVehicleOverride(vehicle.id, updatedOverride)
        viewModelScope.launch {
            repository.saveVehicleOverride(vehicle.id) { current ->
                (current ?: VehicleCustomOverride()).copy(simNumber = cleanSim.takeIf { it.isNotBlank() })
            }
            firebaseAuth?.currentUser?.uid?.let { uid ->
                launch {
                    firebaseRepository.saveVehicleConfig(
                        userId = uid,
                        deviceId = vehicle.id,
                        rule = preferences.value.vehicleAlertRules[vehicle.id],
                        override = updatedOverride
                    )
                }
            }
            val bangla = isBanglaMode()
            _snackbarEvents.emit(
                if (cleanSim.isNotBlank()) {
                    if (bangla) "${vehicle.name} এর সিম আপডেট হয়েছে: $cleanSim"
                    else "SIM updated for ${vehicle.name}: $cleanSim"
                } else {
                    if (bangla) "${vehicle.name} এর সিম মুছে ফেলা হয়েছে"
                    else "SIM cleared for ${vehicle.name}"
                }
            )
        }
    }

    fun lockOrUnlockVehicleEngine(
        vehicle: FleetVehicle,
        commandType: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (session == null) {
            onResult(
                false,
                if (isBanglaMode()) "কমান্ড পাঠাতে VIP GPS অ্যাকাউন্টে সাইন ইন করুন।"
                else "Sign in with VIP GPS credentials to send commands."
            )
            return
        }
        val normalizedCmd = if (commandType.equals("engineResume", ignoreCase = true)) {
            "engineResume"
        } else {
            "engineStop"
        }
        viewModelScope.launch {
            val res = apiClient.sendGprsCommand(session.gatewayUrl, session.apiHash, vehicle.id, normalizedCmd)
            res.onSuccess { msg ->
                val locked = normalizedCmd == "engineStop"
                val existingOverride = preferences.value.vehicleOverrides[vehicle.id] ?: VehicleCustomOverride()
                val updatedOverride = existingOverride.copy(engineLocked = locked)
                monitorCoordinator.applyLocalVehicleOverride(vehicle.id, updatedOverride)
                repository.saveVehicleOverride(vehicle.id) { current ->
                    (current ?: VehicleCustomOverride()).copy(engineLocked = locked)
                }
                val bangla = isBanglaMode()
                val speakBangla = monitorCoordinator.shouldSpeakBangla(preferences.value)
                val spoken = if (speakBangla) {
                    monitorCoordinator.formatActionVehicleContext(
                        vehicle = vehicle,
                        eventPrefixBangla = if (locked) {
                            "ইঞ্জিন এখন লক করা হয়েছে, গাড়ি বন্ধ হয়ে যাবে।"
                        } else {
                            "ইঞ্জিন আনলক করা হয়েছে, এখন গাড়ি স্টার্ট করা যাবে।"
                        }
                    )
                } else {
                    if (locked) {
                        "Engine lock command sent for ${vehicle.name}. Vehicle ignition will be cut off."
                    } else {
                        "Engine unlock command sent for ${vehicle.name}. Vehicle power is restored."
                    }
                }
                val friendlyFeedback = if (locked) {
                    if (bangla) "ইঞ্জিন লক কমান্ড পাঠানো হয়েছে — গাড়ি বন্ধ হবে ($msg)"
                    else "Engine lock command sent — vehicle cut-off triggered ($msg)"
                } else {
                    if (bangla) "ইঞ্জিন আনলক কমান্ড পাঠানো হয়েছে — পাওয়ার চালু হয়েছে ($msg)"
                    else "Engine unlock command sent — vehicle power restored ($msg)"
                }
                monitorCoordinator.announceActionNotification(
                    title = if (bangla) {
                        if (locked) "${vehicle.name} • ইঞ্জিন লক হয়েছে" else "${vehicle.name} • ইঞ্জিন আনলক হয়েছে"
                    } else {
                        if (locked) "${vehicle.name} • Engine Locked" else "${vehicle.name} • Engine Unlocked"
                    },
                    body = friendlyFeedback,
                    spokenBangla = spoken,
                    prefs = preferences.value
                )
                _snackbarEvents.emit("${vehicle.name}: $friendlyFeedback")
                onResult(true, friendlyFeedback)
                launch {
                    delay(2000L)
                    refreshFleet()
                    delay(4000L)
                    refreshFleet()
                }
            }.onFailure { err ->
                val bangla = isBanglaMode()
                val message = err.message ?: if (bangla) "সার্ভার কমান্ড গ্রহণ করেনি" else "Command rejected by server"
                monitorCoordinator.announceActionNotification(
                    title = if (bangla) "${vehicle.name} • কমান্ড অ্যালার্ট" else "${vehicle.name} • Command Alert",
                    body = message,
                    spokenBangla = if (monitorCoordinator.shouldSpeakBangla(preferences.value)) {
                        "${vehicle.name} গাড়িতে কমান্ড পাঠানো যায়নি। $message"
                    } else {
                        "Unable to send command to ${vehicle.name}. $message"
                    },
                    prefs = preferences.value
                )
                _snackbarEvents.emit("${vehicle.name}: $message")
                onResult(false, message)
            }
        }
    }

    fun openVehicleDetails(vehicle: FleetVehicle) {
        _selectedVehicleDetail.value = vehicle
    }

    fun dismissVehicleDetails() {
        _selectedVehicleDetail.value = null
    }

    fun consumePendingPortalUrl() {
        _pendingPortalUrl.value = null
    }

    fun consumePendingPortalAutoLogin() {
        _pendingPortalAutoLogin.value = null
    }

    fun syncWebViewUserAgent(userAgent: String) {
        apiClient.setWebViewUserAgent(userAgent)
    }

    fun onPortalApiHashCaptured(
        portalUrl: String,
        capturedApiHash: String,
        rawCookieHeader: String?
    ) {
        if (_sessionMode.value !is AppSessionMode.WebPortalOnly) return
        val cleanHash = capturedApiHash.trim()
        if (cleanHash.length < 8 || cleanHash.equals("null", ignoreCase = true)) return
        val normalizedGateway = PortalPreferencesRepository.normalizeUrl(portalUrl) ?: return
        viewModelScope.launch {
            apiClient.adoptRawCookieHeader(normalizedGateway, rawCookieHeader)
            runCatching {
                val uri = java.net.URI(normalizedGateway)
                val portPart = if (uri.port > 0 && !(uri.scheme == "https" && uri.port == 443) && !(uri.scheme == "http" && uri.port == 80)) ":${uri.port}" else ""
                val rootOrigin = "${uri.scheme}://${uri.host}$portPart"
                if (rootOrigin != normalizedGateway) {
                    apiClient.adoptRawCookieHeader(rootOrigin, rawCookieHeader)
                }
            }
            val verified = withContext(Dispatchers.IO) {
                apiClient.getDevices(normalizedGateway, cleanHash)
            }
            if (verified.isFailure) return@launch
            val initialVehicles = verified.getOrNull().orEmpty()
            val isSyntheticSession = cleanHash.startsWith(GpswoxApiClient.WEB_COOKIE_SESSION_PREFIX) ||
                cleanHash.startsWith(GpswoxApiClient.TRACCAR_TOKEN_PREFIX) ||
                cleanHash.startsWith(GpswoxApiClient.GPSSERVER_TOKEN_PREFIX) ||
                cleanHash.startsWith(GpswoxApiClient.CUSTOM_ENDPOINT_PREFIX)
            // Never abandon the interactive WebPortal map with 0 vehicles from a synthetic session guess
            if (isSyntheticSession && initialVehicles.isEmpty()) {
                return@launch
            }
            if (_sessionMode.value !is AppSessionMode.WebPortalOnly) return@launch
            _pendingPortalAutoLogin.value = null
            val currentPrefs = runCatching { repository.preferencesFlow.first() }.getOrDefault(PortalPreferences())
            val email = currentPrefs.savedEmail.trim()
            val password = sessionPasswordInMemory.orEmpty()
            val rememberMe = currentPrefs.rememberMe
            monitorCoordinator.clearSession(clearApiSession = false)
            startupCache.saveSessionSnapshot(
                gatewayUrl = normalizedGateway,
                email = email,
                rememberMe = rememberMe,
                apiHash = cleanHash,
                password = password
            )
            repository.saveAuthSession(
                gatewayUrl = normalizedGateway,
                email = email,
                rememberMe = rememberMe,
                apiHash = cleanHash,
                password = password
            )
            monitorCoordinator.setActiveSession(normalizedGateway, cleanHash)
            if (initialVehicles.isNotEmpty()) {
                monitorCoordinator.applyPreloadedVehicles(normalizedGateway, initialVehicles)
            }
            _sessionMode.value = AppSessionMode.Authenticated(
                apiHash = cleanHash,
                gatewayUrl = normalizedGateway
            )
            _selectedTab.value = DashboardTab.Map
            _mapViewMode.value = MapViewMode.FleetMap
            syncCoordinatorVisibility()
            startFleetPolling(normalizedGateway, cleanHash)
            refreshDeviceMonthlyRates()
            syncServerSpeedLimitsIfNeeded()
        }
    }

    private fun resolveSessionPassword(prefs: PortalPreferences, baseGateway: String): String {
        sessionPasswordInMemory?.takeIf { it.isNotBlank() }?.let { return it }
        val emailKey = prefs.savedEmail.trim()
        if (emailKey.isBlank()) return ""
        val baseHost = runCatching {
            java.net.URI(baseGateway).host?.lowercase(Locale.US)?.removePrefix("www.")
        }.getOrNull()
        val matched = prefs.savedAccounts.firstOrNull { acc ->
            acc.email.equals(emailKey, ignoreCase = true) &&
                (baseHost == null || runCatching {
                    java.net.URI(acc.gatewayUrl).host?.lowercase(Locale.US)?.removePrefix("www.") == baseHost
                }.getOrDefault(false))
        } ?: prefs.savedAccounts.firstOrNull { it.email.equals(emailKey, ignoreCase = true) }
        return matched?.password.orEmpty()
    }

    fun refreshDeviceMonthlyRates() {
        val prefs = preferences.value
        val base = prefs.gatewayUrl.ifBlank { PRIMARY_PORTAL_URL }
        val session = _sessionMode.value as? AppSessionMode.Authenticated ?: return
        if (session.apiHash.isBlank()) return
        if (inFlightRatesJob?.isActive == true) return
        val resolvedPassword = resolveSessionPassword(prefs, base)
        inFlightRatesJob = viewModelScope.launch {
            launch(Dispatchers.IO) {
                runCatching { apiClient.prewarmGatewayConnection(base) }
            }
            val webSessionDeferred = async(Dispatchers.IO) {
                runCatching {
                    val liveCookie = runCatching { CookieManager.getInstance().getCookie(base) }.getOrNull()
                    if (!liveCookie.isNullOrBlank()) {
                        apiClient.adoptRawCookieHeader(base, liveCookie)
                    }
                    apiClient.ensureWebSession(
                        gatewayUrl = base,
                        identifier = prefs.savedEmail,
                        password = resolvedPassword,
                        apiHash = session.apiHash
                    )
                }.getOrDefault(false)
            }
            var result = runCatching {
                apiClient.fetchBillingRatesResult(base, session.apiHash, _vehicles.value)
            }.getOrNull()
            if (result == null ||
                (result.deviceRates.isEmpty() && result.accountDefaultRate == null) ||
                !apiClient.hasCompletedYearlyPlanDiscovery(base)
            ) {
                withTimeoutOrNull(3500L) { webSessionDeferred.await() }
                result = runCatching {
                    apiClient.fetchBillingRatesResult(base, session.apiHash, _vehicles.value)
                }.getOrNull()
            }
            val finalResult = result ?: return@launch
            if (finalResult.deviceRates.isNotEmpty()) {
                _deviceMonthlyRates.value = _deviceMonthlyRates.value + finalResult.deviceRates
            }
            if (finalResult.accountDefaultRate != null && finalResult.accountDefaultRate > 0.0) {
                _defaultMonthlyRate.value = finalResult.accountDefaultRate
            }
        }
    }

    fun dismissPaymentCheckout() {
        billingJob?.cancel()
        billingJob = null
        apiClient.clearResolvedPaymentCache()
        _paymentCheckoutState.value = PaymentCheckoutState.Idle
    }

    fun retryPaymentCheckout(vehicles: List<FleetVehicle>, periodMonths: Int?) {
        apiClient.clearResolvedPaymentCache()
        openBillingForVehicles(vehicles, periodMonths)
    }

    fun markPaymentCheckoutGatewayError(
        vehicles: List<FleetVehicle>,
        periodMonths: Int?,
        reason: String
    ) {
        apiClient.clearResolvedPaymentCache()
        _paymentCheckoutState.value = PaymentCheckoutState.Unavailable(
            message = reason,
            vehicles = vehicles,
            periodMonths = periodMonths
        )
    }

    fun openFallbackMonthlyCheckout(
        vehicles: List<FleetVehicle>,
        periodMonths: Int?,
        fallbackUrl: String
    ) {
        if (fallbackUrl.isBlank()) {
            openBillingForVehicles(vehicles, 1)
            return
        }
        val cleanVehicles = vehicles.filter { it.id > 0L }.distinctBy { it.id }
        val prefs = preferences.value
        val base = prefs.gatewayUrl.ifBlank { PRIMARY_PORTAL_URL }
        val isBangla = prefs.appLanguage.contains("বাংলা")
        val baseLabel = when {
            cleanVehicles.size > 1 -> if (isBangla) {
                "${cleanVehicles.size} টি গাড়ির পেমেন্ট"
            } else {
                "Payment (${cleanVehicles.size} vehicles)"
            }
            cleanVehicles.size == 1 -> cleanVehicles.first().name
            else -> if (isBangla) "পেমেন্ট গেটওয়ে" else "Secure Payment"
        }
        val suffix = if (isBangla) " • ১ মাস" else " • 1 Month"
        billingJob?.cancel()
        _paymentCheckoutState.value = PaymentCheckoutState.Ready(
            checkoutUrl = fallbackUrl,
            label = "$baseLabel$suffix",
            cookieBaseUrl = base,
            vehicles = cleanVehicles,
            periodMonths = 1,
            autoLoginIdentifier = prefs.savedEmail.trim(),
            autoLoginPassword = resolveSessionPassword(prefs, base),
            usedWebFallback = true
        )
    }

    fun fallbackToPortalWebCheckoutForYearlyMismatch(
        vehicles: List<FleetVehicle>,
        periodMonths: Int?,
        detectedAmount: Double
    ) {
        if ((periodMonths ?: 1) < 12) return
        val currentState = _paymentCheckoutState.value as? PaymentCheckoutState.Ready ?: return
        if (currentState.usedWebFallback) return

        val cleanVehicles = vehicles.filter { it.id > 0L }.distinctBy { it.id }
        val prefs = preferences.value
        val base = prefs.gatewayUrl.ifBlank { PRIMARY_PORTAL_URL }
        val isBangla = prefs.appLanguage.contains("বাংলা")
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        val apiHash = session?.apiHash.orEmpty()
        val resolvedPassword = resolveSessionPassword(prefs, base)
        val expectedMonthlyTotal = currentState.expectedMonthlyTotal
        val bestFallbackMonthlyUrl = currentState.fallbackMonthlyUrl ?: currentState.checkoutUrl

        val nextExcludedKeys = buildSet {
            addAll(currentState.excludedAttemptKeys)
            currentState.lastWinningAttemptKey?.takeIf { it.isNotBlank() }?.let { key ->
                add(key)
                val modeName = key.substringBefore(':').trim()
                if (modeName.isNotBlank()) add("MODE:$modeName")
            }
        }

        billingJob?.cancel()
        apiClient.clearResolvedPaymentCache()
        _paymentCheckoutState.value = PaymentCheckoutState.Resolving(label = currentState.label)

        billingJob = viewModelScope.launch {
            val webSessionJob = async(Dispatchers.IO) {
                val liveWebViewCookie = runCatching {
                    CookieManager.getInstance().getCookie(base)
                }.getOrNull()
                if (!liveWebViewCookie.isNullOrBlank()) {
                    apiClient.adoptRawCookieHeader(base, liveWebViewCookie)
                }
                runCatching {
                    apiClient.ensureWebSession(
                        gatewayUrl = base,
                        identifier = prefs.savedEmail,
                        password = resolvedPassword,
                        apiHash = apiHash
                    )
                }.getOrDefault(false)
            }

            // Phase 1: Retry untried alternative yearly api/pay_bill parameter grammars (max 3 retries)
            if (currentState.mismatchRetryCount < 3 && nextExcludedKeys.isNotEmpty()) {
                val retryApiOutcome = withContext(Dispatchers.IO) {
                    runCatching {
                        apiClient.resolveDirectApiPaymentGatewayOutcome(
                            gatewayUrl = base,
                            apiHash = apiHash,
                            vehicles = cleanVehicles,
                            periodMonths = periodMonths,
                            expectedMonthlyTotal = expectedMonthlyTotal,
                            excludeAttemptKeys = nextExcludedKeys
                        )
                    }.getOrElse { GpswoxApiClient.DirectPaymentGatewayOutcome() }
                }
                val retryUrl = retryApiOutcome.url
                if (!retryUrl.isNullOrBlank() && retryUrl != currentState.checkoutUrl) {
                    var finalRetryUrl = retryUrl
                    var finalRetryExternal = retryApiOutcome.usedExternalGateway
                    var finalRetryCookies: List<String> = emptyList()
                    var blockedPath: String? = null
                    var retryMismatch = false

                    if (finalRetryExternal) {
                        webSessionJob.cancel()
                    } else {
                        webSessionJob.await()
                        when (
                            val verified = withContext(Dispatchers.IO) {
                                apiClient.verifyAndResolveSameHostCheckoutUrl(
                                    gatewayUrl = base,
                                    candidateUrl = finalRetryUrl,
                                    vehicles = cleanVehicles,
                                    periodMonths = periodMonths,
                                    expectedMonthlyTotal = expectedMonthlyTotal
                                )
                            }
                        ) {
                            is GpswoxApiClient.SameHostCheckoutResolution.ResolvedUrl -> {
                                finalRetryUrl = verified.url
                                finalRetryExternal = verified.isExternalGateway
                                if (!finalRetryExternal) {
                                    finalRetryCookies = apiClient.getSessionCookieHeaders(base)
                                }
                            }
                            is GpswoxApiClient.SameHostCheckoutResolution.BlockedPortalShell -> {
                                blockedPath = verified.blockedPath
                            }
                            GpswoxApiClient.SameHostCheckoutResolution.RejectedMonthlyMismatch -> {
                                retryMismatch = true
                            }
                        }
                    }

                    if (blockedPath == null && !retryMismatch && finalRetryUrl != currentState.checkoutUrl) {
                        _paymentCheckoutState.value = PaymentCheckoutState.Ready(
                            checkoutUrl = finalRetryUrl,
                            label = currentState.label,
                            sessionCookies = finalRetryCookies,
                            cookieBaseUrl = base,
                            vehicles = cleanVehicles,
                            periodMonths = periodMonths,
                            autoLoginIdentifier = prefs.savedEmail.trim(),
                            autoLoginPassword = resolvedPassword,
                            expectedMonthlyTotal = expectedMonthlyTotal,
                            usedWebFallback = false,
                            lastWinningAttemptKey = retryApiOutcome.winningAttemptKey,
                            excludedAttemptKeys = nextExcludedKeys,
                            mismatchRetryCount = currentState.mismatchRetryCount + 1,
                            fallbackMonthlyUrl = bestFallbackMonthlyUrl
                        )
                        return@launch
                    }
                }
            }

            // Phase 2: Try web portal fallback (/payments/subscriptions or portal billing forms)
            webSessionJob.await()
            val webOutcome = withContext(Dispatchers.IO) {
                runCatching {
                    apiClient.resolvePortalWebPaymentGatewayOutcome(
                        gatewayUrl = base,
                        apiHash = apiHash,
                        vehicles = cleanVehicles,
                        periodMonths = periodMonths,
                        priorServerError = null,
                        allowPortalShellFallback = true,
                        expectedMonthlyTotal = expectedMonthlyTotal,
                        skipDirectCheckoutWhenYearlyMismatch = true
                    )
                }.getOrElse {
                    GpswoxApiClient.DirectPaymentGatewayOutcome()
                }
            }

            val webUrl = webOutcome.url
            if (!webUrl.isNullOrBlank()) {
                var finalWebUrl = webUrl
                var finalWebExternal = webOutcome.usedExternalGateway
                var finalWebCookies: List<String> = emptyList()
                var blockedPath: String? = null
                var webMismatch = false

                if (!finalWebExternal) {
                    when (
                        val verified = withContext(Dispatchers.IO) {
                            apiClient.verifyAndResolveSameHostCheckoutUrl(
                                gatewayUrl = base,
                                candidateUrl = finalWebUrl,
                                vehicles = cleanVehicles,
                                periodMonths = periodMonths,
                                expectedMonthlyTotal = expectedMonthlyTotal
                            )
                        }
                    ) {
                        is GpswoxApiClient.SameHostCheckoutResolution.ResolvedUrl -> {
                            finalWebUrl = verified.url
                            finalWebExternal = verified.isExternalGateway
                            if (!finalWebExternal) {
                                finalWebCookies = apiClient.getSessionCookieHeaders(base)
                            }
                        }
                        is GpswoxApiClient.SameHostCheckoutResolution.BlockedPortalShell -> {
                            blockedPath = verified.blockedPath
                        }
                        GpswoxApiClient.SameHostCheckoutResolution.RejectedMonthlyMismatch -> {
                            webMismatch = true
                        }
                    }
                }

                if (blockedPath == null && !webMismatch) {
                    _paymentCheckoutState.value = PaymentCheckoutState.Ready(
                        checkoutUrl = finalWebUrl,
                        label = currentState.label,
                        sessionCookies = finalWebCookies,
                        cookieBaseUrl = base,
                        vehicles = cleanVehicles,
                        periodMonths = periodMonths,
                        autoLoginIdentifier = prefs.savedEmail.trim(),
                        autoLoginPassword = resolvedPassword,
                        expectedMonthlyTotal = expectedMonthlyTotal,
                        usedWebFallback = true,
                        fallbackMonthlyUrl = bestFallbackMonthlyUrl
                    )
                    return@launch
                }
            }

            val formattedDetected = if (detectedAmount % 1.0 == 0.0) {
                detectedAmount.toLong().toString()
            } else {
                String.format(Locale.US, "%.2f", detectedAmount)
            }
            _paymentCheckoutState.value = PaymentCheckoutState.Unavailable(
                message = if (isBangla) {
                    "আপনি ১ বছর সিলেক্ট করলেও সার্ভার থেকে PayStation-এ মাত্র ১ মাসের বিল ($formattedDetected টাকা) তৈরি হচ্ছে। সার্ভারে বাৎসরিক প্ল্যান চালু না থাকলে নিচ থেকে ১ মাসের বিল পরিশোধ করতে পারেন।"
                } else {
                    "You selected 1 year, but the server generated a 1-month PayStation invoice ($formattedDetected). You can retry or pay the 1-month invoice below."
                },
                vehicles = cleanVehicles,
                periodMonths = periodMonths,
                fallbackMonthlyUrl = bestFallbackMonthlyUrl
            )
        }
    }

    fun openPayBillPlanSheet(vehicle: FleetVehicle) {
        _selectedVehicleDetail.value = null
        _payBillPlanVehicle.value = vehicle
        refreshDeviceMonthlyRates()
    }

    fun dismissPayBillPlanSheet() {
        _payBillPlanVehicle.value = null
    }

    fun openBillingInPortal(vehicle: FleetVehicle? = null, periodMonths: Int? = null) {
        _payBillPlanVehicle.value = null
        openBillingForVehicles(listOfNotNull(vehicle), periodMonths)
    }

    fun openBillingForVehicles(vehicles: List<FleetVehicle>, periodMonths: Int? = null) {
        val cleanVehicles = vehicles.filter { it.id > 0L }.distinctBy { it.id }
        val prefs = preferences.value
        val base = prefs.gatewayUrl.ifBlank { PRIMARY_PORTAL_URL }
        val isBangla = prefs.appLanguage.contains("বাংলা")
        if (_sessionMode.value is AppSessionMode.Demo) {
            viewModelScope.launch {
                _snackbarEvents.emit(
                    if (isBangla) "ডেমো মোডে অনলাইন বিল পে চালু নয়। আপনার আইডি দিয়ে সাইন ইন করুন।"
                    else "Billing checkout is disabled in Demo mode. Sign in with your account to pay."
                )
            }
            return
        }
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        val apiHash = session?.apiHash.orEmpty()
        val periodSuffix = when {
            periodMonths == null || periodMonths <= 0 -> ""
            periodMonths >= 12 -> if (isBangla) " • ১ বছর" else " • 1 Year"
            periodMonths == 1 -> if (isBangla) " • ১ মাস" else " • 1 Month"
            else -> if (isBangla) " • $periodMonths মাস" else " • ${periodMonths}m"
        }
        val baseLabel = when {
            cleanVehicles.size > 1 -> if (isBangla) {
                "${cleanVehicles.size} টি গাড়ির পেমেন্ট"
            } else {
                "Payment (${cleanVehicles.size} vehicles)"
            }
            cleanVehicles.size == 1 -> cleanVehicles.first().name
            else -> if (isBangla) "পেমেন্ট গেটওয়ে" else "Secure Payment"
        }
        val label = "$baseLabel$periodSuffix"

        val resolvedPassword = resolveSessionPassword(prefs, base)
        fun computeExpectedMonthlyTotal(): Double? {
            val ratesMap = _deviceMonthlyRates.value
            val defaultRate = _defaultMonthlyRate.value
            val resolvedRates = cleanVehicles.mapNotNull { v ->
                ratesMap[v.id]?.takeIf { it > 0.0 }
                    ?: v.monthlyBillAmount?.takeIf { it > 0.0 }
                    ?: defaultRate?.takeIf { it > 0.0 }
            }
            return when {
                cleanVehicles.isNotEmpty() && resolvedRates.size == cleanVehicles.size -> resolvedRates.sum()
                cleanVehicles.isNotEmpty() && resolvedRates.isNotEmpty() -> resolvedRates.average() * cleanVehicles.size
                defaultRate != null && defaultRate > 0.0 && cleanVehicles.isNotEmpty() -> defaultRate * cleanVehicles.size
                defaultRate != null && defaultRate > 0.0 -> defaultRate
                else -> null
            }
        }
        var expectedMonthlyTotal: Double? = computeExpectedMonthlyTotal()

        _selectedVehicleDetail.value = null
        billingJob?.cancel()
        _paymentCheckoutState.value = PaymentCheckoutState.Resolving(label = label)

        billingJob = viewModelScope.launch {
            if ((periodMonths ?: 1) >= 12 && expectedMonthlyTotal == null && inFlightRatesJob?.isActive == true) {
                withTimeoutOrNull(750L) { inFlightRatesJob?.join() }
                expectedMonthlyTotal = computeExpectedMonthlyTotal()
            }
            fun portalRedirectBlockedMessage(cleanPath: String): String {
                val safePath = cleanPath.trim().ifBlank { "/objects" }
                return if (isBangla) {
                    "সার্ভার থেকে এই অ্যাকাউন্টের পেমেন্ট লিংকটি সরাসরি পেমেন্ট গেটওয়েতে না গিয়ে $safePath পেজে রিডাইরেক্ট হচ্ছে। দয়া করে সার্ভারে PayStation / পেমেন্ট পারমিশন যাচাই করে আবার চেষ্টা করুন।"
                } else {
                    "The server redirected billing back to $safePath instead of opening the PayStation gateway. Please check the account billing permission or server gateway configuration and retry."
                }
            }

            // Prepare web session in parallel right away so fallback or same-host verification adds 0ms wait
            val webSessionJob = async(Dispatchers.IO) {
                val liveWebViewCookie = runCatching {
                    CookieManager.getInstance().getCookie(base)
                }.getOrNull()
                if (!liveWebViewCookie.isNullOrBlank()) {
                    apiClient.adoptRawCookieHeader(base, liveWebViewCookie)
                }
                runCatching {
                    apiClient.ensureWebSession(
                        gatewayUrl = base,
                        identifier = prefs.savedEmail,
                        password = resolvedPassword,
                        apiHash = apiHash
                    )
                }.getOrDefault(false)
            }

            val apiOutcome = runCatching {
                apiClient.resolveDirectApiPaymentGatewayOutcome(
                    gatewayUrl = base,
                    apiHash = apiHash,
                    vehicles = cleanVehicles,
                    periodMonths = periodMonths,
                    expectedMonthlyTotal = expectedMonthlyTotal
                )
            }.getOrElse {
                GpswoxApiClient.DirectPaymentGatewayOutcome()
            }

            val apiUrl = apiOutcome.url
            var apiBlockedPath: String? = null
            var apiRejectedMonthlyMismatch = false
            if (!apiUrl.isNullOrBlank()) {
                var finalUrl: String = apiUrl
                var finalExternal = apiOutcome.usedExternalGateway
                var finalCookies: List<String> = emptyList()

                if (finalExternal) {
                    // External PayStation link is ready right now -> cancel web session warm-up & open immediately!
                    webSessionJob.cancel()
                } else {
                    webSessionJob.await()
                    withContext(Dispatchers.IO) {
                        when (
                            val verified = apiClient.verifyAndResolveSameHostCheckoutUrl(
                                gatewayUrl = base,
                                candidateUrl = finalUrl,
                                vehicles = cleanVehicles,
                                periodMonths = periodMonths,
                                expectedMonthlyTotal = expectedMonthlyTotal
                            )
                        ) {
                            is GpswoxApiClient.SameHostCheckoutResolution.ResolvedUrl -> {
                                finalUrl = verified.url
                                finalExternal = verified.isExternalGateway
                                if (!finalExternal) {
                                    finalCookies = apiClient.getSessionCookieHeaders(base)
                                }
                            }
                            is GpswoxApiClient.SameHostCheckoutResolution.BlockedPortalShell -> {
                                apiBlockedPath = verified.blockedPath
                            }
                            GpswoxApiClient.SameHostCheckoutResolution.RejectedMonthlyMismatch -> {
                                apiRejectedMonthlyMismatch = true
                            }
                        }
                    }
                }

                if (apiBlockedPath == null && !apiRejectedMonthlyMismatch) {
                    _paymentCheckoutState.value = PaymentCheckoutState.Ready(
                        checkoutUrl = finalUrl,
                        label = label,
                        sessionCookies = finalCookies,
                        cookieBaseUrl = base,
                        vehicles = cleanVehicles,
                        periodMonths = periodMonths,
                        autoLoginIdentifier = prefs.savedEmail.trim(),
                        autoLoginPassword = resolvedPassword,
                        expectedMonthlyTotal = expectedMonthlyTotal,
                        usedWebFallback = false,
                        lastWinningAttemptKey = apiOutcome.winningAttemptKey,
                        excludedAttemptKeys = emptySet(),
                        mismatchRetryCount = 0,
                        fallbackMonthlyUrl = finalUrl
                    )
                    return@launch
                }
            }

            val didDetectMonthlyMismatch = apiOutcome.monthlyMismatchDetected || apiRejectedMonthlyMismatch
            val webOutcome = if (apiOutcome.abortFallback) {
                webSessionJob.cancel()
                GpswoxApiClient.DirectPaymentGatewayOutcome(serverError = apiOutcome.serverError)
            } else {
                webSessionJob.await()
                withContext(Dispatchers.IO) {
                    runCatching {
                        apiClient.resolvePortalWebPaymentGatewayOutcome(
                            gatewayUrl = base,
                            apiHash = apiHash,
                            vehicles = cleanVehicles,
                            periodMonths = periodMonths,
                            priorServerError = if (didDetectMonthlyMismatch) null else apiOutcome.serverError,
                            allowPortalShellFallback = !apiOutcome.payBillEndpointAvailable || didDetectMonthlyMismatch,
                            expectedMonthlyTotal = expectedMonthlyTotal,
                            skipDirectCheckoutWhenYearlyMismatch = didDetectMonthlyMismatch
                        )
                    }.getOrElse {
                        GpswoxApiClient.DirectPaymentGatewayOutcome(serverError = apiOutcome.serverError)
                    }
                }
            }

            val webUrl = webOutcome.url
            if (!webUrl.isNullOrBlank()) {
                var finalWebUrl: String = webUrl
                var finalWebExternal = webOutcome.usedExternalGateway
                var finalWebCookies: List<String> = emptyList()
                var webBlockedPath: String? = null
                var webRejectedMonthlyMismatch = false

                if (!finalWebExternal) {
                    val verified = withContext(Dispatchers.IO) {
                        apiClient.verifyAndResolveSameHostCheckoutUrl(
                            gatewayUrl = base,
                            candidateUrl = finalWebUrl,
                            vehicles = cleanVehicles,
                            periodMonths = periodMonths,
                            expectedMonthlyTotal = expectedMonthlyTotal
                        )
                    }
                    when (verified) {
                        is GpswoxApiClient.SameHostCheckoutResolution.ResolvedUrl -> {
                            finalWebUrl = verified.url
                            finalWebExternal = verified.isExternalGateway
                            if (!finalWebExternal) {
                                finalWebCookies = apiClient.getSessionCookieHeaders(base)
                            }
                        }
                        is GpswoxApiClient.SameHostCheckoutResolution.BlockedPortalShell -> {
                            webBlockedPath = verified.blockedPath
                        }
                        GpswoxApiClient.SameHostCheckoutResolution.RejectedMonthlyMismatch -> {
                            webRejectedMonthlyMismatch = true
                        }
                    }
                }

                if (webBlockedPath == null && !webRejectedMonthlyMismatch) {
                    _paymentCheckoutState.value = PaymentCheckoutState.Ready(
                        checkoutUrl = finalWebUrl,
                        label = label,
                        sessionCookies = finalWebCookies,
                        cookieBaseUrl = base,
                        vehicles = cleanVehicles,
                        periodMonths = periodMonths,
                        autoLoginIdentifier = prefs.savedEmail.trim(),
                        autoLoginPassword = resolvedPassword,
                        expectedMonthlyTotal = expectedMonthlyTotal,
                        usedWebFallback = true,
                        fallbackMonthlyUrl = apiOutcome.fallbackMonthlyUrl
                    )
                } else if (webRejectedMonthlyMismatch || didDetectMonthlyMismatch) {
                    _paymentCheckoutState.value = PaymentCheckoutState.Unavailable(
                        message = if (isBangla) {
                            "সার্ভার থেকে ১ বছরের পেমেন্ট ইনভয়েস (১২ মাস) তৈরি হয়নি — সার্ভার শুধুমাত্র ১ মাসের বিল দেখাচ্ছে। সার্ভারে বাৎসরিক প্ল্যান চালু না থাকলে নিচ থেকে ১ মাসের বিল পরিশোধ করতে পারেন।"
                        } else {
                            "The server did not generate a 1-year (12 months) invoice and returned a 1-month bill instead. You can retry or pay the 1-month invoice below."
                        },
                        vehicles = cleanVehicles,
                        periodMonths = periodMonths,
                        fallbackMonthlyUrl = apiOutcome.fallbackMonthlyUrl
                    )
                } else {
                    _paymentCheckoutState.value = PaymentCheckoutState.Unavailable(
                        message = portalRedirectBlockedMessage(webBlockedPath ?: "/objects"),
                        vehicles = cleanVehicles,
                        periodMonths = periodMonths
                    )
                }
            } else {
                val serverErr = webOutcome.serverError?.takeIf { it.isNotBlank() }
                val message = when {
                    didDetectMonthlyMismatch -> if (isBangla) {
                        "সার্ভার থেকে ১ বছরের পেমেন্ট ইনভয়েস (১২ মাস) তৈরি হয়নি — সার্ভার শুধুমাত্র ১ মাসের বিল দেখাচ্ছে। সার্ভারে বাৎসরিক প্ল্যান চালু না থাকলে নিচ থেকে ১ মাসের বিল পরিশোধ করতে পারেন।"
                    } else {
                        "The server did not generate a 1-year (12 months) invoice and returned a 1-month bill instead. You can retry or pay the 1-month invoice below."
                    }
                    serverErr != null && cleanVehicles.size > 1 -> if (isBangla) {
                        "সার্ভারের পেমেন্ট API একসাথে ${cleanVehicles.size} টি গাড়ির জন্য গেটওয়ে লিংক দেয়নি (সার্ভার বার্তা: $serverErr)।"
                    } else {
                        "Server payment API did not return a combined gateway link for ${cleanVehicles.size} vehicles (Server message: $serverErr)."
                    }
                    serverErr != null -> if (isBangla) "সার্ভার বার্তা: $serverErr" else "Server message: $serverErr"
                    apiBlockedPath != null -> portalRedirectBlockedMessage(apiBlockedPath!!)
                    isBangla -> "সার্ভার থেকে সরাসরি পেমেন্ট গেটওয়ে লিংক পাওয়া যায়নি। দয়া করে সার্ভারে পেমেন্ট API/গেটওয়ে কনফিগারেশন যাচাই করে আবার চেষ্টা করুন।"
                    else -> "Could not get the direct payment gateway link from the server. Please verify the payment API/gateway configuration and try again."
                }
                _paymentCheckoutState.value = PaymentCheckoutState.Unavailable(
                    message = message,
                    vehicles = cleanVehicles,
                    periodMonths = periodMonths,
                    fallbackMonthlyUrl = if (didDetectMonthlyMismatch) apiOutcome.fallbackMonthlyUrl else null
                )
            }
        }
    }

    fun openWebPortalTab() {
        _mapViewMode.value = MapViewMode.WebPortal
        _selectedTab.value = DashboardTab.Map
    }

    fun onPermissionResult(granted: Boolean) {
        _hasLocationPermission.value = granted || locationTracker.hasLocationPermission()
        _permissionDeniedOnce.value = !_hasLocationPermission.value
        if (_hasLocationPermission.value) {
            _isGpsTrackingEnabled.value = true
            _gpsRetryTrigger.value += 1
        }
    }

    fun retryGpsTracking() {
        _hasLocationPermission.value = locationTracker.hasLocationPermission()
        _gpsRetryTrigger.value += 1
    }

    fun toggleGpsTracking() {
        _isGpsTrackingEnabled.value = !_isGpsTrackingEnabled.value
    }

    fun setAutoSyncGps(enabled: Boolean) {
        _autoSyncGps.value = enabled
        val uid = firebaseAuth?.currentUser?.uid ?: return
        viewModelScope.launch {
            val result = firebaseRepository.saveTrackerConfig(
                userId = uid,
                gatewayUrl = preferences.value.gatewayUrl,
                autoSyncGps = enabled
            )
            result.onFailure { err ->
                _snackbarEvents.emit(
                    err.localizedMessage ?: if (isBanglaMode()) "ক্লাউড সিঙ্ক পছন্দ আপডেট করা যায়নি" else "Failed to update cloud sync preference"
                )
            }
        }
    }

    fun saveGpsCheckpoint(label: String, savedMessage: String) {
        val activeState = deviceTelemetry.value as? DeviceTelemetryState.Active ?: return
        if (_isSavingGpsLog.value) return
        _isSavingGpsLog.value = true
        viewModelScope.launch {
            val effectiveLabel = label.trim().ifEmpty {
                val timeStr = SimpleDateFormat("MMM dd HH:mm", Locale.getDefault()).format(Date())
                "VIP GPS $timeStr"
            }
            val bangla = isBanglaMode()
            val speakBangla = monitorCoordinator.shouldSpeakBangla(preferences.value)
            val checkpointTitle = if (bangla) "ভিআইপি জিপিএস • চেকপয়েন্ট সেভ হয়েছে" else "VIP GPS • Checkpoint Saved"
            val checkpointSpoken = if (speakBangla) {
                "আপনার ডিভাইসের জিপিএস লোকেশন সফলভাবে সেভ করা হয়েছে।"
            } else {
                "Your device GPS checkpoint has been saved."
            }
            val uid = firebaseAuth?.currentUser?.uid
            if (uid != null) {
                val result = firebaseRepository.addGpsLog(
                    userId = uid,
                    label = effectiveLabel,
                    telemetry = activeState
                )
                _isSavingGpsLog.value = false
                result.onSuccess {
                    monitorCoordinator.announceActionNotification(
                        title = checkpointTitle,
                        body = savedMessage,
                        spokenBangla = checkpointSpoken,
                        prefs = preferences.value
                    )
                    _snackbarEvents.emit(savedMessage)
                }.onFailure { err ->
                    _snackbarEvents.emit(
                        err.localizedMessage ?: if (bangla) "জিপিএস চেকপয়েন্ট সেভ করা যায়নি" else "Failed to save GPS checkpoint"
                    )
                }
            } else {
                repository.addLocalGpsLog(label = effectiveLabel, telemetry = activeState)
                _isSavingGpsLog.value = false
                monitorCoordinator.announceActionNotification(
                    title = checkpointTitle,
                    body = savedMessage,
                    spokenBangla = checkpointSpoken,
                    prefs = preferences.value
                )
                _snackbarEvents.emit(savedMessage)
            }
        }
    }

    fun deleteGpsLog(logId: String, deletedMessage: String) {
        val bangla = isBanglaMode()
        viewModelScope.launch {
            val uid = firebaseAuth?.currentUser?.uid
            if (uid != null) {
                val result = firebaseRepository.deleteGpsLog(uid, logId)
                result.onSuccess {
                    _snackbarEvents.emit(deletedMessage)
                }.onFailure { err ->
                    _snackbarEvents.emit(
                        err.localizedMessage ?: if (bangla) "চেকপয়েন্ট মুছে ফেলা যায়নি" else "Failed to delete checkpoint"
                    )
                }
            } else {
                repository.deleteLocalGpsLog(logId)
                _snackbarEvents.emit(deletedMessage)
            }
        }
    }

    fun updateWebStatus(transform: (WebViewStatus) -> WebViewStatus) {
        _webViewStatus.value = transform(_webViewStatus.value)
    }

    fun openPrimaryPortal() {
        _mapViewMode.value = MapViewMode.WebPortal
        _selectedTab.value = DashboardTab.Map
        viewModelScope.launch {
            repository.setActivePortalUrl(PRIMARY_PORTAL_URL)
            _webCommands.emit(WebViewCommand.LoadUrl(PRIMARY_PORTAL_URL))
        }
    }

    fun openBookmark(bookmark: PortalBookmark) {
        _mapViewMode.value = MapViewMode.WebPortal
        _selectedTab.value = DashboardTab.Map
        viewModelScope.launch {
            repository.setActivePortalUrl(bookmark.url)
            _webCommands.emit(WebViewCommand.LoadUrl(bookmark.url))
        }
    }

    fun addBookmark(name: String, url: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val localSaved = repository.addBookmark(name, url)
            if (!localSaved) {
                onResult(false)
                return@launch
            }
            firebaseAuth?.currentUser?.uid?.let { uid ->
                val cloudResult = firebaseRepository.addBookmark(uid, name, url)
                cloudResult.onFailure { err ->
                    _snackbarEvents.emit(
                        err.localizedMessage ?: if (isBanglaMode()) "লোকালে সেভ হয়েছে; ক্লাউড সিঙ্ক ব্যর্থ" else "Saved locally; cloud sync failed"
                    )
                }
            }
            onResult(true)
        }
    }

    fun syncCloudNow() {
        val bangla = isBanglaMode()
        val uid = firebaseAuth?.currentUser?.uid
        if (uid == null) {
            _snackbarEvents.tryEmit(
                if (bangla) "প্রথমে গুগল ক্লাউড সিঙ্ক সংযুক্ত করুন"
                else "Connect Google Cloud Sync first"
            )
            return
        }
        viewModelScope.launch {
            val snapshotPrefs = runCatching { repository.preferencesFlow.first() }.getOrDefault(preferences.value)
            firebaseRepository.prewarmUserCache(uid)
            val result = firebaseRepository.syncFullBackup(uid, snapshotPrefs, _autoSyncGps.value)
            result.onSuccess {
                val sig = computeCloudSyncSignature(snapshotPrefs, _autoSyncGps.value)
                withContext(Dispatchers.IO) { startupCache.saveLastCloudSyncSignature(uid, sig) }
                _snackbarEvents.emit(
                    if (bangla) "ক্লাউড ব্যাকআপ সফলভাবে সিঙ্ক হয়েছে"
                    else "Cloud backup synced successfully"
                )
            }.onFailure { err ->
                _snackbarEvents.emit(
                    err.localizedMessage ?: if (bangla) "ক্লাউড সিঙ্ক ব্যর্থ হয়েছে" else "Cloud sync failed"
                )
            }
        }
    }

    private fun computeCloudSyncSignature(prefs: PortalPreferences, autoSyncGps: Boolean): String {
        val bms = prefs.bookmarks.filterNot { it.isPrimary }.joinToString(",") { "${it.name}|${it.url}" }
        val rules = prefs.vehicleAlertRules.entries.sortedBy { it.key }.joinToString(",") { (id, r) ->
            "$id:${r.notificationsEnabled}:${r.speedLimitKmh}:${r.engineOnOffAlert}:${r.parkingModeEnabled}"
        }
        val ovs = prefs.vehicleOverrides.entries.sortedBy { it.key }.joinToString(",") { (id, o) ->
            "$id:${o.customName}:${o.iconTypeKey}:${o.customOdometerKm}"
        }
        return "${prefs.gatewayUrl}|$autoSyncGps|${prefs.themeMode}|${prefs.appLanguage}|${prefs.distanceUnit}|${prefs.billingCurrency}|${prefs.pushAlertsEnabled}|${prefs.idleAlertsEnabled}|${prefs.overspeedWarningEnabled}|${prefs.voiceAlertsEnabled}|${prefs.voiceVolume}|${prefs.voiceLanguage}|$bms|$rules|$ovs"
            .hashCode()
            .toString()
    }

    fun resetCloudSyncState() {
        initialCloudSyncDoneForUid = null
        syncPrefsToCloudJob?.cancel()
        firebaseRepository.resetSyncStatus()
    }

    private fun schedulePrefsCloudSync() {
        if (isApplyingCloudConfig) return
        val uid = firebaseAuth?.currentUser?.uid ?: return
        syncPrefsToCloudJob?.cancel()
        syncPrefsToCloudJob = viewModelScope.launch {
            delay(350L)
            val snapshot = runCatching { repository.preferencesFlow.first() }.getOrDefault(preferences.value)
            firebaseRepository.saveTrackerConfig(
                userId = uid,
                gatewayUrl = snapshot.gatewayUrl,
                autoSyncGps = _autoSyncGps.value,
                prefs = snapshot
            )
        }
    }

    fun removeBookmark(bookmarkId: String) {
        viewModelScope.launch {
            val removedUrl = repository.removeBookmark(bookmarkId)
            firebaseAuth?.currentUser?.uid?.let { uid ->
                firebaseRepository.removeBookmark(uid, bookmarkId, bookmarkUrl = removedUrl)
            }
        }
    }

    fun setDesktopMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDesktopMode(enabled)
        }
    }

    fun setPersistentCookies(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPersistentCookies(enabled)
        }
    }

    fun setFullscreenPortal(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFullscreenPortal(enabled)
        }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            repository.setKeepScreenOn(enabled)
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
            schedulePrefsCloudSync()
        }
    }

    fun setAppLanguage(language: String) {
        viewModelScope.launch {
            repository.setAppLanguage(language)
            val updated = runCatching {
                repository.preferencesFlow.first { it.appLanguage == language }
            }.getOrElse { preferences.value.copy(appLanguage = language) }
            if (_sessionMode.value is AppSessionMode.Authenticated) {
                FleetMonitorService.sync(app, updated)
            }
            schedulePrefsCloudSync()
        }
    }

    fun setDistanceUnit(unit: String) {
        viewModelScope.launch {
            repository.setDistanceUnit(unit)
            schedulePrefsCloudSync()
        }
    }

    fun setBillingCurrency(currency: String) {
        viewModelScope.launch {
            repository.setBillingCurrency(currency)
            schedulePrefsCloudSync()
        }
    }

    fun setPushAlertsEnabled(enabled: Boolean) {
        monitorCoordinator.setBackgroundPaused(false)
        monitorCoordinator.setPushAlertsEnabledImmediate(enabled)
        viewModelScope.launch {
            repository.setPushAlertsEnabled(enabled)
            val updated = runCatching {
                repository.preferencesFlow.first { it.pushAlertsEnabled == enabled }
            }.getOrElse { monitorCoordinator.currentPreferences() }
            FleetMonitorService.sync(app, updated)
            schedulePrefsCloudSync()
        }
    }

    fun setIdleAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setIdleAlertsEnabled(enabled)
            schedulePrefsCloudSync()
        }
    }

    fun setOverspeedWarningEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setOverspeedWarningEnabled(enabled)
            schedulePrefsCloudSync()
        }
    }

    fun setAlarmSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAlarmSoundEnabled(enabled)
            schedulePrefsCloudSync()
        }
    }

    fun setVibrateOnTapEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setVibrateOnTapEnabled(enabled)
        }
    }

    fun setUse24HourFormat(enabled: Boolean) {
        viewModelScope.launch {
            repository.setUse24HourFormat(enabled)
        }
    }

    fun setDefaultFuelPrice(pricePerLitre: Double?) {
        val bangla = isBanglaMode()
        viewModelScope.launch {
            repository.setDefaultFuelPrice(pricePerLitre)
            _snackbarEvents.emit(
                if (pricePerLitre != null && pricePerLitre > 0.0) {
                    if (bangla) "ডিফল্ট জ্বালানি মূল্য সেভ হয়েছে: ${"%.1f".format(pricePerLitre)} / লি."
                    else "Default fuel price saved: ${"%.1f".format(pricePerLitre)} / L"
                } else {
                    if (bangla) "ডিফল্ট জ্বালানি মূল্য মুছে ফেলা হয়েছে"
                    else "Default fuel price cleared"
                }
            )
        }
    }

    fun setDefaultKmPerLitre(kmPerLitre: Double?) {
        val bangla = isBanglaMode()
        viewModelScope.launch {
            repository.setDefaultKmPerLitre(kmPerLitre)
            _snackbarEvents.emit(
                if (kmPerLitre != null && kmPerLitre > 0.0) {
                    if (bangla) "ডিফল্ট মাইলেজ সেভ হয়েছে: ${"%.1f".format(kmPerLitre)} km/L"
                    else "Default mileage saved: ${"%.1f".format(kmPerLitre)} km/L"
                } else {
                    if (bangla) "ডিফল্ট মাইলেজ মুছে ফেলা হয়েছে"
                    else "Default mileage cleared"
                }
            )
        }
    }

    fun setVehicleFuelSettings(
        vehicle: FleetVehicle,
        pricePerLitre: Double?,
        kmPerLitre: Double?
    ) {
        val cleanPrice = pricePerLitre?.takeIf { it > 0.0 }
        val cleanKmPerL = kmPerLitre?.takeIf { it > 0.0 }
        val bangla = isBanglaMode()
        viewModelScope.launch {
            repository.saveVehicleOverride(vehicle.id) { current ->
                (current ?: VehicleCustomOverride()).copy(
                    fuelPricePerLitre = cleanPrice,
                    kmPerLitre = cleanKmPerL
                )
            }
            _snackbarEvents.emit(
                if (bangla) "${vehicle.name} এর জ্বালানি সেটিংস সেভ হয়েছে"
                else "Fuel settings saved for ${vehicle.name}"
            )
        }
    }

    fun setDefaultFuelSettings(
        pricePerLitre: Double?,
        kmPerLitre: Double?
    ) {
        val cleanPrice = pricePerLitre?.takeIf { it > 0.0 }
        val cleanKmPerL = kmPerLitre?.takeIf { it > 0.0 }
        val bangla = isBanglaMode()
        viewModelScope.launch {
            repository.setDefaultFuelPrice(cleanPrice)
            repository.setDefaultKmPerLitre(cleanKmPerL)
            _snackbarEvents.emit(
                if (cleanPrice != null || cleanKmPerL != null) {
                    if (bangla) "ডিফল্ট জ্বালানি সেটিংস সেভ হয়েছে" else "Default fuel settings saved"
                } else {
                    if (bangla) "ডিফল্ট জ্বালানি সেটিংস মুছে ফেলা হয়েছে" else "Default fuel settings cleared"
                }
            )
        }
    }

    fun setVoiceAlertsEnabled(enabled: Boolean) {
        voiceToggleJob?.cancel()
        monitorCoordinator.setBackgroundPaused(false)
        monitorCoordinator.setVoiceAlertsEnabledImmediate(enabled)
        voiceToggleJob = viewModelScope.launch {
            repository.setVoiceAlertsEnabled(enabled)
            val updated = runCatching {
                repository.preferencesFlow.first { it.voiceAlertsEnabled == enabled }
            }.getOrElse { monitorCoordinator.currentPreferences() }
            FleetMonitorService.sync(app, updated)
            schedulePrefsCloudSync()
            if (enabled && monitorCoordinator.currentPreferences().voiceAlertsEnabled) {
                val focusedVehicle = focusedVehicleId.value?.let { targetId ->
                    vehicles.value.firstOrNull { it.id == targetId }
                }
                monitorCoordinator.testVoiceAlert(updated, preferredVehicle = focusedVehicle)
            }
        }
    }

    fun setVoiceVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        monitorCoordinator.setVoiceVolumeImmediate(clamped)
        viewModelScope.launch {
            repository.setVoiceVolume(clamped)
            schedulePrefsCloudSync()
        }
    }

    fun setVoiceLanguage(language: String) {
        monitorCoordinator.setVoiceLanguageImmediate(language)
        viewModelScope.launch {
            repository.setVoiceLanguage(language)
            schedulePrefsCloudSync()
        }
    }

    fun replayNotificationHistoryItem(item: NotificationHistoryItem) {
        viewModelScope.launch {
            monitorCoordinator.replayNotificationHistoryItem(item)
        }
    }

    fun retryPendingNotifications() {
        viewModelScope.launch {
            val count = monitorCoordinator.retryPendingNotifications()
            val isBangla = isBanglaMode()
            val msg = if (count > 0) {
                if (isBangla) "$count টি পেন্ডিং অ্যালার্ট পুনরায় পাঠানো হয়েছে"
                else "Retried $count pending alerts"
            } else {
                if (isBangla) "পুনরায় পাঠানোর মতো কোনো অ্যালার্ট নেই"
                else "No pending failed alerts to retry"
            }
            _snackbarEvents.emit(msg)
        }
    }

    fun clearNotificationHistory() {
        viewModelScope.launch {
            monitorCoordinator.clearNotificationHistory()
            val msg = if (isBanglaMode()) {
                "নোটিফিকেশন হিস্ট্রি মুছে ফেলা হয়েছে"
            } else {
                "Notification history cleared"
            }
            _snackbarEvents.emit(msg)
        }
    }

    fun syncBackgroundMonitorService() {
        viewModelScope.launch {
            val prefs = runCatching { repository.preferencesFlow.first() }.getOrDefault(preferences.value)
            FleetMonitorService.sync(app, prefs)
        }
    }

    fun testVoiceAlert() {
        monitorCoordinator.testVoiceAlert(preferences.value)
    }

    fun dismissVoiceBanner() {
        monitorCoordinator.dismissVoiceBanner()
    }

    fun announceVehicle(vehicle: FleetVehicle) {
        monitorCoordinator.announceVehicle(vehicle, preferences.value)
    }

    private fun isBanglaMode(): Boolean = preferences.value.appLanguage.contains("বাংলা")

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAppLockEnabled(enabled)
        }
    }

    fun clearCacheAndCookies(clearedMessage: String) {
        viewModelScope.launch(vmExceptionHandler) {
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
                com.example.ui.components.BannerBitmapCache.trimMemory()
                com.example.ui.components.CustomVehicleIconCache.trimMemory()
                com.example.ui.screens.CarMapSpriteCache.trimMemory()
            }
            _webCommands.emit(WebViewCommand.ClearCacheAndCookies)
            _snackbarEvents.emit(clearedMessage)
        }
    }

    fun showMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    fun refreshDiagnostics() {
        AppTelemetryMonitor.refreshSnapshot()
    }

    fun clearCrashLogs() {
        AppTelemetryMonitor.clearCrashLogs(app)
        _snackbarEvents.tryEmit(
            if (isBanglaMode()) "ক্র্যাশ ও ডায়াগনস্টিক লগ মুছে ফেলা হয়েছে"
            else "Crash & diagnostic logs cleared"
        )
    }

    fun buildDiagnosticsReportText(): String {
        return AppTelemetryMonitor.buildDiagnosticsReportText(app)
    }

    fun changeAccountPassword(
        currentPassword: String,
        newPassword: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val bangla = isBanglaMode()
        val prefs = preferences.value
        val session = _sessionMode.value as? AppSessionMode.Authenticated
        if (session == null || session.apiHash.isBlank()) {
            onResult(
                false,
                if (bangla) "প্রথমে আপনার অ্যাকাউন্টে লগইন করুন।"
                else "Please sign in to your account first."
            )
            return
        }
        val cleanNew = newPassword.trim()
        if (cleanNew.length < 6) {
            onResult(
                false,
                if (bangla) "নতুন পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।"
                else "New password must be at least 6 characters."
            )
            return
        }
        val effectiveCurrent = currentPassword.ifBlank { resolveSessionPassword(prefs, session.gatewayUrl) }
        val accountId = prefs.savedEmail.trim()

        viewModelScope.launch {
            val result = apiClient.changePassword(
                gatewayUrl = session.gatewayUrl,
                apiHash = session.apiHash,
                identifier = accountId,
                currentPassword = effectiveCurrent,
                newPassword = cleanNew
            )
            result.onSuccess { serverMsg ->
                sessionPasswordInMemory = cleanNew
                if (accountId.isNotBlank()) {
                    withContext(Dispatchers.IO) {
                        startupCache.updateSavedAccountPassword(
                            gatewayUrl = session.gatewayUrl,
                            email = accountId,
                            newPassword = cleanNew
                        )
                    }
                    repository.updateSavedAccountPassword(
                        gatewayUrl = session.gatewayUrl,
                        email = accountId,
                        newPassword = cleanNew
                    )
                    // Quietly refresh hash if server rotated token on password update
                    val refreshHash = runCatching {
                        apiClient.login(session.gatewayUrl, accountId, cleanNew).getOrNull()
                    }.getOrNull()
                    if (!refreshHash.isNullOrBlank() && refreshHash != session.apiHash) {
                        withContext(Dispatchers.IO) {
                            startupCache.saveSessionSnapshot(
                                gatewayUrl = session.gatewayUrl,
                                email = accountId,
                                rememberMe = prefs.rememberMe,
                                apiHash = refreshHash,
                                password = cleanNew
                            )
                        }
                        repository.saveAuthSession(
                            gatewayUrl = session.gatewayUrl,
                            email = accountId,
                            rememberMe = prefs.rememberMe,
                            apiHash = refreshHash,
                            password = cleanNew
                        )
                        monitorCoordinator.setActiveSession(session.gatewayUrl, refreshHash)
                        _sessionMode.value = AppSessionMode.Authenticated(
                            apiHash = refreshHash,
                            gatewayUrl = session.gatewayUrl
                        )
                    }
                }
                val successText = if (bangla) {
                    "পাসওয়ার্ড সফলভাবে পরিবর্তন হয়েছে।"
                } else {
                    serverMsg.ifBlank { "Password updated successfully." }
                }
                _snackbarEvents.emit(successText)
                onResult(true, successText)
            }.onFailure { err ->
                val errorText = err.message ?: if (bangla) {
                    "পাসওয়ার্ড পরিবর্তন করা যায়নি। নিচের সিকিউরিটি পোর্টাল দিয়ে চেষ্টা করুন।"
                } else {
                    "Could not update password. Try Security Portal below."
                }
                onResult(false, errorText)
            }
        }
    }

    fun verifyAdminPin(pin: String): Boolean {
        val prefs = preferences.value
        if (!prefs.hasAdminPin) return false
        return PortalPreferencesRepository.verifyAdminPin(
            pin = pin,
            salt = prefs.adminPinSalt,
            expectedHash = prefs.adminPinHash
        )
    }

    fun setAdminPin(
        newPin: String,
        currentPin: String? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        val bangla = isBanglaMode()
        val prefs = preferences.value
        val cleanNew = newPin.trim()
        if (cleanNew.length < 4 || cleanNew.length > 12) {
            onResult(
                false,
                if (bangla) "অ্যাডমিন পিন ৪ থেকে ১২ অক্ষরের মধ্যে দিন।"
                else "Admin PIN must be 4 to 12 characters."
            )
            return
        }
        if (prefs.hasAdminPin) {
            val validCurrent = !currentPin.isNullOrBlank() &&
                PortalPreferencesRepository.verifyAdminPin(
                    pin = currentPin,
                    salt = prefs.adminPinSalt,
                    expectedHash = prefs.adminPinHash
                )
            if (!validCurrent) {
                onResult(
                    false,
                    if (bangla) "বর্তমান অ্যাডমিন পিন সঠিক নয়।"
                    else "Current Admin PIN is incorrect."
                )
                return
            }
        }
        viewModelScope.launch {
            val salt = PortalPreferencesRepository.generateAdminPinSalt()
            val hash = PortalPreferencesRepository.hashAdminPin(cleanNew, salt)
            repository.setAdminPinHash(salt, hash)
            val msg = if (bangla) "অ্যাডমিন পিন সফলভাবে সেট হয়েছে" else "Admin PIN saved"
            _snackbarEvents.emit(msg)
            onResult(true, msg)
        }
    }

    fun updateAdminSupportContactNumber(
        rawPhone: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val bangla = isBanglaMode()
        val normalized = normalizeSupportContactNumber(rawPhone)
        if (normalized == null) {
            onResult(
                false,
                if (bangla) "সঠিক সাপোর্ট মোবাইল নম্বর দিন (যেমন: 017XXXXXXXX)"
                else "Enter a valid support phone number (e.g. 017XXXXXXXX)"
            )
            return
        }
        val (displayLocal, _) = normalized
        viewModelScope.launch {
            repository.setSupportContactNumber(displayLocal)
            val msg = if (bangla) {
                "সাপোর্ট যোগাযোগ নম্বর আপডেট হয়েছে: $displayLocal"
            } else {
                "Support contact number updated to $displayLocal"
            }
            _snackbarEvents.emit(msg)
            onResult(true, msg)
        }
    }

    fun resetAdminSupportContactNumber(onResult: (Boolean, String) -> Unit) {
        val bangla = isBanglaMode()
        viewModelScope.launch {
            repository.setSupportContactNumber(null)
            val msg = if (bangla) {
                "ডিফল্ট সাপোর্ট নম্বর রিসেট হয়েছে ($DEFAULT_SUPPORT_CONTACT_LOCAL)"
            } else {
                "Support number reset to default ($DEFAULT_SUPPORT_CONTACT_LOCAL)"
            }
            _snackbarEvents.emit(msg)
            onResult(true, msg)
        }
    }

    fun updateAdminHeadline(
        rawText: String,
        enabled: Boolean,
        onResult: (Boolean, String) -> Unit
    ) {
        val bangla = isBanglaMode()
        val cleanText = rawText.trim().take(300)
        if (enabled && cleanText.isEmpty()) {
            onResult(
                false,
                if (bangla) "হেডলাইন চালু করতে আগে নোটিশ বা মেসেজ লিখুন।"
                else "Enter a notice message before publishing the headline."
            )
            return
        }
        val effectiveEnabled = enabled && cleanText.isNotEmpty()
        viewModelScope.launch {
            repository.setAdminHeadline(cleanText, effectiveEnabled)
            val signedInUser = firebaseAuth?.currentUser
            if (signedInUser != null) {
                val cloudRes = firebaseRepository.saveGlobalNotice(cleanText, effectiveEnabled)
                if (cloudRes.isSuccess) {
                    val msg = if (effectiveEnabled) {
                        if (bangla) "হেডলাইন প্রকাশিত হয়েছে — সকল ইউজার দেখতে পাবে"
                        else "Headline published — visible across all users"
                    } else {
                        if (bangla) "হেডলাইন বন্ধ করা হয়েছে — সকল ইউজার থেকে সরানো হয়েছে"
                        else "Headline hidden across all users"
                    }
                    _snackbarEvents.emit(msg)
                    onResult(true, msg)
                } else {
                    val err = cloudRes.exceptionOrNull()
                    val isPermDenied = (err as? FirebaseFirestoreException)?.code ==
                        FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                        err?.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true
                    val errDetail = err?.localizedMessage?.take(80).orEmpty()
                    val msg = if (isPermDenied) {
                        if (bangla) {
                            "এই ডিভাইসে সেভ হয়েছে। ক্লাউডে সব ইউজারের জন্য আপডেট করতে প্রথম মালিকের Google অ্যাকাউন্ট দিয়ে সাইন-ইন করুন।"
                        } else {
                            "Saved on this device. Sign in with the primary owner's Google account to broadcast globally."
                        }
                    } else if (bangla) {
                        "এই ডিভাইসে সেভ হয়েছে, তবে ক্লাউডে সিঙ্ক হয়নি${if (errDetail.isNotBlank()) ": $errDetail" else ""}"
                    } else {
                        "Saved locally, but cloud broadcast failed${if (errDetail.isNotBlank()) ": $errDetail" else ""}"
                    }
                    _snackbarEvents.emit(msg)
                    onResult(false, msg)
                }
            } else {
                val msg = if (effectiveEnabled) {
                    if (bangla) "এই ডিভাইসে সেভ হয়েছে। সব ইউজারের আইডিতে দেখাতে Google সাইন-ইন করুন।"
                    else "Saved on this device. Sign in with Google to broadcast to all users."
                } else {
                    if (bangla) "হেডলাইন বন্ধ করা হয়েছে।" else "Headline hidden."
                }
                _snackbarEvents.emit(msg)
                onResult(true, msg)
            }
        }
    }

    fun clearAdminHeadline(onResult: (Boolean, String) -> Unit) {
        updateAdminHeadline(rawText = "", enabled = false, onResult = onResult)
    }

    fun updateOwnerSliderImages(
        rawSlides: List<String>,
        onResult: (Boolean, String) -> Unit
    ) {
        val bangla = isBanglaMode()
        val normalized = normalizeCustomSliderSlots(rawSlides)
        val invalidSlot = normalized.indexOfFirst { !isValidSliderImageSource(it) }
        if (invalidSlot >= 0) {
            val msg = if (bangla) {
                "স্লাইড ${invalidSlot + 1}-এ সঠিক ছবি বা https:// লিংক দিন।"
            } else {
                "Slide ${invalidSlot + 1} must be a valid image or https:// URL."
            }
            onResult(false, msg)
            return
        }
        viewModelScope.launch {
            repository.setCustomSliderImages(normalized)
            val hasCustom = normalized.any { it.isNotEmpty() }
            val signedInUser = firebaseAuth?.currentUser
            if (signedInUser != null) {
                val cloudRes = firebaseRepository.saveGlobalSliderImages(normalized)
                if (cloudRes.isSuccess) {
                    val msg = if (hasCustom) {
                        if (bangla) "স্লাইডার ছবি আপডেট হয়েছে — সকল ইউজার দেখতে পাবে"
                        else "Slider images updated — visible across all users"
                    } else {
                        if (bangla) "ডিফল্ট স্লাইডার চালু হয়েছে — সকল ইউজারে সিঙ্ক হয়েছে"
                        else "Default slider restored across all users"
                    }
                    _snackbarEvents.emit(msg)
                    onResult(true, msg)
                } else {
                    val err = cloudRes.exceptionOrNull()
                    val isPermDenied = (err as? FirebaseFirestoreException)?.code ==
                        FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                        err?.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true
                    val errDetail = err?.localizedMessage?.take(80).orEmpty()
                    val msg = if (isPermDenied) {
                        if (bangla) {
                            "এই ডিভাইসে সেভ হয়েছে। ক্লাউডে সব ইউজারের জন্য আপডেট করতে প্রথম মালিকের Google অ্যাকাউন্ট দিয়ে সাইন-ইন করুন।"
                        } else {
                            "Saved on this device. Sign in with the primary owner's Google account to sync globally."
                        }
                    } else if (bangla) {
                        "এই ডিভাইসে সেভ হয়েছে, তবে ক্লাউডে সিঙ্ক হয়নি${if (errDetail.isNotBlank()) ": $errDetail" else ""}"
                    } else {
                        "Saved locally, but cloud sync failed${if (errDetail.isNotBlank()) ": $errDetail" else ""}"
                    }
                    _snackbarEvents.emit(msg)
                    onResult(false, msg)
                }
            } else {
                val msg = if (hasCustom) {
                    if (bangla) "এই ডিভাইসে সেভ হয়েছে। সকল ইউজারের আইডিতে দেখাতে Google সাইন-ইন করুন।"
                    else "Saved on this device. Sign in with Google to sync slider images to all users."
                } else {
                    if (bangla) "ডিফল্ট স্লাইডার চালু হয়েছে।" else "Default slider restored."
                }
                _snackbarEvents.emit(msg)
                onResult(true, msg)
            }
        }
    }

    fun resetOwnerSliderImages(onResult: (Boolean, String) -> Unit) {
        updateOwnerSliderImages(rawSlides = defaultCustomSliderSlots(), onResult = onResult)
    }

    override fun onCleared() {
        pollingJob?.cancel()
        weeklyHistoryJob?.cancel()
        dashboardSummaryJob?.cancel()
        // Keep FleetMonitorCoordinator & FleetMonitorService alive outside the app
        monitorCoordinator.updateUiVisibility(foreground = false, liveTracking = false)
        networkMonitor.unregister()
        super.onCleared()
    }

    private companion object {
        const val TAG = "MoveOnViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
