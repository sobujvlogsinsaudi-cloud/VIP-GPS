package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

class DeviceLocationTracker(private val context: Context) {

    private val appContext = context.applicationContext

    private val fusedClient by lazy {
        runCatching { LocationServices.getFusedLocationProviderClient(appContext) }.getOrNull()
    }
    private val locationManager: LocationManager? by lazy {
        runCatching {
            appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        }.getOrNull()
    }

    fun hasLocationPermission(): Boolean = runCatching {
        val fineGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        fineGranted || coarseGranted
    }.getOrDefault(false)

    fun isLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return runCatching {
            LocationManagerCompat.isLocationEnabled(lm)
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun locationUpdates(): Flow<DeviceTelemetryState> = callbackFlow {
        if (!hasLocationPermission()) {
            trySend(DeviceTelemetryState.PermissionRequired)
            close()
            return@callbackFlow
        }

        var latestFixTimeMillis = 0L
        var hasEmittedLiveFix = false
        val cancellationTokenSource = CancellationTokenSource()

        val emitLocation: (Location, Boolean) -> Unit = { location, isCachedFallback ->
            val shouldAccept = if (isCachedFallback) {
                !hasEmittedLiveFix && location.time > latestFixTimeMillis
            } else {
                hasEmittedLiveFix = true
                location.time >= latestFixTimeMillis - 5_000L
            }
            if (shouldAccept) {
                latestFixTimeMillis = maxOf(latestFixTimeMillis, location.time)
                trySend(
                    DeviceTelemetryState.Active(
                        latitude = location.latitude,
                        longitude = location.longitude,
                        altitudeMeters = if (location.hasAltitude()) location.altitude else null,
                        speedMps = if (location.hasSpeed()) location.speed else null,
                        bearingDegrees = if (location.hasBearing()) location.bearing else null,
                        accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                        timestampMillis = location.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        provider = location.provider ?: "fused"
                    )
                )
            }
        }

        val fusedCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { emitLocation(it, false) }
            }
        }

        val platformListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                emitLocation(location, false)
            }

            @Deprecated("Deprecated in Android API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) {
                if (!isLocationEnabled() && !hasEmittedLiveFix) {
                    trySend(DeviceTelemetryState.GpsDisabled)
                }
            }
        }

        var providersStarted = false

        fun startLocationProviders() {
            if (providersStarted) return
            providersStarted = true
            trySend(DeviceTelemetryState.WaitingForFix)

            // 1. Seed quickly from cached last location if available
            runCatching {
                fusedClient?.lastLocation?.addOnSuccessListener { last ->
                    if (last != null) {
                        emitLocation(last, true)
                    }
                }
            }

            val candidateProviders = buildList {
                add(LocationManager.GPS_PROVIDER)
                add(LocationManager.NETWORK_PROVIDER)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(LocationManager.FUSED_PROVIDER)
                }
            }

            candidateProviders.forEach { provider ->
                runCatching {
                    val lm = locationManager
                    if (lm != null && lm.isProviderEnabled(provider)) {
                        lm.getLastKnownLocation(provider)?.let { cached ->
                            emitLocation(cached, true)
                        }
                    }
                }
            }

            // 2. Request immediate high-accuracy single fix + continuous Fused updates
            runCatching {
                fusedClient?.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    cancellationTokenSource.token
                )?.addOnSuccessListener { current ->
                    if (current != null) {
                        emitLocation(current, false)
                    }
                }
            }

            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2500L)
                .setMinUpdateIntervalMillis(1200L)
                .setMinUpdateDistanceMeters(1.5f)
                .setWaitForAccurateLocation(false)
                .build()

            val fusedStarted = runCatching {
                val client = fusedClient ?: return@runCatching false
                client.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())
                true
            }.getOrDefault(false)

            // Only attach a single native LocationManager fallback if Fused Location fails to register
            if (!fusedStarted) {
                val lm = locationManager
                val fallbackProvider = candidateProviders.firstOrNull { provider ->
                    lm != null && lm.allProviders.contains(provider) && lm.isProviderEnabled(provider)
                }
                if (fallbackProvider != null && lm != null) {
                    runCatching {
                        lm.requestLocationUpdates(
                            fallbackProvider,
                            2500L,
                            1.5f,
                            platformListener,
                            Looper.getMainLooper()
                        )
                    }
                }
            }
        }

        fun stopLocationProviders() {
            if (!providersStarted) return
            providersStarted = false
            runCatching { fusedClient?.removeLocationUpdates(fusedCallback) }
            runCatching { locationManager?.removeUpdates(platformListener) }
        }

        if (isLocationEnabled()) {
            startLocationProviders()
        } else {
            trySend(DeviceTelemetryState.GpsDisabled)
        }

        val providerReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (isLocationEnabled()) {
                    startLocationProviders()
                } else {
                    stopLocationProviders()
                    hasEmittedLiveFix = false
                    trySend(DeviceTelemetryState.GpsDisabled)
                }
            }
        }

        val filter = IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION).apply {
            addAction(LocationManager.MODE_CHANGED_ACTION)
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                providerReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }

        awaitClose {
            cancellationTokenSource.cancel()
            stopLocationProviders()
            runCatching { context.unregisterReceiver(providerReceiver) }
        }
    }

    suspend fun reverseGeocode(latitude: Double, longitude: Double): String? =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext null
            runCatching {
                val geocoder = Geocoder(context, Locale.getDefault())
                val firstAddress: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(
                            latitude,
                            longitude,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    if (cont.isActive) cont.resume(addresses.firstOrNull())
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) cont.resume(null)
                                }
                            }
                        )
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                }
                firstAddress?.let(::formatAddress)
            }.getOrNull()
        }

    private fun formatAddress(address: Address): String? {
        val rawHouse = address.subThoroughfare?.trim()?.takeIf { it.isNotBlank() }
        val rawRoad = address.thoroughfare?.trim()?.takeIf { it.isNotBlank() }
        val roadPart = when {
            rawHouse != null && rawRoad != null -> "$rawHouse $rawRoad"
            rawRoad != null -> rawRoad
            else -> address.featureName?.trim()?.takeIf {
                it.isNotBlank() && GpswoxApiClient.sanitizeAddressForDisplay(it) != null
            }
        }
        val orderedCandidates = listOfNotNull(
            roadPart,
            address.subLocality?.trim()?.takeIf { it.isNotBlank() },
            address.locality?.trim()?.takeIf { it.isNotBlank() },
            address.subAdminArea?.trim()?.takeIf { it.isNotBlank() },
            if (address.subAdminArea.isNullOrBlank()) address.adminArea?.trim()?.takeIf { it.isNotBlank() } else null
        )
        val seenLower = HashSet<String>()
        val parts = mutableListOf<String>()
        for (rawPart in orderedCandidates) {
            val clean = GpswoxApiClient.sanitizeAddressForDisplay(rawPart) ?: continue
            val lower = clean.lowercase(Locale.US)
            if (seenLower.none { it == lower || it.contains(lower) || lower.contains(it) }) {
                seenLower.add(lower)
                parts.add(clean)
            }
        }

        if (parts.isNotEmpty()) {
            GpswoxApiClient.sanitizeAddressForDisplay(parts.joinToString(", "))?.let { return it }
        }
        val line = (0..address.maxAddressLineIndex)
            .mapNotNull { idx -> address.getAddressLine(idx)?.trim()?.takeIf { it.isNotBlank() } }
            .firstOrNull()
        return GpswoxApiClient.sanitizeAddressForDisplay(line)
    }
}

class NetworkStatusMonitor(context: Context) {

    private val connectivityManager: ConnectivityManager? = runCatching {
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }.getOrNull()

    private val _isOnline = MutableStateFlow(runCatching { checkCurrentConnectivity() }.getOrDefault(true))
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = checkCurrentConnectivity()
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkCurrentConnectivity()
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            _isOnline.value = checkCurrentConnectivity()
        }
    }

    init {
        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        }
    }

    fun unregister() {
        runCatching {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        }
    }

    private fun checkCurrentConnectivity(): Boolean {
        val cm = connectivityManager ?: return true
        return runCatching {
            val activeNetwork = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }
}
