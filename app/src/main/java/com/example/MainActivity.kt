package com.example

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AppTelemetryMonitor
import com.example.data.DashboardTab
import com.example.data.DeviceLocationTracker
import com.example.data.FirebaseTrackerRepository
import com.example.data.FleetVehicle
import com.example.data.MapViewMode
import com.example.data.NetworkStatusMonitor
import com.example.data.PortalPreferencesRepository
import com.example.data.VehicleFilter
import com.example.ui.AppSessionMode
import com.example.ui.MoveOnViewModel
import com.example.ui.PaymentCheckoutState
import com.example.ui.PlaybackUiState
import com.example.ui.screens.AlertRulesScreen
import com.example.ui.screens.AlertsTabScreen
import com.example.ui.screens.BookmarksSettingsScreen
import com.example.ui.screens.DeviceGpsScreen
import com.example.ui.screens.EngineOnOffReportScreen
import com.example.ui.screens.ExpiredVehiclesReminderDialog
import com.example.ui.screens.GeofencesScreen
import com.example.ui.screens.HomeTabScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MapTabScreen
import com.example.ui.screens.PaymentCheckoutDialog
import com.example.ui.screens.PlaybackMapScreen
import com.example.ui.screens.RenewalBillingDialog
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.VehicleDetailDialog
import com.example.ui.screens.VehicleSupportSheet
import com.example.ui.screens.VehiclesScreen
import com.example.ui.screens.onGoogleSignInClicked
import com.example.ui.screens.signOutFromGoogle
import com.example.ui.theme.AppIcons
import com.example.ui.theme.MoveOnGpsTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }
        setContent {
            MoveOnGpsTheme {
                AppContent(
                    onKeepScreenOnChanged = { keepOn ->
                        runCatching {
                            if (keepOn) {
                                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            } else {
                                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            }
                        }
                    }
                )
            }
        }
    }
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppContent(
    onKeepScreenOnChanged: (Boolean) -> Unit,
    auth: FirebaseAuth? = null
) {
    val context = LocalContext.current
    val resolvedAuth = remember(context, auth) {
        auth ?: runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            Firebase.auth
        }.getOrNull()
    }
    val currentUser by remember(resolvedAuth) {
        resolvedAuth?.authStateFlow() ?: kotlinx.coroutines.flow.flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = resolvedAuth?.currentUser)

    val viewModel: MoveOnViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val activeAuth = resolvedAuth ?: runCatching {
                    if (FirebaseApp.getApps(app).isEmpty()) {
                        FirebaseApp.initializeApp(app)
                    }
                    Firebase.auth
                }.getOrNull()
                val db = MoveOnApplication.initFirebaseFastStack(app)
                MoveOnViewModel(
                    app = app,
                    firebaseRepository = FirebaseTrackerRepository(db, activeAuth),
                    repository = PortalPreferencesRepository(app),
                    locationTracker = DeviceLocationTracker(app),
                    networkMonitor = NetworkStatusMonitor(app),
                    firebaseAuth = activeAuth
                )
            }
        }
    )
    MoveOnGpsApp(
        googleEmail = currentUser?.email,
        onKeepScreenOnChanged = onKeepScreenOnChanged,
        viewModel = viewModel
    )
}

private data class FleetNavItem(
    val tab: DashboardTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val fleetNavItems = listOf(
    FleetNavItem(
        tab = DashboardTab.Home,
        labelRes = R.string.nav_home,
        selectedIcon = AppIcons.Dashboard,
        unselectedIcon = AppIcons.DashboardOutlined,
        testTag = "nav_home"
    ),
    FleetNavItem(
        tab = DashboardTab.Map,
        labelRes = R.string.nav_map,
        selectedIcon = AppIcons.Map,
        unselectedIcon = AppIcons.MapOutlined,
        testTag = "nav_map"
    ),
    FleetNavItem(
        tab = DashboardTab.Vehicles,
        labelRes = R.string.nav_vehicles,
        selectedIcon = AppIcons.DirectionsCar,
        unselectedIcon = AppIcons.DirectionsCarOutlined,
        testTag = "nav_vehicles"
    ),
    FleetNavItem(
        tab = DashboardTab.Alerts,
        labelRes = R.string.nav_alerts,
        selectedIcon = Icons.Filled.Notifications,
        unselectedIcon = AppIcons.NotificationsOutlined,
        testTag = "nav_alerts"
    ),
    FleetNavItem(
        tab = DashboardTab.More,
        labelRes = R.string.nav_more,
        selectedIcon = AppIcons.MoreHoriz,
        unselectedIcon = AppIcons.MoreHoriz,
        testTag = "nav_more"
    )
)

@Composable
private fun localizedNavLabel(item: FleetNavItem, isBangla: Boolean): String {
    if (!isBangla) return stringResource(item.labelRes)
    return when (item.tab) {
        DashboardTab.Home -> "হোম"
        DashboardTab.Map -> "ম্যাপ"
        DashboardTab.Vehicles -> "গাড়ি"
        DashboardTab.Alerts -> "অ্যালার্ট"
        DashboardTab.More -> "আরও"
    }
}

@Composable
fun MoveOnGpsApp(
    googleEmail: String?,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    viewModel: MoveOnViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    val sessionMode by viewModel.sessionMode.collectAsStateWithLifecycle()
    val isSigningIn by viewModel.isSigningIn.collectAsStateWithLifecycle()
    val loginError by viewModel.loginError.collectAsStateWithLifecycle()
    val webPortalFallbackUrl by viewModel.webPortalFallbackUrl.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val mapViewMode by viewModel.mapViewMode.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()

    var showDeviceGpsOverlay by remember { mutableStateOf(false) }
    var showSetFuelPriceOverlay by remember { mutableStateOf(false) }
    var supportVehicle by remember { mutableStateOf<FleetVehicle?>(null) }
    var dismissedExpiredReminderSessionKey by rememberSaveable { mutableStateOf<String?>(null) }
    var showExpiredRenewalBillingSheet by rememberSaveable { mutableStateOf(false) }
    var notificationPermissionRequested by remember { mutableStateOf(false) }
    var appUnlocked by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(sessionMode) {
        if (sessionMode is AppSessionMode.LoginRequired) {
            dismissedExpiredReminderSessionKey = null
            showExpiredRenewalBillingSheet = false
        }
    }

    val appLockLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            appUnlocked = true
        }
    }

    LaunchedEffect(preferences.appLockEnabled) {
        if (!preferences.appLockEnabled) {
            appUnlocked = true
        }
    }

    LaunchedEffect(Unit) {
        AppTelemetryMonitor.markFirstFrameRendered()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel, context) {
        val hostWindow: Window? = (context as? Activity)?.window
        var metricsThread: android.os.HandlerThread? = null
        var metricsHandler: Handler? = null
        var metricsListenerAttached = false
        val frameMetricsListener = Window.OnFrameMetricsAvailableListener { _, frameMetrics, _ ->
            runCatching {
                val totalNs = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION)
                val diffMs = totalNs / 1_000_000L
                if (diffMs in 35L..999L) {
                    AppTelemetryMonitor.recordSlowFrame()
                }
            }
        }
        fun startJankMonitor() {
            if (!metricsListenerAttached && hostWindow != null) {
                runCatching {
                    val thread = metricsThread ?: android.os.HandlerThread("vipgps-frame-metrics").also {
                        it.start()
                        metricsThread = it
                        metricsHandler = Handler(it.looper)
                    }
                    val handler = metricsHandler ?: Handler(thread.looper).also { metricsHandler = it }
                    hostWindow.addOnFrameMetricsAvailableListener(frameMetricsListener, handler)
                    metricsListenerAttached = true
                }
            }
        }
        fun stopJankMonitor() {
            if (metricsListenerAttached && hostWindow != null) {
                metricsListenerAttached = false
                runCatching {
                    hostWindow.removeOnFrameMetricsAvailableListener(frameMetricsListener)
                }
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.setAppForeground(true)
                    startJankMonitor()
                }
                Lifecycle.Event.ON_STOP -> {
                    stopJankMonitor()
                    viewModel.setAppForeground(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            stopJankMonitor()
            runCatching { metricsThread?.quitSafely() }
            metricsThread = null
            metricsHandler = null
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.syncBackgroundMonitorService()
        }
    }

    LaunchedEffect(sessionMode) {
        if (sessionMode is AppSessionMode.Authenticated &&
            !notificationPermissionRequested &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            notificationPermissionRequested = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                runCatching {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    LaunchedEffect(preferences.keepScreenOn) {
        onKeepScreenOnChanged(preferences.keepScreenOn)
    }

    LaunchedEffect(viewModel.snackbarEvents) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (preferences.appLockEnabled && !appUnlocked) {
        val lockIsBangla = preferences.appLanguage.contains("বাংলা")
        val km = remember(context) {
            runCatching {
                context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            }.getOrNull()
        }
        val canPromptCredential = runCatching { km != null && km.isDeviceSecure }.getOrDefault(false)
        LaunchedEffect(canPromptCredential, lockIsBangla) {
            if (km != null && km.isDeviceSecure) {
                @Suppress("DEPRECATION")
                val intent = runCatching {
                    km.createConfirmDeviceCredentialIntent(
                        if (lockIsBangla) "ভিআইপি জিপিএস আনলক করুন" else "Unlock VIP GPS",
                        if (lockIsBangla) "অ্যাপে প্রবেশ করতে স্ক্রিন লক বা ফিঙ্গারপ্রিন্ট যাচাই করুন"
                        else "Confirm your screen lock or fingerprint to access VIP GPS"
                    )
                }.getOrNull()
                if (intent != null) {
                    runCatching { appLockLauncher.launch(intent) }.onFailure { appUnlocked = true }
                } else {
                    appUnlocked = true
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF131418)),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                color = Color(0xFF1E222B),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2B313F)),
                modifier = Modifier.padding(24.dp)
            ) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Fingerprint,
                        contentDescription = null,
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = if (lockIsBangla) "ভিআইপি জিপিএস লক করা আছে" else "VIP GPS Locked",
                        color = Color.White,
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium
                    )
                    androidx.compose.material3.Button(
                        onClick = {
                            if (km != null && km.isDeviceSecure) {
                                @Suppress("DEPRECATION")
                                val intent = runCatching {
                                    km.createConfirmDeviceCredentialIntent(
                                        if (lockIsBangla) "ভিআইপি জিপিএস আনলক করুন" else "Unlock VIP GPS",
                                        if (lockIsBangla) "অ্যাপে প্রবেশ করতে স্ক্রিন লক বা ফিঙ্গারপ্রিন্ট যাচাই করুন"
                                        else "Confirm your screen lock or fingerprint to access VIP GPS"
                                    )
                                }.getOrNull()
                                if (intent != null) {
                                    runCatching { appLockLauncher.launch(intent) }.onFailure { appUnlocked = true }
                                } else {
                                    appUnlocked = true
                                }
                            } else {
                                appUnlocked = true
                            }
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFEF4444),
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            if (canPromptCredential) {
                                if (lockIsBangla) "অ্যাপ আনলক করুন" else "Unlock App"
                            } else {
                                if (lockIsBangla) "চালিয়ে যান" else "Continue"
                            }
                        )
                    }
                }
            }
        }
        return
    }

    if (showDeviceGpsOverlay && (sessionMode is AppSessionMode.LoginRequired || sessionMode is AppSessionMode.Checking)) {
        val overlayIsBangla = preferences.appLanguage.contains("বাংলা")
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            DeviceGpsOverlayHost(
                viewModel = viewModel,
                isBangla = overlayIsBangla,
                onNavigateBack = { showDeviceGpsOverlay = false },
                modifier = Modifier.padding(innerPadding)
            )
        }
        return
    }

    when (val mode = sessionMode) {
        AppSessionMode.Checking -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF131417)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color(0xFFE52D27))
            }
        }

        AppSessionMode.LoginRequired -> {
            val loginIsBangla = preferences.appLanguage.contains("বাংলা")
            LoginScreen(
                initialGatewayUrl = preferences.gatewayUrl,
                initialEmail = preferences.savedEmail,
                initialRememberMe = preferences.rememberMe,
                savedAccounts = preferences.savedAccounts,
                savedPortals = preferences.bookmarks,
                isSigningIn = isSigningIn,
                loginError = loginError,
                webPortalFallbackUrl = webPortalFallbackUrl,
                isBangla = loginIsBangla,
                onClearError = viewModel::clearLoginError,
                onSignIn = viewModel::signIn,
                onStartDemo = viewModel::startDemoSession,
                onOpenWebPortal = viewModel::openWebPortalDirectly,
                onDeleteSavedAccount = viewModel::deleteSavedAccount,
                onOpenDeviceGps = { showDeviceGpsOverlay = true }
            )
        }

        is AppSessionMode.Authenticated,
        AppSessionMode.Demo,
        is AppSessionMode.WebPortalOnly -> {
            val isDemoMode = mode is AppSessionMode.Demo
            val isApiAuthenticated = mode is AppSessionMode.Authenticated || isDemoMode
            val isPortalFullscreen = !showDeviceGpsOverlay &&
                selectedTab == DashboardTab.Map &&
                (!isApiAuthenticated || mapViewMode == MapViewMode.WebPortal) &&
                preferences.fullscreenPortal

            val isDarkTheme = !preferences.themeMode.equals("Light", ignoreCase = true)
            val isBangla = preferences.appLanguage.contains("বাংলা")
            val isDarkTab = !showDeviceGpsOverlay && isDarkTheme &&
                (selectedTab == DashboardTab.Alerts || selectedTab == DashboardTab.More)
            val navBarContainer = if (isDarkTab) Color(0xFF161920) else Color.White
            val scaffoldContainer = if (isDarkTab) Color(0xFF131418) else Color(0xFFF4F7FC)

            val navColors = NavigationBarItemDefaults.colors(
                selectedIconColor = if (isDarkTab) Color(0xFFEF4444) else Color(0xFFD91E2A),
                selectedTextColor = if (isDarkTab) Color(0xFFEF4444) else Color(0xFFD91E2A),
                indicatorColor = if (isDarkTab) Color(0xFF281A1E) else Color(0xFFFDE8EA),
                unselectedIconColor = if (isDarkTab) Color(0xFF8E97A8) else Color(0xFF536B90),
                unselectedTextColor = if (isDarkTab) Color(0xFF8E97A8) else Color(0xFF536B90)
            )
            val railColors = NavigationRailItemDefaults.colors(
                selectedIconColor = if (isDarkTab) Color(0xFFEF4444) else Color(0xFFD91E2A),
                selectedTextColor = if (isDarkTab) Color(0xFFEF4444) else Color(0xFFD91E2A),
                indicatorColor = if (isDarkTab) Color(0xFF281A1E) else Color(0xFFFDE8EA),
                unselectedIconColor = if (isDarkTab) Color(0xFF8E97A8) else Color(0xFF536B90),
                unselectedTextColor = if (isDarkTab) Color(0xFF8E97A8) else Color(0xFF536B90)
            )

            MoveOnGpsTheme(darkTheme = isDarkTheme) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = scaffoldContainer,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!useNavigationRail && !isPortalFullscreen && !showDeviceGpsOverlay) {
                            NavigationBar(
                                containerColor = navBarContainer,
                                tonalElevation = 4.dp
                            ) {
                                fleetNavItems.forEach { item ->
                                    val selected = selectedTab == item.tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(item.tab) },
                                        colors = navColors,
                                        icon = {
                                            NavTabAlertIcon(
                                                item = item,
                                                selected = selected,
                                                viewModel = viewModel,
                                                isBangla = isBangla
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = localizedNavLabel(item, isBangla),
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                fontSize = 11.sp
                                            )
                                        },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavigationRail && !isPortalFullscreen && !showDeviceGpsOverlay) {
                            NavigationRail(
                                containerColor = navBarContainer,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .windowInsetsPadding(
                                        WindowInsets.safeDrawing.only(WindowInsetsSides.Start)
                                    )
                            ) {
                                fleetNavItems.forEach { item ->
                                    val selected = selectedTab == item.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(item.tab) },
                                        colors = railColors,
                                        icon = {
                                            NavTabAlertIcon(
                                                item = item,
                                                selected = selected,
                                                viewModel = viewModel,
                                                isBangla = isBangla
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = localizedNavLabel(item, isBangla),
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            if (isDemoMode) {
                                Surface(
                                    color = Color(0xFF0F172A),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("demo_mode_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isBangla) {
                                                "ডেমো মোড • লাইভ প্রিভিউ"
                                            } else {
                                                stringResource(R.string.demo_mode_badge)
                                            },
                                            color = Color(0xFF5EEAD4),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFE52D27),
                                            modifier = Modifier
                                                .clickable { viewModel.signOut() }
                                                .testTag("demo_exit_button")
                                        ) {
                                            Text(
                                                text = if (isBangla) "লগইন" else stringResource(R.string.demo_exit_to_login),
                                                color = Color.White,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            var hasMountedMapTab by rememberSaveable { mutableStateOf(false) }
                            if (selectedTab == DashboardTab.Map || mode is AppSessionMode.WebPortalOnly) {
                                hasMountedMapTab = true
                            }

                            // Defer WebView creation until Map/Portal tab is first visited, then keep it warm
                            if (hasMountedMapTab) {
                                Box(
                                    modifier = if (!showDeviceGpsOverlay && selectedTab == DashboardTab.Map) {
                                        Modifier.fillMaxSize()
                                    } else {
                                        Modifier.size(0.dp)
                                    }
                                ) {
                                    MapTabHost(
                                        isVisible = !showDeviceGpsOverlay && selectedTab == DashboardTab.Map,
                                        isApiAuthenticated = isApiAuthenticated,
                                        mapViewMode = mapViewMode,
                                        preferences = preferences,
                                        viewModel = viewModel,
                                        onOpenSupport = { vehicle -> supportVehicle = vehicle },
                                        onSwitchToDeviceGps = { showDeviceGpsOverlay = true }
                                    )
                                }
                            }

                            if (showDeviceGpsOverlay) {
                                DeviceGpsOverlayHost(
                                    viewModel = viewModel,
                                    isBangla = isBangla,
                                    onNavigateBack = { showDeviceGpsOverlay = false }
                                )
                            } else {
                                when (selectedTab) {
                                    DashboardTab.Home -> HomeTabHost(
                                        preferences = preferences,
                                        viewModel = viewModel,
                                        onOpenDeviceGps = { showDeviceGpsOverlay = true }
                                    )

                                    DashboardTab.Map -> Unit // Rendered above in persistent Box

                                    DashboardTab.Vehicles -> VehiclesTabHost(
                                        preferences = preferences,
                                        viewModel = viewModel,
                                        onSupport = { vehicle -> supportVehicle = vehicle },
                                        onOpenDeviceGps = { showDeviceGpsOverlay = true }
                                    )

                                    DashboardTab.Alerts -> AlertsTabHost(
                                        preferences = preferences,
                                        viewModel = viewModel
                                    )

                                    DashboardTab.More -> MoreTabHost(
                                        preferences = preferences,
                                        isApiAuthenticated = isApiAuthenticated,
                                        googleEmail = googleEmail,
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        viewModel = viewModel,
                                        onOpenDeviceGps = { showDeviceGpsOverlay = true },
                                        onOpenSetFuelPrice = { showSetFuelPriceOverlay = true },
                                        onOpenSupport = { vehicle -> supportVehicle = vehicle }
                                    )
                                }
                            }
                        }
                    }
                }
                }

                FleetOverlaysHost(
                    mode = mode,
                    isApiAuthenticated = isApiAuthenticated,
                    isBangla = isBangla,
                    isDarkTheme = isDarkTheme,
                    preferences = preferences,
                    showDeviceGpsOverlay = showDeviceGpsOverlay,
                    showSetFuelPriceOverlay = showSetFuelPriceOverlay,
                    onDismissSetFuelPrice = { showSetFuelPriceOverlay = false },
                    supportVehicle = supportVehicle,
                    onSetSupportVehicle = { supportVehicle = it },
                    dismissedExpiredReminderSessionKey = dismissedExpiredReminderSessionKey,
                    onDismissExpiredReminder = { dismissedExpiredReminderSessionKey = it },
                    showExpiredRenewalBillingSheet = showExpiredRenewalBillingSheet,
                    onSetShowExpiredRenewalBillingSheet = { showExpiredRenewalBillingSheet = it },
                    viewModel = viewModel
                )
            }
            } // end MoveOnGpsTheme
        }
    }
}

@Composable
private fun NavTabAlertIcon(
    item: FleetNavItem,
    selected: Boolean,
    viewModel: MoveOnViewModel,
    isBangla: Boolean
) {
    if (item.tab == DashboardTab.Alerts) {
        val alerts by viewModel.alerts.collectAsStateWithLifecycle()
        NavTabIcon(
            item = item,
            selected = selected,
            alertsCount = alerts.size,
            isBangla = isBangla
        )
    } else {
        NavTabIcon(
            item = item,
            selected = selected,
            alertsCount = 0,
            isBangla = isBangla
        )
    }
}

@Composable
private fun HomeTabHost(
    preferences: com.example.data.PortalPreferences,
    viewModel: MoveOnViewModel,
    onOpenDeviceGps: () -> Unit
) {
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val isLoadingFleet by viewModel.isLoadingFleet.collectAsStateWithLifecycle()
    val weeklyMileage by viewModel.weeklyMileage.collectAsStateWithLifecycle()
    val selectedVehicleWeeklyMileage by viewModel.selectedVehicleWeeklyMileage.collectAsStateWithLifecycle()
    val selectedDashboardVehicleId by viewModel.selectedDashboardVehicleId.collectAsStateWithLifecycle()
    val dashboardTodaySummary by viewModel.dashboardTodaySummary.collectAsStateWithLifecycle()
    val isLoadingDashboardSummary by viewModel.isLoadingDashboardSummary.collectAsStateWithLifecycle()
    val deviceMonthlyRates by viewModel.deviceMonthlyRates.collectAsStateWithLifecycle()
    val defaultMonthlyRate by viewModel.defaultMonthlyRate.collectAsStateWithLifecycle()

    HomeTabScreen(
        vehicles = vehicles,
        weeklyMileage = weeklyMileage,
        selectedVehicleWeeklyMileage = selectedVehicleWeeklyMileage,
        alertsCount = alerts.size,
        preferences = preferences,
        isLoadingFleet = isLoadingFleet,
        selectedDashboardVehicleId = selectedDashboardVehicleId,
        dashboardTodaySummary = dashboardTodaySummary,
        isLoadingTodaySummary = isLoadingDashboardSummary,
        onSelectDashboardVehicle = viewModel::selectDashboardVehicle,
        onRefreshFleet = viewModel::refreshFleet,
        onOpenAlerts = { viewModel.openAlertsReport(null) },
        onOpenAlertTopic = { topic -> viewModel.openAlertsReport(topic.name) },
        onOpenVehicles = { viewModel.selectTab(DashboardTab.Vehicles) },
        onOpenVehiclesWithFilter = viewModel::openVehiclesWithFilter,
        onOpenPlaybackForVehicle = { vehicle -> viewModel.openVehiclePlayback(vehicle) },
        onOpenFleetMap = {
            viewModel.setMapViewMode(MapViewMode.FleetMap)
            viewModel.selectTab(DashboardTab.Map)
        },
        onOpenWebPortal = viewModel::openWebPortalTab,
        onPayVehicle = { vehicle -> viewModel.openPayBillPlanSheet(vehicle) },
        onOpenPayBill = { viewModel.openBillingInPortal(null) },
        onPayVehicleWithPlan = viewModel::openBillingInPortal,
        onPayVehicles = { list -> viewModel.openBillingForVehicles(list, null) },
        onPayVehiclesWithPlan = viewModel::openBillingForVehicles,
        deviceMonthlyRates = deviceMonthlyRates,
        defaultMonthlyRate = defaultMonthlyRate,
        onRefreshMonthlyRates = viewModel::refreshDeviceMonthlyRates,
        onOpenMileageReports = { vehicle ->
            viewModel.openReportsScreen(
                vehicle = vehicle,
                initialSection = com.example.ui.ReportsSection.Mileage
            )
        },
        onOpenReportsHub = { vehicle ->
            viewModel.openReportsScreen(
                vehicle = vehicle,
                initialSection = com.example.ui.ReportsSection.Hub
            )
        },
        onOpenEngineOnOffReport = { vehicle -> viewModel.openEngineOnOffReport(vehicle) },
        onOpenEngineHoursReport = { vehicle ->
            viewModel.openReportsScreen(
                vehicle = vehicle,
                initialSection = com.example.ui.ReportsSection.EngineHours
            )
        },
        onOpenGeofences = viewModel::openGeofencesScreen,
        onOpenAlertRules = viewModel::openAlertRulesScreen,
        onOpenDeviceGps = onOpenDeviceGps,
        onNavigateBack = { viewModel.selectTab(DashboardTab.Vehicles) }
    )
}

@Composable
private fun VehiclesTabHost(
    preferences: com.example.data.PortalPreferences,
    viewModel: MoveOnViewModel,
    onSupport: (FleetVehicle) -> Unit,
    onOpenDeviceGps: () -> Unit
) {
    val allVehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val filteredVehicles by viewModel.filteredVehicles.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val isLoadingFleet by viewModel.isLoadingFleet.collectAsStateWithLifecycle()
    val fleetError by viewModel.fleetError.collectAsStateWithLifecycle()
    val lastFleetSyncMillis by viewModel.lastFleetSyncMillis.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val selectedVehicleDetail by viewModel.selectedVehicleDetail.collectAsStateWithLifecycle()

    VehiclesScreen(
        allVehicles = allVehicles,
        filteredVehicles = filteredVehicles,
        searchQuery = searchQuery,
        selectedFilter = selectedFilter,
        isLoading = isLoadingFleet,
        fleetError = fleetError,
        lastFleetSyncMillis = lastFleetSyncMillis,
        distanceUnit = preferences.distanceUnit,
        appLanguage = preferences.appLanguage,
        alertsCount = alerts.size,
        playbackState = playbackState,
        selectedVehicleDetail = selectedVehicleDetail,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onSelectFilter = viewModel::selectFilter,
        onRefresh = viewModel::refreshFleet,
        onResolveAddress = viewModel::ensureVehicleAddress,
        onLiveTrack = viewModel::liveTrackVehicle,
        onPlayback = { vehicle -> viewModel.openVehiclePlayback(vehicle) },
        onDismissPlayback = viewModel::dismissPlayback,
        onOpenVehicleDetail = viewModel::openVehicleDetails,
        onDismissVehicleDetail = viewModel::dismissVehicleDetails,
        onPayBill = { vehicle -> viewModel.openPayBillPlanSheet(vehicle) },
        onSupport = onSupport,
        onOpenAlerts = { viewModel.openAlertsReport(null) },
        onOpenWebPortal = viewModel::openWebPortalTab,
        onOpenDeviceGps = onOpenDeviceGps,
        onSignOut = viewModel::signOut
    )
}

@Composable
private fun AlertsTabHost(
    preferences: com.example.data.PortalPreferences,
    viewModel: MoveOnViewModel
) {
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val geofences by viewModel.geofences.collectAsStateWithLifecycle()
    val notificationHistory by viewModel.notificationHistory.collectAsStateWithLifecycle()
    val selectedAlertTopicName by viewModel.selectedAlertTopicName.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val isLoadingFleet by viewModel.isLoadingFleet.collectAsStateWithLifecycle()

    AlertsTabScreen(
        alerts = alerts,
        vehicles = vehicles,
        geofences = geofences,
        notificationHistory = notificationHistory,
        selectedTopicName = selectedAlertTopicName,
        onSelectTopicName = viewModel::selectAlertTopic,
        distanceUnit = preferences.distanceUnit,
        themeMode = preferences.themeMode,
        appLanguage = preferences.appLanguage,
        use24HourFormat = preferences.use24HourFormat,
        playbackState = playbackState,
        onRefresh = viewModel::refreshFleet,
        onFocusVehicleOnMap = viewModel::liveTrackVehicle,
        onRequestPlayback = { vehicle -> viewModel.openVehiclePlayback(vehicle) },
        onDismissPlayback = viewModel::dismissPlayback,
        onOpenWebPortal = viewModel::openWebPortalTab,
        onPayBill = { vehicle -> viewModel.openPayBillPlanSheet(vehicle) },
        onReplayHistoryItem = viewModel::replayNotificationHistoryItem,
        onRetryPendingNotifications = viewModel::retryPendingNotifications,
        onClearNotificationHistory = viewModel::clearNotificationHistory,
        onNavigateBack = { viewModel.selectTab(DashboardTab.Home) },
        isRefreshing = isLoadingFleet
    )
}

@Composable
private fun MoreTabHost(
    preferences: com.example.data.PortalPreferences,
    isApiAuthenticated: Boolean,
    googleEmail: String?,
    credentialManager: CredentialManager?,
    scope: kotlinx.coroutines.CoroutineScope,
    viewModel: MoveOnViewModel,
    onOpenDeviceGps: () -> Unit,
    onOpenSetFuelPrice: () -> Unit,
    onOpenSupport: (FleetVehicle) -> Unit
) {
    val context = LocalContext.current
    val isBangla = preferences.appLanguage.contains("বাংলা")
    val allVehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val isLoadingFleet by viewModel.isLoadingFleet.collectAsStateWithLifecycle()
    val cloudSyncStatus by viewModel.cloudSyncStatus.collectAsStateWithLifecycle()
    val performanceSnapshot by viewModel.performanceSnapshot.collectAsStateWithLifecycle()
    val crashLogs by viewModel.crashLogs.collectAsStateWithLifecycle()
    val deviceMonthlyRates by viewModel.deviceMonthlyRates.collectAsStateWithLifecycle()
    val defaultMonthlyRate by viewModel.defaultMonthlyRate.collectAsStateWithLifecycle()

    BookmarksSettingsScreen(
        preferences = preferences,
        vehicles = allVehicles,
        isAuthenticated = isApiAuthenticated,
        googleEmail = googleEmail,
        cloudSyncStatus = cloudSyncStatus,
        onSyncCloudNow = viewModel::syncCloudNow,
        onOpenDeviceGps = onOpenDeviceGps,
        onOpenAlerts = { viewModel.openAlertsReport("DeviceAlert") },
        onOpenAlertRules = viewModel::openAlertRulesScreen,
        onOpenMileageReports = {
            viewModel.openReportsScreen(allVehicles.firstOrNull())
        },
        onOpenEngineReports = {
            viewModel.openEngineOnOffReport(allVehicles.firstOrNull())
        },
        onOpenGeofences = viewModel::openGeofencesScreen,
        onOpenFleetMap = {
            viewModel.setMapViewMode(MapViewMode.FleetMap)
            viewModel.selectTab(DashboardTab.Map)
        },
        onLiveTrackVehicle = viewModel::liveTrackVehicle,
        onOpenVehicleSpeedLimit = viewModel::liveTrackVehicleForSpeedLimit,
        onSyncSpeedLimits = viewModel::syncServerSpeedLimitsIfNeeded,
        onOpenVehicleEngineLock = viewModel::liveTrackVehicleForEngineLock,
        onOpenWebPortal = viewModel::openWebPortalTab,
        onOpenPayBill = { viewModel.openBillingInPortal(null) },
        onPayVehicle = { vehicle -> viewModel.openPayBillPlanSheet(vehicle) },
        onPayVehicleWithPlan = viewModel::openBillingInPortal,
        onPayVehicles = { list -> viewModel.openBillingForVehicles(list, null) },
        onPayVehiclesWithPlan = viewModel::openBillingForVehicles,
        deviceMonthlyRates = deviceMonthlyRates,
        defaultMonthlyRate = defaultMonthlyRate,
        onRefreshMonthlyRates = viewModel::refreshDeviceMonthlyRates,
        onOpenSupportForVehicle = onOpenSupport,
        onUpdateVehicleDetails = viewModel::updateVehicleDetails,
        onSendCommand = viewModel::lockOrUnlockVehicleEngine,
        onUpdateVehicleAlertRule = viewModel::updateVehicleAlertRule,
        onRefreshFleet = viewModel::refreshFleet,
        onSignOut = viewModel::signOut,
        onGoogleSignIn = {
            val cm = credentialManager
            if (cm == null) {
                viewModel.showMessage(
                    if (isBangla) "এই ডিভাইসে গুগল সাইন-ইন সুবিধা নেই"
                    else "Google Sign-In unavailable on this device"
                )
            } else {
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = cm,
                    onAuthSuccess = {
                        viewModel.showMessage(
                            if (isBangla) "গুগল ক্লাউড সিঙ্ক সংযুক্ত হয়েছে"
                            else "Google Cloud Sync connected"
                        )
                    },
                    onAuthError = { msg ->
                        viewModel.showMessage(msg)
                    },
                    scope = scope
                )
            }
        },
        onGoogleSignOut = {
            val cm = credentialManager
            if (cm == null) {
                viewModel.resetCloudSyncState()
                viewModel.showMessage(
                    if (isBangla) "গুগল ক্লাউড সিঙ্ক বিচ্ছিন্ন হয়েছে"
                    else "Google Cloud Sync disconnected"
                )
            } else {
                signOutFromGoogle(
                    credentialManager = cm,
                    scope = scope,
                    onSignOutComplete = {
                        viewModel.resetCloudSyncState()
                        viewModel.showMessage(
                            if (isBangla) "গুগল ক্লাউড সিঙ্ক বিচ্ছিন্ন হয়েছে"
                            else "Google Cloud Sync disconnected"
                        )
                    }
                )
            }
        },
        onOpenBookmark = viewModel::openBookmark,
        onAddBookmark = viewModel::addBookmark,
        onRemoveBookmark = viewModel::removeBookmark,
        onSetDesktopMode = viewModel::setDesktopMode,
        onSetPersistentCookies = viewModel::setPersistentCookies,
        onSetFullscreenPortal = viewModel::setFullscreenPortal,
        onSetKeepScreenOn = viewModel::setKeepScreenOn,
        onSetThemeMode = viewModel::setThemeMode,
        onSetAppLanguage = viewModel::setAppLanguage,
        onSetDistanceUnit = viewModel::setDistanceUnit,
        onSetBillingCurrency = viewModel::setBillingCurrency,
        onSetPushAlertsEnabled = viewModel::setPushAlertsEnabled,
        onSetIdleAlertsEnabled = viewModel::setIdleAlertsEnabled,
        onSetOverspeedWarningEnabled = viewModel::setOverspeedWarningEnabled,
        onSetVoiceAlertsEnabled = viewModel::setVoiceAlertsEnabled,
        onSetVoiceVolume = viewModel::setVoiceVolume,
        onSetVoiceLanguage = viewModel::setVoiceLanguage,
        onTestVoiceAlert = viewModel::testVoiceAlert,
        onOpenNotificationHistory = { viewModel.openAlertsReport("NotificationHistory") },
        onSetAlarmSoundEnabled = viewModel::setAlarmSoundEnabled,
        onSetVibrateOnTapEnabled = viewModel::setVibrateOnTapEnabled,
        onSetUse24HourFormat = viewModel::setUse24HourFormat,
        onSetDefaultFuelPrice = viewModel::setDefaultFuelPrice,
        onSetDefaultKmPerLitre = viewModel::setDefaultKmPerLitre,
        onOpenSetFuelPrice = onOpenSetFuelPrice,
        onSetVehicleFuelSettings = viewModel::setVehicleFuelSettings,
        onSetAppLockEnabled = viewModel::setAppLockEnabled,
        onClearCacheAndCookies = viewModel::clearCacheAndCookies,
        performanceSnapshot = performanceSnapshot,
        crashLogs = crashLogs,
        onRefreshDiagnostics = viewModel::refreshDiagnostics,
        onClearCrashLogs = viewModel::clearCrashLogs,
        onBuildDiagnosticsReport = viewModel::buildDiagnosticsReportText,
        onChangeAccountPassword = viewModel::changeAccountPassword,
        onVerifyAdminPin = viewModel::verifyAdminPin,
        onSetAdminPin = viewModel::setAdminPin,
        onUpdateSupportContactNumber = viewModel::updateAdminSupportContactNumber,
        onResetSupportContactNumber = viewModel::resetAdminSupportContactNumber,
        onUpdateAdminHeadline = viewModel::updateAdminHeadline,
        onClearAdminHeadline = viewModel::clearAdminHeadline,
        onUpdateOwnerSliderImages = viewModel::updateOwnerSliderImages,
        onResetOwnerSliderImages = viewModel::resetOwnerSliderImages,
        onShowMessage = viewModel::showMessage,
        onNavigateBack = { viewModel.selectTab(DashboardTab.Home) },
        isRefreshing = isLoadingFleet
    )
}

@Composable
private fun FleetOverlaysHost(
    mode: AppSessionMode,
    isApiAuthenticated: Boolean,
    isBangla: Boolean,
    isDarkTheme: Boolean,
    preferences: com.example.data.PortalPreferences,
    showDeviceGpsOverlay: Boolean,
    showSetFuelPriceOverlay: Boolean,
    onDismissSetFuelPrice: () -> Unit,
    supportVehicle: FleetVehicle?,
    onSetSupportVehicle: (FleetVehicle?) -> Unit,
    dismissedExpiredReminderSessionKey: String?,
    onDismissExpiredReminder: (String) -> Unit,
    showExpiredRenewalBillingSheet: Boolean,
    onSetShowExpiredRenewalBillingSheet: (Boolean) -> Unit,
    viewModel: MoveOnViewModel
) {
    val context = LocalContext.current
    val selectedVehicleDetail by viewModel.selectedVehicleDetail.collectAsStateWithLifecycle()
    val isReportsScreenOpen by viewModel.isReportsScreenOpen.collectAsStateWithLifecycle()
    val isEngineReportScreenOpen by viewModel.isEngineReportScreenOpen.collectAsStateWithLifecycle()
    val isGeofencesScreenOpen by viewModel.isGeofencesScreenOpen.collectAsStateWithLifecycle()
    val isAlertRulesScreenOpen by viewModel.isAlertRulesScreenOpen.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val payBillPlanVehicle by viewModel.payBillPlanVehicle.collectAsStateWithLifecycle()
    val paymentCheckoutState by viewModel.paymentCheckoutState.collectAsStateWithLifecycle()

    selectedVehicleDetail?.let { detailVehicle ->
        VehicleDetailDialog(
            vehicle = detailVehicle,
            isBangla = isBangla,
            onDismiss = viewModel::dismissVehicleDetails,
            onLiveTrack = {
                viewModel.dismissVehicleDetails()
                viewModel.liveTrackVehicle(detailVehicle)
            },
            onOpenBilling = { viewModel.openPayBillPlanSheet(detailVehicle) },
            onOpenSupport = {
                viewModel.dismissVehicleDetails()
                onSetSupportVehicle(detailVehicle)
            }
        )
    }

    supportVehicle?.let { vehicleForSupport ->
        VehicleSupportSheet(
            vehicle = vehicleForSupport,
            accountIdentifier = preferences.savedEmail,
            supportPhone = preferences.supportContactNumber,
            isBangla = isBangla,
            onOpenSupportPortal = {
                onSetSupportVehicle(null)
                viewModel.openWebPortalTab()
            },
            onShowMessage = viewModel::showMessage,
            onDismiss = { onSetSupportVehicle(null) }
        )
    }

    if (isReportsScreenOpen) {
        val allVehicles by viewModel.vehicles.collectAsStateWithLifecycle()
        val isLoadingFleet by viewModel.isLoadingFleet.collectAsStateWithLifecycle()
        val reportsSection by viewModel.reportsSection.collectAsStateWithLifecycle()
        val reportsVehicleId by viewModel.reportsVehicleId.collectAsStateWithLifecycle()
        val mileageReportState by viewModel.mileageReportState.collectAsStateWithLifecycle()
        val tripHistoryReportState by viewModel.tripHistoryReportState.collectAsStateWithLifecycle()
        val engineHoursReportState by viewModel.engineHoursReportState.collectAsStateWithLifecycle()
        val reportFileState by viewModel.reportFileState.collectAsStateWithLifecycle()

        ReportsScreen(
            vehicles = allVehicles,
            selectedVehicleId = reportsVehicleId,
            activeSection = reportsSection,
            mileageState = mileageReportState,
            tripHistoryState = tripHistoryReportState,
            engineHoursState = engineHoursReportState,
            reportFileState = reportFileState,
            distanceUnit = preferences.distanceUnit,
            appLanguage = preferences.appLanguage,
            onSelectSection = viewModel::selectReportsSection,
            onSelectVehicle = viewModel::selectReportsVehicle,
            onLoadMileage = viewModel::loadMileageReport,
            onLoadTripHistory = viewModel::loadTripHistoryReport,
            onLoadEngineHours = viewModel::loadEngineHoursReport,
            onCreateAndOpenFile = viewModel::createAndOpenReportFile,
            onPrintReportFilePdf = { vehicle, allVehiclesToggle, reportType, fromDate, toDate ->
                viewModel.printReportFileAsPdf(
                    context = context,
                    selectedVehicle = vehicle,
                    allVehiclesSelected = allVehiclesToggle,
                    reportType = reportType,
                    fromDate = fromDate,
                    toDate = toDate
                )
            },
            onConsumeFileReady = viewModel::consumeReportFileReady,
            onOpenEngineOnOffReport = viewModel::switchFromReportsToEngineReport,
            onOpenPlayback = { vehicle, label, fromDate, toDate ->
                viewModel.openVehiclePlayback(
                    vehicle = vehicle,
                    label = label,
                    fromDate = fromDate,
                    toDate = toDate
                )
            },
            onShowMessage = viewModel::showMessage,
            onDismiss = viewModel::dismissReportsScreen,
            isRefreshingFleet = isLoadingFleet,
            onRefreshFleet = viewModel::refreshFleet
        )
    }

    if (isEngineReportScreenOpen) {
        val allVehicles by viewModel.vehicles.collectAsStateWithLifecycle()
        val isLoadingFleet by viewModel.isLoadingFleet.collectAsStateWithLifecycle()
        val engineReportVehicleId by viewModel.engineReportVehicleId.collectAsStateWithLifecycle()
        val engineReportState by viewModel.engineReportState.collectAsStateWithLifecycle()

        EngineOnOffReportScreen(
            vehicles = allVehicles,
            selectedVehicleId = engineReportVehicleId,
            reportState = engineReportState,
            distanceUnit = preferences.distanceUnit,
            appLanguage = preferences.appLanguage,
            onSelectVehicle = viewModel::selectEngineReportVehicle,
            onLoadReport = viewModel::loadEngineOnOffReport,
            onOpenPlayback = { vehicle, label, fromDate, toDate ->
                viewModel.openVehiclePlayback(
                    vehicle = vehicle,
                    label = label,
                    fromDate = fromDate,
                    toDate = toDate
                )
            },
            onDismiss = viewModel::dismissEngineOnOffReport,
            onShowMessage = viewModel::showMessage,
            isRefreshingFleet = isLoadingFleet,
            onRefreshFleet = viewModel::refreshFleet
        )
    }

    if (isGeofencesScreenOpen) {
        val allVehicles by viewModel.vehicles.collectAsStateWithLifecycle()
        val geofences by viewModel.geofences.collectAsStateWithLifecycle()
        val isLoadingGeofences by viewModel.isLoadingGeofences.collectAsStateWithLifecycle()
        val isSavingGeofence by viewModel.isSavingGeofence.collectAsStateWithLifecycle()
        val geofenceError by viewModel.geofenceError.collectAsStateWithLifecycle()

        GeofencesScreen(
            geofences = geofences,
            vehicles = allVehicles,
            isLoading = isLoadingGeofences,
            isSaving = isSavingGeofence,
            errorMessage = geofenceError,
            isBangla = isBangla,
            onRefresh = viewModel::refreshGeofences,
            onCreateGeofence = viewModel::createGeofence,
            onToggleActive = viewModel::toggleGeofenceActive,
            onDeleteGeofence = viewModel::deleteGeofence,
            onDismiss = viewModel::dismissGeofencesScreen
        )
    }

    if (isAlertRulesScreenOpen) {
        val allVehicles by viewModel.vehicles.collectAsStateWithLifecycle()
        val serverAlertRules by viewModel.serverAlertRules.collectAsStateWithLifecycle()
        val isLoadingAlertRules by viewModel.isLoadingAlertRules.collectAsStateWithLifecycle()
        val isSavingAlertRule by viewModel.isSavingAlertRule.collectAsStateWithLifecycle()
        val alertRuleError by viewModel.alertRuleError.collectAsStateWithLifecycle()

        AlertRulesScreen(
            serverRules = serverAlertRules,
            vehicles = allVehicles,
            preferences = preferences,
            isLoading = isLoadingAlertRules,
            isSaving = isSavingAlertRule,
            errorMessage = alertRuleError,
            onRefresh = viewModel::refreshAlertRules,
            onToggleServerRule = viewModel::toggleServerAlertRule,
            onDeleteServerRule = viewModel::deleteServerAlertRule,
            onCreateServerRule = viewModel::createServerAlertRule,
            onSetVehicleNotification = viewModel::setVehicleNotificationEnabled,
            onSetAllVehicleNotifications = viewModel::setAllVehicleNotificationsEnabled,
            onDismiss = viewModel::dismissAlertRulesScreen
        )
    }

    if (showSetFuelPriceOverlay) {
        val allVehicles by viewModel.vehicles.collectAsStateWithLifecycle()
        val isLoadingFleet by viewModel.isLoadingFleet.collectAsStateWithLifecycle()
        com.example.ui.screens.SetFuelPriceScreen(
            preferences = preferences,
            vehicles = allVehicles,
            onSaveDefaultFuel = viewModel::setDefaultFuelSettings,
            onSaveVehicleFuel = viewModel::setVehicleFuelSettings,
            onDismiss = onDismissSetFuelPrice,
            isRefreshingFleet = isLoadingFleet,
            onRefreshFleet = viewModel::refreshFleet
        )
    }

    if (playbackState !is PlaybackUiState.Hidden) {
        val playbackVehicle by viewModel.playbackVehicle.collectAsStateWithLifecycle()
        val playbackDateLabel by viewModel.playbackDateLabel.collectAsStateWithLifecycle()
        PlaybackMapScreen(
            playbackState = playbackState,
            vehicle = playbackVehicle,
            distanceUnit = preferences.distanceUnit,
            selectedRangeLabel = playbackDateLabel,
            isBangla = isBangla,
            onSelectDateRange = viewModel::reloadPlaybackDateRange,
            onRetry = viewModel::retryPlayback,
            onShowMessage = viewModel::showMessage,
            onDismiss = viewModel::dismissPlayback
        )
    }

    payBillPlanVehicle?.let { billVehicle ->
        val deviceMonthlyRates by viewModel.deviceMonthlyRates.collectAsStateWithLifecycle()
        val defaultMonthlyRate by viewModel.defaultMonthlyRate.collectAsStateWithLifecycle()
        val currencySymbol = remember(preferences.billingCurrency) {
            when (preferences.billingCurrency.uppercase(java.util.Locale.US)) {
                "USD" -> "$"
                "INR" -> "₹"
                "SAR" -> "SAR "
                else -> "৳"
            }
        }
        com.example.ui.screens.PayForVehicleBottomSheet(
            vehicles = listOf(billVehicle),
            deviceMonthlyRates = deviceMonthlyRates,
            defaultMonthlyRate = defaultMonthlyRate,
            currencySymbol = currencySymbol,
            isBangla = isBangla,
            isDarkTheme = isDarkTheme,
            onConfirmPay = { periodMonths ->
                viewModel.dismissPayBillPlanSheet()
                viewModel.openBillingInPortal(billVehicle, periodMonths)
            },
            onDismiss = viewModel::dismissPayBillPlanSheet
        )
    }

    if (paymentCheckoutState !is PaymentCheckoutState.Idle) {
        PaymentCheckoutDialog(
            state = paymentCheckoutState,
            isBangla = isBangla,
            isDarkTheme = isDarkTheme,
            onRetry = viewModel::retryPaymentCheckout,
            onGatewayPageError = viewModel::markPaymentCheckoutGatewayError,
            onMonthlyMismatchFallback = viewModel::fallbackToPortalWebCheckoutForYearlyMismatch,
            onOpenFallbackMonthlyUrl = viewModel::openFallbackMonthlyCheckout,
            onPaymentCompleted = {
                viewModel.refreshFleet()
                viewModel.showMessage(
                    if (isBangla) "পেমেন্ট সফল হয়েছে!" else "Payment completed!"
                )
            },
            onShowMessage = viewModel::showMessage,
            onDismiss = viewModel::dismissPaymentCheckout
        )
    }

    val sessionReminderKey = when (mode) {
        is AppSessionMode.Authenticated -> "auth:${mode.gatewayUrl}:${mode.apiHash.take(12)}"
        AppSessionMode.Demo -> "demo"
        else -> null
    }
    val canCheckExpiredReminder = isApiAuthenticated &&
        sessionReminderKey != null &&
        dismissedExpiredReminderSessionKey != sessionReminderKey &&
        !showDeviceGpsOverlay &&
        !showSetFuelPriceOverlay &&
        !isGeofencesScreenOpen &&
        !isAlertRulesScreenOpen &&
        !isReportsScreenOpen &&
        !isEngineReportScreenOpen &&
        playbackState is PlaybackUiState.Hidden &&
        selectedVehicleDetail == null &&
        payBillPlanVehicle == null &&
        supportVehicle == null &&
        !showExpiredRenewalBillingSheet &&
        paymentCheckoutState is PaymentCheckoutState.Idle

    if (canCheckExpiredReminder) {
        val allVehicles by viewModel.vehicles.collectAsStateWithLifecycle()
        val expiredReminderVehicles = remember(allVehicles) {
            allVehicles.filter { it.isExpired }
                .sortedWith(compareBy<FleetVehicle> { it.name.lowercase() }.thenBy { it.id })
        }
        if (expiredReminderVehicles.isNotEmpty()) {
            ExpiredVehiclesReminderDialog(
                expiredVehicles = expiredReminderVehicles,
                isBangla = isBangla,
                isDarkTheme = isDarkTheme,
                onPayVehicle = { vehicle ->
                    onDismissExpiredReminder(sessionReminderKey)
                    viewModel.openPayBillPlanSheet(vehicle)
                },
                onOpenRenewalBilling = {
                    onDismissExpiredReminder(sessionReminderKey)
                    viewModel.refreshDeviceMonthlyRates()
                    onSetShowExpiredRenewalBillingSheet(true)
                },
                onOpenExpiredListTab = {
                    onDismissExpiredReminder(sessionReminderKey)
                    viewModel.openVehiclesWithFilter(VehicleFilter.Expired)
                },
                onDismiss = {
                    onDismissExpiredReminder(sessionReminderKey)
                }
            )
        }
    }

    if (showExpiredRenewalBillingSheet) {
        val allVehicles by viewModel.vehicles.collectAsStateWithLifecycle()
        val isLoadingFleet by viewModel.isLoadingFleet.collectAsStateWithLifecycle()
        val deviceMonthlyRates by viewModel.deviceMonthlyRates.collectAsStateWithLifecycle()
        val defaultMonthlyRate by viewModel.defaultMonthlyRate.collectAsStateWithLifecycle()
        RenewalBillingDialog(
            vehicles = allVehicles,
            deviceMonthlyRates = deviceMonthlyRates,
            defaultMonthlyRate = defaultMonthlyRate,
            currencyCode = preferences.billingCurrency,
            isBangla = isBangla,
            isDarkTheme = isDarkTheme,
            isRefreshingFleet = isLoadingFleet,
            onRefreshFleet = {
                viewModel.refreshFleet()
                viewModel.refreshDeviceMonthlyRates()
            },
            onRefreshMonthlyRates = viewModel::refreshDeviceMonthlyRates,
            onPayVehicle = { vehicle, periodMonths ->
                onSetShowExpiredRenewalBillingSheet(false)
                viewModel.openBillingInPortal(vehicle, periodMonths)
            },
            onPayVehicles = { selected, periodMonths ->
                onSetShowExpiredRenewalBillingSheet(false)
                viewModel.openBillingForVehicles(selected, periodMonths)
            },
            onOpenServerPayment = {
                onSetShowExpiredRenewalBillingSheet(false)
                viewModel.openBillingInPortal(null)
            },
            onDismiss = { onSetShowExpiredRenewalBillingSheet(false) }
        )
    }
}

@Composable
private fun MapTabHost(
    isVisible: Boolean,
    isApiAuthenticated: Boolean,
    mapViewMode: MapViewMode,
    preferences: com.example.data.PortalPreferences,
    viewModel: MoveOnViewModel,
    onOpenSupport: (FleetVehicle) -> Unit,
    onSwitchToDeviceGps: () -> Unit
) {
    val liveVehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val liveGeofences by viewModel.geofences.collectAsStateWithLifecycle()
    val liveAlerts by viewModel.alerts.collectAsStateWithLifecycle()
    val liveFocusedVehicleId by viewModel.focusedVehicleId.collectAsStateWithLifecycle()
    val liveVehicleTrails by viewModel.vehicleTrails.collectAsStateWithLifecycle()
    val liveLastFleetSyncMillis by viewModel.lastFleetSyncMillis.collectAsStateWithLifecycle()

    var activeVehicles by remember { mutableStateOf(liveVehicles) }
    var activeGeofences by remember { mutableStateOf(liveGeofences) }
    var activeAlerts by remember { mutableStateOf(liveAlerts) }
    var activeFocusedVehicleId by remember { mutableStateOf(liveFocusedVehicleId) }
    var activeVehicleTrails by remember { mutableStateOf(liveVehicleTrails) }
    var activeLastFleetSyncMillis by remember { mutableStateOf(liveLastFleetSyncMillis) }

    if (isVisible) {
        activeVehicles = liveVehicles
        activeGeofences = liveGeofences
        activeAlerts = liveAlerts
        activeFocusedVehicleId = liveFocusedVehicleId
        activeVehicleTrails = liveVehicleTrails
        activeLastFleetSyncMillis = liveLastFleetSyncMillis
    }

    val webStatus by viewModel.webViewStatus.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val liveVoiceBanner by viewModel.liveVoiceBanner.collectAsStateWithLifecycle()
    val pendingPortalUrl by viewModel.pendingPortalUrl.collectAsStateWithLifecycle()
    val pendingPortalAutoLogin by viewModel.pendingPortalAutoLogin.collectAsStateWithLifecycle()
    val pendingEngineLockVehicleId by viewModel.pendingMapEngineLockVehicleId.collectAsStateWithLifecycle()
    val pendingSpeedLimitVehicleId by viewModel.pendingMapSpeedLimitVehicleId.collectAsStateWithLifecycle()

    MapTabScreen(
        isVisible = isVisible,
        isApiAuthenticated = isApiAuthenticated,
        mapViewMode = mapViewMode,
        vehicles = activeVehicles,
        geofences = activeGeofences,
        vehicleTrails = activeVehicleTrails,
        focusedVehicleId = activeFocusedVehicleId,
        alerts = activeAlerts,
        lastFleetSyncMillis = activeLastFleetSyncMillis,
        distanceUnit = preferences.distanceUnit,
        preferences = preferences,
        webStatus = webStatus,
        isOnline = isOnline,
        liveVoiceBanner = liveVoiceBanner,
        webCommands = viewModel.webCommands,
        pendingPortalUrl = pendingPortalUrl,
        onConsumePendingPortalUrl = viewModel::consumePendingPortalUrl,
        pendingAutoLogin = pendingPortalAutoLogin,
        onConsumePendingAutoLogin = viewModel::consumePendingPortalAutoLogin,
        onPortalApiHashCaptured = viewModel::onPortalApiHashCaptured,
        onSyncWebUserAgent = viewModel::syncWebViewUserAgent,
        onPortalSignOut = viewModel::signOut,
        pendingEngineLockVehicleId = pendingEngineLockVehicleId,
        onConsumePendingEngineLock = viewModel::consumePendingMapEngineLock,
        pendingSpeedLimitVehicleId = pendingSpeedLimitVehicleId,
        onConsumePendingSpeedLimit = viewModel::consumePendingMapSpeedLimit,
        onSelectMapMode = viewModel::setMapViewMode,
        onRefreshFleet = viewModel::refreshFleet,
        onRefreshGeofences = viewModel::refreshGeofences,
        onRequestPlayback = { vehicle -> viewModel.openVehiclePlayback(vehicle) },
        onSendEngineCommand = viewModel::lockOrUnlockVehicleEngine,
        onUpdateVehicleAlertRule = viewModel::updateVehicleAlertRule,
        onSaveVehicleSpeedLimit = viewModel::saveVehicleSpeedLimit,
        onUpdateVehicleDetails = viewModel::updateVehicleDetails,
        onUpdateVehicleOdometer = viewModel::updateVehicleOdometer,
        onPayBill = { vehicle -> viewModel.openPayBillPlanSheet(vehicle) },
        onOpenSupport = onOpenSupport,
        onOpenReports = { vehicle -> viewModel.openReportsScreen(vehicle) },
        onSendCustomCommand = viewModel::sendVehicleCommand,
        onUpdateVehicleSimNumber = viewModel::updateVehicleSimNumber,
        onOpenVehicleDetail = viewModel::openVehicleDetails,
        onClearFocusedVehicle = viewModel::clearFocusedVehicle,
        onAnnounceVehicle = viewModel::announceVehicle,
        onToggleVoiceAlerts = viewModel::setVoiceAlertsEnabled,
        onDismissVoiceBanner = viewModel::dismissVoiceBanner,
        onUpdateWebStatus = viewModel::updateWebStatus,
        onToggleDesktopMode = viewModel::setDesktopMode,
        onToggleFullscreen = viewModel::setFullscreenPortal,
        onOpenHome = viewModel::openPrimaryPortal,
        onSwitchToDeviceGps = onSwitchToDeviceGps,
        onShowMessage = viewModel::showMessage,
        onReturnToLogin = viewModel::signOut,
        onNavigateBack = { viewModel.selectTab(DashboardTab.Vehicles) }
    )
}

@Composable
private fun DeviceGpsOverlayHost(
    viewModel: MoveOnViewModel,
    isBangla: Boolean = false,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deviceTelemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
    val isGpsTrackingEnabled by viewModel.isGpsTrackingEnabled.collectAsStateWithLifecycle()
    val autoSyncGps by viewModel.autoSyncGps.collectAsStateWithLifecycle()
    val isSavingGpsLog by viewModel.isSavingGpsLog.collectAsStateWithLifecycle()
    val gpsLogsState by viewModel.gpsLogsState.collectAsStateWithLifecycle()

    DeviceGpsScreen(
        telemetryState = deviceTelemetry,
        isTrackingEnabled = isGpsTrackingEnabled,
        autoSyncGps = autoSyncGps,
        isSavingGpsLog = isSavingGpsLog,
        gpsLogsState = gpsLogsState,
        isBangla = isBangla,
        onPermissionResult = viewModel::onPermissionResult,
        onRetryGps = viewModel::retryGpsTracking,
        onToggleTracking = viewModel::toggleGpsTracking,
        onToggleAutoSync = viewModel::setAutoSyncGps,
        onSaveCheckpoint = viewModel::saveGpsCheckpoint,
        onDeleteCheckpoint = viewModel::deleteGpsLog,
        onShowMessage = viewModel::showMessage,
        onNavigateBack = onNavigateBack,
        modifier = modifier
    )
}

@Composable
private fun NavTabIcon(
    item: FleetNavItem,
    selected: Boolean,
    alertsCount: Int,
    isBangla: Boolean = false
) {
    val icon = if (selected) item.selectedIcon else item.unselectedIcon
    val labelDesc = localizedNavLabel(item, isBangla)
    if (item.tab == DashboardTab.Alerts && alertsCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = Color(0xFFD91E2A),
                    contentColor = Color.White
                ) {
                    Text(if (alertsCount > 9) "9+" else alertsCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = labelDesc)
        }
    } else {
        Icon(imageVector = icon, contentDescription = labelDesc)
    }
}
