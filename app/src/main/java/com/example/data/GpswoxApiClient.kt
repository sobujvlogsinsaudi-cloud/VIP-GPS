package com.example.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class GpswoxApiClient {

    @Volatile
    private var customWebViewUserAgent: String? = null

    fun setWebViewUserAgent(userAgent: String?) {
        val cleaned = userAgent?.trim().orEmpty()
        if (cleaned.isNotEmpty()) {
            customWebViewUserAgent = cleaned
        }
    }

    private val browserUserAgentInterceptor = okhttp3.Interceptor { chain ->
        val req = chain.request()
        val effectiveUa = customWebViewUserAgent ?: BROWSER_USER_AGENT
        val next = if (req.header("User-Agent") == null) {
            req.newBuilder()
                .header("User-Agent", effectiveUa)
                .build()
        } else {
            req
        }
        chain.proceed(next)
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 16
                }
            )
            .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
            .cookieJar(sessionCookieJar)
            .addInterceptor(browserUserAgentInterceptor)
            .retryOnConnectionFailure(true)
            .pingInterval(20, TimeUnit.SECONDS)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .apply {
                sharedHttpCacheDir?.let { dir ->
                    runCatching {
                        cache(okhttp3.Cache(java.io.File(dir, "vipgps_http_cache"), 8L * 1024L * 1024L))
                    }
                }
            }
            .build()
    }

    private val loginNoRedirectClient: OkHttpClient by lazy {
        client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    /**
     * Dedicated high-priority HTTP client for sub-second live GPS polling so heavy background
     * history, report, or geocoding calls never starve real-time position updates.
     */
    private val livePollClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 24
                    maxRequestsPerHost = 8
                }
            )
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .cookieJar(sessionCookieJar)
            .addInterceptor(browserUserAgentInterceptor)
            .retryOnConnectionFailure(true)
            .pingInterval(20, TimeUnit.SECONDS)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(22, TimeUnit.SECONDS)
            .build()
    }

    private val paymentUrlCache = ConcurrentHashMap<String, Pair<Long, String>>()
    private val verifiedWebSessionHosts = ConcurrentHashMap<String, Long>()
    private val unsupportedApiPathsByHost = ConcurrentHashMap<String, MutableSet<String>>()
    private val billingRatesCache = ConcurrentHashMap<String, Pair<Long, BillingRatesResult>>()
    private val historyCache = ConcurrentHashMap<String, Pair<Long, VehiclePlaybackSummary>>()
    private val inFlightRequests = ConcurrentHashMap<String, CompletableDeferred<Any?>>()
    private val sessionCookiesByHost = ConcurrentHashMap<String, MutableList<okhttp3.Cookie>>()
    private val latestDeltaUnsupportedHosts = ConcurrentHashMap.newKeySet<String>()
    private val resolvedDevicesEndpointByHost = ConcurrentHashMap<String, String>()
    private val resolvedPayBillStrategyByHost = ConcurrentHashMap<String, ApiPayAttempt>()
    private val discoveredPlanIdsByHost = ConcurrentHashMap<String, String>()
    private val planDiscoveryAttemptedAtByHost = ConcurrentHashMap<String, Long>()
    private val prewarmedHosts = ConcurrentHashMap<String, Long>()
    private val fastBillingDispatcher = Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 24
    }

    private data class ApiPayAttempt(
        val mode: BillingFormParser.ApiPayParamMode,
        val isPost: Boolean,
        val useJsonBody: Boolean = false
    ) {
        fun key(): String = "${mode.name}:${if (isPost) "POST" else "GET"}:$useJsonBody"
    }

    data class DirectPaymentGatewayOutcome(
        val url: String? = null,
        val serverError: String? = null,
        val usedExternalGateway: Boolean = false,
        val payBillEndpointAvailable: Boolean = false,
        val abortFallback: Boolean = false,
        val monthlyMismatchDetected: Boolean = false,
        val fallbackMonthlyUrl: String? = null,
        val winningAttemptKey: String? = null
    )

    sealed interface SameHostCheckoutResolution {
        data class ResolvedUrl(val url: String, val isExternalGateway: Boolean) : SameHostCheckoutResolution
        data class BlockedPortalShell(val blockedPath: String) : SameHostCheckoutResolution
        data object RejectedMonthlyMismatch : SameHostCheckoutResolution
    }

    private val sessionCookieJar = object : okhttp3.CookieJar {
        override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) {
            if (cookies.isEmpty()) return
            val host = url.host.lowercase(Locale.US)
            val list = sessionCookiesByHost.getOrPut(host) { mutableListOf() }
            synchronized(list) {
                for (cookie in cookies) {
                    list.removeAll { it.name == cookie.name && it.path == cookie.path }
                    if (cookie.expiresAt > System.currentTimeMillis()) {
                        list.add(cookie)
                    }
                }
            }
        }

        override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> {
            val host = url.host.lowercase(Locale.US)
            val list = sessionCookiesByHost[host] ?: return emptyList()
            val now = System.currentTimeMillis()
            return synchronized(list) {
                list.removeAll { it.expiresAt <= now }
                list.filter { it.matches(url) }
            }
        }
    }

    fun getSessionCookieHeaders(url: String): List<String> {
        val parsed = url.toHttpUrlOrNull() ?: return emptyList()
        return sessionCookieJar.loadForRequest(parsed).map { cookie ->
            val domainAttr = if (cookie.hostOnly) "" else "; Domain=${cookie.domain}"
            val secureAttr = if (cookie.secure) "; Secure" else ""
            "${cookie.name}=${cookie.value}; Path=${cookie.path}$domainAttr$secureAttr"
        }
    }

    fun adoptRawCookieHeader(url: String, rawCookieHeader: String?) {
        val parsed = url.toHttpUrlOrNull() ?: return
        val raw = rawCookieHeader?.trim().orEmpty()
        if (raw.isEmpty()) return
        val host = parsed.host.lowercase(Locale.US)
        val parsedCookies = raw.split(';').mapNotNull { pair ->
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) return@mapNotNull null
            val name = pair.substring(0, eqIdx).trim()
            val value = pair.substring(eqIdx + 1).trim()
            if (name.isEmpty()) return@mapNotNull null
            runCatching {
                okhttp3.Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain(host)
                    .path("/")
                    .build()
            }.getOrNull()
        }
        if (parsedCookies.isNotEmpty()) {
            sessionCookieJar.saveFromResponse(parsed, parsedCookies)
        }
    }

    private fun extractDecodedXsrfToken(url: okhttp3.HttpUrl): String? {
        val raw = sessionCookieJar.loadForRequest(url)
            .firstOrNull { it.name.equals("XSRF-TOKEN", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
    }

    fun clearResolvedPaymentCache() {
        paymentUrlCache.clear()
    }

    fun clearPaymentUrlCache() {
        paymentUrlCache.clear()
        verifiedWebSessionHosts.clear()
        unsupportedApiPathsByHost.clear()
        billingRatesCache.clear()
        historyCache.clear()
        sessionCookiesByHost.clear()
        resolvedDevicesEndpointByHost.clear()
        resolvedPayBillStrategyByHost.clear()
        discoveredPlanIdsByHost.clear()
        planDiscoveryAttemptedAtByHost.clear()
        prewarmedHosts.clear()
    }

    fun hasCachedPayBillStrategy(
        gatewayUrl: String,
        vehicleCount: Int,
        periodMonths: Int?
    ): Boolean {
        val base = gatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
        val baseHost = base.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: return false
        val isYearly = (periodMonths ?: 1) >= 12
        val key = "$baseHost|${if (vehicleCount > 1) "multi" else "single"}|${if (isYearly) "1y" else "1m"}"
        return resolvedPayBillStrategyByHost.containsKey(key)
    }

    fun hasCompletedYearlyPlanDiscovery(gatewayUrl: String): Boolean {
        val base = gatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
        val baseHost = base.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: return true
        return discoveredPlanIdsByHost.containsKey("$baseHost|1y") ||
            planDiscoveryAttemptedAtByHost.containsKey(baseHost)
    }

    fun hasFreshVerifiedWebSession(gatewayUrl: String): Boolean {
        val base = gatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
        val last = verifiedWebSessionHosts[base] ?: return false
        return System.currentTimeMillis() - last < 900_000L
    }

    suspend fun prewarmGatewayConnection(gatewayUrl: String) = withContext(Dispatchers.IO) {
        val base = gatewayUrl.trim().trimEnd('/').ifBlank { return@withContext }
        val baseHost = base.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: return@withContext
        val now = System.currentTimeMillis()
        val last = prewarmedHosts[baseHost] ?: 0L
        if (now - last < 90_000L) return@withContext
        prewarmedHosts[baseHost] = now
        val warmClient = client.newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
        val req = Request.Builder()
            .url("$base/login")
            .head()
            .build()
        runCatching {
            warmClient.newCall(req).execute().close()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> coalesceInFlight(
        key: String,
        block: suspend () -> Result<T>
    ): Result<T> {
        val existing = inFlightRequests[key] as? CompletableDeferred<Result<T>>
        if (existing != null) {
            AppTelemetryMonitor.recordCoalescedCall()
            return existing.await()
        }
        val created = CompletableDeferred<Result<T>>()
        val race = inFlightRequests.putIfAbsent(key, created as CompletableDeferred<Any?>) as? CompletableDeferred<Result<T>>
        if (race != null) {
            AppTelemetryMonitor.recordCoalescedCall()
            return race.await()
        }
        return try {
            val result = block()
            created.complete(result)
            result
        } catch (t: Throwable) {
            val failure = Result.failure<T>(t)
            created.complete(failure)
            if (t is kotlinx.coroutines.CancellationException) throw t
            failure
        } finally {
            inFlightRequests.remove(key, created)
        }
    }

    data class LoginGatewayResult(
        val apiHash: String,
        val resolvedGatewayUrl: String
    )

    class WebPortalRequiredException(
        val portalUrl: String,
        message: String
    ) : IllegalStateException(message)

    internal fun buildLoginGatewayCandidates(
        gatewayUrl: String,
        allowHttpFallback: Boolean = true
    ): List<String> {
        val raw = gatewayUrl.trim().trimEnd('/')
        if (raw.isEmpty()) return emptyList()
        val withScheme = if (raw.startsWith("http://", ignoreCase = true) ||
            raw.startsWith("https://", ignoreCase = true)
        ) {
            raw
        } else {
            "https://$raw"
        }
        val parsed = withScheme.toHttpUrlOrNull() ?: return listOf(withScheme)
        val scheme = parsed.scheme.lowercase(Locale.US)
        val host = parsed.host
        val port = parsed.port
        val defaultPort = (scheme == "https" && port == 443) || (scheme == "http" && port == 80)
        val portPart = if (defaultPort) "" else ":$port"
        val cleanPath = parsed.encodedPath.trimEnd('/').let { if (it == "/") "" else it }

        val candidates = LinkedHashSet<String>()
        val primary = "$scheme://$host$portPart$cleanPath"
        candidates.add(primary)
        if (cleanPath.isNotEmpty()) {
            candidates.add("$scheme://$host$portPart")
        }
        if (allowHttpFallback) {
            val altScheme = if (scheme == "https") "http" else "https"
            val altPortPart = when {
                (altScheme == "https" && port == 443) || (altScheme == "http" && port == 80) -> ""
                scheme == "https" && port == 443 -> ""
                scheme == "http" && port == 80 -> ""
                else -> ":$port"
            }
            candidates.add("$altScheme://$host$altPortPart$cleanPath")
            if (cleanPath.isNotEmpty()) {
                candidates.add("$altScheme://$host$altPortPart")
            }
        }
        return candidates.toList()
    }

    internal fun buildExpandedLoginCandidates(
        gatewayUrl: String,
        allowHttpFallback: Boolean = true
    ): List<String> {
        val baseParsed = gatewayUrl.trim().trimEnd('/').let { raw ->
            if (raw.startsWith("http://", ignoreCase = true) ||
                raw.startsWith("https://", ignoreCase = true)
            ) raw else "https://$raw"
        }.toHttpUrlOrNull() ?: return buildLoginGatewayCandidates(gatewayUrl, allowHttpFallback)

        val candidates = LinkedHashSet<String>()
        candidates.addAll(buildLoginGatewayCandidates(gatewayUrl, allowHttpFallback = false))

        val scheme = baseParsed.scheme.lowercase(Locale.US)
        val host = baseParsed.host.lowercase(Locale.US)
        val port = baseParsed.port
        val defaultPort = (scheme == "https" && port == 443) || (scheme == "http" && port == 80)
        val portPart = if (defaultPort) "" else ":$port"
        val cleanPath = baseParsed.encodedPath.trimEnd('/').let { if (it == "/") "" else it }

        val isIpOrLocal = host == "localhost" ||
            host.contains(":") ||
            host.all { it.isDigit() || it == '.' }
        if (!isIpOrLocal && host.contains(".")) {
            val altHost = if (host.startsWith("www.")) host.removePrefix("www.") else "www.$host"
            if (cleanPath.isNotEmpty()) {
                candidates.add("$scheme://$altHost$portPart$cleanPath")
            }
            candidates.add("$scheme://$altHost$portPart")
        }

        if (allowHttpFallback) {
            val firstPass = candidates.toList()
            for (entry in firstPass) {
                val parsed = entry.toHttpUrlOrNull() ?: continue
                val eScheme = parsed.scheme.lowercase(Locale.US)
                val ePort = parsed.port
                val eDefaultPort = (eScheme == "https" && ePort == 443) || (eScheme == "http" && ePort == 80)
                // Never upgrade an explicit custom-port or IP/local http:// URL (e.g. http://1.2.3.4:8082) to https:// on the same port.
                if (eScheme == "http" && (!eDefaultPort || isIpOrLocal)) continue
                val altScheme = if (eScheme == "https") "http" else "https"
                val altPortPart = if (eDefaultPort) "" else ":$ePort"
                val ePath = parsed.encodedPath.trimEnd('/').let { if (it == "/") "" else it }
                candidates.add("$altScheme://${parsed.host}$altPortPart$ePath")
            }
        }
        return candidates.toList()
    }

    suspend fun login(
        gatewayUrl: String,
        identifier: String,
        password: String
    ): Result<String> = loginWithResolvedGateway(
        gatewayUrl = gatewayUrl,
        identifier = identifier,
        password = password,
        allowHttpFallback = true
    ).map { it.apiHash }

    suspend fun loginWithResolvedGateway(
        gatewayUrl: String,
        identifier: String,
        password: String,
        allowHttpFallback: Boolean = true
    ): Result<LoginGatewayResult> = withContext(Dispatchers.IO) {
        runCatching {
            val candidates = buildExpandedLoginCandidates(gatewayUrl, allowHttpFallback = allowHttpFallback)
            if (candidates.isEmpty()) {
                throw IllegalArgumentException("Invalid Server Link URL")
            }

            val trimmedId = identifier.trim()
            val reachableWebPortalBases = LinkedHashSet<String>()
            var lastError: Throwable? = null

            val endpointSuffixes = listOf(
                "/api/login",
                "/api/v1/login",
                "/api/v2/login",
                "/api/auth/login",
                "/api/user/login"
            )

            for (base in candidates) {
                var baseUnreachable = false
                for (suffix in endpointSuffixes) {
                    val endpoint = "$base$suffix"
                    val url = endpoint.toHttpUrlOrNull() ?: continue
                    val primaryAttempt = executeLoginRequest(
                        url = url,
                        fields = mapOf(
                            "email" to trimmedId,
                            "password" to password
                        )
                    )
                    if (primaryAttempt.isSuccess) {
                        return@runCatching primaryAttempt.getOrThrow()
                    }

                    val primaryErr = primaryAttempt.exceptionOrNull()
                    if (primaryErr is NonJsonLoginException && primaryErr.reachableBaseUrl.isNotBlank()) {
                        reachableWebPortalBases.add(primaryErr.reachableBaseUrl)
                    }

                    if (primaryErr is ApiAuthRejectedException) {
                        val fallbackAttempt = executeLoginRequest(
                            url = url,
                            fields = mapOf(
                                "email" to trimmedId,
                                "username" to trimmedId,
                                "phone" to trimmedId,
                                "login" to trimmedId,
                                "mobile" to trimmedId,
                                "user" to trimmedId,
                                "password" to password
                            )
                        )
                        if (fallbackAttempt.isSuccess) {
                            return@runCatching fallbackAttempt.getOrThrow()
                        }
                        val fallbackErr = fallbackAttempt.exceptionOrNull() ?: primaryErr
                        if (fallbackErr is NonJsonLoginException && fallbackErr.reachableBaseUrl.isNotBlank()) {
                            reachableWebPortalBases.add(fallbackErr.reachableBaseUrl)
                        }
                        if (!isEndpointUnavailableError(fallbackErr.message)) {
                            throw fallbackErr
                        }
                        if (lastError == null || !isTransportFailure(fallbackErr)) {
                            lastError = fallbackErr
                        }
                        continue
                    }

                    if (primaryErr != null) {
                        if (lastError == null || !isTransportFailure(primaryErr) || isTransportFailure(lastError)) {
                            lastError = primaryErr
                        }
                        if (isTransportFailure(primaryErr)) {
                            baseUnreachable = true
                            break
                        }
                    }
                }
                if (baseUnreachable) continue
            }

            // Secondary probes on reachable hosts: Traccar (/api/session), GPS-Server.net (func/fn_connect.php), & HTML form/cookie recovery
            val probeBases = reachableWebPortalBases.ifEmpty { LinkedHashSet(candidates) }
            for (base in probeBases) {
                val traccarAttempt = tryLoginTraccar(base, trimmedId, password)
                if (traccarAttempt.isSuccess) {
                    return@runCatching traccarAttempt.getOrThrow()
                }
                val traccarErr = traccarAttempt.exceptionOrNull()
                if (traccarErr is ApiAuthRejectedException) {
                    throw traccarErr
                }

                val gpsServerAttempt = tryLoginGpsServerNet(base, trimmedId, password)
                if (gpsServerAttempt.isSuccess) {
                    return@runCatching gpsServerAttempt.getOrThrow()
                }
                val gpsServerErr = gpsServerAttempt.exceptionOrNull()
                if (gpsServerErr is ApiAuthRejectedException) {
                    throw gpsServerErr
                }

                val webHashAttempt = tryLoginViaLaravelWebSession(base, trimmedId, password)
                if (webHashAttempt.isSuccess) {
                    return@runCatching webHashAttempt.getOrThrow()
                }
                val webErr = webHashAttempt.exceptionOrNull()
                if (webErr is ApiAuthRejectedException) {
                    throw webErr
                }
            }

            val webFallback = reachableWebPortalBases.firstOrNull()
            if (!webFallback.isNullOrBlank()) {
                throw WebPortalRequiredException(
                    portalUrl = webFallback,
                    message = "This server does not expose the JSON login API. Use Open Web Portal to sign in directly."
                )
            }

            throw (lastError ?: IllegalStateException("Authentication failed on ${candidates.first()}"))
        }
    }

    private fun isTransportFailure(error: Throwable): Boolean =
        error is java.io.IOException || error.cause is java.io.IOException

    private fun isEndpointUnavailableError(message: String?): Boolean {
        val lower = message?.lowercase(Locale.US)?.trim().orEmpty()
        if (lower.isEmpty()) return false
        return lower.contains("could not be found") ||
            lower.contains("route ") ||
            lower.contains("no route") ||
            lower.contains("method not allowed") ||
            (lower.contains("not found") &&
                !lower.contains("user") &&
                !lower.contains("email") &&
                !lower.contains("account") &&
                !lower.contains("credentials"))
    }

    private fun executeLoginRequest(
        url: okhttp3.HttpUrl,
        fields: Map<String, String>
    ): Result<LoginGatewayResult> = runCatching {
        val formBuilder = FormBody.Builder()
        fields.forEach { (k, v) -> formBuilder.add(k, v) }
        val postRequest = Request.Builder()
            .url(url)
            .post(formBuilder.build())
            .header("Accept", "application/json")
            .build()

        val postAttempt = parseLoginHttpCall(postRequest)
        if (postAttempt.isSuccess) {
            return@runCatching postAttempt.getOrThrow()
        }

        val postErr = postAttempt.exceptionOrNull()
        val shouldTryAlternatives = postErr is NonJsonLoginException ||
            postErr is MethodRejectedLoginException ||
            (postErr is ApiAuthRejectedException && isEndpointUnavailableError(postErr.message))
        if (shouldTryAlternatives) {
            val getUrlBuilder = url.newBuilder().addQueryParameter("lang", "en")
            fields.forEach { (k, v) -> getUrlBuilder.addQueryParameter(k, v) }
            val getRequest = Request.Builder()
                .url(getUrlBuilder.build())
                .get()
                .header("Accept", "application/json")
                .build()
            val getAttempt = parseLoginHttpCall(getRequest)
            if (getAttempt.isSuccess) {
                return@runCatching getAttempt.getOrThrow()
            }
            val getErr = getAttempt.exceptionOrNull()
            if (getErr is ApiAuthRejectedException && !isEndpointUnavailableError(getErr.message)) {
                throw getErr
            }

            val jsonPayload = fields.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
                val escK = k.replace("\\", "\\\\").replace("\"", "\\\"")
                val escV = v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r")
                "\"$escK\":\"$escV\""
            }
            val jsonMediaType = okhttp3.MediaType.Companion.run { "application/json; charset=utf-8".toMediaType() }
            val jsonBody = okhttp3.RequestBody.Companion.run { jsonPayload.toRequestBody(jsonMediaType) }
            val jsonRequest = Request.Builder()
                .url(url)
                .post(jsonBody)
                .header("Accept", "application/json")
                .build()
            val jsonAttempt = parseLoginHttpCall(jsonRequest)
            if (jsonAttempt.isSuccess) {
                return@runCatching jsonAttempt.getOrThrow()
            }
            val jsonErr = jsonAttempt.exceptionOrNull()
            if (jsonErr is ApiAuthRejectedException && !isEndpointUnavailableError(jsonErr.message)) {
                throw jsonErr
            }
        }

        throw (postErr ?: IllegalStateException("Authentication failed"))
    }

    private class NonJsonLoginException(
        val reachableBaseUrl: String,
        message: String
    ) : IllegalStateException(message)

    private class MethodRejectedLoginException(message: String) : IllegalStateException(message)
    private class ApiAuthRejectedException(message: String) : IllegalStateException(message)

    private data class LoginHttpOutcome(
        val code: Int,
        val finalUrl: okhttp3.HttpUrl,
        val body: String
    )

    private fun executeHttpFollowingLoginRedirects(initialRequest: Request): LoginHttpOutcome {
        var currentReq = initialRequest
        var hops = 0
        while (true) {
            loginNoRedirectClient.newCall(currentReq).execute().use { response ->
                val code = response.code
                val isRedirect = code == 301 || code == 302 || code == 303 || code == 307 || code == 308
                val location = if (isRedirect) response.header("Location") else null
                val nextUrl = if (!location.isNullOrBlank()) currentReq.url.resolve(location) else null
                if (isRedirect && nextUrl != null && hops < 5) {
                    val pathLower = nextUrl.encodedPath.lowercase(Locale.US)
                    val looksLikeApiTarget = pathLower.contains("/api/") ||
                        pathLower.endsWith("/session") ||
                        pathLower.endsWith("login.php") ||
                        code == 307 ||
                        code == 308
                    currentReq = if (currentReq.method.equals("POST", ignoreCase = true) && looksLikeApiTarget) {
                        currentReq.newBuilder()
                            .url(nextUrl)
                            .method("POST", currentReq.body)
                            .build()
                    } else {
                        Request.Builder()
                            .url(nextUrl)
                            .get()
                            .header("Accept", currentReq.header("Accept") ?: "text/html,application/json")
                            .build()
                    }
                    hops++
                } else {
                    val rawBody = response.body?.string().orEmpty()
                    return LoginHttpOutcome(
                        code = code,
                        finalUrl = response.request.url,
                        body = rawBody
                    )
                }
            }
        }
    }

    internal fun extractResolvedBaseUrl(responseUrl: okhttp3.HttpUrl): String {
        val scheme = responseUrl.scheme.lowercase(Locale.US)
        val host = responseUrl.host
        val port = responseUrl.port
        val defaultPort = (scheme == "https" && port == 443) || (scheme == "http" && port == 80)
        val portPart = if (defaultPort) "" else ":$port"
        var reqPath = responseUrl.encodedPath.trimEnd('/')
        val knownSuffixes = listOf(
            "/api/v2/login",
            "/api/v1/login",
            "/api/auth/login",
            "/api/user/login",
            "/api/login",
            "/api/session/token",
            "/api/session",
            "/api/get_user_data",
            "/api/get_devices",
            "/api/devices",
            "/mobile/func/fn_connect.php",
            "/func/fn_connect.php",
            "/mobile/func/fn_objects.php",
            "/func/fn_objects.php",
            "/authentication/create",
            "/authentication",
            "/auth/login",
            "/users/sign_in",
            "/sign-in",
            "/signin",
            "/login.php",
            "/login",
            "/objects",
            "/dashboard",
            "/tracking",
            "/home",
            "/index.php",
            "/index.html"
        )
        var matchedAny = false
        var changed: Boolean
        do {
            changed = false
            for (suffix in knownSuffixes) {
                if (reqPath.endsWith(suffix, ignoreCase = true)) {
                    reqPath = reqPath.dropLast(suffix.length).trimEnd('/')
                    changed = true
                    matchedAny = true
                    break
                }
            }
        } while (changed && reqPath.isNotEmpty())
        val basePath = if (matchedAny && reqPath != "/") reqPath else ""
        return "$scheme://$host$portPart$basePath"
    }

    internal fun extractJsonObjectLenient(rawBody: String): JSONObject? {
        val cleaned = rawBody.replace("\uFEFF", "").trim()
        if (cleaned.isEmpty()) return null
        runCatching { return JSONObject(cleaned) }
        val firstBrace = cleaned.indexOf('{')
        val lastBrace = cleaned.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            runCatching { return JSONObject(cleaned.substring(firstBrace, lastBrace + 1)) }
        }
        return null
    }

    internal fun extractJsonValueLenient(rawBody: String): Any? {
        val cleaned = rawBody.replace("\uFEFF", "").trim()
        if (cleaned.isEmpty()) return null
        runCatching {
            val v = JSONTokener(cleaned).nextValue()
            if (v is JSONObject || v is JSONArray) return v
        }
        val firstObj = cleaned.indexOf('{')
        val firstArr = cleaned.indexOf('[')
        val startIdx = listOf(firstObj, firstArr).filter { it >= 0 }.minOrNull() ?: return null
        return runCatching {
            val v = JSONTokener(cleaned.substring(startIdx)).nextValue()
            if (v is JSONObject || v is JSONArray) v else null
        }.getOrNull()
    }

    private fun parseLoginHttpCall(request: Request): Result<LoginGatewayResult> = runCatching {
        val outcome = executeHttpFollowingLoginRedirects(request)
        val resolvedBase = extractResolvedBaseUrl(outcome.finalUrl)
        if (outcome.code == 405) {
            throw MethodRejectedLoginException("HTTP 405")
        }
        if (outcome.code == 404 || outcome.code == 501) {
            throw NonJsonLoginException(
                reachableBaseUrl = resolvedBase,
                message = "Endpoint not available (HTTP ${outcome.code})"
            )
        }
        if (outcome.body.isBlank()) {
            throw NonJsonLoginException(
                reachableBaseUrl = resolvedBase,
                message = "Empty server response (${outcome.code})"
            )
        }
        val json = extractJsonObjectLenient(outcome.body) ?: throw NonJsonLoginException(
            reachableBaseUrl = resolvedBase,
            message = "Server did not return a JSON API login response (HTTP ${outcome.code}). Check Server Link or tap Open Web Portal."
        )
        val hash = extractApiHash(json)
        if (!hash.isNullOrBlank()) {
            return@runCatching LoginGatewayResult(
                apiHash = hash,
                resolvedGatewayUrl = resolvedBase
            )
        }
        val errorMessage = extractErrorMessage(json)
            ?: "Authentication failed (${outcome.code})"
        if (isEndpointUnavailableError(errorMessage)) {
            throw NonJsonLoginException(
                reachableBaseUrl = resolvedBase,
                message = errorMessage
            )
        }
        throw ApiAuthRejectedException(errorMessage)
    }

    private fun extractApiHash(json: JSONObject): String? {
        fun readTokenFrom(obj: JSONObject): String? {
            val candidate = obj.optString("user_api_hash")
                .ifBlank { obj.optString("api_hash") }
                .ifBlank { obj.optString("hash") }
                .ifBlank { obj.optString("token") }
                .ifBlank { obj.optString("api_token") }
                .ifBlank { obj.optString("access_token") }
                .ifBlank { obj.optString("auth_token") }
                .ifBlank { obj.optString("key") }
            return candidate.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        }

        readTokenFrom(json)?.let { return it }
        listOf("data", "item", "user", "result", "response").forEach { key ->
            val nested = json.optJSONObject(key) ?: return@forEach
            readTokenFrom(nested)?.let { return it }
            nested.optJSONObject("user")?.let { deeplyNested ->
                readTokenFrom(deeplyNested)?.let { return it }
            }
        }
        return null
    }

    private fun tryLoginTraccar(
        base: String,
        identifier: String,
        password: String
    ): Result<LoginGatewayResult> = runCatching {
        val sessionUrl = "$base/api/session".toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid Traccar session URL")
        val form = FormBody.Builder()
            .add("email", identifier)
            .add("password", password)
            .build()
        val formReq = Request.Builder()
            .url(sessionUrl)
            .post(form)
            .header("Accept", "application/json")
            .build()
        var outcome = executeHttpFollowingLoginRedirects(formReq)
        if (outcome.code !in 200..299 && outcome.code != 401) {
            val escId = identifier.replace("\\", "\\\\").replace("\"", "\\\"")
            val escPw = password.replace("\\", "\\\\").replace("\"", "\\\"")
            val jsonMedia = okhttp3.MediaType.Companion.run { "application/json; charset=utf-8".toMediaType() }
            val jsonReqBody = okhttp3.RequestBody.Companion.run {
                """{"email":"$escId","password":"$escPw"}""".toRequestBody(jsonMedia)
            }
            val jsonOutcome = runCatching {
                executeHttpFollowingLoginRedirects(
                    Request.Builder()
                        .url(sessionUrl)
                        .post(jsonReqBody)
                        .header("Accept", "application/json")
                        .build()
                )
            }.getOrNull()
            if (jsonOutcome != null && (jsonOutcome.code in 200..299 || jsonOutcome.code == 401)) {
                outcome = jsonOutcome
            }
        }
        val resolvedBase = extractResolvedBaseUrl(outcome.finalUrl).ifBlank { base }
        if (outcome.code == 401) {
            val serverCheck = runCatching {
                val checkReq = Request.Builder()
                    .url("$resolvedBase/api/server")
                    .get()
                    .header("Accept", "application/json")
                    .build()
                executeHttpFollowingLoginRedirects(checkReq)
            }.getOrNull()
            if (serverCheck != null && serverCheck.code == 200 &&
                extractJsonObjectLenient(serverCheck.body)?.has("version") == true
            ) {
                throw ApiAuthRejectedException("Wrong email/username or password.")
            }
            throw IllegalStateException("Traccar 401 unverified")
        }
        if (outcome.code in 200..299) {
            val json = extractJsonObjectLenient(outcome.body)
                ?: throw IllegalStateException("Non-JSON /api/session response")
            val hasUserShape = json.has("id") && (
                json.has("email") ||
                    json.has("username") ||
                    json.has("administrator") ||
                    json.has("name") ||
                    json.has("login")
                )
            if (!hasUserShape) {
                throw IllegalStateException("Not a Traccar user payload")
            }
            val tokenStr = runCatching {
                val tokenUrl = "$resolvedBase/api/session/token".toHttpUrlOrNull() ?: return@runCatching ""
                val tokenReq = Request.Builder()
                    .url(tokenUrl)
                    .post(FormBody.Builder().build())
                    .header("Accept", "text/plain, application/json")
                    .build()
                val tokenOutcome = executeHttpFollowingLoginRedirects(tokenReq)
                if (tokenOutcome.code in 200..299) {
                    val trimmed = tokenOutcome.body.trim()
                    if (trimmed.isNotBlank() && !trimmed.startsWith("<")) {
                        extractJsonObjectLenient(trimmed)?.optString("token")?.ifBlank { trimmed } ?: trimmed
                    } else ""
                } else ""
            }.getOrDefault("")
            val encodedToken = "$TRACCAR_TOKEN_PREFIX$tokenStr"
            return@runCatching LoginGatewayResult(
                apiHash = encodedToken,
                resolvedGatewayUrl = resolvedBase
            )
        }
        throw IllegalStateException("Traccar endpoint unavailable (${outcome.code})")
    }

    private fun tryLoginGpsServerNet(
        base: String,
        identifier: String,
        password: String
    ): Result<LoginGatewayResult> = runCatching {
        val connectEndpoints = listOf("$base/func/fn_connect.php", "$base/mobile/func/fn_connect.php")
        for (endpoint in connectEndpoints) {
            val url = endpoint.toHttpUrlOrNull() ?: continue
            val form = FormBody.Builder()
                .add("cmd", "login")
                .add("username", identifier)
                .add("password", password)
                .add("remember_me", "true")
                .add("mobile", "false")
                .build()
            val req = Request.Builder()
                .url(url)
                .post(form)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Origin", base)
                .header("Referer", "$base/")
                .header("Accept", "text/plain, application/json, */*")
                .build()
            val outcome = executeHttpFollowingLoginRedirects(req)
            if (outcome.code !in 200..299) continue
            val bodyTrimmed = outcome.body.replace("\uFEFF", "").trim()
            val upper = bodyTrimmed.uppercase(Locale.US)
            if (upper.contains("ERROR_USERNAME_PASSWORD_INCORRECT") ||
                upper.contains("ERROR_USERNAME_OR_PASSWORD_INCORRECT") ||
                upper.contains("ERROR_ACCOUNT_LOCKED") ||
                upper.contains("ERROR_API_KEY_INVALID") ||
                upper.contains("ERROR_PASSWORD_INCORRECT") ||
                upper.contains("ERROR_EMAIL_NOT_FOUND")
            ) {
                throw ApiAuthRejectedException("Wrong username or password.")
            }
            if (upper.startsWith("LOGIN_TRACKING") ||
                upper.startsWith("LOGIN_CPANEL") ||
                upper.startsWith("LOGIN_ADMIN")
            ) {
                val resolvedOrigin = extractResolvedBaseUrl(outcome.finalUrl).ifBlank { base }
                return@runCatching LoginGatewayResult(
                    apiHash = "${GPSSERVER_TOKEN_PREFIX}session",
                    resolvedGatewayUrl = resolvedOrigin
                )
            }
        }
        throw IllegalStateException("Not a GPS-Server.net endpoint")
    }

    private fun fetchLandingPageFollowingMetaRedirects(startUrl: okhttp3.HttpUrl): LoginHttpOutcome? {
        var currentUrl = startUrl
        repeat(3) {
            val outcome = runCatching {
                executeHttpFollowingLoginRedirects(
                    Request.Builder()
                        .url(currentUrl)
                        .get()
                        .header("Accept", "text/html,application/xhtml+xml")
                        .build()
                )
            }.getOrNull() ?: return null
            if (outcome.code !in 200..299) return outcome
            val html = outcome.body
            if (html.contains("type=\"password\"", ignoreCase = true) ||
                html.contains("type='password'", ignoreCase = true)
            ) {
                return outcome
            }
            val metaTarget = Regex(
                """http-equiv=["']refresh["'][^>]*content=["'][^"']*url\s*=\s*([^"'\s>]+)["']""",
                RegexOption.IGNORE_CASE
            ).find(html)?.groupValues?.getOrNull(1)
                ?: Regex(
                    """window\.location(?:\.href)?\s*=\s*["']([^"']+)["']""",
                    RegexOption.IGNORE_CASE
                ).find(html)?.groupValues?.getOrNull(1)
            val resolvedNext = if (!metaTarget.isNullOrBlank()) outcome.finalUrl.resolve(metaTarget) else null
            if (resolvedNext != null && resolvedNext != outcome.finalUrl) {
                currentUrl = resolvedNext
            } else {
                return outcome
            }
        }
        return null
    }

    private fun tryLoginViaLaravelWebSession(
        base: String,
        identifier: String,
        password: String
    ): Result<LoginGatewayResult> = runCatching {
        val loginCandidates = listOf(
            base,
            "$base/login",
            "$base/authentication/create",
            "$base/index.php",
            "$base/auth/login",
            "$base/signin"
        ).distinct()
        val seenUrls = HashSet<String>()
        for (loginPageUrl in loginCandidates) {
            val pageHttpUrl = loginPageUrl.toHttpUrlOrNull() ?: continue
            val pageOutcome = fetchLandingPageFollowingMetaRedirects(pageHttpUrl) ?: continue
            if (pageOutcome.code !in 200..299) continue
            val finalUrlStr = pageOutcome.finalUrl.toString()
            if (!seenUrls.add(finalUrlStr)) continue
            val html = pageOutcome.body
            if (!html.contains("type=\"password\"", ignoreCase = true) &&
                !html.contains("type='password'", ignoreCase = true)
            ) {
                continue
            }

            // Locate the login <form> block if present
            val formMatches = Regex("""<form\b[\s\S]*?</form>""", RegexOption.IGNORE_CASE).findAll(html)
            val loginFormHtml = formMatches.firstOrNull {
                it.value.contains("type=\"password\"", ignoreCase = true) ||
                    it.value.contains("type='password'", ignoreCase = true)
            }?.value ?: html

            val csrfToken = Regex(
                """name=["']_token["'][^>]*value=["']([^"']+)["']""",
                RegexOption.IGNORE_CASE
            ).find(loginFormHtml)?.groupValues?.getOrNull(1)
                ?: Regex(
                    """value=["']([^"']+)["'][^>]*name=["']_token["']""",
                    RegexOption.IGNORE_CASE
                ).find(loginFormHtml)?.groupValues?.getOrNull(1)
                ?: Regex(
                    """name=["']csrf-token["'][^>]*content=["']([^"']+)["']""",
                    RegexOption.IGNORE_CASE
                ).find(html)?.groupValues?.getOrNull(1)
                ?: ""

            val rawAction = Regex(
                """<form[^>]*action=["']([^"']*)["']""",
                RegexOption.IGNORE_CASE
            ).find(loginFormHtml)?.groupValues?.getOrNull(1)
            val postTargetUrl = if (!rawAction.isNullOrBlank()) {
                pageOutcome.finalUrl.resolve(rawAction) ?: pageOutcome.finalUrl
            } else {
                pageOutcome.finalUrl
            }

            val inputRegex = Regex("""<input\b([^>]+)>""", RegexOption.IGNORE_CASE)
            val hiddenInputs = LinkedHashMap<String, String>()
            var discoveredUserField: String? = null
            var discoveredPasswordField: String? = null
            for (m in inputRegex.findAll(loginFormHtml)) {
                val attrs = m.groupValues[1]
                val name = Regex("""name=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(attrs)?.groupValues?.getOrNull(1) ?: continue
                val type = Regex("""type=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(attrs)?.groupValues?.getOrNull(1)?.lowercase(Locale.US) ?: "text"
                val value = Regex("""value=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
                    .find(attrs)?.groupValues?.getOrNull(1) ?: ""
                when {
                    type == "hidden" -> hiddenInputs[name] = value
                    type == "password" && discoveredPasswordField == null -> discoveredPasswordField = name
                    (type == "text" || type == "email" || type == "tel") &&
                        discoveredUserField == null &&
                        !name.contains("captcha", ignoreCase = true) -> {
                        discoveredUserField = name
                    }
                }
            }

            val primaryIdField = discoveredUserField ?: "email"
            val pwField = discoveredPasswordField ?: "password"
            val originHeader = "${pageOutcome.finalUrl.scheme}://${pageOutcome.finalUrl.host}" +
                if ((pageOutcome.finalUrl.scheme == "https" && pageOutcome.finalUrl.port == 443) ||
                    (pageOutcome.finalUrl.scheme == "http" && pageOutcome.finalUrl.port == 80)
                ) "" else ":${pageOutcome.finalUrl.port}"

            fun submitWebLoginForm(idFieldName: String): LoginHttpOutcome {
                val formBuilder = FormBody.Builder().apply {
                    hiddenInputs.forEach { (k, v) -> add(k, v) }
                    if (csrfToken.isNotBlank() && !hiddenInputs.containsKey("_token")) {
                        add("_token", csrfToken)
                    }
                    add(idFieldName, identifier)
                    add(pwField, password)
                    if (!hiddenInputs.containsKey("remember")) add("remember", "1")
                }
                val reqBuilder = Request.Builder()
                    .url(postTargetUrl)
                    .post(formBuilder.build())
                    .header("Origin", originHeader)
                    .header("Referer", finalUrlStr)
                    .header("Accept", "text/html,application/json")
                if (csrfToken.isNotBlank()) {
                    reqBuilder.header("X-CSRF-TOKEN", csrfToken)
                }
                extractDecodedXsrfToken(postTargetUrl)?.let { xsrf ->
                    reqBuilder.header("X-XSRF-TOKEN", xsrf)
                }
                return executeHttpFollowingLoginRedirects(reqBuilder.build())
            }

            var postOutcome = submitWebLoginForm(primaryIdField)
            val initialLower = postOutcome.body.lowercase(Locale.US)
            if ((postOutcome.code == 422 || initialLower.contains("field is required")) &&
                discoveredUserField == null &&
                primaryIdField != "username"
            ) {
                postOutcome = submitWebLoginForm("username")
            }

            val postBody = postOutcome.body
            val resolvedOrigin = extractResolvedBaseUrl(postOutcome.finalUrl).ifBlank { base }

            extractJsonObjectLenient(postBody)?.let { postJson ->
                extractApiHash(postJson)?.let { h ->
                    return@runCatching LoginGatewayResult(apiHash = h, resolvedGatewayUrl = resolvedOrigin)
                }
            }

            val hashRegex = Regex(
                """(?:user_api_hash|api_hash)["']?\s*[:=]\s*["']([A-Za-z0-9$./_=-]{8,})["']""",
                RegexOption.IGNORE_CASE
            )
            val directHtmlHash = hashRegex.find(postBody)?.groupValues?.getOrNull(1)
            if (!directHtmlHash.isNullOrBlank()) {
                return@runCatching LoginGatewayResult(apiHash = directHtmlHash, resolvedGatewayUrl = resolvedOrigin)
            }

            val lowerPost = postBody.lowercase(Locale.US)
            if (lowerPost.contains("these credentials do not match") ||
                lowerPost.contains("wrong login or password") ||
                lowerPost.contains("invalid email or password") ||
                lowerPost.contains("incorrect password") ||
                lowerPost.contains("wrong username or password")
            ) {
                throw ApiAuthRejectedException("Wrong login or password.")
            }

            val hasSessionCookie = getSessionCookieHeaders(resolvedOrigin).any {
                it.contains("laravel_session", ignoreCase = true) ||
                    it.contains("session", ignoreCase = true) ||
                    it.contains("PHPSESSID", ignoreCase = true) ||
                    it.contains("JSESSIONID", ignoreCase = true)
            }
            if (hasSessionCookie) {
                for (probeUrl in listOf(
                    "$resolvedOrigin/api/get_user_data",
                    "$resolvedOrigin/objects",
                    "$resolvedOrigin/dashboard",
                    "$resolvedOrigin/"
                )) {
                    val parsedProbe = probeUrl.toHttpUrlOrNull() ?: continue
                    val probeOutcome = runCatching {
                        executeHttpFollowingLoginRedirects(
                            Request.Builder()
                                .url(parsedProbe)
                                .get()
                                .header("Accept", "application/json,text/html")
                                .build()
                        )
                    }.getOrNull() ?: continue
                    extractJsonObjectLenient(probeOutcome.body)?.let { probeJson ->
                        extractApiHash(probeJson)?.let { h ->
                            return@runCatching LoginGatewayResult(apiHash = h, resolvedGatewayUrl = resolvedOrigin)
                        }
                    }
                    val htmlHash = hashRegex.find(probeOutcome.body)?.groupValues?.getOrNull(1)
                    if (!htmlHash.isNullOrBlank()) {
                        return@runCatching LoginGatewayResult(apiHash = htmlHash, resolvedGatewayUrl = resolvedOrigin)
                    }
                }

                // Try cookie-authenticated GPSWOX get_devices or /objects/items directly if session cookie alone grants API access
                val cookieGpswoxUrl = listOf(
                    "$resolvedOrigin/api/get_devices?lang=en" to null,
                    "$resolvedOrigin/objects/items" to "cookie:/objects/items",
                    "$resolvedOrigin/api/v1/devices" to "cookie:/api/v1/devices",
                    "$resolvedOrigin/api/vehicles" to "cookie:/api/vehicles",
                    "$resolvedOrigin/api/objects" to "cookie:/api/objects"
                )
                for ((probeEndpoint, endpointSpec) in cookieGpswoxUrl) {
                    val outcome = runCatching {
                        val devicesUrl = probeEndpoint.toHttpUrlOrNull() ?: return@runCatching null
                        executeHttpFollowingLoginRedirects(
                            Request.Builder()
                                .url(devicesUrl)
                                .get()
                                .header("Accept", "application/json, text/plain, */*")
                                .header("X-Requested-With", "XMLHttpRequest")
                                .build()
                        )
                    }.getOrNull() ?: continue
                    if (outcome.code in 200..299 && outcome.body.isNotBlank()) {
                        val parsedVehicles = runCatching { parseDevicesResponse(outcome.body) }.getOrNull()
                        if (!parsedVehicles.isNullOrEmpty()) {
                            if (endpointSpec != null) {
                                resolvedDevicesEndpointByHost[resolvedOrigin] = endpointSpec
                            }
                            return@runCatching LoginGatewayResult(
                                apiHash = "${WEB_COOKIE_SESSION_PREFIX}active",
                                resolvedGatewayUrl = resolvedOrigin
                            )
                        }
                    }
                }

                // Try cookie-authenticated Traccar /api/devices
                val traccarCookieOk = runCatching {
                    val devicesUrl = "$resolvedOrigin/api/devices".toHttpUrlOrNull() ?: return@runCatching false
                    val outcome = executeHttpFollowingLoginRedirects(
                        Request.Builder().url(devicesUrl).get().header("Accept", "application/json").build()
                    )
                    outcome.code in 200..299 && extractJsonValueLenient(outcome.body) is JSONArray
                }.getOrDefault(false)
                if (traccarCookieOk) {
                    return@runCatching LoginGatewayResult(
                        apiHash = TRACCAR_TOKEN_PREFIX,
                        resolvedGatewayUrl = resolvedOrigin
                    )
                }

                // Try cookie-authenticated GPS-Server.net /func/fn_objects.php (POST & GET fallback)
                val gpsServerCookieOk = runCatching {
                    val objUrl = "$resolvedOrigin/func/fn_objects.php".toHttpUrlOrNull() ?: return@runCatching false
                    val postOut = executeHttpFollowingLoginRedirects(
                        Request.Builder()
                            .url(objUrl)
                            .post(
                                FormBody.Builder()
                                    .add("cmd", "load_object_data")
                                    .add("page", "1")
                                    .add("rows", "1000")
                                    .build()
                            )
                            .header("X-Requested-With", "XMLHttpRequest")
                            .header("Accept", "application/json, text/plain, */*")
                            .build()
                    )
                    if (postOut.code in 200..299 && extractJsonValueLenient(postOut.body) != null) {
                        true
                    } else {
                        val getUrl = objUrl.newBuilder()
                            .addQueryParameter("cmd", "load_object_data")
                            .addQueryParameter("page", "1")
                            .addQueryParameter("rows", "1000")
                            .build()
                        val getOut = executeHttpFollowingLoginRedirects(
                            Request.Builder()
                                .url(getUrl)
                                .get()
                                .header("X-Requested-With", "XMLHttpRequest")
                                .header("Accept", "application/json, text/plain, */*")
                                .build()
                        )
                        getOut.code in 200..299 && extractJsonValueLenient(getOut.body) != null
                    }
                }.getOrDefault(false)
                if (gpsServerCookieOk) {
                    return@runCatching LoginGatewayResult(
                        apiHash = "${GPSSERVER_TOKEN_PREFIX}session",
                        resolvedGatewayUrl = resolvedOrigin
                    )
                }
            }
        }
        throw IllegalStateException("Web hash recovery unavailable")
    }

    data class DevicesLatestDelta(
        val serverTimeSec: Long,
        val updates: List<FleetVehicle>
    )

    fun isLatestDeltaUnsupported(gatewayUrl: String): Boolean {
        val base = gatewayUrl.trim().trimEnd('/')
        return latestDeltaUnsupportedHosts.contains(base)
    }

    private fun isTraccarSessionHash(apiHash: String): Boolean =
        apiHash.startsWith(TRACCAR_TOKEN_PREFIX)

    private fun isGpsServerNetSessionHash(apiHash: String): Boolean =
        apiHash.startsWith(GPSSERVER_TOKEN_PREFIX)

    private fun isWebCookieSessionHash(apiHash: String): Boolean =
        apiHash.startsWith(WEB_COOKIE_SESSION_PREFIX)

    private fun isCustomEndpointSessionHash(apiHash: String): Boolean =
        apiHash.startsWith(CUSTOM_ENDPOINT_PREFIX)

    private fun isSameRootDomain(hostA: String, hostB: String): Boolean {
        val a = hostA.lowercase(Locale.US).removePrefix("www.").trim()
        val b = hostB.lowercase(Locale.US).removePrefix("www.").trim()
        if (a.isBlank() || b.isBlank()) return false
        if (a == b || a.endsWith(".$b") || b.endsWith(".$a")) return true
        fun root(host: String): String {
            val parts = host.split('.').filter { it.isNotBlank() }
            if (parts.size <= 2) return host
            val secondLast = parts[parts.size - 2]
            return if (secondLast in setOf("com", "co", "net", "org", "gov", "edu", "ac") && parts.size >= 3) {
                parts.takeLast(3).joinToString(".")
            } else {
                parts.takeLast(2).joinToString(".")
            }
        }
        return root(a) == root(b)
    }

    private fun fetchGpsServerNetDevices(base: String): List<FleetVehicle> {
        val candidateRequests = mutableListOf<Request>()
        "$base/func/fn_objects.php".toHttpUrlOrNull()?.let { objectsUrl ->
            val form = FormBody.Builder()
                .add("cmd", "load_object_data")
                .add("page", "1")
                .add("rows", "1000")
                .build()
            candidateRequests.add(
                Request.Builder()
                    .url(objectsUrl)
                    .post(form)
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("Origin", base)
                    .header("Referer", "$base/")
                    .header("Accept", "application/json, text/plain, */*")
                    .build()
            )
            objectsUrl.newBuilder()
                .addQueryParameter("cmd", "load_object_data")
                .addQueryParameter("page", "1")
                .addQueryParameter("rows", "1000")
                .build()
                .let { getUrl ->
                    candidateRequests.add(
                        Request.Builder()
                            .url(getUrl)
                            .get()
                            .header("X-Requested-With", "XMLHttpRequest")
                            .header("Referer", "$base/")
                            .header("Accept", "application/json, text/plain, */*")
                            .build()
                    )
                }
        }
        "$base/mobile/func/fn_objects.php".toHttpUrlOrNull()?.let { mobileUrl ->
            val form = FormBody.Builder()
                .add("cmd", "load_object_data")
                .add("page", "1")
                .add("rows", "1000")
                .build()
            candidateRequests.add(
                Request.Builder()
                    .url(mobileUrl)
                    .post(form)
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("Origin", base)
                    .header("Referer", "$base/")
                    .header("Accept", "application/json, text/plain, */*")
                    .build()
            )
        }
        if (candidateRequests.isEmpty()) {
            throw IllegalArgumentException("Invalid GPS-Server URL")
        }

        var parsed: Any? = null
        var sawAuthFailure = false
        var lastHttpCode = 0
        for (req in candidateRequests) {
            val outcome = runCatching {
                livePollClient.newCall(req).execute().use { resp ->
                    val code = resp.code
                    val body = resp.body?.string().orEmpty()
                    code to body
                }
            }.getOrNull() ?: continue
            val (code, rawBody) = outcome
            lastHttpCode = code
            if (code == 401 || code == 403) {
                sawAuthFailure = true
                continue
            }
            if (code !in 200..299) continue
            val value = extractJsonValueLenient(rawBody)
            if (value != null) {
                parsed = value
                break
            }
        }
        if (parsed == null) {
            if (sawAuthFailure || lastHttpCode in 200..299) {
                throw IllegalStateException("Session expired. Please sign in again.")
            }
            throw IllegalStateException(
                if (lastHttpCode > 0) "Server error $lastHttpCode" else "Session expired. Please sign in again."
            )
        }
        val unwrapped: Any = if (parsed is JSONObject) {
            var candidate: Any = parsed
            for (wrapKey in listOf("objects", "data", "items", "result", "devices")) {
                val child = (candidate as? JSONObject)?.opt(wrapKey)
                if (child is JSONObject || child is JSONArray) {
                    candidate = child
                    break
                }
            }
            candidate
        } else {
            parsed
        }
        val items = mutableListOf<Pair<String, JSONObject>>()
        when (unwrapped) {
            is JSONObject -> {
                val keys = unwrapped.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val obj = unwrapped.optJSONObject(key) ?: continue
                    items.add(key to obj)
                }
            }
            is JSONArray -> {
                for (i in 0 until unwrapped.length()) {
                    val obj = unwrapped.optJSONObject(i) ?: continue
                    val imei = obj.optString("imei").ifBlank { i.toString() }
                    items.add(imei to obj)
                }
            }
        }
        return items.mapIndexed { idx, (keyImei, entry) ->
            val dObj = entry.optJSONObject("d") ?: entry.optJSONArray("d")?.optJSONObject(0)
            val dCompactArr = if (dObj == null) entry.optJSONArray("d") else null
            val dataObj = dObj ?: entry
            val paramsObj = dataObj.optJSONObject("params") ?: entry.optJSONObject("params")
            val imei = entry.optString("imei").ifBlank { keyImei }
            val numericId = imei.filter { it.isDigit() }.takeLast(12).toLongOrNull() ?: (idx + 1L)
            val name = entry.optString("name").ifBlank { entry.optString("plate_number") }.ifBlank { "Vehicle #$numericId" }
            val plate = entry.optString("plate_number").ifBlank { name }
            val compactLat = if (dCompactArr != null && dCompactArr.length() >= 4) {
                dCompactArr.optDouble(2, Double.NaN).takeIf { it.isFinite() }
            } else null
            val compactLng = if (dCompactArr != null && dCompactArr.length() >= 4) {
                dCompactArr.optDouble(3, Double.NaN).takeIf { it.isFinite() }
            } else null
            val compactAngle = if (dCompactArr != null && dCompactArr.length() >= 6) {
                dCompactArr.optDouble(5, Double.NaN).toFloat().takeIf { it.isFinite() }
            } else null
            val compactSpeed = if (dCompactArr != null && dCompactArr.length() >= 7) {
                dCompactArr.optDouble(6, Double.NaN).takeIf { it.isFinite() && it >= 0.0 }?.roundToInt()
            } else null
            val compactDt = if (dCompactArr != null && dCompactArr.length() >= 2) {
                dCompactArr.optString(1).ifBlank { dCompactArr.optString(0) }
            } else ""

            val lat = compactLat
                ?: dataObj.optDouble("lat", Double.NaN).takeIf { it.isFinite() }
                ?: entry.optDouble("lat", Double.NaN).takeIf { it.isFinite() }
                ?: 0.0
            val lng = compactLng
                ?: dataObj.optDouble("lng", Double.NaN).takeIf { it.isFinite() }
                ?: entry.optDouble("lng", Double.NaN).takeIf { it.isFinite() }
                ?: 0.0
            val speedKmh = compactSpeed
                ?: dataObj.optDouble("speed", Double.NaN).takeIf { it.isFinite() && it >= 0.0 }?.roundToInt()
                ?: entry.optDouble("speed", Double.NaN).takeIf { it.isFinite() && it >= 0.0 }?.roundToInt()
                ?: 0
            val angle = compactAngle
                ?: dataObj.optDouble("angle", Double.NaN).toFloat().takeIf { it.isFinite() }
                ?: entry.optDouble("angle", Double.NaN).toFloat().takeIf { it.isFinite() }
                ?: 0f
            val dtTracker = compactDt.ifBlank {
                dataObj.optString("dt_tracker").ifBlank { dataObj.optString("dt_server") }
            }.ifBlank { "—" }
            val connStr = entry.optString("conn").lowercase(Locale.US)
            val activeFlag = entry.optString("active", "true")
            val isActive = activeFlag != "false" && activeFlag != "0"
            val isOffline = connStr == "0" || connStr == "false" || dtTracker == "0000-00-00 00:00:00"
            val accVal = paramsObj?.optString("acc")?.trim()?.lowercase(Locale.US)
            val ignition = when (accVal) {
                "1", "true", "on" -> true
                "0", "false", "off" -> false
                else -> null
            }
            val motionStatus = when {
                isOffline -> VehicleMotionStatus.Stopped
                speedKmh > 1 -> VehicleMotionStatus.Moving
                ignition == true -> VehicleMotionStatus.Idle
                else -> VehicleMotionStatus.Stopped
            }
            FleetVehicle(
                id = numericId,
                name = name,
                imei = imei,
                plateNumber = plate,
                status = motionStatus,
                speedKmh = speedKmh,
                latitude = lat,
                longitude = lng,
                courseDegrees = angle,
                address = "",
                stopDuration = "—",
                ignitionOn = ignition,
                todayMileageKm = entry.optDouble("distance", Double.NaN).takeIf { it.isFinite() && it >= 0.0 },
                totalKm = entry.optDouble("odometer", Double.NaN).takeIf { it.isFinite() && it >= 0.0 },
                expirationDate = entry.optString("object_expire_dt").takeIf { it.isNotBlank() && it != "0000-00-00" && it != "null" },
                lastTime = dtTracker,
                onlineStatus = if (isOffline) "offline" else "online",
                isActive = isActive,
                isExpired = false,
                iconTypeKey = "car",
                simNumber = entry.optString("sim_number")
            )
        }
    }

    private fun extractTraccarBearerToken(apiHash: String): String =
        apiHash.removePrefix(TRACCAR_TOKEN_PREFIX).trim()

    private fun ensureTraccarCookieSessionIfNeeded(base: String, apiHash: String) {
        val bearer = extractTraccarBearerToken(apiHash)
        if (bearer.isBlank()) return
        val existingCookies = getSessionCookieHeaders(base)
        if (existingCookies.any { it.contains("JSESSIONID", ignoreCase = true) }) return
        runCatching {
            val sessionUrl = "$base/api/session".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("token", bearer)
                ?.build()
                ?: return@runCatching
            val req = Request.Builder().url(sessionUrl).get().build()
            livePollClient.newCall(req).execute().close()
        }
    }

    private fun fetchTraccarDevices(base: String, apiHash: String): List<FleetVehicle> {
        ensureTraccarCookieSessionIfNeeded(base, apiHash)
        val bearer = extractTraccarBearerToken(apiHash)
        fun traccarGet(path: String): String {
            val reqUrl = "$base$path".toHttpUrlOrNull()
                ?: throw IllegalArgumentException("Invalid Traccar URL")
            val builder = Request.Builder()
                .url(reqUrl)
                .get()
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache, no-store")
            if (bearer.isNotBlank()) {
                builder.header("Authorization", "Bearer $bearer")
            }
            livePollClient.newCall(builder.build()).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    throw IllegalStateException("Session expired. Please sign in again.")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Server error ${resp.code}")
                }
                return resp.body?.string().orEmpty()
            }
        }

        val devicesArr = extractJsonValueLenient(traccarGet("/api/devices")) as? JSONArray ?: JSONArray()
        val positionsArr = runCatching {
            extractJsonValueLenient(traccarGet("/api/positions")) as? JSONArray
        }.getOrNull() ?: JSONArray()

        val posByDeviceId = HashMap<Long, JSONObject>(positionsArr.length())
        for (i in 0 until positionsArr.length()) {
            val pos = positionsArr.optJSONObject(i) ?: continue
            val devId = pos.optLong("deviceId", -1L)
            if (devId >= 0L) {
                posByDeviceId[devId] = pos
            }
        }

        val vehicles = ArrayList<FleetVehicle>(devicesArr.length())
        for (i in 0 until devicesArr.length()) {
            val dev = devicesArr.optJSONObject(i) ?: continue
            val id = dev.optLong("id", -1L)
            if (id < 0L) continue
            val pos = posByDeviceId[id]
            val attrs = pos?.optJSONObject("attributes")
            val statusStr = dev.optString("status").lowercase(Locale.US)
            val isOffline = statusStr == "offline" || statusStr == "unknown"
            val knots = pos?.optDouble("speed", 0.0)?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            val speedKmh = (knots * 1.852).roundToInt().coerceAtLeast(0)
            val ignition = when {
                attrs?.has("ignition") == true -> attrs.optBoolean("ignition")
                else -> null
            }
            val motionStatus = when {
                isOffline -> VehicleMotionStatus.Stopped
                speedKmh > 1 -> VehicleMotionStatus.Moving
                ignition == true -> VehicleMotionStatus.Idle
                else -> VehicleMotionStatus.Stopped
            }
            val totalMeters = attrs?.optDouble("totalDistance", Double.NaN)?.takeIf { it.isFinite() && it >= 0.0 }
            val distanceMeters = attrs?.optDouble("distance", Double.NaN)?.takeIf { it.isFinite() && it >= 0.0 }
            vehicles.add(
                FleetVehicle(
                    id = id,
                    name = dev.optString("name").ifBlank { "Vehicle #$id" },
                    imei = dev.optString("uniqueId"),
                    plateNumber = dev.optString("plate"),
                    status = motionStatus,
                    speedKmh = speedKmh,
                    latitude = pos?.optDouble("latitude", 0.0)?.takeIf { it.isFinite() } ?: 0.0,
                    longitude = pos?.optDouble("longitude", 0.0)?.takeIf { it.isFinite() } ?: 0.0,
                    courseDegrees = (pos?.optDouble("course", 0.0)?.toFloat()?.takeIf { it.isFinite() } ?: 0f),
                    address = sanitizeAddressForDisplay(pos?.optString("address")).orEmpty(),
                    stopDuration = "—",
                    ignitionOn = ignition,
                    todayMileageKm = distanceMeters?.div(1000.0),
                    totalKm = totalMeters?.div(1000.0),
                    expirationDate = dev.optString("expirationTime").takeIf { it.isNotBlank() && it != "null" },
                    lastTime = dev.optString("lastUpdate").ifBlank { pos?.optString("fixTime").orEmpty() }.ifBlank { "—" },
                    onlineStatus = if (isOffline) "offline" else "online",
                    isActive = !dev.optBoolean("disabled", false),
                    isExpired = false,
                    iconTypeKey = dev.optString("category").ifBlank { "car" },
                    simNumber = dev.optString("phone")
                )
            )
        }
        return vehicles
    }

    private fun fetchCustomObservedEndpointDevices(base: String, apiHash: String): List<FleetVehicle> {
        val baseHttp = base.toHttpUrlOrNull() ?: throw IllegalArgumentException("Invalid gateway URL")
        val encodedPayload = apiHash.removePrefix(CUSTOM_ENDPOINT_PREFIX).trim()
        val jsonStr = runCatching {
            String(android.util.Base64.decode(encodedPayload, android.util.Base64.DEFAULT), Charsets.UTF_8)
        }.getOrNull() ?: throw IllegalStateException("Invalid custom endpoint descriptor")
        val spec = extractJsonObjectLenient(jsonStr)
            ?: throw IllegalStateException("Malformed custom endpoint descriptor")
        val targetUrlRaw = spec.optString("url").trim()
        val targetHttp = targetUrlRaw.toHttpUrlOrNull()
            ?: throw IllegalStateException("Invalid observed endpoint URL")
        if (targetHttp.scheme.lowercase(Locale.US) !in setOf("http", "https")) {
            throw IllegalStateException("Unsupported scheme for observed endpoint")
        }
        if (!isSameRootDomain(targetHttp.host, baseHttp.host)) {
            throw IllegalStateException("Cross-origin observed endpoint rejected")
        }

        val method = spec.optString("method", "GET").uppercase(Locale.US).let {
            if (it == "POST") "POST" else "GET"
        }
        val bodyStr = spec.optString("body")
        val contentType = spec.optString("contentType")
            .ifBlank { "application/x-www-form-urlencoded; charset=utf-8" }
        val authHeader = spec.optString("auth").trim()

        val reqBuilder = Request.Builder()
            .url(targetHttp)
            .header("Accept", "application/json, text/plain, */*")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", "$base/")
            .header("Cache-Control", "no-cache, no-store")
        if (authHeader.isNotBlank()) {
            reqBuilder.header("Authorization", authHeader)
        }
        if (method == "POST") {
            val mediaType = okhttp3.MediaType.Companion.run { contentType.toMediaTypeOrNull() ?: "application/x-www-form-urlencoded; charset=utf-8".toMediaType() }
            val reqBody = okhttp3.RequestBody.Companion.run { bodyStr.toRequestBody(mediaType) }
            reqBuilder.post(reqBody)
            reqBuilder.header("Origin", "${baseHttp.scheme}://${baseHttp.host}" + if ((baseHttp.scheme == "https" && baseHttp.port == 443) || (baseHttp.scheme == "http" && baseHttp.port == 80)) "" else ":${baseHttp.port}")
        } else {
            reqBuilder.get()
        }

        livePollClient.newCall(reqBuilder.build()).execute().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            if (resp.code == 401 || resp.code == 403) {
                throw IllegalStateException("Session expired. Please sign in again.")
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("Server error ${resp.code}")
            }
            return parseDevicesResponse(rawBody)
        }
    }

    private fun executeDevicesEndpointSpec(
        base: String,
        apiHash: String,
        spec: String
    ): List<FleetVehicle> {
        if (spec == "gpsserver:/func/fn_objects.php") {
            return fetchGpsServerNetDevices(base)
        }
        val useBearer = spec.startsWith("bearer:")
        val path = spec.substringAfter(":")
        val urlBuilder = "$base$path".toHttpUrlOrNull()?.newBuilder()
            ?: throw IllegalArgumentException("Invalid gateway URL")
        if (spec == "hash:/api/get_devices") {
            urlBuilder.addQueryParameter("lang", "en")
            if (!isWebCookieSessionHash(apiHash)) {
                urlBuilder.addQueryParameter("user_api_hash", apiHash)
            }
        } else if (useBearer) {
            urlBuilder.addQueryParameter("lang", "en")
        }
        val reqBuilder = Request.Builder()
            .url(urlBuilder.build())
            .get()
            .header("Accept", "application/json, text/plain, */*")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Cache-Control", "no-cache, no-store")
            .header("Pragma", "no-cache")
        if (useBearer && apiHash.isNotBlank() && !isWebCookieSessionHash(apiHash)) {
            reqBuilder.header("Authorization", "Bearer $apiHash")
        }
        livePollClient.newCall(reqBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Server error ${response.code}")
            }
            return parseDevicesResponse(rawBody)
        }
    }

    suspend fun getDevices(
        gatewayUrl: String,
        apiHash: String
    ): Result<List<FleetVehicle>> = withContext(Dispatchers.IO) {
        val base = gatewayUrl.trimEnd('/')
        coalesceInFlight("devices:$base:$apiHash") {
            val t0 = System.nanoTime()
            runCatching {
                if (isTraccarSessionHash(apiHash)) {
                    return@runCatching fetchTraccarDevices(base, apiHash)
                }
                if (isGpsServerNetSessionHash(apiHash)) {
                    return@runCatching fetchGpsServerNetDevices(base)
                }
                if (isCustomEndpointSessionHash(apiHash)) {
                    return@runCatching fetchCustomObservedEndpointDevices(base, apiHash)
                }

                val cachedSpec = resolvedDevicesEndpointByHost[base]
                if (cachedSpec != null) {
                    val cachedAttempt = runCatching { executeDevicesEndpointSpec(base, apiHash, cachedSpec) }
                    val cachedList = cachedAttempt.getOrNull()
                    if (cachedList != null) {
                        return@runCatching cachedList
                    }
                    resolvedDevicesEndpointByHost.remove(base, cachedSpec)
                }

                val primaryAttempt = runCatching {
                    executeDevicesEndpointSpec(base, apiHash, "hash:/api/get_devices")
                }
                val primaryList = primaryAttempt.getOrNull()
                if (!primaryList.isNullOrEmpty()) {
                    return@runCatching primaryList
                }

                val fallbackSpecs = buildList {
                    add("cookie:/objects/items")
                    if (isWebCookieSessionHash(apiHash)) {
                        add("cookie:/api/v1/devices")
                        add("cookie:/api/v2/devices")
                        add("cookie:/api/devices")
                        add("cookie:/api/vehicles")
                        add("cookie:/api/objects")
                    } else {
                        add("bearer:/api/get_devices")
                        add("bearer:/api/v1/get_devices")
                        add("bearer:/api/v1/devices")
                        add("bearer:/api/v2/devices")
                        add("bearer:/api/devices")
                        add("bearer:/api/vehicles")
                        add("bearer:/api/objects")
                    }
                }
                for (spec in fallbackSpecs) {
                    val attempt = runCatching { executeDevicesEndpointSpec(base, apiHash, spec) }.getOrNull()
                    if (!attempt.isNullOrEmpty()) {
                        resolvedDevicesEndpointByHost[base] = spec
                        return@runCatching attempt
                    }
                }
                val gpsServerFallback = runCatching { fetchGpsServerNetDevices(base) }.getOrNull()
                if (!gpsServerFallback.isNullOrEmpty()) {
                    resolvedDevicesEndpointByHost[base] = "gpsserver:/func/fn_objects.php"
                    return@runCatching gpsServerFallback
                }

                if (primaryAttempt.isSuccess) {
                    return@runCatching primaryList ?: emptyList()
                }
                throw (primaryAttempt.exceptionOrNull() ?: IllegalStateException("Unable to load vehicles"))
            }.also { res ->
                val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
                AppTelemetryMonitor.recordApiMetric(elapsedMs, res.isSuccess)
                if (res.isFailure) {
                    AppTelemetryMonitor.recordNonFatalError("API:get_devices", res.exceptionOrNull())
                }
            }
        }
    }

    /**
     * Fetches 1-second incremental GPS position updates from GPSWOX `/api/get_devices_latest`
     * so large fleets (300+ vehicles) receive real-time movement every second without re-downloading
     * static metadata for every vehicle. Returns `Result.success(null)` if the server endpoint is
     * unsupported so the caller transparently uses `/api/get_devices`.
     */
    suspend fun getDevicesLatest(
        gatewayUrl: String,
        apiHash: String,
        sinceUnixSec: Long,
        existingById: Map<Long, FleetVehicle>
    ): Result<DevicesLatestDelta?> = withContext(Dispatchers.IO) {
        if (isTraccarSessionHash(apiHash) || isGpsServerNetSessionHash(apiHash) || isCustomEndpointSessionHash(apiHash)) {
            return@withContext Result.success(null)
        }
        val base = gatewayUrl.trim().trimEnd('/')
        if (latestDeltaUnsupportedHosts.contains(base) || resolvedDevicesEndpointByHost.containsKey(base)) {
            return@withContext Result.success(null)
        }
        coalesceInFlight("devices_latest:$base:$apiHash") {
            val t0 = System.nanoTime()
            runCatching {
                val urlBuilder = "$base/api/get_devices_latest".toHttpUrlOrNull()
                    ?.newBuilder()
                    ?.addQueryParameter("lang", "en")
                    ?.addQueryParameter("time", sinceUnixSec.coerceAtLeast(0L).toString())
                    ?: throw IllegalArgumentException("Invalid gateway URL")
                if (!isWebCookieSessionHash(apiHash)) {
                    urlBuilder.addQueryParameter("user_api_hash", apiHash)
                }
                val url = urlBuilder.build()

                val request = Request.Builder()
                    .url(url)
                    .get()
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-cache, no-store")
                    .header("Pragma", "no-cache")
                    .build()

                livePollClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (response.code == 404 || response.code == 405) {
                        latestDeltaUnsupportedHosts.add(base)
                        return@use null
                    }
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Server error ${response.code}")
                    }
                    val trimmed = rawBody.replace("\uFEFF", "").trim()
                    if (trimmed.isBlank()) {
                        return@use DevicesLatestDelta(
                            serverTimeSec = System.currentTimeMillis() / 1000L,
                            updates = emptyList()
                        )
                    }
                    val parsed = extractJsonValueLenient(trimmed)
                    if (parsed == null) {
                        if (trimmed.startsWith("<")) {
                            latestDeltaUnsupportedHosts.add(base)
                        }
                        return@use null
                    }
                    if (parsed is JSONObject && parsed.has("status") && parsed.optInt("status", 1) == 0) {
                        val msg = extractErrorMessage(parsed).orEmpty()
                        val lower = msg.lowercase(Locale.US)
                        if (lower.contains("not found") || lower.contains("unknown") || lower.contains("route")) {
                            latestDeltaUnsupportedHosts.add(base)
                            return@use null
                        }
                        throw IllegalStateException(msg.ifBlank { "Session expired. Please sign in again." })
                    }
                    val serverTimeSec = (parsed as? JSONObject)?.optLong("time", 0L)?.takeIf { it > 1_000_000_000L }
                        ?: (System.currentTimeMillis() / 1000L)
                    val deltaList = parseDevicesLatestItems(parsed, existingById)
                    DevicesLatestDelta(
                        serverTimeSec = serverTimeSec,
                        updates = deltaList
                    )
                }
            }.also { res ->
                val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
                AppTelemetryMonitor.recordApiMetric(elapsedMs, res.isSuccess)
            }
        }
    }

    private fun parseDevicesLatestItems(
        parsed: Any?,
        existingById: Map<Long, FleetVehicle>
    ): List<FleetVehicle> {
        val rawItems = mutableListOf<Pair<String, JSONObject>>()
        when (parsed) {
            is JSONArray -> {
                for (i in 0 until parsed.length()) {
                    val item = parsed.optJSONObject(i) ?: continue
                    val groupTitle = item.optString("title").takeIf { it.isNotBlank() && it != "null" } ?: "Ungrouped"
                    val nested = item.optJSONArray("items")
                    if (nested != null) {
                        for (j in 0 until nested.length()) {
                            nested.optJSONObject(j)?.let { rawItems.add(groupTitle to it) }
                        }
                    } else if (item.has("id")) {
                        rawItems.add("Ungrouped" to item)
                    }
                }
            }
            is JSONObject -> {
                val arr = parsed.optJSONArray("items")
                    ?: parsed.optJSONArray("devices")
                    ?: parsed.optJSONArray("data")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val entry = arr.optJSONObject(i) ?: continue
                        val groupTitle = entry.optString("title").takeIf { it.isNotBlank() && it != "null" } ?: "Ungrouped"
                        val nested = entry.optJSONArray("items")
                        if (nested != null) {
                            for (j in 0 until nested.length()) {
                                nested.optJSONObject(j)?.let { rawItems.add(groupTitle to it) }
                            }
                        } else if (entry.has("id")) {
                            rawItems.add("Ungrouped" to entry)
                        }
                    }
                }
            }
        }
        return rawItems.mapNotNull { (groupTitle, obj) ->
            val id = obj.optLong("id", -1L)
            if (id < 0L) return@mapNotNull null
            val existing = existingById[id]
            val parsedVehicle = parseVehicleObject(
                obj = obj,
                groupTitle = existing?.groupName ?: groupTitle
            ) ?: return@mapNotNull null
            if (existing == null) {
                parsedVehicle
            } else {
                val keptAddress = parsedVehicle.address.ifBlank {
                    val sameSpot = PerformanceUtils.fastDistanceMeters(
                        parsedVehicle.latitude,
                        parsedVehicle.longitude,
                        existing.latitude,
                        existing.longitude
                    ) < 35f
                    if (sameSpot) sanitizeAddressForDisplay(existing.address).orEmpty() else ""
                }
                val deviceDataObj = obj.optJSONObject("device_data")
                val hasOnlineField = obj.has("online") || obj.has("online_status") || obj.has("icon_color") ||
                    deviceDataObj?.has("online") == true || deviceDataObj?.has("online_status") == true || deviceDataObj?.has("icon_color") == true
                val hasActiveField = (obj.has("active") && !obj.isNull("active")) ||
                    (deviceDataObj?.has("active") == true && !deviceDataObj.isNull("active"))
                val hasExpiredField = (obj.has("expired") && !obj.isNull("expired")) ||
                    (deviceDataObj?.has("expired") == true && !deviceDataObj.isNull("expired")) ||
                    (obj.has("expiration_date") && !obj.isNull("expiration_date")) ||
                    (deviceDataObj?.has("expiration_date") == true && !deviceDataObj.isNull("expiration_date")) ||
                    parsedVehicle.isExpired
                val hasSensorsField = obj.has("sensors") || deviceDataObj?.has("sensors") == true
                val hasIgnitionField = obj.has("ignition") || obj.has("acc") || obj.has("engine_status") ||
                    obj.has("engine_on") || deviceDataObj?.has("ignition") == true ||
                    deviceDataObj?.has("acc") == true || deviceDataObj?.has("engine_status") == true ||
                    deviceDataObj?.has("engine_on") == true || hasSensorsField
                val mergedOnline = if (hasOnlineField) parsedVehicle.onlineStatus else existing.onlineStatus
                val mergedIgnition = if (hasIgnitionField) parsedVehicle.ignitionOn else existing.ignitionOn
                val mergedIsActive = if (hasActiveField) parsedVehicle.isActive else existing.isActive
                val mergedIsExpired = if (hasExpiredField) parsedVehicle.isExpired else existing.isExpired
                val mergedInactive = !mergedIsActive || (
                    parsedVehicle.latitude == 0.0 &&
                        parsedVehicle.longitude == 0.0 &&
                        (parsedVehicle.lastTime == "—" ||
                            parsedVehicle.lastTime.contains("not connected", ignoreCase = true) ||
                            parsedVehicle.lastTime.contains("never", ignoreCase = true))
                    )
                val mergedOffline = !mergedIsExpired && !mergedInactive &&
                    mergedOnline.equals("offline", ignoreCase = true)
                val mergedStatus = when {
                    mergedIsExpired || mergedInactive || mergedOffline -> VehicleMotionStatus.Stopped
                    parsedVehicle.status == VehicleMotionStatus.Moving -> VehicleMotionStatus.Moving
                    parsedVehicle.speedKmh > 1 -> VehicleMotionStatus.Moving
                    mergedIgnition == true -> VehicleMotionStatus.Idle
                    mergedOnline.equals("engine", ignoreCase = true) && mergedIgnition != false -> VehicleMotionStatus.Idle
                    !hasOnlineField && !hasIgnitionField && existing.status == VehicleMotionStatus.Idle && mergedIgnition != false -> VehicleMotionStatus.Idle
                    else -> VehicleMotionStatus.Stopped
                }
                parsedVehicle.copy(
                    name = if (parsedVehicle.name == "Vehicle #$id") existing.name else parsedVehicle.name,
                    plateNumber = parsedVehicle.plateNumber.ifBlank { existing.plateNumber },
                    imei = parsedVehicle.imei.ifBlank { existing.imei },
                    address = keptAddress,
                    sensors = if (hasSensorsField) parsedVehicle.sensors else existing.sensors,
                    ignitionOn = mergedIgnition,
                    onlineStatus = mergedOnline,
                    isActive = mergedIsActive,
                    isExpired = mergedIsExpired,
                    status = mergedStatus,
                    expirationDate = parsedVehicle.expirationDate ?: existing.expirationDate,
                    todayMileageKm = parsedVehicle.todayMileageKm ?: existing.todayMileageKm,
                    totalKm = parsedVehicle.totalKm ?: existing.totalKm,
                    iconTypeKey = if (obj.has("icon_id") || obj.has("icon_type")) parsedVehicle.iconTypeKey else existing.iconTypeKey,
                    groupName = if (parsedVehicle.groupName == "Ungrouped") existing.groupName else parsedVehicle.groupName,
                    paymentUrl = parsedVehicle.paymentUrl ?: existing.paymentUrl,
                    monthlyBillAmount = parsedVehicle.monthlyBillAmount ?: existing.monthlyBillAmount,
                    simNumber = parsedVehicle.simNumber.ifBlank { existing.simNumber }
                )
            }
        }
    }

    suspend fun getEvents(
        gatewayUrl: String,
        apiHash: String
    ): Result<List<FleetAlert>> = withContext(Dispatchers.IO) {
        if (isTraccarSessionHash(apiHash) || isGpsServerNetSessionHash(apiHash) || isCustomEndpointSessionHash(apiHash)) {
            return@withContext Result.success(emptyList())
        }
        val base = gatewayUrl.trimEnd('/')
        coalesceInFlight("events:$base:$apiHash") {
            val t0 = System.nanoTime()
            runCatching {
                val urlBuilder = "$base/api/get_events".toHttpUrlOrNull()
                    ?.newBuilder()
                    ?.addQueryParameter("lang", "en")
                    ?: throw IllegalArgumentException("Invalid gateway URL")
                if (!isWebCookieSessionHash(apiHash)) {
                    urlBuilder.addQueryParameter("user_api_hash", apiHash)
                }
                val url = urlBuilder.build()

                val request = Request.Builder()
                    .url(url)
                    .get()
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-cache, no-store")
                    .header("Pragma", "no-cache")
                    .build()

                client.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Server error ${response.code}")
                    }
                    parseEventsResponse(rawBody)
                }
            }.also { res ->
                val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
                AppTelemetryMonitor.recordApiMetric(elapsedMs, res.isSuccess)
                if (res.isFailure) {
                    AppTelemetryMonitor.recordNonFatalError("API:get_events", res.exceptionOrNull())
                }
            }
        }
    }

    suspend fun getHistory(
        gatewayUrl: String,
        apiHash: String,
        vehicle: FleetVehicle,
        fromDate: String,
        toDate: String,
        forceRefresh: Boolean = false
    ): Result<VehiclePlaybackSummary> = withContext(Dispatchers.IO) {
        val base = gatewayUrl.trimEnd('/')
        val cacheKey = "hist:$base:${vehicle.id}:$fromDate:$toDate"
        val todayIso = getThreadLocalDateFormat("yyyy-MM-dd").format(java.util.Date())
        val ttlMs = if (toDate >= todayIso) 5_000L else 10 * 60_000L
        val cached = if (forceRefresh) null else historyCache[cacheKey]
        if (cached != null && (System.currentTimeMillis() - cached.first) <= ttlMs) {
            AppTelemetryMonitor.recordApiMetric(0L, success = true, fromCache = true)
            return@withContext Result.success(cached.second)
        }

        coalesceInFlight(cacheKey) {
            val t0 = System.nanoTime()
            runCatching {
                fetchHistoryWithFallbacks(
                    base = base,
                    apiHash = apiHash,
                    vehicle = vehicle,
                    fromDate = fromDate,
                    toDate = toDate,
                    todayIso = todayIso,
                    allowChunking = true
                )
            }.also { res ->
                val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
                AppTelemetryMonitor.recordApiMetric(elapsedMs, res.isSuccess)
                res.onSuccess { summary ->
                    historyCache[cacheKey] = System.currentTimeMillis() to summary
                    PerformanceUtils.enforceMapCapacity(historyCache, 60)
                }.onFailure { err ->
                    AppTelemetryMonitor.recordNonFatalError("API:get_history", err)
                }
            }
        }
    }

    internal fun emptyPlaybackSummary(vehicle: FleetVehicle): VehiclePlaybackSummary = VehiclePlaybackSummary(
        deviceId = vehicle.id,
        deviceName = vehicle.name,
        distanceLabel = "0 km",
        topSpeedKmh = 0,
        moveDuration = "0m",
        stopDuration = "0m",
        points = emptyList(),
        idleDuration = "0m",
        segments = emptyList()
    )

    internal enum class HistoryHttp400Kind {
        EMPTY_DATA,
        DATE_RANGE_LIMIT,
        EXPIRED_DEVICE,
        AUTH_ERROR,
        OTHER
    }

    internal fun classifyHistoryHttpError(httpCode: Int, rawBody: String): Pair<HistoryHttp400Kind, String> {
        val msg = runCatching { extractErrorMessage(JSONObject(rawBody.trim())) }.getOrNull()
            ?: rawBody.trim().takeIf { it.isNotBlank() && !it.startsWith("<") && it.length < 180 }
            ?: "Server error $httpCode"
        val lower = msg.lowercase(Locale.US)
        val kind = when {
            httpCode == 401 || httpCode == 403 || lower.contains("unauthorized") ||
                lower.contains("session expired") || lower.contains("invalid api") ||
                lower.contains("user_api_hash") -> HistoryHttp400Kind.AUTH_ERROR

            lower.contains("expired") || lower.contains("subscription") -> HistoryHttp400Kind.EXPIRED_DEVICE

            lower.contains("no data") || lower.contains("no history") || lower.contains("no record") ||
                lower.contains("no point") || lower.contains("empty") || lower.contains("nothing found") ||
                lower.contains("not found") && !lower.contains("device") -> HistoryHttp400Kind.EMPTY_DATA

            lower.contains("too many") || lower.contains("max") || lower.contains("exceed") ||
                lower.contains("interval") || lower.contains("period") || lower.contains("days") ||
                lower.contains("limit") -> HistoryHttp400Kind.DATE_RANGE_LIMIT

            else -> HistoryHttp400Kind.OTHER
        }
        return kind to msg
    }

    internal fun mergePlaybackSummaries(
        vehicle: FleetVehicle,
        dailySummaries: List<VehiclePlaybackSummary>
    ): VehiclePlaybackSummary {
        if (dailySummaries.isEmpty()) return emptyPlaybackSummary(vehicle)
        if (dailySummaries.size == 1) return dailySummaries.first()

        val allPoints = cleanAndNormalizePlaybackPoints(dailySummaries.flatMap { it.points })
        var totalKm = 0.0
        var moveMs = 0L
        var stopMs = 0L
        var idleMs = 0L
        var topSpeed = 0

        for (s in dailySummaries) {
            val d = parseDistanceStringKm(s.distanceLabel)
                ?: if (s.points.size >= 2) computePathDistanceKm(s.points) else 0.0
            totalKm += d
            if (s.topSpeedKmh > topSpeed) topSpeed = s.topSpeedKmh
            moveMs += parseDurationLabelToMillis(s.moveDuration)
            stopMs += parseDurationLabelToMillis(s.stopDuration)
            idleMs += parseDurationLabelToMillis(s.idleDuration)
        }
        if (topSpeed <= 0 && allPoints.isNotEmpty()) {
            topSpeed = allPoints.maxOf { it.speedKmh }
        }
        val timeline = buildPlaybackTimeline(allPoints)
        return VehiclePlaybackSummary(
            deviceId = vehicle.id,
            deviceName = vehicle.name,
            distanceLabel = String.format(Locale.US, "%.1f km", totalKm),
            topSpeedKmh = topSpeed,
            moveDuration = formatDurationCompact(moveMs, 1),
            stopDuration = formatDurationCompact(stopMs, 1),
            points = allPoints,
            idleDuration = if (idleMs > 0L) formatDurationCompact(idleMs, 1) else timeline.idleDurationLabel,
            segments = timeline.segments
        )
    }

    private fun executeSingleHistoryGet(url: okhttp3.HttpUrl, vehicle: FleetVehicle): Result<VehiclePlaybackSummary> = runCatching {
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpStatusBodyException(response.code, rawBody)
            }
            parseHistoryResponseSafe(rawBody, vehicle)
        }
    }

    private fun executeSingleHistoryPost(url: okhttp3.HttpUrl, fields: Map<String, String>, vehicle: FleetVehicle): Result<VehiclePlaybackSummary> = runCatching {
        val form = FormBody.Builder()
        fields.forEach { (k, v) -> form.add(k, v) }
        val request = Request.Builder()
            .url(url)
            .post(form.build())
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpStatusBodyException(response.code, rawBody)
            }
            parseHistoryResponseSafe(rawBody, vehicle)
        }
    }

    private class HttpStatusBodyException(val code: Int, val rawBody: String) : IllegalStateException("Server error $code")

    private fun parseHistoryResponseSafe(rawBody: String, vehicle: FleetVehicle): VehiclePlaybackSummary {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return emptyPlaybackSummary(vehicle)
        if (trimmed.startsWith("<")) {
            throw IllegalStateException("Unexpected HTML response from GPS server")
        }
        val json = runCatching { JSONObject(trimmed) }.getOrNull()
        if (json != null && json.has("status") && !json.isNull("status")) {
            val rawStatus = json.opt("status")
            val isZeroStatus = (rawStatus is Number && rawStatus.toInt() == 0) ||
                (rawStatus is Boolean && !rawStatus) ||
                rawStatus.toString().equals("0", true) ||
                rawStatus.toString().equals("false", true)
            if (isZeroStatus) {
                val (kind, msg) = classifyHistoryHttpError(200, trimmed)
                return when (kind) {
                    HistoryHttp400Kind.EMPTY_DATA -> emptyPlaybackSummary(vehicle)
                    HistoryHttp400Kind.EXPIRED_DEVICE -> throw IllegalStateException("${vehicle.name}: $msg")
                    else -> throw HttpStatusBodyException(400, trimmed)
                }
            }
        }
        return parseHistoryResponse(trimmed, vehicle)
    }

    private suspend fun fetchHistoryWithFallbacks(
        base: String,
        apiHash: String,
        vehicle: FleetVehicle,
        fromDate: String,
        toDate: String,
        todayIso: String,
        allowChunking: Boolean
    ): VehiclePlaybackSummary {
        val primaryUrl = "$base/api/get_history".toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("lang", "en")
            ?.addQueryParameter("user_api_hash", apiHash)
            ?.addQueryParameter("device_id", vehicle.id.toString())
            ?.addQueryParameter("from_date", fromDate)
            ?.addQueryParameter("from_time", "00:00")
            ?.addQueryParameter("to_date", toDate)
            ?.addQueryParameter("to_time", "23:59")
            ?.build()
            ?: throw IllegalArgumentException("Invalid gateway URL")

        val firstAttempt = executeSingleHistoryGet(primaryUrl, vehicle)
        if (firstAttempt.isSuccess) return firstAttempt.getOrThrow()

        val firstErr = firstAttempt.exceptionOrNull()
        if (firstErr !is HttpStatusBodyException) {
            throw (firstErr ?: IllegalStateException("Unable to load history"))
        }

        val (firstKind, firstMsg) = classifyHistoryHttpError(firstErr.code, firstErr.rawBody)
        when (firstKind) {
            HistoryHttp400Kind.EMPTY_DATA -> return emptyPlaybackSummary(vehicle)
            HistoryHttp400Kind.AUTH_ERROR -> throw IllegalStateException(firstMsg)
            HistoryHttp400Kind.EXPIRED_DEVICE -> throw IllegalStateException("${vehicle.name}: $firstMsg")
            else -> Unit
        }

        // Fallback 1: Include id + snap_to_road=false and clamp to_time to current clock if today
        val clampedToTime = if (toDate >= todayIso) {
            getThreadLocalDateFormat("HH:mm").format(java.util.Date()).takeIf { it > "00:01" } ?: "23:59"
        } else {
            "23:59"
        }
        val altUrl = "$base/api/get_history".toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("lang", "en")
            ?.addQueryParameter("user_api_hash", apiHash)
            ?.addQueryParameter("device_id", vehicle.id.toString())
            ?.addQueryParameter("id", vehicle.id.toString())
            ?.addQueryParameter("from_date", fromDate)
            ?.addQueryParameter("from_time", "00:00")
            ?.addQueryParameter("to_date", toDate)
            ?.addQueryParameter("to_time", clampedToTime)
            ?.addQueryParameter("snap_to_road", "false")
            ?.build()
        if (altUrl != null) {
            val altAttempt = executeSingleHistoryGet(altUrl, vehicle)
            if (altAttempt.isSuccess) return altAttempt.getOrThrow()
            val err = altAttempt.exceptionOrNull()
            if (err is HttpStatusBodyException) {
                val (k, m) = classifyHistoryHttpError(err.code, err.rawBody)
                if (k == HistoryHttp400Kind.EMPTY_DATA) return emptyPlaybackSummary(vehicle)
                if (k == HistoryHttp400Kind.EXPIRED_DEVICE) throw IllegalStateException("${vehicle.name}: $m")
            }
        }

        // Fallback 2: POST /api/get_history with form parameters
        val postUrl = "$base/api/get_history".toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("lang", "en")
            ?.addQueryParameter("user_api_hash", apiHash)
            ?.build()
        if (postUrl != null) {
            val postAttempt = executeSingleHistoryPost(
                postUrl,
                mapOf(
                    "user_api_hash" to apiHash,
                    "device_id" to vehicle.id.toString(),
                    "id" to vehicle.id.toString(),
                    "from_date" to fromDate,
                    "from_time" to "00:00",
                    "to_date" to toDate,
                    "to_time" to clampedToTime,
                    "snap_to_road" to "false"
                ),
                vehicle
            )
            if (postAttempt.isSuccess) return postAttempt.getOrThrow()
        }

        // Fallback 3: Split multi-day queries day-by-day (prevents server 400 on max-days / too many points)
        if (allowChunking && fromDate < toDate) {
            val dayIsos = buildDateRangeIsos(fromDate, toDate, emptySet())
            if (dayIsos.size in 2..31) {
                val dayResults = coroutineScope {
                    dayIsos.chunked(4).flatMap { batch ->
                        batch.map { iso ->
                            async {
                                runCatching {
                                    fetchHistoryWithFallbacks(
                                        base = base,
                                        apiHash = apiHash,
                                        vehicle = vehicle,
                                        fromDate = iso,
                                        toDate = iso,
                                        todayIso = todayIso,
                                        allowChunking = false
                                    )
                                }.getOrNull()
                            }
                        }.awaitAll()
                    }.filterNotNull()
                }
                if (dayResults.isNotEmpty()) {
                    return mergePlaybackSummaries(vehicle, dayResults)
                }
            }
        }

        // Fallback 4: Web-session /history/items endpoint (via login_with_hash)
        if (apiHash.isNotBlank()) {
            val encodedHash = android.net.Uri.encode(apiHash)
            val sessionClient = client.newBuilder()
                .cookieJar(sessionCookieJar)
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
            if (getSessionCookieHeaders(base).none { it.contains("laravel_session", ignoreCase = true) }) {
                runCatching {
                    sessionClient.newCall(
                        Request.Builder().url("$base/login_with_hash?hash=$encodedHash").get().build()
                    ).execute().close()
                }
            }
            if (getSessionCookieHeaders(base).isNotEmpty()) {
                val webHistUrl = "$base/history/items".toHttpUrlOrNull()
                    ?.newBuilder()
                    ?.addQueryParameter("device_id", vehicle.id.toString())
                    ?.addQueryParameter("from_date", fromDate)
                    ?.addQueryParameter("from_time", "00:00")
                    ?.addQueryParameter("to_date", toDate)
                    ?.addQueryParameter("to_time", clampedToTime)
                    ?.addQueryParameter("snap_to_road", "false")
                    ?.build()
                if (webHistUrl != null) {
                    val webAttempt = runCatching {
                        val req = Request.Builder()
                            .url(webHistUrl)
                            .get()
                            .header("Accept", "application/json")
                            .header("X-Requested-With", "XMLHttpRequest")
                            .build()
                        sessionClient.newCall(req).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful) throw HttpStatusBodyException(resp.code, raw)
                            parseHistoryResponseSafe(raw, vehicle)
                        }
                    }
                    if (webAttempt.isSuccess) return webAttempt.getOrThrow()
                }
            }
        }

        // If device is marked expired or inactive locally, give a clear actionable explanation
        if (vehicle.isExpired) {
            throw IllegalStateException("${vehicle.name}: Subscription expired on server")
        }
        throw IllegalStateException(
            if (firstMsg == "Server error 400") "No history available for ${vehicle.name} on $fromDate (Server 400)"
            else firstMsg
        )
    }

    internal fun parseDevicesResponse(rawBody: String): List<FleetVehicle> {
        if (rawBody.isBlank()) return emptyList()
        val parsed = extractJsonValueLenient(rawBody)
            ?: throw IllegalStateException("Unexpected response from GPS server.")
        val rawItems = mutableListOf<Triple<String, JSONObject, String?>>()

        val containerKeys = listOf(
            "items", "devices", "data", "vehicles", "objects",
            "units", "trackers", "rows", "list", "result",
            "response", "records", "payload", "groups"
        )

        fun collectFromArray(arr: JSONArray, defaultGroup: String) {
            for (i in 0 until arr.length()) {
                val entry = arr.optJSONObject(i) ?: continue
                val groupTitle = entry.optString("title")
                    .ifBlank { entry.optString("name") }
                    .takeIf { it.isNotBlank() && it != "null" }
                    ?: defaultGroup
                val nested = entry.optJSONArray("items")
                    ?: entry.optJSONArray("devices")
                    ?: entry.optJSONArray("vehicles")
                    ?: entry.optJSONArray("objects")
                    ?: entry.optJSONArray("units")
                    ?: entry.optJSONArray("data")
                    ?: entry.optJSONArray("children")
                if (nested != null) {
                    collectFromArray(nested, groupTitle)
                } else {
                    rawItems.add(Triple(defaultGroup, entry, null))
                }
            }
        }

        fun collectFromContainer(node: Any, depth: Int, defaultGroup: String) {
            if (depth > 5) return
            when (node) {
                is JSONArray -> collectFromArray(node, defaultGroup)
                is JSONObject -> {
                    for (key in containerKeys) {
                        val child = node.opt(key) ?: continue
                        when (child) {
                            is JSONArray -> {
                                collectFromArray(child, defaultGroup)
                                if (rawItems.isNotEmpty()) return
                            }
                            is JSONObject -> {
                                collectFromContainer(child, depth + 1, defaultGroup)
                                if (rawItems.isNotEmpty()) return
                            }
                        }
                    }
                    // Check if object itself is an ID/IMEI-keyed map: {"458": {...}, "459": {...}}
                    val mapEntries = mutableListOf<Triple<String, JSONObject, String?>>()
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = node.optJSONObject(k) ?: continue
                        mapEntries.add(Triple(defaultGroup, v, k))
                    }
                    if (mapEntries.isNotEmpty()) {
                        val parsedFromMap = mapEntries.mapNotNull { (grp, obj, keyHint) ->
                            parseVehicleObject(obj, grp, keyHint)?.let { Triple(grp, obj, keyHint) }
                        }
                        if (parsedFromMap.isNotEmpty()) {
                            rawItems.addAll(parsedFromMap)
                            return
                        }
                    }
                    // Check if node itself is a single vehicle object
                    if (parseVehicleObject(node, defaultGroup, null) != null) {
                        rawItems.add(Triple(defaultGroup, node, null))
                    }
                }
            }
        }

        collectFromContainer(parsed, 0, "Ungrouped")

        if (rawItems.isEmpty() && parsed is JSONObject &&
            parsed.has("status") && parsed.opt("status")?.toString() in setOf("0", "false")
        ) {
            throw IllegalStateException(
                extractErrorMessage(parsed) ?: "Session expired. Please sign in again."
            )
        }

        return rawItems.mapNotNull { (groupTitle, obj, fallbackKey) ->
            parseVehicleObject(obj, groupTitle, fallbackKey)
        }
    }

    internal fun parseVehicleObject(
        obj: JSONObject,
        groupTitle: String = "Ungrouped",
        fallbackKey: String? = null
    ): FleetVehicle? {
        val deviceData = obj.optJSONObject("device_data")
            ?: obj.optJSONObject("device")
            ?: obj.optJSONObject("unit")
            ?: obj.optJSONObject("tracker")
        val posObj = obj.optJSONObject("position")
            ?: obj.optJSONObject("last_position")
            ?: obj.optJSONObject("lastPosition")
            ?: obj.optJSONObject("location")
            ?: obj.optJSONObject("gps")
            ?: obj.optJSONObject("d")
            ?: obj.optJSONObject("telemetry")
            ?: deviceData?.optJSONObject("position")
            ?: deviceData?.optJSONObject("last_position")

        val imei = listOf(
            optCleanString(obj, "imei"),
            optCleanString(obj, "uniqueId"),
            optCleanString(obj, "unique_id"),
            deviceData?.let { optCleanString(it, "imei") }.orEmpty(),
            deviceData?.let { optCleanString(it, "uniqueId") }.orEmpty()
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val idKeys = arrayOf("id", "device_id", "object_id", "unit_id", "tracker_id", "vehicle_id")
        val id = idKeys.firstNotNullOfOrNull { k ->
            obj.optLong(k, -1L).takeIf { it >= 0L }
                ?: deviceData?.optLong(k, -1L)?.takeIf { it >= 0L }
        } ?: imei.filter { it.isDigit() }.takeLast(12).toLongOrNull()
            ?: fallbackKey?.filter { it.isDigit() }?.takeLast(12)?.toLongOrNull()
            ?: fallbackKey?.takeIf { it.isNotBlank() }?.let { kotlin.math.abs(it.hashCode().toLong()) + 1L }
            ?: return null

        val name = listOf(
            optCleanString(obj, "name"),
            optCleanString(obj, "title"),
            optCleanString(obj, "label"),
            optCleanString(obj, "vehicle_name"),
            optCleanString(obj, "device_name"),
            optCleanString(obj, "plate_number"),
            optCleanString(obj, "plate"),
            optCleanString(obj, "reg_no"),
            deviceData?.let { optCleanString(it, "name") }.orEmpty(),
            deviceData?.let { optCleanString(it, "title") }.orEmpty(),
            deviceData?.let { optCleanString(it, "plate_number") }.orEmpty()
        ).firstOrNull { it.isNotBlank() } ?: "Vehicle #$id"

        val plate = listOf(
            optCleanString(obj, "plate_number"),
            optCleanString(obj, "plate"),
            optCleanString(obj, "reg_no"),
            deviceData?.let { optCleanString(it, "plate_number") }.orEmpty(),
            deviceData?.let { optCleanString(it, "plate") }.orEmpty()
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val lat = firstFlexibleDouble(obj, "lat", "latitude", "y")
            ?: posObj?.let { firstFlexibleDouble(it, "lat", "latitude", "y") }
            ?: deviceData?.let { firstFlexibleDouble(it, "lat", "latitude", "y") }
            ?: 0.0
        val lng = firstFlexibleDouble(obj, "lng", "lon", "longitude", "x")
            ?: posObj?.let { firstFlexibleDouble(it, "lng", "lon", "longitude", "x") }
            ?: deviceData?.let { firstFlexibleDouble(it, "lng", "lon", "longitude", "x") }
            ?: 0.0

        val sensors = parseSensors(
            obj.optJSONArray("sensors") ?: deviceData?.optJSONArray("sensors"),
            obj.optJSONObject("sensors") ?: deviceData?.optJSONObject("sensors")
        )
        val rawSpeed = firstFlexibleDouble(obj, "speed", "spd")
            ?: posObj?.let { firstFlexibleDouble(it, "speed", "spd") }
            ?: deviceData?.let { firstFlexibleDouble(it, "speed", "spd") }
            ?: sensors.firstOrNull {
                it.type == "speed" || it.name.equals("speed", ignoreCase = true)
            }?.let { parseDistanceStringKm(it.formattedValue) }
            ?: 0.0
        val speed = rawSpeed.roundToInt().coerceAtLeast(0)
        val course = firstFlexibleDouble(obj, "course", "direction", "angle", "bearing", "heading")
            ?: posObj?.let { firstFlexibleDouble(it, "course", "direction", "angle", "bearing", "heading") }
            ?: deviceData?.let { firstFlexibleDouble(it, "course", "direction", "angle", "bearing", "heading") }
            ?: 0.0
        val onlineStr = listOf(
            optCleanString(obj, "online"),
            deviceData?.let { optCleanString(it, "online") }.orEmpty(),
            optCleanString(obj, "online_status"),
            deviceData?.let { optCleanString(it, "online_status") }.orEmpty(),
            optCleanString(obj, "status")
        ).firstOrNull { it.isNotBlank() }.orEmpty().lowercase(Locale.US)
        val normalizedOnlineStr = when (onlineStr) {
            "0", "false", "off", "disconnected", "offline", "not_connected", "not connected" -> "offline"
            "1", "true", "online" -> "online"
            else -> onlineStr
        }
        val iconColor = optCleanString(obj, "icon_color")
            .ifBlank { deviceData?.let { optCleanString(it, "icon_color") }.orEmpty() }
            .lowercase(Locale.US)
        val iconColorsObj = obj.optJSONObject("icon_colors") ?: deviceData?.optJSONObject("icon_colors")
        val iconStoppedColor = iconColorsObj?.optString("stopped")?.trim()?.lowercase(Locale.US).orEmpty()
        val iconOfflineColor = iconColorsObj?.optString("offline")?.trim()?.lowercase(Locale.US).orEmpty()
        val iconEngineColor = iconColorsObj?.optString("engine")?.trim()?.lowercase(Locale.US).orEmpty()
        val isActive = resolveActiveFlag(obj, deviceData)

        val expiration = obj.optString("expiration_date")
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?: deviceData?.optString("expiration_date")
                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

        val time = listOf(
            optCleanString(obj, "time"),
            posObj?.let { optCleanString(it, "time") }.orEmpty(),
            posObj?.let { optCleanString(it, "fixTime") }.orEmpty(),
            posObj?.let { optCleanString(it, "dt_tracker") }.orEmpty(),
            optCleanString(obj, "lastUpdate"),
            optCleanString(obj, "updated_at")
        ).firstOrNull { it.isNotBlank() } ?: "—"

        val isExpired = isTruthyFlag(obj, "expired") ||
            (deviceData != null && isTruthyFlag(deviceData, "expired")) ||
            normalizedOnlineStr == "expired" ||
            isExpirationDatePast(expiration)

        val isInactiveLocal = !isActive || (
            lat == 0.0 && lng == 0.0 &&
                (time == "—" ||
                    time.contains("not connected", ignoreCase = true) ||
                    time.contains("never", ignoreCase = true))
            )

        val isGrayOfflineIcon = iconColor in setOf("black", "gray", "grey") ||
            (iconOfflineColor.isNotBlank() && iconColor == iconOfflineColor &&
                iconOfflineColor != iconStoppedColor &&
                iconOfflineColor != iconEngineColor &&
                iconOfflineColor != "green")
        val iconColorMeansMoving = iconColor == "green" &&
            iconStoppedColor != "green" &&
            iconOfflineColor != "green"
        val isDefinitelyMoving = !isExpired && !isInactiveLocal && !isGrayOfflineIcon && (
            (normalizedOnlineStr != "offline" && (
                speed > 1 ||
                    (rawSpeed >= 0.8 && (normalizedOnlineStr == "online" || iconColorMeansMoving)) ||
                    (normalizedOnlineStr == "online" && speed > 0) ||
                    iconColorMeansMoving
                )) ||
                (normalizedOnlineStr == "offline" && iconColor == "green" && (rawSpeed >= 0.8 || speed > 1))
            )

        val effectiveOnlineStatus = when {
            isGrayOfflineIcon -> "offline"
            isDefinitelyMoving -> "online"
            normalizedOnlineStr == "offline" -> "offline"
            else -> normalizedOnlineStr
        }

        val isOfflineLocal = !isExpired && !isInactiveLocal && effectiveOnlineStatus == "offline"
        val ignitionOn = resolveIgnition(
            obj = obj,
            deviceData = deviceData,
            sensors = sensors,
            speedKmh = speed,
            canInferFromMovement = !isExpired && !isInactiveLocal && !isOfflineLocal
        )

        // Note: Standard GPSwox icon_colors defaults BOTH "stopped" and "engine" to "yellow".
        // Therefore "yellow" alone with online="ack" must NEVER be classified as Idle; Idle requires
        // explicit ignition/ACC ON, server online="engine", or a distinct icon_colors.engine color.
        val iconColorUniquelyMeansEngine = iconEngineColor.isNotBlank() &&
            iconColor == iconEngineColor &&
            iconEngineColor != iconStoppedColor &&
            iconEngineColor != iconOfflineColor
        val motionStatus = when {
            isDefinitelyMoving -> VehicleMotionStatus.Moving
            !isOfflineLocal && !isInactiveLocal && !isExpired && speed <= 1 && (
                ignitionOn == true ||
                    (normalizedOnlineStr == "engine" && ignitionOn != false) ||
                    (iconColorUniquelyMeansEngine && ignitionOn != false)
                ) -> VehicleMotionStatus.Idle
            else -> VehicleMotionStatus.Stopped
        }

        val rawAddress = listOfNotNull(
            obj.opt("address") as? String,
            posObj?.opt("address") as? String,
            obj.opt("location") as? String,
            obj.opt("geo_address") as? String,
            obj.opt("formatted_address") as? String,
            deviceData?.opt("address") as? String,
            deviceData?.opt("location") as? String
        ).firstNotNullOfOrNull { sanitizeAddressForDisplay(it) }

        val displayAddress = rawAddress.orEmpty()

        val stopDuration = obj.optString("stop_duration")
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?.uppercase(Locale.US)
            ?: "0S"

        val todayMileage = firstFlexibleDouble(
            obj,
            "today_distance",
            "daily_distance",
            "moved_today",
            "distance_today",
            "today_mileage",
            "mileage_today",
            "day_distance",
            "daily_mileage"
        ) ?: deviceData?.let {
            firstFlexibleDouble(
                it,
                "today_distance",
                "daily_distance",
                "moved_today",
                "distance_today",
                "today_mileage",
                "mileage_today",
                "day_distance"
            )
        } ?: sensors.firstOrNull {
            val n = it.name.lowercase(Locale.US)
            n.contains("today") || n.contains("daily")
        }?.let { parseDistanceStringKm(it.formattedValue) }

        val totalKm = firstFlexibleDouble(
            obj,
            "total_distance",
            "odometer",
            "mileage"
        ) ?: deviceData?.let {
            firstFlexibleDouble(it, "total_distance", "odometer", "mileage")
        } ?: sensors.firstOrNull {
            it.type == "odometer" || it.name.contains("odometer", ignoreCase = true)
        }?.let { parseDistanceStringKm(it.formattedValue) }

        val groupName = obj.optString("group_title")
            .ifBlank { deviceData?.optString("group_title").orEmpty() }
            .ifBlank { groupTitle }
            .ifBlank { "Ungrouped" }

        val iconId = obj.optInt("icon_id", deviceData?.optInt("icon_id", -1) ?: -1)
        val iconHint = obj.optString("icon_type")
            .ifBlank { deviceData?.optString("vehicle_type").orEmpty() }
            .ifBlank { obj.optString("icon").orEmpty() }
        val iconTypeKey = inferVehicleIconKey(iconId, iconHint, name)

        val carBatteryLabel = resolveCarBatteryLabel(obj, deviceData, sensors, effectiveOnlineStatus)
        val deviceBatteryPercent = resolveDeviceBatteryPercent(obj, deviceData, sensors)
        val engineLocked = resolveEngineLocked(obj, deviceData, sensors)
        val paymentUrl = extractPaymentUrlFromObject(obj)
            ?: deviceData?.let { extractPaymentUrlFromObject(it) }
        val monthlyBillAmount = extractMonthlyBillAmount(obj, deviceData)

        val rawServerTime = listOfNotNull(
            obj.optString("server_time"),
            deviceData?.optString("server_time"),
            obj.optString("timestamp"),
            deviceData?.optString("timestamp")
        ).firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }?.trim().orEmpty()
        val serverTime = rawServerTime.toLongOrNull()?.let { epoch ->
            val millis = if (epoch in 1_000_000_000L..9_999_999_999L) epoch * 1000L else epoch
            if (millis >= 1_500_000_000_000L) {
                getThreadLocalDateFormat("yyyy-MM-dd HH:mm:ss").format(java.util.Date(millis))
            } else ""
        } ?: rawServerTime

        val simNumber = listOfNotNull(
            obj.optString("sim_number"),
            obj.optString("sim"),
            obj.optString("phone_number"),
            obj.optString("phone"),
            obj.optString("device_sim"),
            deviceData?.optString("sim_number"),
            deviceData?.optString("sim"),
            deviceData?.optString("phone_number"),
            deviceData?.optString("phone")
        ).firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }?.trim().orEmpty()

        return FleetVehicle(
            id = id,
            name = name,
            imei = imei,
            plateNumber = plate,
            status = motionStatus,
            speedKmh = speed,
            latitude = lat,
            longitude = lng,
            courseDegrees = course.toFloat(),
            address = displayAddress,
            stopDuration = stopDuration,
            ignitionOn = ignitionOn,
            todayMileageKm = todayMileage,
            totalKm = totalKm,
            expirationDate = expiration,
            lastTime = time,
            serverTime = serverTime,
            simNumber = simNumber,
            sensors = sensors,
            onlineStatus = effectiveOnlineStatus,
            isActive = isActive,
            isExpired = isExpired,
            groupName = groupName,
            iconTypeKey = iconTypeKey,
            carBatteryLabel = carBatteryLabel,
            deviceBatteryPercent = deviceBatteryPercent,
            engineLocked = engineLocked,
            paymentUrl = paymentUrl,
            monthlyBillAmount = monthlyBillAmount
        )
    }

    data class BillingRatesResult(
        val deviceRates: Map<Long, Double> = emptyMap(),
        val accountDefaultRate: Double? = null
    )

    private fun extractMonthlyBillAmount(obj: JSONObject, deviceData: JSONObject?): Double? {
        val rateKeys = arrayOf(
            "monthly_price",
            "monthly_fee",
            "monthly_bill",
            "monthly_amount",
            "monthly_rate",
            "monthly_charge",
            "plan_price",
            "billing_price",
            "subscription_price",
            "subscription_fee",
            "subscription_amount",
            "renewal_price",
            "renew_price",
            "renewal_amount",
            "bill_amount",
            "due_amount",
            "per_month",
            "device_price",
            "device_fee",
            "unit_price",
            "price",
            "fee",
            "rate"
        )
        val direct = firstFlexibleDouble(obj, *rateKeys)
            ?: deviceData?.let { firstFlexibleDouble(it, *rateKeys) }
        if (direct != null && direct > 0.0) return direct

        val nestedKeys = listOf(
            "plan",
            "device_plan",
            "billing_plan",
            "billing",
            "subscription",
            "pricing",
            "tariff",
            "plan_data",
            "payment",
            "paystation"
        )
        for (source in listOfNotNull(obj, deviceData)) {
            for (nestedKey in nestedKeys) {
                val nested = source.optJSONObject(nestedKey) ?: continue
                val nestedVal = firstFlexibleDouble(
                    nested,
                    "monthly_price",
                    "monthly_fee",
                    "monthly_bill",
                    "monthly_amount",
                    "plan_price",
                    "per_month",
                    "price",
                    "fee",
                    "amount",
                    "rate"
                )
                if (nestedVal != null && nestedVal > 0.0) {
                    return normalizePlanMonthlyRate(nested, nestedVal)
                }
            }
        }
        return null
    }

    private fun normalizePlanMonthlyRate(obj: JSONObject, rawPrice: Double): Double {
        if (rawPrice <= 0.0) return rawPrice
        val durationType = obj.optString("duration_type").lowercase(Locale.US)
        val durationVal = obj.optInt("duration_value", 1).coerceAtLeast(1)
        return when {
            durationType.contains("year") -> rawPrice / (12.0 * durationVal)
            durationType.contains("month") && durationVal > 1 -> rawPrice / durationVal.toDouble()
            else -> rawPrice
        }
    }

    private fun inferVehicleIconKey(iconId: Int, iconHint: String, name: String): String {
        val fromId = VehicleIconType.entries.firstOrNull { it.gpswoxIconId == iconId }
        if (fromId != null) return fromId.key
        val combined = "$iconHint $name".lowercase(Locale.US)
        return when {
            combined.contains("ambulance") -> VehicleIconType.Ambulance.key
            combined.contains("covered") -> VehicleIconType.CoveredVan.key
            combined.contains("tanker") -> VehicleIconType.Tanker.key
            combined.contains("microbus") -> VehicleIconType.Microbus.key
            combined.contains("pickup") -> VehicleIconType.Pickup.key
            combined.contains("easy bike") || combined.contains("easybike") -> VehicleIconType.EasyBike.key
            combined.contains("leguna") -> VehicleIconType.Leguna.key
            combined.contains("rickshaw") -> VehicleIconType.Rickshaw.key
            combined.contains("tractor") -> VehicleIconType.Tractor.key
            combined.contains("sports bike") -> VehicleIconType.SportsBike.key
            combined.contains("motorcycle") || combined.contains("bike") -> VehicleIconType.Motorcycle.key
            combined.contains("scooter") -> VehicleIconType.Scooter.key
            combined.contains("cng") -> VehicleIconType.CNG.key
            combined.contains("truck") -> VehicleIconType.Truck.key
            combined.contains("bus") -> VehicleIconType.Bus.key
            combined.contains("suv") -> VehicleIconType.SUV.key
            combined.contains("boat") -> VehicleIconType.Boat.key
            combined.contains("person") -> VehicleIconType.Person.key
            else -> VehicleIconType.Car.key
        }
    }

    private fun resolveCarBatteryLabel(
        obj: JSONObject,
        deviceData: JSONObject?,
        sensors: List<VehicleSensor>,
        effectiveOnline: String
    ): String {
        val powerSensor = sensors.firstOrNull {
            val n = it.name.lowercase(Locale.US)
            it.type in setOf("battery_external", "power", "ext_battery") ||
                n.contains("car battery") || n.contains("external") || n == "power"
        }
        if (powerSensor != null && powerSensor.formattedValue.isNotBlank()) {
            val v = powerSensor.formattedValue.trim()
            return if (v.equals("1", true) || v.equals("on", true) || v.equals("true", true)) {
                "Connected"
            } else {
                v
            }
        }
        val powerVal = obj.optString("power").ifBlank { deviceData?.optString("power").orEmpty() }
        if (powerVal.isNotBlank() && !powerVal.equals("null", true)) return powerVal
        return if (effectiveOnline != "offline") "Connected" else "Standby"
    }

    private fun resolveDeviceBatteryPercent(
        obj: JSONObject,
        deviceData: JSONObject?,
        sensors: List<VehicleSensor>
    ): String {
        val batSensor = sensors.firstOrNull {
            val n = it.name.lowercase(Locale.US)
            it.type == "battery" || n.contains("device batt") || n.contains("battery")
        }
        if (batSensor != null && batSensor.formattedValue.isNotBlank()) {
            val raw = batSensor.formattedValue.trim()
            return if (raw.contains("%") || raw.contains("V", true)) raw else "$raw%"
        }
        val rawLevel = obj.optInt("battery_level", deviceData?.optInt("battery_level", -1) ?: -1)
        if (rawLevel in 0..100) return "$rawLevel%"
        return "100%"
    }

    private fun resolveEngineLocked(
        obj: JSONObject,
        deviceData: JSONObject?,
        sensors: List<VehicleSensor>
    ): Boolean? {
        val containers = listOfNotNull(obj, deviceData, obj.optJSONObject("traccar"), deviceData?.optJSONObject("traccar"))
        for (container in containers) {
            for (key in listOf("blocked", "engine_blocked", "immobilizer")) {
                if (container.has(key) && !container.isNull(key)) {
                    parseIgnitionAny(container.opt(key))?.let { return it }
                }
            }
        }
        val relaySensor = sensors.firstOrNull {
            val n = it.name.lowercase(Locale.US)
            val t = it.type.lowercase(Locale.US)
            t in setOf("blocked", "immobilizer", "relay") ||
                n.contains("lock") ||
                n.contains("immob") ||
                n.contains("block") ||
                n.contains("relay") ||
                n.contains("cut")
        } ?: return null

        val candidates = listOf(relaySensor.rawValue, relaySensor.formattedValue)
        for (raw in candidates) {
            val v = raw.trim().lowercase(Locale.US)
            if (v.isBlank() || v == "-" || v == "—") continue
            when {
                v == "1" || v == "locked" || v == "blocked" || v == "true" || v == "on" || v == "cut" || v == "active" -> return true
                v == "0" || v == "unlocked" || v == "unblocked" || v == "false" || v == "off" || v == "restored" || v == "inactive" -> return false
            }
        }
        return null
    }

    private fun isTruthyFlag(obj: JSONObject, key: String): Boolean {
        if (!obj.has(key) || obj.isNull(key)) return false
        return when (val raw = obj.opt(key)) {
            is Boolean -> raw
            is Number -> raw.toInt() != 0
            is String -> {
                val clean = raw.trim().lowercase(Locale.US)
                clean == "1" || clean == "true" || clean == "yes"
            }
            else -> false
        }
    }

    private fun resolveActiveFlag(obj: JSONObject, deviceData: JSONObject?): Boolean {
        val raw = when {
            obj.has("active") && !obj.isNull("active") -> obj.opt("active")
            deviceData != null && deviceData.has("active") && !deviceData.isNull("active") -> deviceData.opt("active")
            else -> return true
        }
        return when (raw) {
            is Boolean -> raw
            is Number -> raw.toInt() != 0
            is String -> raw != "0" && !raw.equals("false", ignoreCase = true) && !raw.equals("no", ignoreCase = true)
            else -> true
        }
    }

    private fun optCleanString(obj: JSONObject, key: String): String {
        if (!obj.has(key) || obj.isNull(key)) return ""
        val raw = obj.opt(key) ?: return ""
        if (raw == JSONObject.NULL) return ""
        val str = raw.toString().trim()
        return if (str.equals("null", ignoreCase = true)) "" else str
    }

    private fun parseSensors(
        array: JSONArray?,
        objectMap: JSONObject? = null
    ): List<VehicleSensor> {
        val sensorObjects = mutableListOf<JSONObject>()
        if (array != null) {
            for (i in 0 until array.length()) {
                array.optJSONObject(i)?.let(sensorObjects::add)
            }
        } else if (objectMap != null) {
            val keys = objectMap.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                objectMap.optJSONObject(key)?.let(sensorObjects::add)
            }
        }
        if (sensorObjects.isEmpty()) return emptyList()

        val list = mutableListOf<VehicleSensor>()
        for (s in sensorObjects) {
            val type = optCleanString(s, "type").lowercase(Locale.US)
            val name = optCleanString(s, "name").ifBlank { type }
            val tagName = optCleanString(s, "tag_name")
                .ifBlank { optCleanString(s, "tag") }
                .lowercase(Locale.US)
            val rawVal = optCleanString(s, "val")
            val rawValueField = optCleanString(s, "value")
            val unit = optCleanString(s, "unit")
            val formattedField = optCleanString(s, "formatted")
            val valueWithUnit = when {
                rawValueField.isNotBlank() && unit.isNotBlank() && !rawValueField.contains(unit, ignoreCase = true) ->
                    "$rawValueField $unit"
                else -> rawValueField
            }
            val formatted = when {
                formattedField.isNotBlank() && formattedField != "-" && formattedField != "—" -> formattedField
                valueWithUnit.isNotBlank() && valueWithUnit != "-" && valueWithUnit != "—" -> valueWithUnit
                rawVal.isNotBlank() -> when {
                    rawVal.equals("true", ignoreCase = true) -> "On"
                    rawVal.equals("false", ignoreCase = true) -> "Off"
                    unit.isNotBlank() -> "$rawVal $unit"
                    else -> rawVal
                }
                else -> formattedField.ifBlank { rawValueField }
            }
            if (name.isNotBlank()) {
                list.add(
                    VehicleSensor(
                        name = name,
                        type = type,
                        formattedValue = formatted,
                        rawValue = rawVal.ifBlank { rawValueField },
                        tagName = tagName
                    )
                )
            }
        }
        return list
    }

    private fun parseIgnitionAny(raw: Any?): Boolean? {
        if (raw == null || raw == JSONObject.NULL) return null
        return when (raw) {
            is Boolean -> raw
            is Number -> when (raw.toInt()) {
                1 -> true
                0 -> false
                else -> raw.toDouble() > 0.0
            }
            is String -> parseIgnitionStateString(raw)
            else -> null
        }
    }

    internal fun parseIgnitionStateString(raw: String): Boolean? {
        val v = raw.trim().lowercase(Locale.US)
        if (v.isBlank() || v == "-" || v == "—" || v == "null" || v == "n/a") return null
        return when {
            v == "1" || v == "on" || v == "true" || v == "yes" ||
                v == "active" || v == "enabled" || v == "running" ||
                v == "started" || v == "start" || v == "open" ||
                v == "opened" || v == "connected" || v == "চালু" ||
                v.startsWith("on ") || v.startsWith("on(") || v.startsWith("1 ") || v.startsWith("1(") ||
                v.contains("engine on") || v.contains("ignition on") || v.contains("acc on") ||
                v.contains("engine: on") || v.contains("ignition: on") || v.contains("acc: on") -> true

            v == "0" || v == "off" || v == "false" || v == "no" ||
                v == "inactive" || v == "disabled" || v == "stopped" ||
                v == "stop" || v == "closed" || v == "disconnected" || v == "বন্ধ" ||
                v.startsWith("off ") || v.startsWith("off(") || v.startsWith("0 ") || v.startsWith("0(") ||
                v.contains("engine off") || v.contains("ignition off") || v.contains("acc off") ||
                v.contains("engine: off") || v.contains("ignition: off") || v.contains("acc: off") -> false

            else -> null
        }
    }

    private fun isExcludedNonIgnitionSensor(sensor: VehicleSensor): Boolean {
        val n = sensor.name.lowercase(Locale.US)
        val t = sensor.type.lowercase(Locale.US)
        val excludedWords = listOf(
            "lock", "cut", "immob", "block", "relay", "hour",
            "temp", "rpm", "oil", "fuel", "volt", "batt", "check"
        )
        return excludedWords.any { w -> n.contains(w) || t.contains(w) }
    }

    internal fun resolveIgnitionFromSensors(sensors: List<VehicleSensor>): Boolean? {
        if (sensors.isEmpty()) return null
        val accWordRegex = Regex("\\bacc\\b")
        val primaryCandidates = mutableListOf<VehicleSensor>()
        val secondaryCandidates = mutableListOf<VehicleSensor>()

        for (s in sensors) {
            if (isExcludedNonIgnitionSensor(s)) continue
            val n = s.name.lowercase(Locale.US)
            val t = s.type.lowercase(Locale.US)
            val tag = s.tagName.lowercase(Locale.US)
            val isPrimary = t in setOf("acc", "ignition") ||
                tag in setOf("acc", "ignition", "io239") ||
                n == "acc" ||
                accWordRegex.containsMatchIn(n) ||
                n.contains("ignition")
            val isSecondary = !isPrimary && (
                t == "engine" ||
                    tag == "engine" ||
                    n == "engine" ||
                    n.contains("engine status") ||
                    n.contains("engine state") ||
                    n.contains("engine on")
                )
            if (isPrimary) {
                primaryCandidates.add(s)
            } else if (isSecondary) {
                secondaryCandidates.add(s)
            }
        }

        val primaryValues = primaryCandidates.mapNotNull { s ->
            parseIgnitionStateString(s.formattedValue) ?: parseIgnitionStateString(s.rawValue)
        }
        if (primaryValues.any { it }) return true
        if (primaryValues.any { !it }) return false

        val secondaryValues = secondaryCandidates.mapNotNull { s ->
            parseIgnitionStateString(s.formattedValue) ?: parseIgnitionStateString(s.rawValue)
        }
        if (secondaryValues.any { it }) return true
        if (secondaryValues.any { !it }) return false

        return null
    }

    internal fun parseIgnitionFromOtherText(rawOther: String?): Boolean? {
        val other = rawOther?.trim()?.lowercase(Locale.US).orEmpty()
        if (other.isBlank()) return null
        if (
            other.contains("<ignition>true</ignition>") ||
            other.contains("<ignition>1</ignition>") ||
            other.contains("<acc>1</acc>") ||
            other.contains("<acc>true</acc>") ||
            other.contains("<engine>1</engine>") ||
            other.contains("<engine>true</engine>") ||
            other.contains("<io239>1</io239>") ||
            other.contains("<io239>true</io239>") ||
            other.contains("engine: on") ||
            other.contains("acc: on") ||
            other.contains("ignition: on") ||
            other.contains("\"ignition\":true") ||
            other.contains("\"ignition\":1") ||
            other.contains("\"acc\":true") ||
            other.contains("\"acc\":1")
        ) {
            return true
        }
        if (
            other.contains("<ignition>false</ignition>") ||
            other.contains("<ignition>0</ignition>") ||
            other.contains("<acc>0</acc>") ||
            other.contains("<acc>false</acc>") ||
            other.contains("<engine>0</engine>") ||
            other.contains("<engine>false</engine>") ||
            other.contains("<io239>0</io239>") ||
            other.contains("<io239>false</io239>") ||
            other.contains("engine: off") ||
            other.contains("acc: off") ||
            other.contains("ignition: off") ||
            other.contains("\"ignition\":false") ||
            other.contains("\"ignition\":0") ||
            other.contains("\"acc\":false") ||
            other.contains("\"acc\":0")
        ) {
            return false
        }
        return null
    }

    private fun resolveIgnition(
        obj: JSONObject,
        deviceData: JSONObject?,
        sensors: List<VehicleSensor>,
        speedKmh: Int = 0,
        canInferFromMovement: Boolean = false
    ): Boolean? {
        val sensorSignal = resolveIgnitionFromSensors(sensors)

        val traccarObj = obj.optJSONObject("traccar")
        val deviceTraccarObj = deviceData?.optJSONObject("traccar")
        val topContainers = listOfNotNull(obj, deviceData)
        val rawContainers = listOfNotNull(
            traccarObj,
            deviceTraccarObj,
            obj.optJSONObject("attributes"),
            deviceData?.optJSONObject("attributes"),
            traccarObj?.optJSONObject("attributes"),
            deviceTraccarObj?.optJSONObject("attributes")
        )
        val allContainers = topContainers + rawContainers

        fun scanDedicatedKeys(list: List<JSONObject>): Boolean? {
            var resolved: Boolean? = null
            val dedicatedKeys = listOf("ignition", "acc", "engine_status", "engine_on", "ign", "io239")
            for (container in list) {
                for (key in dedicatedKeys) {
                    if (container.has(key) && !container.isNull(key)) {
                        val parsed = parseIgnitionAny(container.opt(key))
                        if (parsed == true) {
                            return true
                        } else if (parsed == false && resolved == null) {
                            resolved = false
                        }
                    }
                }
            }
            return resolved
        }

        val explicitIgnitionField = scanDedicatedKeys(topContainers) ?: scanDedicatedKeys(rawContainers)

        var otherSignal: Boolean? = null
        for (container in listOfNotNull(obj, deviceData, traccarObj, deviceTraccarObj)) {
            for (textKey in listOf("other", "tail")) {
                if (container.has(textKey) && !container.isNull(textKey)) {
                    val parsed = parseIgnitionFromOtherText(optCleanString(container, textKey))
                    if (parsed == true) {
                        otherSignal = true
                        break
                    } else if (parsed == false && otherSignal == null) {
                        otherSignal = false
                    }
                }
            }
            if (otherSignal == true) break
        }

        var engineFieldSignal: Boolean? = null
        for (container in allContainers) {
            if (container.has("engine") && !container.isNull("engine")) {
                val parsed = parseIgnitionAny(container.opt("engine"))
                if (parsed == true) {
                    engineFieldSignal = true
                    break
                } else if (parsed == false && engineFieldSignal == null) {
                    engineFieldSignal = false
                }
            }
        }

        return when {
            sensorSignal != null -> sensorSignal
            explicitIgnitionField != null -> explicitIgnitionField
            otherSignal != null -> otherSignal
            engineFieldSignal != null -> engineFieldSignal
            canInferFromMovement && speedKmh > 1 -> true
            else -> null
        }
    }

    private fun parseEventsResponse(rawBody: String): List<FleetAlert> {
        if (rawBody.isBlank()) return emptyList()
        val json = extractJsonObjectLenient(rawBody) ?: return emptyList()
        val itemsContainer = json.optJSONObject("items")
        val array = itemsContainer?.optJSONArray("data")
            ?: json.optJSONArray("items")
            ?: json.optJSONArray("events")
            ?: return emptyList()

        val alerts = mutableListOf<FleetAlert>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id").ifBlank { i.toString() }
            val deviceName = obj.optString("device_name").ifBlank {
                obj.optJSONObject("device")?.optString("name").orEmpty().ifBlank { "Vehicle" }
            }
            val message = obj.optString("message").ifBlank {
                obj.optString("name").ifBlank { "Telemetry event" }
            }
            val time = obj.optString("time").ifBlank { obj.optString("created_at") }
            val address = sanitizeAddressForDisplay(obj.optString("address"))
            val type = obj.optString("type").ifBlank { "alert" }
            val deviceId = obj.optLong("device_id", 0L).takeIf { it > 0L }
                ?: obj.optJSONObject("device")?.optLong("id", 0L)?.takeIf { it > 0L }
            val lat = obj.optDouble("latitude", Double.NaN).takeIf { it.isFinite() && it != 0.0 }
                ?: obj.optDouble("lat", Double.NaN).takeIf { it.isFinite() && it != 0.0 }
            val lng = obj.optDouble("longitude", Double.NaN).takeIf { it.isFinite() && it != 0.0 }
                ?: obj.optDouble("lng", Double.NaN).takeIf { it.isFinite() && it != 0.0 }
            val speedKmh = obj.optDouble("speed", Double.NaN)
                .takeIf { it.isFinite() && it >= 0.0 }
                ?.roundToInt()
            alerts.add(
                FleetAlert(
                    id = id,
                    deviceName = deviceName,
                    message = message,
                    time = time,
                    address = address,
                    type = type,
                    deviceId = deviceId,
                    latitude = lat,
                    longitude = lng,
                    speedKmh = speedKmh
                )
            )
        }
        return alerts
    }

    internal fun parseHistoryResponse(rawBody: String, vehicle: FleetVehicle): VehiclePlaybackSummary {
        val json = JSONObject(rawBody)
        val distanceSum = json.optString("distance_sum").ifBlank { "0 km" }
        var topSpeed = json.optDouble("top_speed", 0.0).roundToInt()
        val rawMoveDuration = json.optString("move_duration")
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        val rawStopDuration = json.optString("stop_duration")
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        val rawIdleDuration = json.optString("idle_duration")
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

        val rawPoints = mutableListOf<PlaybackPoint>()
        val fallbackPoints = mutableListOf<PlaybackPoint>()
        val itemsArray = json.optJSONArray("items")
        if (itemsArray != null) {
            for (i in 0 until itemsArray.length()) {
                val segment = itemsArray.optJSONObject(i) ?: continue
                val segStatus = segment.optInt("status", -1)
                val segEngineHint: Boolean? = when {
                    segStatus == 1 -> true
                    segment.has("engine_idle") -> segment.optDouble("engine_idle", 0.0) > 0
                    else -> null
                }
                val segItems = segment.optJSONArray("items")
                if (segItems != null) {
                    for (j in 0 until segItems.length()) {
                        val pt = segItems.optJSONObject(j) ?: continue
                        val lat = pt.optDouble("lat", pt.optDouble("latitude", Double.NaN))
                        val lng = pt.optDouble("lng", pt.optDouble("longitude", Double.NaN))
                        if (!lat.isNaN() && !lng.isNaN()) {
                            val ptSpeed = pt.optDouble("speed", 0.0).roundToInt()
                            val ptEngine = parsePointEngineState(pt) ?: if (segStatus == 1 && ptSpeed > 0) true else segEngineHint
                            val ptTime = pt.optString("raw_time")
                                .ifBlank { pt.optString("time") }
                                .ifBlank { segment.optString("show") }
                            rawPoints.add(
                                PlaybackPoint(
                                    latitude = lat,
                                    longitude = lng,
                                    speedKmh = ptSpeed,
                                    time = ptTime,
                                    engineOn = ptEngine
                                )
                            )
                        }
                    }
                } else {
                    val lat = segment.optDouble("lat", segment.optDouble("latitude", Double.NaN))
                    val lng = segment.optDouble("lng", segment.optDouble("longitude", Double.NaN))
                    if (!lat.isNaN() && !lng.isNaN()) {
                        val ptSpeed = segment.optDouble("speed", 0.0).roundToInt()
                        val candidate = PlaybackPoint(
                            latitude = lat,
                            longitude = lng,
                            speedKmh = ptSpeed,
                            time = segment.optString("raw_time").ifBlank { segment.optString("time") },
                            engineOn = parsePointEngineState(segment)
                        )
                        // Skip top-level summary/event markers (status 3,4,5) when path segments exist
                        if (segStatus == -1 || segStatus == 1 || segStatus == 2) {
                            rawPoints.add(candidate)
                        } else {
                            fallbackPoints.add(candidate)
                        }
                    }
                }
            }
        }

        val points = cleanAndNormalizePlaybackPoints(
            if (rawPoints.isNotEmpty()) rawPoints else fallbackPoints
        )

        if (topSpeed <= 0 && points.isNotEmpty()) {
            topSpeed = points.maxOf { it.speedKmh }
        }

        val pointsDistance = if (points.size >= 2) computePathDistanceKm(points) else 0.0
        val parsedSum = parseDistanceStringKm(distanceSum)
        val effectiveDistanceLabel = if ((parsedSum == null || parsedSum <= 0.0) && pointsDistance > 0.05) {
            String.format(Locale.US, "%.1f km", pointsDistance)
        } else {
            distanceSum
        }

        val timelineData = buildPlaybackTimeline(points)
        val effectiveMoveDuration = rawMoveDuration
            ?.takeIf { parseDurationLabelToMillis(it) > 0L }
            ?: timelineData.moveDurationLabel
        val effectiveStopDuration = rawStopDuration
            ?.takeIf { parseDurationLabelToMillis(it) > 0L }
            ?: timelineData.stopDurationLabel
        val effectiveIdleDuration = rawIdleDuration
            ?.takeIf { parseDurationLabelToMillis(it) > 0L }
            ?: timelineData.idleDurationLabel

        return VehiclePlaybackSummary(
            deviceId = vehicle.id,
            deviceName = vehicle.name,
            distanceLabel = effectiveDistanceLabel,
            topSpeedKmh = topSpeed,
            moveDuration = effectiveMoveDuration,
            stopDuration = effectiveStopDuration,
            points = points,
            idleDuration = effectiveIdleDuration,
            segments = timelineData.segments
        )
    }

    private fun parsePointEngineState(obj: JSONObject): Boolean? {
        for (key in listOf("engine", "acc", "ignition")) {
            if (obj.has(key) && !obj.isNull(key)) {
                val raw = obj.opt(key)
                when (raw) {
                    is Boolean -> return raw
                    is Number -> return raw.toInt() == 1
                    is String -> {
                        val trimmed = raw.trim()
                        if (trimmed == "1" || trimmed.equals("true", true) || trimmed.equals("on", true)) return true
                        if (trimmed == "0" || trimmed.equals("false", true) || trimmed.equals("off", true)) return false
                    }
                }
            }
        }
        val other = obj.optString("other").lowercase(Locale.US)
        if (
            other.contains("<ignition>true</ignition>") ||
            other.contains("<ignition>1</ignition>") ||
            other.contains("<acc>1</acc>") ||
            other.contains("<acc>true</acc>") ||
            other.contains("<io239>1</io239>") ||
            other.contains("engine: on") ||
            other.contains("acc: on") ||
            other.contains("ignition: on")
        ) {
            return true
        }
        if (
            other.contains("<ignition>false</ignition>") ||
            other.contains("<ignition>0</ignition>") ||
            other.contains("<acc>0</acc>") ||
            other.contains("<acc>false</acc>") ||
            other.contains("<io239>0</io239>") ||
            other.contains("engine: off") ||
            other.contains("acc: off") ||
            other.contains("ignition: off")
        ) {
            return false
        }
        return null
    }

    private data class PlaybackTimelineResult(
        val segments: List<PlaybackTimelineSegment>,
        val moveDurationLabel: String,
        val stopDurationLabel: String,
        val idleDurationLabel: String
    )

    private fun buildPlaybackTimeline(points: List<PlaybackPoint>): PlaybackTimelineResult {
        if (points.isEmpty()) return PlaybackTimelineResult(emptyList(), "0m", "0m", "0m")

        val timestamps = points.map { parsePlaybackTimestampMillis(it.time) }
        var totalMoveMillis = 0L
        var totalIdleMillis = 0L
        var totalStopMillis = 0L
        for (i in 0 until points.lastIndex) {
            val pt = points[i]
            val t1 = timestamps[i]
            val t2 = timestamps[i + 1]
            val dt = if (t1 != null && t2 != null && t2 > t1) (t2 - t1).coerceAtMost(30 * 60_000L) else 10_000L
            when {
                pt.speedKmh > 4 -> totalMoveMillis += dt
                (pt.speedKmh in 1..4) || (pt.speedKmh <= 1 && pt.engineOn == true) -> totalIdleMillis += dt
                else -> totalStopMillis += dt
            }
        }

        // Identify significant stop runs (>= 2 points and (>= 45s or >= 3 points))
        val isStopMask = BooleanArray(points.size)
        var i = 0
        while (i < points.size) {
            if (points[i].speedKmh <= 1) {
                var j = i
                while (j + 1 < points.size && points[j + 1].speedKmh <= 1) {
                    j++
                }
                val count = j - i + 1
                val tStart = timestamps[i]
                val tEnd = timestamps[j]
                val durMillis = if (tStart != null && tEnd != null && tEnd >= tStart) tEnd - tStart else 0L
                if (count >= 2 && (durMillis >= 45_000L || count >= 3)) {
                    for (k in i..j) isStopMask[k] = true
                }
                i = j + 1
            } else {
                i++
            }
        }

        val segments = mutableListOf<PlaybackTimelineSegment>()
        var stopCounter = 0
        var idx = 0
        while (idx < points.size) {
            val isStop = isStopMask[idx]
            var endIdx = idx
            while (endIdx + 1 < points.size && isStopMask[endIdx + 1] == isStop) {
                endIdx++
            }
            val startPt = points[idx]
            val endPt = points[endIdx]
            val tStart = timestamps[idx]
            val tEnd = timestamps[endIdx]
            val durMillis = if (tStart != null && tEnd != null && tEnd >= tStart) tEnd - tStart else 0L
            val durLabel = formatDurationCompact(
                millis = durMillis,
                pointCount = endIdx - idx + 1,
                allowPointEstimate = (tStart == null || tEnd == null) && (endIdx > idx)
            )
            val startLabel = formatCardDateTime(startPt.time)
            val endLabel = formatCardDateTime(endPt.time)

            if (isStop) {
                stopCounter++
                var engineOnMillis = 0L
                for (k in idx until endIdx) {
                    val p = points[k]
                    if (p.engineOn == true || p.speedKmh == 1) {
                        val a = timestamps[k]
                        val b = timestamps[k + 1]
                        engineOnMillis += if (a != null && b != null && b > a) (b - a).coerceAtMost(30 * 60_000L) else 10_000L
                    }
                }
                val engineNote = if (engineOnMillis >= 60_000L) {
                    "engine on ${formatDurationShortMin(engineOnMillis)}"
                } else null
                segments.add(
                    PlaybackStopSegment(
                        stopNumber = stopCounter,
                        latitude = startPt.latitude,
                        longitude = startPt.longitude,
                        startTime = startLabel,
                        endTime = endLabel,
                        durationLabel = durLabel,
                        engineOnLabel = engineNote,
                        startIndex = idx,
                        endIndex = endIdx
                    )
                )
            } else {
                val slice = points.subList(idx, endIdx + 1)
                val segDist = if (slice.size >= 2) computePathDistanceKm(slice) else 0.0
                val segMaxSpeed = slice.maxOf { it.speedKmh }
                if (segDist >= 0.02 || segMaxSpeed > 1 || endIdx > idx) {
                    segments.add(
                        PlaybackTripSegment(
                            distanceKm = segDist,
                            maxSpeedKmh = segMaxSpeed,
                            startTime = startLabel,
                            endTime = endLabel,
                            durationLabel = durLabel,
                            startIndex = idx,
                            endIndex = endIdx
                        )
                    )
                }
            }
            idx = endIdx + 1
        }

        return PlaybackTimelineResult(
            segments = segments,
            moveDurationLabel = formatDurationCompact(totalMoveMillis),
            stopDurationLabel = formatDurationCompact(totalStopMillis),
            idleDurationLabel = formatDurationShortMin(totalIdleMillis)
        )
    }

    private fun parsePlaybackTimestampMillis(raw: String): Long? {
        return parseTimestampCached(raw)
    }

    private fun formatCardDateTime(raw: String): String {
        val millis = parsePlaybackTimestampMillis(raw) ?: return raw.trim().ifBlank { "—" }
        return getThreadLocalDateFormat("h:mm:ss a - dd MMM yyyy").format(java.util.Date(millis))
    }

    internal fun formatDurationCompact(
        millis: Long,
        pointCount: Int = 0,
        allowPointEstimate: Boolean = false
    ): String {
        val totalSec = when {
            millis > 0L -> millis / 1000L
            allowPointEstimate && pointCount > 1 -> pointCount * 10L
            else -> 0L
        }
        if (totalSec <= 0L) return "0m"
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return when {
            hours > 0 -> String.format(Locale.US, "%dh %02dm %02ds", hours, mins, secs)
            mins > 0 -> String.format(Locale.US, "%dm %02ds", mins, secs)
            else -> "${secs}s"
        }
    }

    private fun formatDurationShortMin(millis: Long): String {
        val totalMins = (millis / 60_000L).coerceAtLeast(0L)
        val hours = totalMins / 60L
        val mins = totalMins % 60L
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
    }

    fun buildEngineOnOffReport(
        vehicle: FleetVehicle,
        summary: VehiclePlaybackSummary,
        fromDate: String,
        toDate: String
    ): EngineOnOffReport {
        val points = summary.points
        if (points.isEmpty()) {
            val totalDist = parseDistanceStringKm(summary.distanceLabel) ?: 0.0
            return EngineOnOffReport(
                vehicleId = vehicle.id,
                vehicleName = vehicle.name,
                fromDate = fromDate,
                toDate = toDate,
                totalOnCount = 0,
                totalOffCount = 0,
                totalOnDurationLabel = "0m",
                totalOffDurationLabel = "0m",
                totalDistanceKm = totalDist,
                moveDurationLabel = summary.moveDuration.ifBlank { "0m" },
                idleDurationLabel = summary.idleDuration.ifBlank { "0m" },
                stopDurationLabel = summary.stopDuration.ifBlank { "0m" },
                sessions = emptyList(),
                isAllVehicles = false
            )
        }

        val timestamps = points.map { parsePlaybackTimestampMillis(it.time) }
        val engineStates = BooleanArray(points.size)
        var lastKnownState = false
        for (i in points.indices) {
            val pt = points[i]
            val resolved = when {
                pt.engineOn != null -> pt.engineOn
                pt.speedKmh > 1 -> true
                else -> lastKnownState && pt.speedKmh > 0
            }
            engineStates[i] = resolved
            lastKnownState = resolved
        }

        // Debounce brief < 90s inferred OFF dips between two ON points ONLY when points lack hardware ACC/ignition signal
        var scanIdx = 0
        while (scanIdx < points.size) {
            if (!engineStates[scanIdx]) {
                var runEnd = scanIdx
                while (runEnd + 1 < points.size && !engineStates[runEnd + 1]) {
                    runEnd++
                }
                val hasExplicitOffSignal = (scanIdx..runEnd).any { points[it].engineOn == false }
                if (!hasExplicitOffSignal && scanIdx > 0 && runEnd < points.lastIndex) {
                    val tRunStart = timestamps[scanIdx]
                    val tAfter = timestamps[runEnd + 1]
                    val gapMillis = if (tRunStart != null && tAfter != null && tAfter >= tRunStart) {
                        tAfter - tRunStart
                    } else {
                        Long.MAX_VALUE
                    }
                    if (gapMillis < 90_000L) {
                        for (k in scanIdx..runEnd) {
                            engineStates[k] = true
                        }
                    }
                }
                scanIdx = runEnd + 1
            } else {
                scanIdx++
            }
        }

        val todayStr = getThreadLocalDateFormat("yyyy-MM-dd").format(java.util.Date())
        val sessions = mutableListOf<EngineOnOffSession>()
        var totalOnMillis = 0L
        var totalOffMillis = 0L
        var onCount = 0
        var offCount = 0
        var sessionCounter = 0

        var idx = 0
        while (idx < points.size) {
            val isOn = engineStates[idx]
            var endIdx = idx
            while (endIdx + 1 < points.size && engineStates[endIdx + 1] == isOn) {
                endIdx++
            }
            val startPt = points[idx]
            val endPt = points[endIdx]
            val tStart = timestamps[idx]
            val tEndPoint = timestamps[endIdx]
            val tNextTransition = if (endIdx + 1 < points.size) timestamps[endIdx + 1] else null
            val tEffectiveEnd = when {
                tEndPoint != null && tNextTransition != null && tNextTransition > tEndPoint &&
                    (tNextTransition - tEndPoint) <= 30 * 60_000L -> tNextTransition
                else -> tEndPoint
            }
            val durMillis = if (tStart != null && tEffectiveEnd != null && tEffectiveEnd >= tStart) {
                tEffectiveEnd - tStart
            } else {
                0L
            }
            val slice = points.subList(idx, endIdx + 1)
            val segDistKm = if (slice.size >= 2) computePathDistanceKm(slice) else 0.0
            val maxSpeed = slice.maxOfOrNull { it.speedKmh } ?: 0
            val isStillActive = (endIdx == points.lastIndex) && isOn && (vehicle.ignitionOn == true) && toDate == todayStr

            sessionCounter++
            if (isOn) {
                onCount++
                totalOnMillis += durMillis
            } else {
                offCount++
                totalOffMillis += durMillis
            }

            sessions.add(
                EngineOnOffSession(
                    index = sessionCounter,
                    isOn = isOn,
                    startTimeLabel = formatCardDateTime(startPt.time),
                    endTimeLabel = if (isStillActive) "Active now" else formatCardDateTime(endPt.time),
                    durationLabel = formatDurationCompact(
                        millis = durMillis,
                        pointCount = slice.size,
                        allowPointEstimate = (tStart == null || tEffectiveEnd == null) && slice.size > 1
                    ),
                    durationMillis = durMillis,
                    distanceKm = segDistKm,
                    maxSpeedKmh = maxSpeed,
                    startLat = startPt.latitude,
                    startLng = startPt.longitude,
                    stillActive = isStillActive,
                    vehicleName = vehicle.name,
                    placeLabel = null
                )
            )
            idx = endIdx + 1
        }

        val parsedTotalDist = parseDistanceStringKm(summary.distanceLabel)
            ?: if (points.size >= 2) computePathDistanceKm(points) else 0.0

        return EngineOnOffReport(
            vehicleId = vehicle.id,
            vehicleName = vehicle.name,
            fromDate = fromDate,
            toDate = toDate,
            totalOnCount = onCount,
            totalOffCount = offCount,
            totalOnDurationLabel = formatDurationCompact(totalOnMillis, onCount.coerceAtLeast(1)),
            totalOffDurationLabel = formatDurationCompact(totalOffMillis, offCount.coerceAtLeast(1)),
            totalDistanceKm = parsedTotalDist,
            moveDurationLabel = summary.moveDuration.ifBlank { "0m" },
            idleDurationLabel = summary.idleDuration.ifBlank { "0m" },
            stopDurationLabel = summary.stopDuration.ifBlank { "0m" },
            sessions = sessions,
            isAllVehicles = false
        )
    }

    fun buildFleetEngineOnOffReport(
        vehicleSummaries: List<Pair<FleetVehicle, VehiclePlaybackSummary>>,
        fromDate: String,
        toDate: String
    ): EngineOnOffReport {
        val reports = vehicleSummaries.map { (v, s) -> buildEngineOnOffReport(v, s, fromDate, toDate) }
        val combinedSessions = reports.flatMap { it.sessions }
            .mapIndexed { idx, s -> s.copy(index = idx + 1) }
        val totalOnCount = reports.sumOf { it.totalOnCount }
        val totalOffCount = reports.sumOf { it.totalOffCount }
        val totalOnMillis = combinedSessions.filter { it.isOn }.sumOf { it.durationMillis }
        val totalOffMillis = combinedSessions.filter { !it.isOn }.sumOf { it.durationMillis }
        val totalDist = reports.sumOf { it.totalDistanceKm }
        val totalMoveMillis = vehicleSummaries.sumOf { parseDurationLabelToMillis(it.second.moveDuration) }
        val totalIdleMillis = vehicleSummaries.sumOf { parseDurationLabelToMillis(it.second.idleDuration) }
        val totalStopMillis = vehicleSummaries.sumOf { parseDurationLabelToMillis(it.second.stopDuration) }
        return EngineOnOffReport(
            vehicleId = null,
            vehicleName = "All vehicles (${vehicleSummaries.size})",
            fromDate = fromDate,
            toDate = toDate,
            totalOnCount = totalOnCount,
            totalOffCount = totalOffCount,
            totalOnDurationLabel = formatDurationCompact(totalOnMillis, totalOnCount.coerceAtLeast(1)),
            totalOffDurationLabel = formatDurationCompact(totalOffMillis, totalOffCount.coerceAtLeast(1)),
            totalDistanceKm = totalDist,
            moveDurationLabel = formatDurationCompact(totalMoveMillis, 1),
            idleDurationLabel = formatDurationCompact(totalIdleMillis, 1),
            stopDurationLabel = formatDurationCompact(totalStopMillis, 1),
            sessions = combinedSessions,
            isAllVehicles = true
        )
    }

    fun formatDurationDetailed(millis: Long): String {
        val totalSec = (millis / 1000L).coerceAtLeast(0L)
        if (totalSec <= 0L) return "0min"
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return when {
            hours > 0 -> String.format(Locale.US, "%dh %dmin %ds", hours, mins, secs)
            mins > 0 -> String.format(Locale.US, "%dmin %ds", mins, secs)
            else -> "${secs}s"
        }
    }

    private fun resolveDetailedDurationLabel(raw: String): String {
        val parsedMs = parseDurationLabelToMillis(raw)
        return if (parsedMs > 0L) formatDurationDetailed(parsedMs) else raw.ifBlank { "0min" }
    }

    fun buildMileageReport(
        vehicle: FleetVehicle,
        summary: VehiclePlaybackSummary,
        fromDate: String,
        toDate: String,
        fuelPricePerLitre: Double? = null,
        kmPerLitre: Double? = null,
        currencyCode: String = "BDT",
        isDefaultFuelEstimate: Boolean = false
    ): MileageReportResult {
        val points = summary.points
        val pointsDist = if (points.size >= 2) computePathDistanceKm(points) else 0.0
        val parsedSum = parseDistanceStringKm(summary.distanceLabel)
        val totalDistanceKm = when {
            parsedSum != null && parsedSum > 0.0 -> parsedSum
            else -> pointsDist
        }

        val validKmPerL = kmPerLitre?.takeIf { it > 0.0 }
        val validFuelPrice = fuelPricePerLitre?.takeIf { it > 0.0 }
        val totalLitres = validKmPerL?.let { totalDistanceKm / it }
        val totalFuelCost = if (totalLitres != null && validFuelPrice != null) totalLitres * validFuelPrice else null

        val dayFmt = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val labelFmt = java.text.SimpleDateFormat("dd MMM", Locale.US)

        val dailyBreakdown = if (fromDate == toDate) {
            val dayLabel = runCatching {
                dayFmt.parse(fromDate)?.let { labelFmt.format(it) }
            }.getOrNull() ?: fromDate
            listOf(
                MileageReportDay(
                    dateIso = fromDate,
                    dayLabel = dayLabel,
                    distanceKm = totalDistanceKm,
                    topSpeedKmh = summary.topSpeedKmh,
                    estimatedFuelCost = totalFuelCost
                )
            )
        } else {
            val grouped = linkedMapOf<String, MutableList<PlaybackPoint>>()
            for (pt in points) {
                val millis = parsePlaybackTimestampMillis(pt.time)
                val iso = if (millis != null) dayFmt.format(java.util.Date(millis)) else fromDate
                grouped.getOrPut(iso) { mutableListOf() }.add(pt)
            }
            val orderedDates = buildDateRangeIsos(fromDate, toDate, grouped.keys)
            val rawDays = orderedDates.map { iso ->
                val dayPoints = grouped[iso].orEmpty()
                val rawDist = if (dayPoints.size >= 2) computePathDistanceKm(dayPoints) else 0.0
                val maxSpd = dayPoints.maxOfOrNull { it.speedKmh } ?: 0
                Triple(iso, rawDist, maxSpd)
            }
            val rawSum = rawDays.sumOf { it.second }
            val totalDayPointCount = orderedDates.sumOf { grouped[it]?.size ?: 0 }
            rawDays.map { (iso, rawDist, maxSpd) ->
                val dayLabel = runCatching {
                    dayFmt.parse(iso)?.let { labelFmt.format(it) }
                }.getOrNull() ?: iso
                val scaledDist = when {
                    rawSum > 0.05 && totalDistanceKm > 0.05 -> rawDist * (totalDistanceKm / rawSum)
                    rawSum <= 0.05 && totalDistanceKm > 0.05 && totalDayPointCount > 0 -> {
                        val ptsCount = grouped[iso]?.size ?: 0
                        totalDistanceKm * (ptsCount.toDouble() / totalDayPointCount.toDouble())
                    }
                    rawSum <= 0.05 && totalDistanceKm > 0.05 && orderedDates.isNotEmpty() -> {
                        totalDistanceKm / orderedDates.size.toDouble()
                    }
                    else -> rawDist
                }
                val dayFuelCost = if (validKmPerL != null && validFuelPrice != null) {
                    (scaledDist / validKmPerL) * validFuelPrice
                } else null
                MileageReportDay(
                    dateIso = iso,
                    dayLabel = dayLabel,
                    distanceKm = scaledDist,
                    topSpeedKmh = maxSpd,
                    estimatedFuelCost = dayFuelCost
                )
            }
        }

        val moveLabel = resolveDetailedDurationLabel(summary.moveDuration)
        val stopLabel = resolveDetailedDurationLabel(summary.stopDuration)
        val idleLabel = resolveDetailedDurationLabel(summary.idleDuration)

        return MileageReportResult(
            vehicleId = vehicle.id,
            vehicleName = vehicle.name,
            fromDate = fromDate,
            toDate = toDate,
            totalDistanceKm = totalDistanceKm,
            topSpeedKmh = summary.topSpeedKmh,
            moveDurationLabel = moveLabel,
            stopDurationLabel = stopLabel,
            idleDurationLabel = idleLabel,
            dailyBreakdown = dailyBreakdown,
            summary = summary,
            isAllVehicles = false,
            estimatedFuelLitres = totalLitres,
            estimatedFuelCost = totalFuelCost,
            currencyCode = currencyCode,
            vehicleBreakdown = listOf(
                MileageReportVehicleRow(
                    vehicleId = vehicle.id,
                    vehicleName = vehicle.name,
                    distanceKm = totalDistanceKm,
                    topSpeedKmh = summary.topSpeedKmh,
                    moveDurationLabel = moveLabel,
                    estimatedFuelLitres = totalLitres,
                    estimatedFuelCost = totalFuelCost
                )
            ),
            isDefaultFuelEstimate = isDefaultFuelEstimate
        )
    }

    fun buildFleetMileageReport(
        vehicleInputs: List<Triple<FleetVehicle, VehiclePlaybackSummary, Pair<Double?, Double?>>>,
        fromDate: String,
        toDate: String,
        currencyCode: String = "BDT",
        isDefaultFuelEstimate: Boolean = false
    ): MileageReportResult {
        val perVehicleReports = vehicleInputs.map { (vehicle, summary, fuelCfg) ->
            buildMileageReport(
                vehicle = vehicle,
                summary = summary,
                fromDate = fromDate,
                toDate = toDate,
                fuelPricePerLitre = fuelCfg.first,
                kmPerLitre = fuelCfg.second,
                currencyCode = currencyCode,
                isDefaultFuelEstimate = isDefaultFuelEstimate
            )
        }
        val dayMap = linkedMapOf<String, MileageReportDay>()
        perVehicleReports.forEach { rep ->
            rep.dailyBreakdown.forEach { d ->
                val existing = dayMap[d.dateIso]
                val combinedFuel = when {
                    existing?.estimatedFuelCost != null && d.estimatedFuelCost != null -> existing.estimatedFuelCost + d.estimatedFuelCost
                    else -> existing?.estimatedFuelCost ?: d.estimatedFuelCost
                }
                dayMap[d.dateIso] = if (existing == null) {
                    d
                } else {
                    existing.copy(
                        distanceKm = existing.distanceKm + d.distanceKm,
                        topSpeedKmh = maxOf(existing.topSpeedKmh, d.topSpeedKmh),
                        estimatedFuelCost = combinedFuel
                    )
                }
            }
        }
        val totalDistance = perVehicleReports.sumOf { it.totalDistanceKm }
        val topSpeed = perVehicleReports.maxOfOrNull { it.topSpeedKmh } ?: 0
        val totalMoveMillis = vehicleInputs.sumOf { parseDurationLabelToMillis(it.second.moveDuration) }
        val totalStopMillis = vehicleInputs.sumOf { parseDurationLabelToMillis(it.second.stopDuration) }
        val totalIdleMillis = vehicleInputs.sumOf { parseDurationLabelToMillis(it.second.idleDuration) }
        val hasLitres = perVehicleReports.any { it.estimatedFuelLitres != null }
        val hasFuelCost = perVehicleReports.any { it.estimatedFuelCost != null }
        val totalLitres = if (hasLitres) perVehicleReports.sumOf { it.estimatedFuelLitres ?: 0.0 } else null
        val totalFuelCost = if (hasFuelCost) perVehicleReports.sumOf { it.estimatedFuelCost ?: 0.0 } else null

        val vehicleRows = perVehicleReports.mapNotNull { it.vehicleBreakdown.firstOrNull() }
            .sortedByDescending { it.distanceKm }

        return MileageReportResult(
            vehicleId = null,
            vehicleName = "All vehicles (${vehicleInputs.size})",
            fromDate = fromDate,
            toDate = toDate,
            totalDistanceKm = totalDistance,
            topSpeedKmh = topSpeed,
            moveDurationLabel = formatDurationDetailed(totalMoveMillis),
            stopDurationLabel = formatDurationDetailed(totalStopMillis),
            idleDurationLabel = formatDurationDetailed(totalIdleMillis),
            dailyBreakdown = dayMap.values.toList(),
            summary = null,
            isAllVehicles = true,
            estimatedFuelLitres = totalLitres,
            estimatedFuelCost = totalFuelCost,
            currencyCode = currencyCode,
            vehicleBreakdown = vehicleRows,
            isDefaultFuelEstimate = isDefaultFuelEstimate
        )
    }

    fun buildTripHistoryReport(
        vehicle: FleetVehicle,
        summary: VehiclePlaybackSummary,
        fromDate: String,
        toDate: String
    ): TripHistoryReportResult {
        val points = summary.points
        val rawTripSegments = summary.segments.filterIsInstance<PlaybackTripSegment>().ifEmpty {
            if (points.size >= 2) {
                buildPlaybackTimeline(points).segments.filterIsInstance<PlaybackTripSegment>()
            } else emptyList()
        }

        val dayFmt = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val labelFmt = java.text.SimpleDateFormat("dd MMM", Locale.US)
        val timeFmt = java.text.SimpleDateFormat("h:mm a", Locale.US)

        val dayBuckets = linkedMapOf<String, MutableList<TripHistoryItem>>()
        rawTripSegments.forEach { seg ->
            val startPt = points.getOrNull(seg.startIndex) ?: points.firstOrNull()
            val endPt = points.getOrNull(seg.endIndex) ?: points.lastOrNull()
            val startMillis = startPt?.let { parsePlaybackTimestampMillis(it.time) }
            val endMillis = endPt?.let { parsePlaybackTimestampMillis(it.time) }
            val dateIso = if (startMillis != null) dayFmt.format(java.util.Date(startMillis)) else fromDate
            val durMillis = if (startMillis != null && endMillis != null && endMillis >= startMillis) {
                endMillis - startMillis
            } else {
                parseDurationLabelToMillis(seg.durationLabel)
            }
            val startLabel = if (startMillis != null) timeFmt.format(java.util.Date(startMillis)) else seg.startTime
            val endLabel = if (endMillis != null) timeFmt.format(java.util.Date(endMillis)) else seg.endTime
            val distKm = if (seg.distanceKm > 0.0) {
                seg.distanceKm
            } else if (seg.endIndex > seg.startIndex && seg.endIndex < points.size) {
                computePathDistanceKm(points.subList(seg.startIndex, seg.endIndex + 1))
            } else 0.0

            val bucket = dayBuckets.getOrPut(dateIso) { mutableListOf() }
            bucket.add(
                TripHistoryItem(
                    tripNumber = bucket.size + 1,
                    dateIso = dateIso,
                    vehicleId = vehicle.id,
                    vehicleName = vehicle.name,
                    startTimeLabel = startLabel,
                    endTimeLabel = endLabel,
                    durationLabel = formatDurationDetailed(durMillis.takeIf { it > 0L } ?: parseDurationLabelToMillis(seg.durationLabel)),
                    durationMillis = durMillis,
                    distanceKm = distKm,
                    topSpeedKmh = seg.maxSpeedKmh,
                    startLat = startPt?.latitude ?: vehicle.latitude,
                    startLng = startPt?.longitude ?: vehicle.longitude,
                    endLat = endPt?.latitude ?: vehicle.latitude,
                    endLng = endPt?.longitude ?: vehicle.longitude
                )
            )
        }

        val orderedDates = buildDateRangeIsos(fromDate, toDate, dayBuckets.keys)
        val dailyBreakdown = orderedDates.map { iso ->
            val dayTrips = dayBuckets[iso].orEmpty()
            val dayLabel = runCatching { dayFmt.parse(iso)?.let { labelFmt.format(it) } }.getOrNull() ?: iso
            val dayDist = dayTrips.sumOf { it.distanceKm }
            val dayMoveMs = dayTrips.sumOf { it.durationMillis }
            val dayMaxSpeed = dayTrips.maxOfOrNull { it.topSpeedKmh } ?: 0
            TripHistoryDaySummary(
                dateIso = iso,
                dayLabel = dayLabel,
                tripCount = dayTrips.size,
                totalDistanceKm = dayDist,
                totalMoveMillis = dayMoveMs,
                totalMoveLabel = formatDurationDetailed(dayMoveMs),
                topSpeedKmh = dayMaxSpeed,
                trips = dayTrips
            )
        }

        val totalTrips = dailyBreakdown.sumOf { it.tripCount }
        val activeDays = dailyBreakdown.count { it.tripCount > 0 }
        val avgPerDay = if (dailyBreakdown.isNotEmpty()) totalTrips.toDouble() / dailyBreakdown.size.toDouble() else 0.0
        val parsedSummaryDist = parseDistanceStringKm(summary.distanceLabel) ?: 0.0
        val summedTripDist = dailyBreakdown.sumOf { it.totalDistanceKm }
        val totalDistance = if (summedTripDist > 0.05) summedTripDist else parsedSummaryDist
        val totalMoveMs = dailyBreakdown.sumOf { it.totalMoveMillis }.takeIf { it > 0L }
            ?: parseDurationLabelToMillis(summary.moveDuration)
        val topSpeed = maxOf(dailyBreakdown.maxOfOrNull { it.topSpeedKmh } ?: 0, summary.topSpeedKmh)
        val totalMoveLabel = formatDurationDetailed(totalMoveMs)

        return TripHistoryReportResult(
            vehicleId = vehicle.id,
            vehicleName = vehicle.name,
            fromDate = fromDate,
            toDate = toDate,
            totalTrips = totalTrips,
            activeDays = activeDays,
            averageTripsPerDay = avgPerDay,
            totalDistanceKm = totalDistance,
            totalMoveLabel = totalMoveLabel,
            topSpeedKmh = topSpeed,
            dailyBreakdown = dailyBreakdown,
            vehicleBreakdown = listOf(
                TripHistoryVehicleRow(
                    vehicleId = vehicle.id,
                    vehicleName = vehicle.name,
                    tripCount = totalTrips,
                    totalDistanceKm = totalDistance,
                    totalMoveLabel = totalMoveLabel,
                    topSpeedKmh = topSpeed
                )
            ),
            isAllVehicles = false
        )
    }

    fun buildFleetTripHistoryReport(
        vehicleSummaries: List<Pair<FleetVehicle, VehiclePlaybackSummary>>,
        fromDate: String,
        toDate: String
    ): TripHistoryReportResult {
        val perVehicle = vehicleSummaries.map { (v, s) -> buildTripHistoryReport(v, s, fromDate, toDate) }
        val dayMap = linkedMapOf<String, MutableList<TripHistoryItem>>()
        val labelMap = linkedMapOf<String, String>()
        perVehicle.forEach { rep ->
            rep.dailyBreakdown.forEach { day ->
                labelMap.putIfAbsent(day.dateIso, day.dayLabel)
                dayMap.getOrPut(day.dateIso) { mutableListOf() }.addAll(day.trips)
            }
        }
        val orderedDates = buildDateRangeIsos(fromDate, toDate, dayMap.keys)
        val dailyBreakdown = orderedDates.map { iso ->
            val rawTrips = dayMap[iso].orEmpty()
                .mapIndexed { idx, trip -> trip.copy(tripNumber = idx + 1) }
            val dayDist = rawTrips.sumOf { it.distanceKm }
            val dayMoveMs = rawTrips.sumOf { it.durationMillis }
            val dayMaxSpeed = rawTrips.maxOfOrNull { it.topSpeedKmh } ?: 0
            val dayLabel = labelMap[iso] ?: iso
            TripHistoryDaySummary(
                dateIso = iso,
                dayLabel = dayLabel,
                tripCount = rawTrips.size,
                totalDistanceKm = dayDist,
                totalMoveMillis = dayMoveMs,
                totalMoveLabel = formatDurationDetailed(dayMoveMs),
                topSpeedKmh = dayMaxSpeed,
                trips = rawTrips
            )
        }
        val totalTrips = dailyBreakdown.sumOf { it.tripCount }
        val activeDays = dailyBreakdown.count { it.tripCount > 0 }
        val avgPerDay = if (dailyBreakdown.isNotEmpty()) totalTrips.toDouble() / dailyBreakdown.size.toDouble() else 0.0
        val totalDist = perVehicle.sumOf { it.totalDistanceKm }
        val totalMoveMs = dailyBreakdown.sumOf { it.totalMoveMillis }
        val topSpeed = perVehicle.maxOfOrNull { it.topSpeedKmh } ?: 0
        val vehicleRows = perVehicle.mapNotNull { it.vehicleBreakdown.firstOrNull() }
            .sortedByDescending { it.tripCount }

        return TripHistoryReportResult(
            vehicleId = null,
            vehicleName = "All vehicles (${vehicleSummaries.size})",
            fromDate = fromDate,
            toDate = toDate,
            totalTrips = totalTrips,
            activeDays = activeDays,
            averageTripsPerDay = avgPerDay,
            totalDistanceKm = totalDist,
            totalMoveLabel = formatDurationDetailed(totalMoveMs),
            topSpeedKmh = topSpeed,
            dailyBreakdown = dailyBreakdown,
            vehicleBreakdown = vehicleRows,
            isAllVehicles = true
        )
    }

    fun buildEngineHoursReport(
        vehicle: FleetVehicle,
        summary: VehiclePlaybackSummary,
        fromDate: String,
        toDate: String
    ): EngineHoursReportResult {
        val (drivingTotal, idleTotal, stoppedTotal, daily) = computeEngineHoursBreakdown(
            summary = summary,
            fromDate = fromDate,
            toDate = toDate
        )
        val totalEngine = drivingTotal + idleTotal
        return EngineHoursReportResult(
            vehicleId = vehicle.id,
            vehicleName = vehicle.name,
            fromDate = fromDate,
            toDate = toDate,
            totalEngineMillis = totalEngine,
            drivingMillis = drivingTotal,
            idleMillis = idleTotal,
            stoppedMillis = stoppedTotal,
            totalEngineLabel = formatDurationCompact(totalEngine, 1),
            drivingLabel = formatDurationCompact(drivingTotal, 1),
            idleLabel = formatDurationCompact(idleTotal, 1),
            stoppedLabel = formatDurationCompact(stoppedTotal, 1),
            dailyBreakdown = daily,
            vehicleBreakdown = listOf(
                EngineHoursVehicleRow(
                    vehicleId = vehicle.id,
                    vehicleName = vehicle.name,
                    drivingMillis = drivingTotal,
                    idleMillis = idleTotal,
                    totalEngineMillis = totalEngine,
                    stoppedMillis = stoppedTotal
                )
            ),
            isAllVehicles = false
        )
    }

    fun buildFleetEngineHoursReport(
        vehicleSummaries: List<Pair<FleetVehicle, VehiclePlaybackSummary>>,
        fromDate: String,
        toDate: String
    ): EngineHoursReportResult {
        val perVehicle = vehicleSummaries.map { (v, s) -> buildEngineHoursReport(v, s, fromDate, toDate) }
        val dayMap = linkedMapOf<String, EngineHoursDay>()
        perVehicle.forEach { rep ->
            rep.dailyBreakdown.forEach { d ->
                val prev = dayMap[d.dateIso]
                dayMap[d.dateIso] = if (prev == null) {
                    d
                } else {
                    prev.copy(
                        drivingMillis = prev.drivingMillis + d.drivingMillis,
                        idleMillis = prev.idleMillis + d.idleMillis,
                        stoppedMillis = prev.stoppedMillis + d.stoppedMillis,
                        totalEngineMillis = prev.totalEngineMillis + d.totalEngineMillis
                    )
                }
            }
        }
        val drivingTotal = perVehicle.sumOf { it.drivingMillis }
        val idleTotal = perVehicle.sumOf { it.idleMillis }
        val stoppedTotal = perVehicle.sumOf { it.stoppedMillis }
        val totalEngine = drivingTotal + idleTotal
        val vehicleRows = perVehicle.mapNotNull { it.vehicleBreakdown.firstOrNull() }
            .sortedByDescending { it.totalEngineMillis }

        return EngineHoursReportResult(
            vehicleId = null,
            vehicleName = "All vehicles (${vehicleSummaries.size})",
            fromDate = fromDate,
            toDate = toDate,
            totalEngineMillis = totalEngine,
            drivingMillis = drivingTotal,
            idleMillis = idleTotal,
            stoppedMillis = stoppedTotal,
            totalEngineLabel = formatDurationCompact(totalEngine, 1),
            drivingLabel = formatDurationCompact(drivingTotal, 1),
            idleLabel = formatDurationCompact(idleTotal, 1),
            stoppedLabel = formatDurationCompact(stoppedTotal, 1),
            dailyBreakdown = dayMap.values.toList(),
            vehicleBreakdown = vehicleRows,
            isAllVehicles = true
        )
    }

    private data class EngineHoursComputation(
        val drivingMillis: Long,
        val idleMillis: Long,
        val stoppedMillis: Long,
        val daily: List<EngineHoursDay>
    )

    private fun computeEngineHoursBreakdown(
        summary: VehiclePlaybackSummary,
        fromDate: String,
        toDate: String
    ): EngineHoursComputation {
        val points = summary.points
        val dayFmt = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val labelFmt = java.text.SimpleDateFormat("dd MMM", Locale.US)

        val serverMoveMs = parseDurationLabelToMillis(summary.moveDuration)
        val serverIdleMs = parseDurationLabelToMillis(summary.idleDuration)
        val serverStopMs = parseDurationLabelToMillis(summary.stopDuration)

        val timestamps = points.map { parsePlaybackTimestampMillis(it.time) }
        val groupedDriving = linkedMapOf<String, Long>()
        val groupedIdle = linkedMapOf<String, Long>()
        val groupedStop = linkedMapOf<String, Long>()

        for (i in 0 until points.lastIndex) {
            val pt = points[i]
            val t1 = timestamps[i]
            val t2 = timestamps[i + 1]
            val dt = if (t1 != null && t2 != null && t2 > t1) (t2 - t1).coerceAtMost(30 * 60_000L) else 10_000L
            val iso = if (t1 != null) dayFmt.format(java.util.Date(t1)) else fromDate
            when {
                pt.speedKmh > 4 -> groupedDriving[iso] = (groupedDriving[iso] ?: 0L) + dt
                (pt.speedKmh in 1..4) || (pt.speedKmh <= 1 && pt.engineOn == true) ->
                    groupedIdle[iso] = (groupedIdle[iso] ?: 0L) + dt
                else -> groupedStop[iso] = (groupedStop[iso] ?: 0L) + dt
            }
        }

        val rawDriveSum = groupedDriving.values.sum()
        val rawIdleSum = groupedIdle.values.sum()
        val rawStopSum = groupedStop.values.sum()

        val totalDrive = if (serverMoveMs > 0L) serverMoveMs else rawDriveSum
        val totalIdle = if (serverIdleMs > 0L) serverIdleMs else rawIdleSum
        val totalStop = if (serverStopMs > 0L) serverStopMs else rawStopSum

        val orderedDates = buildDateRangeIsos(
            fromDate,
            toDate,
            (groupedDriving.keys + groupedIdle.keys + groupedStop.keys).toSet()
        )
        val daily = orderedDates.map { iso ->
            val rawD = groupedDriving[iso] ?: 0L
            val rawI = groupedIdle[iso] ?: 0L
            val rawS = groupedStop[iso] ?: 0L
            val scaledD = if (orderedDates.size == 1) totalDrive
            else if (rawDriveSum > 0L) ((rawD.toDouble() / rawDriveSum) * totalDrive).toLong() else 0L
            val scaledI = if (orderedDates.size == 1) totalIdle
            else if (rawIdleSum > 0L) ((rawI.toDouble() / rawIdleSum) * totalIdle).toLong() else 0L
            val scaledS = if (orderedDates.size == 1) totalStop
            else if (rawStopSum > 0L) ((rawS.toDouble() / rawStopSum) * totalStop).toLong() else 0L
            val dayLabel = runCatching { dayFmt.parse(iso)?.let { labelFmt.format(it) } }.getOrNull() ?: iso
            EngineHoursDay(
                dateIso = iso,
                dayLabel = dayLabel,
                drivingMillis = scaledD,
                idleMillis = scaledI,
                stoppedMillis = scaledS,
                totalEngineMillis = scaledD + scaledI
            )
        }
        return EngineHoursComputation(totalDrive, totalIdle, totalStop, daily)
    }

    private fun buildDateRangeIsos(
        fromDate: String,
        toDate: String,
        fallbackKeys: Set<String>
    ): List<String> {
        val dayFmt = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val startCal = runCatching {
            java.util.Calendar.getInstance().apply {
                time = dayFmt.parse(fromDate) ?: java.util.Date()
            }
        }.getOrNull()
        val endDateObj = runCatching { dayFmt.parse(toDate) }.getOrNull()
        val orderedDates = mutableListOf<String>()
        if (startCal != null && endDateObj != null) {
            var guard = 0
            while (!startCal.time.after(endDateObj) && guard < 35) {
                orderedDates.add(dayFmt.format(startCal.time))
                startCal.add(java.util.Calendar.DAY_OF_YEAR, 1)
                guard++
            }
        }
        if (orderedDates.isEmpty()) {
            orderedDates.addAll(fallbackKeys.sorted())
        }
        return orderedDates
    }

    data class ServerReportPayload(
        val url: String? = null,
        val bytes: ByteArray? = null,
        val contentType: String? = null
    )

    suspend fun requestServerReportFile(
        gatewayUrl: String,
        apiHash: String,
        reportTypeId: Int,
        format: ReportFileFormat,
        fromDate: String,
        toDate: String,
        deviceIds: List<Long>,
        title: String
    ): Result<ServerReportPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val base = gatewayUrl.trimEnd('/')
            val url = "$base/api/generate_report".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.build()
                ?: throw IllegalArgumentException("Invalid gateway URL")

            val formBuilder = FormBody.Builder()
                .add("title", title)
                .add("type", reportTypeId.toString())
                .add("format", format.apiCode)
                .add("date_from", fromDate)
                .add("date_to", toDate)
                .add("from_time", "00:00")
                .add("to_time", "23:59")
                .add("show_addresses", "1")
            deviceIds.forEach { id ->
                formBuilder.add("devices[]", id.toString())
            }

            val request = Request.Builder()
                .url(url)
                .post(formBuilder.build())
                .header("Accept", "*/*")
                .build()

            client.newCall(request).execute().use { response ->
                val contentType = response.header("Content-Type")?.lowercase(Locale.US).orEmpty()
                val rawBytes = response.body?.bytes() ?: ByteArray(0)
                if (!response.isSuccessful || rawBytes.isEmpty()) {
                    val errText = rawBytes.toString(Charsets.UTF_8).trim()
                    val serverMsg = runCatching { extractErrorMessage(JSONObject(errText)) }.getOrNull()
                    throw IllegalStateException(serverMsg ?: "Server report endpoint unavailable (${response.code})")
                }
                if (contentType.contains("application/pdf") ||
                    contentType.contains("spreadsheet") ||
                    contentType.contains("ms-excel") ||
                    contentType.contains("octet-stream")
                ) {
                    return@runCatching ServerReportPayload(bytes = rawBytes, contentType = contentType)
                }
                val text = rawBytes.toString(Charsets.UTF_8).trim()
                if (text.startsWith("{")) {
                    val json = JSONObject(text)
                    val directUrl = json.optString("url")
                        .ifBlank { json.optJSONObject("data")?.optString("url").orEmpty() }
                    if (directUrl.startsWith("http", ignoreCase = true)) {
                        return@runCatching ServerReportPayload(url = directUrl)
                    }
                    if (json.optInt("status", 1) == 0) {
                        throw IllegalStateException(extractErrorMessage(json) ?: "Report generation rejected")
                    }
                    if (format == ReportFileFormat.JSON) {
                        return@runCatching ServerReportPayload(bytes = rawBytes, contentType = "application/json")
                    }
                }
                if (format == ReportFileFormat.HTML && (text.contains("<html", true) || text.contains("<table", true))) {
                    return@runCatching ServerReportPayload(bytes = rawBytes, contentType = "text/html")
                }
                throw IllegalStateException("Server returned non-file response")
            }
        }
    }

    suspend fun getTodayMileageKm(
        gatewayUrl: String,
        apiHash: String,
        vehicle: FleetVehicle,
        todayDate: String
    ): Double? = withContext(Dispatchers.IO) {
        getHistory(
            gatewayUrl = gatewayUrl,
            apiHash = apiHash,
            vehicle = vehicle,
            fromDate = todayDate,
            toDate = todayDate
        ).map { summary ->
            val parsed = parseDistanceStringKm(summary.distanceLabel)
            if (parsed != null && parsed > 0.0) {
                parsed
            } else if (summary.points.size >= 2) {
                computePathDistanceKm(summary.points)
            } else {
                0.0
            }
        }.getOrNull()
    }

    suspend fun getGeofences(
        gatewayUrl: String,
        apiHash: String
    ): Result<List<FleetGeofence>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = gatewayUrl.trimEnd('/')
            if (isTraccarSessionHash(apiHash)) {
                ensureTraccarCookieSessionIfNeeded(base, apiHash)
                val bearer = extractTraccarBearerToken(apiHash)
                val traccarUrl = "$base/api/geofences".toHttpUrlOrNull() ?: return@runCatching emptyList()
                val reqBuilder = Request.Builder().url(traccarUrl).get().header("Accept", "application/json")
                if (bearer.isNotBlank()) reqBuilder.header("Authorization", "Bearer $bearer")
                return@runCatching client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) emptyList()
                    else parseGeofencesResponse(resp.body?.string().orEmpty())
                }
            }
            if (isGpsServerNetSessionHash(apiHash) || isCustomEndpointSessionHash(apiHash)) {
                return@runCatching emptyList()
            }
            val urlBuilder = "$base/api/get_geofences".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?: throw IllegalArgumentException("Invalid gateway URL")
            if (!isWebCookieSessionHash(apiHash)) {
                urlBuilder.addQueryParameter("user_api_hash", apiHash)
            }
            val url = urlBuilder.build()

            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Server error ${response.code}")
                }
                parseGeofencesResponse(rawBody)
            }
        }
    }

    suspend fun sendFcmToken(
        gatewayUrl: String,
        apiHash: String,
        fcmToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanToken = fcmToken.trim()
            if (cleanToken.isBlank()) throw IllegalArgumentException("Empty FCM token")
            val base = gatewayUrl.trimEnd('/')
            val candidates = listOf("fcm_token", "add_fcm_token", "send_fcm_token")
            var lastError: Throwable? = null
            for (endpoint in candidates) {
                val url = "$base/api/$endpoint".toHttpUrlOrNull()
                    ?.newBuilder()
                    ?.addQueryParameter("lang", "en")
                    ?.addQueryParameter("user_api_hash", apiHash)
                    ?.addQueryParameter("token", cleanToken)
                    ?.build()
                    ?: continue
                val formBody = FormBody.Builder()
                    .add("user_api_hash", apiHash)
                    .add("token", cleanToken)
                    .build()
                val req = Request.Builder()
                    .url(url)
                    .post(formBody)
                    .header("Accept", "application/json")
                    .build()
                val ok = runCatching {
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            true
                        } else {
                            lastError = IllegalStateException("Endpoint $endpoint returned HTTP ${resp.code}")
                            false
                        }
                    }
                }.onFailure { err ->
                    lastError = err
                }.getOrDefault(false)
                if (ok) return@runCatching Unit
            }
            throw (lastError ?: IllegalStateException("No server FCM endpoint accepted token"))
        }
    }

    internal fun parseGeofencesResponse(rawBody: String): List<FleetGeofence> {
        if (rawBody.isBlank()) return emptyList()
        val parsed = runCatching { JSONTokener(rawBody).nextValue() }.getOrNull() ?: return emptyList()
        val itemsArray: JSONArray? = when (parsed) {
            is JSONArray -> parsed
            is JSONObject -> parsed.optJSONObject("items")?.optJSONArray("geofences")
                ?: parsed.optJSONArray("items")
                ?: parsed.optJSONArray("geofences")
                ?: parsed.optJSONArray("data")
            else -> null
        }
        if (itemsArray == null) return emptyList()

        val result = mutableListOf<FleetGeofence>()
        for (i in 0 until itemsArray.length()) {
            val obj = itemsArray.optJSONObject(i) ?: continue
            val id = obj.optLong("id", i.toLong())
            val name = obj.optString("name").ifBlank { "Zone #$id" }
            val active = obj.optInt("active", 1) == 1 || obj.optBoolean("active", true)
            val color = obj.optString("polygon_color").ifBlank { "#DC2626" }
            val groupId = obj.optLong("group_id", 0L).takeIf { it > 0L }
            val radiusVal = obj.optDouble("radius", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }

            val points = mutableListOf<GeoPoint>()
            val coordsRaw = obj.opt("coordinates")
            val coordsArray: JSONArray? = when (coordsRaw) {
                is JSONArray -> coordsRaw
                is String -> runCatching { JSONArray(coordsRaw) }.getOrNull()
                else -> null
            }
            if (coordsArray != null) {
                for (j in 0 until coordsArray.length()) {
                    when (val item = coordsArray.opt(j)) {
                        is JSONObject -> {
                            val pLat = item.optDouble("lat", Double.NaN)
                            val pLng = item.optDouble("lng", item.optDouble("lon", Double.NaN))
                            if (!pLat.isNaN() && !pLng.isNaN()) {
                                points.add(GeoPoint(pLat, pLng))
                            }
                        }
                        is JSONArray -> if (item.length() >= 2) {
                            val pLat = item.optDouble(0, Double.NaN)
                            val pLng = item.optDouble(1, Double.NaN)
                            if (!pLat.isNaN() && !pLng.isNaN()) {
                                points.add(GeoPoint(pLat, pLng))
                            }
                        }
                    }
                }
            }

            val centerObj = obj.optJSONObject("center")
                ?: obj.optString("center").takeIf { it.startsWith("{") }?.let { raw ->
                    runCatching { JSONObject(raw) }.getOrNull()
                }
            val explicitCenterLat = centerObj?.optDouble("lat", Double.NaN)?.takeIf { !it.isNaN() }
            val explicitCenterLng = centerObj?.optDouble("lng", centerObj.optDouble("lon", Double.NaN))
                ?.takeIf { !it.isNaN() }

            val centerLat = explicitCenterLat ?: points.takeIf { it.isNotEmpty() }?.map { it.lat }?.average()
            val centerLng = explicitCenterLng ?: points.takeIf { it.isNotEmpty() }?.map { it.lng }?.average()

            val rawType = obj.optString("type").trim().lowercase(Locale.US)
            val resolvedType = when {
                rawType == "circle" || (radiusVal != null && points.isEmpty()) -> "circle"
                else -> "polygon"
            }

            result.add(
                FleetGeofence(
                    id = id,
                    name = name,
                    active = active,
                    colorHex = color,
                    centerLat = centerLat,
                    centerLng = centerLng,
                    type = resolvedType,
                    radiusMeters = radiusVal,
                    coordinates = points,
                    groupId = groupId
                )
            )
        }
        return result
    }

    suspend fun createGeofence(
        gatewayUrl: String,
        apiHash: String,
        name: String,
        colorHex: String,
        type: String,
        centerLat: Double?,
        centerLng: Double?,
        radiusMeters: Double?,
        polygonPoints: List<GeoPoint>
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            if (cleanName.isBlank()) throw IllegalArgumentException("Please enter a geofence name")
            val cleanColor = if (colorHex.startsWith("#")) colorHex else "#$colorHex"
            val normalizedType = type.trim().lowercase(Locale.US)

            if (normalizedType == "circle") {
                val cLat = centerLat ?: throw IllegalArgumentException("Tap on the map to set the zone center")
                val cLng = centerLng ?: throw IllegalArgumentException("Tap on the map to set the zone center")
                val radius = (radiusMeters ?: 300.0).coerceIn(50.0, 50000.0)

                val circleAttempt = postAddGeofence(
                    gatewayUrl = gatewayUrl,
                    apiHash = apiHash,
                    name = cleanName,
                    colorHex = cleanColor,
                    type = "circle",
                    centerLat = cLat,
                    centerLng = cLng,
                    radiusMeters = radius,
                    polygonPoints = emptyList()
                )
                if (circleAttempt.isSuccess) {
                    return@runCatching circleAttempt.getOrThrow()
                }
                // Some GPSWOX server versions only support polygon coordinates: fall back seamlessly
                val circlePoly = circleToPolygon(cLat, cLng, radius, vertices = 24)
                return@runCatching postAddGeofence(
                    gatewayUrl = gatewayUrl,
                    apiHash = apiHash,
                    name = cleanName,
                    colorHex = cleanColor,
                    type = "polygon",
                    centerLat = null,
                    centerLng = null,
                    radiusMeters = null,
                    polygonPoints = circlePoly
                ).getOrThrow()
            } else {
                if (polygonPoints.size < 3) {
                    throw IllegalArgumentException("Tap at least 3 points on the map to form a polygon")
                }
                return@runCatching postAddGeofence(
                    gatewayUrl = gatewayUrl,
                    apiHash = apiHash,
                    name = cleanName,
                    colorHex = cleanColor,
                    type = "polygon",
                    centerLat = null,
                    centerLng = null,
                    radiusMeters = null,
                    polygonPoints = polygonPoints
                ).getOrThrow()
            }
        }
    }

    private fun postAddGeofence(
        gatewayUrl: String,
        apiHash: String,
        name: String,
        colorHex: String,
        type: String,
        centerLat: Double?,
        centerLng: Double?,
        radiusMeters: Double?,
        polygonPoints: List<GeoPoint>
    ): Result<String> = runCatching {
        val base = gatewayUrl.trimEnd('/')
        val url = "$base/api/add_geofence".toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("lang", "en")
            ?.addQueryParameter("user_api_hash", apiHash)
            ?.build()
            ?: throw IllegalArgumentException("Invalid gateway URL")

        val formBuilder = FormBody.Builder()
            .add("name", name)
            .add("polygon_color", colorHex)
            .add("type", type)
            .add("active", "1")

        if (type == "circle" && centerLat != null && centerLng != null && radiusMeters != null) {
            val centerJson = JSONObject().apply {
                put("lat", centerLat)
                put("lng", centerLng)
            }.toString()
            formBuilder.add("center", centerJson)
            formBuilder.add("radius", radiusMeters.toInt().toString())
        } else {
            val coordsJson = JSONArray().apply {
                polygonPoints.forEach { pt ->
                    put(JSONObject().apply {
                        put("lat", pt.lat)
                        put("lng", pt.lng)
                    })
                }
            }.toString()
            formBuilder.add("polygon", coordsJson)
        }

        val request = Request.Builder()
            .url(url)
            .post(formBuilder.build())
            .header("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val err = runCatching { extractErrorMessage(JSONObject(rawBody)) }.getOrNull()
                throw IllegalStateException(err ?: "Unable to create geofence (HTTP ${response.code})")
            }
            val json = runCatching { JSONObject(rawBody) }.getOrNull()
            if (json != null && json.optInt("status", 1) == 0) {
                throw IllegalStateException(
                    extractErrorMessage(json) ?: "Server rejected geofence"
                )
            }
            json?.optString("message")?.takeIf { it.isNotBlank() && it != "null" }
                ?: "Geofence added"
        }
    }

    suspend fun setGeofenceActive(
        gatewayUrl: String,
        apiHash: String,
        geofenceId: Long,
        active: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = gatewayUrl.trimEnd('/')
            val url = "$base/api/change_active_geofence".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.addQueryParameter("id", geofenceId.toString())
                ?.addQueryParameter("active", if (active) "1" else "0")
                ?.build()
                ?: throw IllegalArgumentException("Invalid gateway URL")

            val form = FormBody.Builder()
                .add("id", geofenceId.toString())
                .add("active", if (active) "1" else "0")
                .build()

            val postReq = Request.Builder()
                .url(url)
                .post(form)
                .header("Accept", "application/json")
                .build()

            client.newCall(postReq).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (response.code == 405) {
                    val getReq = Request.Builder().url(url).get().header("Accept", "application/json").build()
                    client.newCall(getReq).execute().use { getResp ->
                        val getBody = getResp.body?.string().orEmpty()
                        if (!getResp.isSuccessful) throw IllegalStateException("Failed (${getResp.code})")
                        val json = runCatching { JSONObject(getBody) }.getOrNull()
                        if (json != null && json.optInt("status", 1) == 0) {
                            throw IllegalStateException(extractErrorMessage(json) ?: "Update failed")
                        }
                    }
                    return@runCatching
                }
                if (!response.isSuccessful) {
                    val err = runCatching { extractErrorMessage(JSONObject(rawBody)) }.getOrNull()
                    throw IllegalStateException(err ?: "Update failed (HTTP ${response.code})")
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                if (json != null && json.optInt("status", 1) == 0) {
                    throw IllegalStateException(extractErrorMessage(json) ?: "Update failed")
                }
            }
        }
    }

    suspend fun deleteGeofence(
        gatewayUrl: String,
        apiHash: String,
        geofenceId: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = gatewayUrl.trimEnd('/')
            val url = "$base/api/destroy_geofence".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.addQueryParameter("id", geofenceId.toString())
                ?.build()
                ?: throw IllegalArgumentException("Invalid gateway URL")

            val form = FormBody.Builder()
                .add("id", geofenceId.toString())
                .build()

            val postReq = Request.Builder()
                .url(url)
                .post(form)
                .header("Accept", "application/json")
                .build()

            client.newCall(postReq).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (response.code == 405) {
                    val getReq = Request.Builder().url(url).get().header("Accept", "application/json").build()
                    client.newCall(getReq).execute().use { getResp ->
                        val getBody = getResp.body?.string().orEmpty()
                        if (!getResp.isSuccessful) throw IllegalStateException("Delete failed (${getResp.code})")
                        val json = runCatching { JSONObject(getBody) }.getOrNull()
                        if (json != null && json.optInt("status", 1) == 0) {
                            throw IllegalStateException(extractErrorMessage(json) ?: "Delete failed")
                        }
                    }
                    return@runCatching
                }
                if (!response.isSuccessful) {
                    val err = runCatching { extractErrorMessage(JSONObject(rawBody)) }.getOrNull()
                    throw IllegalStateException(err ?: "Delete failed (HTTP ${response.code})")
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                if (json != null && json.optInt("status", 1) == 0) {
                    throw IllegalStateException(extractErrorMessage(json) ?: "Delete failed")
                }
            }
        }
    }

    internal fun circleToPolygon(
        centerLat: Double,
        centerLng: Double,
        radiusMeters: Double,
        vertices: Int = 24
    ): List<GeoPoint> {
        val earthRadius = 6371000.0
        val latRad = Math.toRadians(centerLat)
        val lngRad = Math.toRadians(centerLng)
        val angularDist = radiusMeters / earthRadius
        return (0 until vertices).map { step ->
            val bearing = 2.0 * Math.PI * step / vertices
            val pLat = kotlin.math.asin(
                kotlin.math.sin(latRad) * kotlin.math.cos(angularDist) +
                    kotlin.math.cos(latRad) * kotlin.math.sin(angularDist) * kotlin.math.cos(bearing)
            )
            val pLng = lngRad + kotlin.math.atan2(
                kotlin.math.sin(bearing) * kotlin.math.sin(angularDist) * kotlin.math.cos(latRad),
                kotlin.math.cos(angularDist) - kotlin.math.sin(latRad) * kotlin.math.sin(pLat)
            )
            GeoPoint(Math.toDegrees(pLat), Math.toDegrees(pLng))
        }
    }

    suspend fun sendGprsCommand(
        gatewayUrl: String,
        apiHash: String,
        deviceId: Long,
        commandType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val base = gatewayUrl.trimEnd('/')
        if (base.isBlank() || !base.startsWith("http")) {
            return@withContext Result.failure(IllegalArgumentException("Invalid gateway URL"))
        }

        val apiCmdUrls = listOfNotNull(
            "$base/api/send_gprs_command".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.build(),
            "$base/api/send_command".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.build()
        )
        if (apiCmdUrls.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Invalid gateway URL"))
        }

        val isLockIntent = commandType.equals("engineStop", ignoreCase = true) ||
            (commandType.contains("lock", ignoreCase = true) && !commandType.contains("unlock", ignoreCase = true)) ||
            (commandType.contains("stop", ignoreCase = true) && !commandType.contains("resume", ignoreCase = true))
        val isUnlockIntent = commandType.equals("engineResume", ignoreCase = true) ||
            commandType.contains("unlock", ignoreCase = true) ||
            commandType.contains("resume", ignoreCase = true) ||
            commandType.contains("restore", ignoreCase = true) ||
            commandType.contains("unblock", ignoreCase = true)

        // For lock/unlock, inspect send_command_data first so we send the tracker's exact supported command,
        // required attributes, or GPRS template (rather than sending bare engineStop blindly).
        val commandDataJson = if (isLockIntent || isUnlockIntent) {
            fetchSendCommandData(base, apiHash, deviceId)
        } else {
            null
        }
        val dataObj = commandDataJson?.optJSONObject("data") ?: commandDataJson

        val candidatePayloads = mutableListOf<Pair<String, Map<String, String>>>()
        val triedFingerprints = hashSetOf<String>()
        fun queuePayload(type: String, extra: Map<String, String> = emptyMap()) {
            val fields = linkedMapOf(
                "device_id" to deviceId.toString(),
                "id" to deviceId.toString(),
                "type" to type
            )
            extra.forEach { (k, v) -> fields.putIfAbsent(k, v) }
            val fp = fields.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }
            if (triedFingerprints.add(fp)) {
                candidatePayloads.add(type to fields)
            }
        }

        if (dataObj != null) {
            val candidateCommands = extractCommandCandidates(
                dataObj = dataObj,
                targetCommand = commandType,
                isLockIntent = isLockIntent,
                isUnlockIntent = isUnlockIntent
            )
            candidateCommands.forEach { (resolvedType, attrs) ->
                queuePayload(resolvedType, attrs)
            }
        }

        // Standard GPSWOX command type fallback (or primary for non-lock commands)
        queuePayload(commandType)

        if (isLockIntent || isUnlockIntent) {
            val resolvedDataObj = dataObj ?: fetchSendCommandData(base, apiHash, deviceId)?.let {
                it.optJSONObject("data") ?: it
            }
            if (resolvedDataObj != null) {
                val templates = extractMatchingTemplates(
                    dataObj = resolvedDataObj,
                    isLockIntent = isLockIntent,
                    isUnlockIntent = isUnlockIntent
                )
                for ((tplId, tplMsg) in templates) {
                    for (tplType in listOf("template", "gprs_template")) {
                        val extra = linkedMapOf(
                            "gprs_template_id" to tplId,
                            "template_id" to tplId,
                            "gprs_template_only" to "1"
                        )
                        if (tplMsg.isNotBlank()) {
                            extra["data"] = tplMsg
                        }
                        queuePayload(tplType, extra)
                    }
                    if (tplMsg.isNotBlank()) {
                        queuePayload(
                            "custom",
                            mapOf(
                                "data" to tplMsg,
                                "gprs_template_id" to tplId
                            )
                        )
                    }
                }
            }
        }

        if (!isLockIntent && !isUnlockIntent && commandType.isNotBlank()) {
            queuePayload("custom", mapOf("data" to commandType))
        }

        var lastError: Throwable = IllegalStateException("Command rejected by server")
        val primaryUrl = apiCmdUrls.first()
        for ((_, fields) in candidatePayloads) {
            val attempt = executeGprsCommandPost(primaryUrl, fields)
            if (attempt.isSuccess) return@withContext attempt
            attempt.exceptionOrNull()?.let { lastError = it }
        }

        // Secondary API endpoint fallback (/api/send_command)
        if (apiCmdUrls.size > 1) {
            val altUrl = apiCmdUrls[1]
            for ((_, fields) in candidatePayloads.take(3)) {
                val attempt = executeGprsCommandPost(altUrl, fields)
                if (attempt.isSuccess) return@withContext attempt
                attempt.exceptionOrNull()?.let { lastError = it }
            }
        }

        // Web-session GPRS endpoints fallback if API hash endpoint rejected
        if (apiHash.isNotBlank()) {
            val encodedHash = android.net.Uri.encode(apiHash)
            val sessionClient = client.newBuilder()
                .cookieJar(sessionCookieJar)
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
            if (getSessionCookieHeaders(base).none { it.contains("laravel_session", ignoreCase = true) }) {
                runCatching {
                    sessionClient.newCall(
                        Request.Builder().url("$base/login_with_hash?hash=$encodedHash").get().build()
                    ).execute().close()
                }
            }
            if (getSessionCookieHeaders(base).isNotEmpty()) {
                for (webPath in listOf("send_command/gprs", "devices_commands/send", "send_command/send")) {
                    val webUrl = "$base/$webPath".toHttpUrlOrNull() ?: continue
                    for ((_, fields) in candidatePayloads.take(3)) {
                        val formBuilder = FormBody.Builder()
                            .add("device_id[]", deviceId.toString())
                        fields.forEach { (k, v) -> formBuilder.add(k, v) }
                        val webAttempt = runCatching {
                            val req = Request.Builder()
                                .url(webUrl)
                                .post(formBuilder.build())
                                .header("Accept", "application/json")
                                .header("X-Requested-With", "XMLHttpRequest")
                                .build()
                            sessionClient.newCall(req).execute().use { resp ->
                                val raw = resp.body?.string().orEmpty()
                                validateCommandHttpResponse(resp.code, resp.isSuccessful, raw, "Web command failed (HTTP ${resp.code})")
                            }
                        }
                        if (webAttempt.isSuccess) return@withContext webAttempt
                        webAttempt.exceptionOrNull()?.let { lastError = it }
                    }
                }
            }
        }

        Result.failure(lastError)
    }

    private fun fetchSendCommandData(base: String, apiHash: String, deviceId: Long): JSONObject? {
        val commandDataUrl = "$base/api/send_command_data".toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("lang", "en")
            ?.addQueryParameter("user_api_hash", apiHash)
            ?.addQueryParameter("device_id", deviceId.toString())
            ?.addQueryParameter("id", deviceId.toString())
            ?.build()
            ?: return null

        return runCatching {
            val req = Request.Builder()
                .url(commandDataUrl)
                .get()
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null
                else runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull()
            }
        }.getOrNull()
    }

    private fun executeGprsCommandPost(
        url: okhttp3.HttpUrl,
        fields: Map<String, String>
    ): Result<String> = runCatching {
        val formBuilder = FormBody.Builder()
        fields.forEach { (k, v) -> formBuilder.add(k, v) }
        val request = Request.Builder()
            .url(url)
            .post(formBuilder.build())
            .header("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            validateCommandHttpResponse(
                httpCode = response.code,
                isSuccessful = response.isSuccessful,
                rawBody = rawBody,
                fallbackHttpError = "Command failed (HTTP ${response.code})"
            )
        }
    }

    internal fun validateCommandHttpResponse(
        httpCode: Int,
        isSuccessful: Boolean,
        rawBody: String,
        fallbackHttpError: String = "Command failed (HTTP $httpCode)"
    ): String {
        val trimmed = rawBody.trim()
        val json = runCatching { JSONObject(trimmed) }.getOrNull()
        if (!isSuccessful) {
            val err = json?.let { extractErrorMessage(it) }
            throw IllegalStateException(err ?: fallbackHttpError)
        }
        if (trimmed.startsWith("<")) {
            throw IllegalStateException("Session expired or unsupported command endpoint")
        }
        if (json != null) {
            val errMsg = extractErrorMessage(json)
            val statusRejected = if (json.has("status") && !json.isNull("status")) {
                val rawStatus = json.opt("status")
                when (rawStatus) {
                    is Boolean -> !rawStatus
                    is Number -> rawStatus.toInt() == 0
                    is String -> {
                        val s = rawStatus.trim().lowercase(Locale.US)
                        s == "0" || s == "false" || s == "error" || s == "fail" || s == "failed"
                    }
                    else -> false
                }
            } else {
                false
            }
            val successRejected = if (json.has("success") && !json.isNull("success")) {
                parseIgnitionAny(json.opt("success")) == false
            } else {
                false
            }
            if (statusRejected || successRejected) {
                throw IllegalStateException(errMsg ?: "Server rejected command")
            }
            val explicitMsg = optCleanString(json, "message")
            val hasExplicitErrors = json.has("error") || json.has("errors")
            if (hasExplicitErrors && errMsg != null && explicitMsg.isBlank()) {
                throw IllegalStateException(errMsg)
            }
            return explicitMsg.ifBlank { "Command sent successfully" }
        }
        return if (trimmed.contains("error", ignoreCase = true) || trimmed.contains("failed", ignoreCase = true)) {
            throw IllegalStateException(trimmed.take(140))
        } else {
            "Command sent successfully"
        }
    }

    internal fun extractCommandCandidates(
        dataObj: JSONObject,
        targetCommand: String,
        isLockIntent: Boolean,
        isUnlockIntent: Boolean
    ): List<Pair<String, Map<String, String>>> {
        val result = mutableListOf<Pair<String, Map<String, String>>>()
        val seenTypes = hashSetOf<String>()

        fun processCommandTypeAndMeta(
            type: String,
            titleText: String,
            obj: JSONObject? = null
        ) {
            if (type.isBlank() || type.equals("template", ignoreCase = true)) return
            val title = "$titleText $type".lowercase(Locale.US)
            val matches = when {
                type.equals(targetCommand, ignoreCase = true) -> true
                isLockIntent -> (title.contains("enginestop") || title.contains("engine stop") ||
                    title.contains("engine_stop") || title.contains("stopengine") ||
                    title.contains("stop engine") || title.contains("stop_engine") ||
                    title.contains("cut engine") || title.contains("cut_engine") ||
                    title.contains("cut fuel") || title.contains("engine off") ||
                    title.contains("immobiliz") ||
                    (title.contains("lock") && !title.contains("unlock")) ||
                    (title.contains("block") && !title.contains("unblock")))
                isUnlockIntent -> (title.contains("engineresume") || title.contains("engine resume") ||
                    title.contains("engine_resume") || title.contains("resumeengine") ||
                    title.contains("resume") || title.contains("unlock") ||
                    title.contains("unblock") || title.contains("restore") ||
                    title.contains("engine on"))
                else -> false
            }
            if (!matches || !seenTypes.add(type.lowercase(Locale.US))) return

            val attrs = linkedMapOf<String, String>()
            if (obj != null) {
                val attrArray = obj.optJSONArray("attributes")
                if (attrArray != null) {
                    for (i in 0 until attrArray.length()) {
                        val attr = attrArray.optJSONObject(i) ?: continue
                        val name = optCleanString(attr, "name")
                        if (name.isBlank()) continue
                        val defVal = optCleanString(attr, "default")
                            .ifBlank { optCleanString(attr, "value") }
                        if (defVal.isNotEmpty()) {
                            attrs[name] = defVal
                        }
                    }
                } else {
                    val attrObj = obj.optJSONObject("attributes")
                    if (attrObj != null) {
                        val keys = attrObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = optCleanString(attrObj, k)
                            if (v.isNotBlank()) attrs[k] = v
                        }
                    }
                }
            }
            result.add(type to attrs)
        }

        fun processCommandObj(obj: JSONObject, fallbackKey: String = "") {
            val type = optCleanString(obj, "id")
                .ifBlank { optCleanString(obj, "type") }
                .ifBlank { fallbackKey.trim() }
            val titleText = "${optCleanString(obj, "title")} ${optCleanString(obj, "name")}"
            processCommandTypeAndMeta(type, titleText, obj)
        }

        val cmdArray = dataObj.optJSONArray("commands")
        if (cmdArray != null) {
            for (i in 0 until cmdArray.length()) {
                val obj = cmdArray.optJSONObject(i)
                if (obj != null) {
                    processCommandObj(obj)
                } else {
                    val str = cmdArray.optString(i).trim()
                    if (str.isNotBlank() && !str.equals("null", ignoreCase = true)) {
                        processCommandTypeAndMeta(str, str, null)
                    }
                }
            }
        } else {
            val cmdMap = dataObj.optJSONObject("commands")
            if (cmdMap != null) {
                val keys = cmdMap.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val obj = cmdMap.optJSONObject(key)
                    if (obj != null) {
                        processCommandObj(obj, key)
                    } else {
                        val label = optCleanString(cmdMap, key)
                        if (label.isNotBlank()) {
                            processCommandTypeAndMeta(key.trim(), label, null)
                        }
                    }
                }
            }
        }
        return result.sortedByDescending { (type, _) ->
            type.equals(targetCommand, ignoreCase = true)
        }
    }

    internal fun matchesLockOrUnlockTemplate(
        labelText: String,
        msg: String,
        isLockIntent: Boolean,
        isUnlockIntent: Boolean
    ): Boolean {
        val label = "$labelText $msg".lowercase(Locale.US)
        return when {
            isLockIntent -> (label.contains("stop") && !label.contains("resume")) ||
                (label.contains("lock") && !label.contains("unlock")) ||
                (label.contains("block") && !label.contains("unblock")) ||
                label.contains("cut") ||
                label.contains("dyd") ||
                label.contains("relay,1") ||
                label.contains("relay 1") ||
                label.contains("লক") ||
                label.contains("বন্ধ") ||
                (label.contains("off") && (label.contains("engine") || label.contains("relay") || label.contains("power")))
            isUnlockIntent -> label.contains("resume") ||
                label.contains("unlock") ||
                label.contains("unblock") ||
                label.contains("restore") ||
                label.contains("hfyd") ||
                label.contains("relay,0") ||
                label.contains("relay 0") ||
                label.contains("আনলক") ||
                label.contains("চালু") ||
                (label.contains("on") && (label.contains("engine") || label.contains("relay") || label.contains("power")))
            else -> false
        }
    }

    internal fun extractMatchingTemplates(
        dataObj: JSONObject,
        isLockIntent: Boolean,
        isUnlockIntent: Boolean
    ): List<Pair<String, String>> {
        val templates = mutableListOf<Pair<String, String>>()
        val seenIds = hashSetOf<String>()

        fun considerTemplate(id: String, labelText: String, msg: String) {
            val cleanId = id.trim()
            if (cleanId.isBlank() || cleanId.equals("null", ignoreCase = true)) return
            val matches = matchesLockOrUnlockTemplate(labelText, msg, isLockIntent, isUnlockIntent)
            if (matches && seenIds.add(cleanId)) {
                templates.add(cleanId to msg.trim())
            }
        }

        val containerKeys = listOf("gprs_templates", "templates", "command_templates", "gprs_command_templates")
        for (key in containerKeys) {
            val arr = dataObj.optJSONArray(key)
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val tpl = arr.optJSONObject(i) ?: continue
                    val id = optCleanString(tpl, "id")
                        .ifBlank { tpl.optLong("id", 0L).takeIf { it > 0L }?.toString().orEmpty() }
                    val msg = optCleanString(tpl, "message").ifBlank { optCleanString(tpl, "command") }
                    val label = "${optCleanString(tpl, "title")} ${optCleanString(tpl, "name")}"
                    considerTemplate(id, label, msg)
                }
            } else {
                val obj = dataObj.optJSONObject(key) ?: continue
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val nested = obj.optJSONObject(k)
                    if (nested != null) {
                        val id = optCleanString(nested, "id").ifBlank { k }
                        val msg = optCleanString(nested, "message").ifBlank { optCleanString(nested, "command") }
                        val label = "${optCleanString(nested, "title")} ${optCleanString(nested, "name")}"
                        considerTemplate(id, label, msg)
                    } else {
                        val title = optCleanString(obj, k)
                        considerTemplate(k, title, "")
                    }
                }
            }
        }
        return templates
    }

    suspend fun updateDeviceDetails(
        gatewayUrl: String,
        apiHash: String,
        vehicle: FleetVehicle,
        newName: String,
        iconType: VehicleIconType
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = gatewayUrl.trimEnd('/')
            val endpoints = listOf("edit_device", "edit_device_data")
            var lastError: Throwable? = null
            for (ep in endpoints) {
                val url = "$base/api/$ep".toHttpUrlOrNull()
                    ?.newBuilder()
                    ?.addQueryParameter("lang", "en")
                    ?.addQueryParameter("user_api_hash", apiHash)
                    ?.build() ?: continue
                val formBody = FormBody.Builder()
                    .add("id", vehicle.id.toString())
                    .add("device_id", vehicle.id.toString())
                    .add("name", newName.trim())
                    .add("imei", vehicle.imei)
                    .add("icon_id", iconType.gpswoxIconId.toString())
                    .build()
                val request = Request.Builder()
                    .url(url)
                    .post(formBody)
                    .header("Accept", "application/json")
                    .build()
                val attempt = runCatching {
                    client.newCall(request).execute().use { response ->
                        val rawBody = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            throw IllegalStateException("HTTP ${response.code}")
                        }
                        val json = runCatching { JSONObject(rawBody) }.getOrNull()
                        if (json != null && json.optInt("status", 1) == 0) {
                            throw IllegalStateException(extractErrorMessage(json) ?: "Server rejected update")
                        }
                        "Saved"
                    }
                }
                if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
                lastError = attempt.exceptionOrNull()
            }
            throw (lastError ?: IllegalStateException("Unable to update device on server"))
        }
    }

    suspend fun updateVehicleOdometer(
        gatewayUrl: String,
        apiHash: String,
        vehicle: FleetVehicle,
        odometerKm: Double
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = gatewayUrl.trimEnd('/')
            val url = "$base/api/edit_device".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.build() ?: throw IllegalArgumentException("Invalid gateway URL")

            val formBody = FormBody.Builder()
                .add("id", vehicle.id.toString())
                .add("device_id", vehicle.id.toString())
                .add("name", vehicle.name)
                .add("imei", vehicle.imei)
                .add("odometer", String.format(Locale.US, "%.1f", odometerKm))
                .add("total_distance", String.format(Locale.US, "%.1f", odometerKm))
                .build()

            val request = Request.Builder()
                .url(url)
                .post(formBody)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}")
                }
                "Odometer saved"
            }
        }
    }

    suspend fun syncVehicleAlertRule(
        gatewayUrl: String,
        apiHash: String,
        vehicle: FleetVehicle,
        rule: VehicleAlertRule
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (rule.speedLimitKmh > 0) {
                return@runCatching saveVehicleSpeedLimit(
                    gatewayUrl = gatewayUrl,
                    apiHash = apiHash,
                    vehicle = vehicle,
                    speedLimitKmh = rule.speedLimitKmh
                ).getOrThrow()
            }

            val base = gatewayUrl.trimEnd('/')
            val url = "$base/api/add_alert".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.build() ?: throw IllegalArgumentException("Invalid gateway URL")

            val type = when {
                rule.engineOnOffAlert -> "ignition"
                rule.parkingModeEnabled -> "geofence_out"
                else -> return@runCatching "Alert settings updated"
            }
            val formBuilder = FormBody.Builder()
                .add("name", "${vehicle.name} Alert")
                .add("type", type)
                .add("devices[]", vehicle.id.toString())
                .add("active", if (rule.engineOnOffAlert || rule.parkingModeEnabled) "1" else "0")

            val request = Request.Builder()
                .url(url)
                .post(formBuilder.build())
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = runCatching { extractErrorMessage(JSONObject(rawBody)) }.getOrNull()
                    throw IllegalStateException(err ?: "HTTP ${response.code}")
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                if (json != null && json.optInt("status", 1) == 0) {
                    throw IllegalStateException(extractErrorMessage(json) ?: "Server rejected alert rule")
                }
                "Alert synced"
            }
        }
    }

    suspend fun saveVehicleSpeedLimit(
        gatewayUrl: String,
        apiHash: String,
        vehicle: FleetVehicle,
        speedLimitKmh: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = gatewayUrl.trimEnd('/')
            val sanitizedSpeed = speedLimitKmh.coerceIn(0, 300)
            val existingAlerts = getAlertRules(gatewayUrl, apiHash).getOrNull().orEmpty()
            val matchingOverspeedRules = existingAlerts.filter { alert ->
                alert.type.equals("overspeed", ignoreCase = true) &&
                    alert.deviceIds.size == 1 &&
                    alert.deviceIds.contains(vehicle.id)
            }

            if (sanitizedSpeed <= 0) {
                var removedAny = false
                for (existing in matchingOverspeedRules) {
                    val deleted = deleteAlertRule(gatewayUrl, apiHash, existing.id).isSuccess ||
                        setAlertRuleActive(gatewayUrl, apiHash, existing.id, active = false).isSuccess
                    if (deleted) removedAny = true
                }
                if (matchingOverspeedRules.isNotEmpty() && !removedAny) {
                    throw IllegalStateException("Unable to remove speed limit on server")
                }
                return@runCatching "Speed limit removed"
            }

            val existing = matchingOverspeedRules.firstOrNull()
            if (existing != null) {
                val editUrl = "$base/api/edit_alert".toHttpUrlOrNull()
                    ?.newBuilder()
                    ?.addQueryParameter("lang", "en")
                    ?.addQueryParameter("user_api_hash", apiHash)
                    ?.build()
                if (editUrl != null) {
                    val editForm = FormBody.Builder()
                        .add("id", existing.id.toString())
                        .add("alert_id", existing.id.toString())
                        .add("name", existing.name.ifBlank { "${vehicle.name} Speed Limit" })
                        .add("type", "overspeed")
                        .add("active", "1")
                        .add("devices[]", vehicle.id.toString())
                        .add("overspeed_speed", sanitizedSpeed.toString())
                        .add("overspeed_distance", "1")
                        .build()
                    val editRequest = Request.Builder()
                        .url(editUrl)
                        .post(editForm)
                        .header("Accept", "application/json")
                        .build()
                    val editSucceeded = runCatching {
                        client.newCall(editRequest).execute().use { response ->
                            val rawBody = response.body?.string().orEmpty()
                            if (!response.isSuccessful) return@use false
                            val json = runCatching { JSONObject(rawBody) }.getOrNull()
                            json == null || json.optInt("status", 1) != 0
                        }
                    }.getOrDefault(false)
                    if (editSucceeded) {
                        return@runCatching "Speed limit saved ($sanitizedSpeed km/h)"
                    }
                }
            }

            val addUrl = "$base/api/add_alert".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.build() ?: throw IllegalArgumentException("Invalid gateway URL")

            val addForm = FormBody.Builder()
                .add("name", "${vehicle.name} Speed Limit")
                .add("type", "overspeed")
                .add("active", "1")
                .add("devices[]", vehicle.id.toString())
                .add("overspeed_speed", sanitizedSpeed.toString())
                .add("overspeed_distance", "1")
                .build()

            val addRequest = Request.Builder()
                .url(addUrl)
                .post(addForm)
                .header("Accept", "application/json")
                .build()

            client.newCall(addRequest).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = runCatching { extractErrorMessage(JSONObject(rawBody)) }.getOrNull()
                    throw IllegalStateException(err ?: "Unable to save speed limit (HTTP ${response.code})")
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                if (json != null && json.optInt("status", 1) == 0) {
                    throw IllegalStateException(extractErrorMessage(json) ?: "Server rejected speed limit")
                }
            }

            if (existing != null) {
                runCatching { deleteAlertRule(gatewayUrl, apiHash, existing.id) }
            }
            "Speed limit saved ($sanitizedSpeed km/h)"
        }
    }

    internal fun parseVehicleSpeedLimitsFromAlerts(alerts: List<ServerAlertRule>): Map<Long, Int> {
        val singleDeviceLimits = mutableMapOf<Long, Int>()
        val sharedLimits = mutableMapOf<Long, Int>()
        alerts.forEach { alert ->
            if (!alert.active || !alert.type.equals("overspeed", ignoreCase = true) || alert.overspeedSpeedKmh <= 0) {
                return@forEach
            }
            if (alert.deviceIds.size == 1) {
                singleDeviceLimits[alert.deviceIds.first()] = alert.overspeedSpeedKmh
            } else {
                alert.deviceIds.forEach { devId ->
                    sharedLimits.putIfAbsent(devId, alert.overspeedSpeedKmh)
                }
            }
        }
        return sharedLimits + singleDeviceLimits
    }

    suspend fun getAlertRules(
        gatewayUrl: String,
        apiHash: String
    ): Result<List<ServerAlertRule>> = withContext(Dispatchers.IO) {
        if (isTraccarSessionHash(apiHash) || isGpsServerNetSessionHash(apiHash) || isCustomEndpointSessionHash(apiHash)) {
            return@withContext Result.success(emptyList())
        }
        runCatching {
            val base = gatewayUrl.trimEnd('/')
            val urlBuilder = "$base/api/get_alerts".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?: throw IllegalArgumentException("Invalid gateway URL")
            if (!isWebCookieSessionHash(apiHash)) {
                urlBuilder.addQueryParameter("user_api_hash", apiHash)
            }
            val url = urlBuilder.build()

            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Server error ${response.code}")
                }
                parseAlertRulesResponse(rawBody)
            }
        }
    }

    internal fun parseAlertRulesResponse(rawBody: String): List<ServerAlertRule> {
        if (rawBody.isBlank()) return emptyList()
        val parsed = runCatching { JSONTokener(rawBody).nextValue() }.getOrNull() ?: return emptyList()
        val itemsArray: JSONArray? = when (parsed) {
            is JSONArray -> parsed
            is JSONObject -> parsed.optJSONObject("items")?.optJSONArray("alerts")
                ?: parsed.optJSONArray("items")
                ?: parsed.optJSONArray("alerts")
                ?: parsed.optJSONArray("data")
            else -> null
        }
        if (itemsArray == null) return emptyList()

        val result = mutableListOf<ServerAlertRule>()
        for (i in 0 until itemsArray.length()) {
            val obj = itemsArray.optJSONObject(i) ?: continue
            val id = obj.optLong("id", i.toLong())
            val name = obj.optString("name").ifBlank { "Alert #$id" }
            val type = obj.optString("type").ifBlank { "custom" }
            val active = obj.optInt("active", 1) == 1 || obj.optBoolean("active", true)
            val dataObj = obj.optJSONObject("data")
            val overspeedSpeed = listOf(
                obj.optInt("overspeed_speed", 0),
                obj.optInt("overspeed", 0),
                obj.optString("overspeed_speed").trim().toDoubleOrNull()?.toInt() ?: 0,
                dataObj?.optInt("overspeed_speed", 0) ?: 0,
                dataObj?.optInt("overspeed", 0) ?: 0,
                dataObj?.optString("overspeed")?.trim()?.toDoubleOrNull()?.toInt() ?: 0,
                dataObj?.optString("overspeed_speed")?.trim()?.toDoubleOrNull()?.toInt() ?: 0
            ).firstOrNull { it > 0 } ?: 0

            val deviceIds = mutableListOf<Long>()
            val devicesArr = obj.optJSONArray("devices")
            if (devicesArr != null) {
                for (j in 0 until devicesArr.length()) {
                    val item = devicesArr.opt(j)
                    when (item) {
                        is Number -> deviceIds.add(item.toLong())
                        is String -> item.toLongOrNull()?.let { deviceIds.add(it) }
                        is JSONObject -> item.optLong("id", 0L).takeIf { it > 0L }?.let { deviceIds.add(it) }
                    }
                }
            }
            val count = maxOf(deviceIds.size, obj.optInt("devices_count", 0))
            result.add(
                ServerAlertRule(
                    id = id,
                    name = name,
                    type = type,
                    active = active,
                    deviceIds = deviceIds,
                    deviceCount = count,
                    overspeedSpeedKmh = overspeedSpeed
                )
            )
        }
        return result
    }

    suspend fun setAlertRuleActive(
        gatewayUrl: String,
        apiHash: String,
        alertId: Long,
        active: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = gatewayUrl.trimEnd('/')
            val url = "$base/api/change_active_alert".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.addQueryParameter("id", alertId.toString())
                ?.addQueryParameter("active", if (active) "1" else "0")
                ?.build() ?: throw IllegalArgumentException("Invalid gateway URL")

            val form = FormBody.Builder()
                .add("id", alertId.toString())
                .add("active", if (active) "1" else "0")
                .build()

            val postReq = Request.Builder()
                .url(url)
                .post(form)
                .header("Accept", "application/json")
                .build()

            client.newCall(postReq).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (response.code == 405) {
                    val getReq = Request.Builder().url(url).get().header("Accept", "application/json").build()
                    client.newCall(getReq).execute().use { getResp ->
                        val getBody = getResp.body?.string().orEmpty()
                        if (!getResp.isSuccessful) throw IllegalStateException("Failed (${getResp.code})")
                        val json = runCatching { JSONObject(getBody) }.getOrNull()
                        if (json != null && json.optInt("status", 1) == 0) {
                            throw IllegalStateException(extractErrorMessage(json) ?: "Update failed")
                        }
                    }
                    return@runCatching
                }
                if (!response.isSuccessful) {
                    val err = runCatching { extractErrorMessage(JSONObject(rawBody)) }.getOrNull()
                    throw IllegalStateException(err ?: "Update failed (HTTP ${response.code})")
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                if (json != null && json.optInt("status", 1) == 0) {
                    throw IllegalStateException(extractErrorMessage(json) ?: "Update failed")
                }
            }
        }
    }

    suspend fun deleteAlertRule(
        gatewayUrl: String,
        apiHash: String,
        alertId: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = gatewayUrl.trimEnd('/')
            val url = "$base/api/destroy_alert".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.addQueryParameter("id", alertId.toString())
                ?.build() ?: throw IllegalArgumentException("Invalid gateway URL")

            val form = FormBody.Builder()
                .add("id", alertId.toString())
                .build()

            val postReq = Request.Builder()
                .url(url)
                .post(form)
                .header("Accept", "application/json")
                .build()

            client.newCall(postReq).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (response.code == 405) {
                    val getReq = Request.Builder().url(url).get().header("Accept", "application/json").build()
                    client.newCall(getReq).execute().use { getResp ->
                        val getBody = getResp.body?.string().orEmpty()
                        if (!getResp.isSuccessful) throw IllegalStateException("Delete failed (${getResp.code})")
                        val json = runCatching { JSONObject(getBody) }.getOrNull()
                        if (json != null && json.optInt("status", 1) == 0) {
                            throw IllegalStateException(extractErrorMessage(json) ?: "Delete failed")
                        }
                    }
                    return@runCatching
                }
                if (!response.isSuccessful) {
                    val err = runCatching { extractErrorMessage(JSONObject(rawBody)) }.getOrNull()
                    throw IllegalStateException(err ?: "Delete failed (HTTP ${response.code})")
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                if (json != null && json.optInt("status", 1) == 0) {
                    throw IllegalStateException(extractErrorMessage(json) ?: "Delete failed")
                }
            }
        }
    }

    suspend fun createAlertRule(
        gatewayUrl: String,
        apiHash: String,
        name: String,
        type: String,
        deviceIds: List<Long>,
        overspeedKmh: Int = 80
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            if (cleanName.isBlank()) throw IllegalArgumentException("Please enter an alert rule name")
            if (deviceIds.isEmpty()) throw IllegalArgumentException("Select at least one vehicle")

            val base = gatewayUrl.trimEnd('/')
            val url = "$base/api/add_alert".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.build() ?: throw IllegalArgumentException("Invalid gateway URL")

            val formBuilder = FormBody.Builder()
                .add("name", cleanName)
                .add("type", type)
                .add("active", "1")
            deviceIds.forEach { devId ->
                formBuilder.add("devices[]", devId.toString())
            }
            if (type == "overspeed") {
                formBuilder.add("overspeed_speed", overspeedKmh.coerceIn(10, 300).toString())
                formBuilder.add("overspeed_distance", "1")
            }

            val request = Request.Builder()
                .url(url)
                .post(formBuilder.build())
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = runCatching { extractErrorMessage(JSONObject(rawBody)) }.getOrNull()
                    throw IllegalStateException(err ?: "Unable to create alert rule (HTTP ${response.code})")
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                if (json != null && json.optInt("status", 1) == 0) {
                    throw IllegalStateException(extractErrorMessage(json) ?: "Server rejected alert rule")
                }
                json?.optString("message")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: "Alert rule created"
            }
        }
    }

    suspend fun reverseGeocodeServer(
        gatewayUrl: String,
        apiHash: String,
        lat: Double,
        lng: Double
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val base = gatewayUrl.trimEnd('/')
            val url = "$base/api/geo_address".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.addQueryParameter("user_api_hash", apiHash)
                ?.addQueryParameter("lat", lat.toString())
                ?.addQueryParameter("lon", lng.toString())
                ?.build() ?: return@runCatching null

            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json, text/plain")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string()?.trim().orEmpty()
                if (body.isBlank()) return@use null
                if (body.startsWith("{")) {
                    val json = JSONObject(body)
                    listOf(
                        json.optString("address"),
                        json.optString("geo_address"),
                        json.optString("result"),
                        json.optString("data")
                    ).firstNotNullOfOrNull { sanitizeAddressForDisplay(it) }
                } else {
                    val unquoted = body.trim('"').trim()
                    sanitizeAddressForDisplay(unquoted)
                }
            }
        }.getOrNull()
    }

    suspend fun reverseGeocodeNominatim(
        lat: Double,
        lng: Double
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://nominatim.openstreetmap.org/reverse".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("format", "jsonv2")
                ?.addQueryParameter("lat", lat.toString())
                ?.addQueryParameter("lon", lng.toString())
                ?.addQueryParameter("zoom", "18")
                ?.addQueryParameter("addressdetails", "1")
                ?.addQueryParameter("namedetails", "1")
                ?.build() ?: return@runCatching null

            val request = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", "VIPGPS-Android/1.0")
                .header("Accept", "application/json")
                .header("Accept-Language", "en,bn")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                formatNominatimAddress(JSONObject(body))
            }
        }.getOrNull()
    }

    internal fun formatNominatimAddress(json: JSONObject): String? {
        val addrObj = json.optJSONObject("address")
        if (addrObj != null) {
            fun optClean(vararg keys: String): String {
                for (k in keys) {
                    val v = addrObj.optString(k).trim()
                    if (v.isNotBlank() && !v.equals("null", ignoreCase = true)) {
                        return v
                    }
                }
                return ""
            }

            val landmark = optClean("amenity", "building", "tourism", "shop", "office", "leisure", "historic")
                .takeIf { it.lowercase(Locale.US) !in setOf("yes", "building", "house", "residential") }
                .orEmpty()

            val houseNo = optClean("house_number")
            val roadRaw = optClean("road", "pedestrian", "footway", "residential", "track", "path", "highway", "unclassified")
            val roadSegment = when {
                houseNo.isNotBlank() && roadRaw.isNotBlank() -> "$houseNo $roadRaw"
                roadRaw.isNotBlank() -> roadRaw
                else -> ""
            }

            val microArea = optClean("neighbourhood", "quarter", "suburb", "city_block")
            val villageOrHamlet = optClean("village", "hamlet", "isolated_dwelling", "locality")
            val townOrUpazila = optClean("town", "city_district", "municipality", "county", "city")
            val district = optClean("state_district").ifBlank { optClean("state") }

            val seenLower = HashSet<String>()
            val assembled = mutableListOf<String>()
            fun addUnique(candidate: String) {
                val cleaned = sanitizeAddressForDisplay(candidate) ?: return
                val norm = cleaned.lowercase(Locale.US)
                if (seenLower.any { it == norm || it.contains(norm) || norm.contains(it) }) {
                    // Replace shorter fragment only if new one is clearly more descriptive with same base
                    return
                }
                seenLower.add(norm)
                assembled.add(cleaned)
            }

            if (landmark.isNotBlank()) addUnique(landmark)
            if (roadSegment.isNotBlank()) addUnique(roadSegment)
            if (microArea.isNotBlank()) addUnique(microArea)
            if (villageOrHamlet.isNotBlank()) addUnique(villageOrHamlet)
            if (townOrUpazila.isNotBlank()) addUnique(townOrUpazila)
            if (district.isNotBlank()) addUnique(district)

            if (assembled.isNotEmpty()) {
                sanitizeAddressForDisplay(assembled.joinToString(", "))?.let { return it }
            }
        }

        val displayName = json.optString("display_name")
        if (displayName.isNotBlank()) {
            val parts = displayName.split(',')
                .map { it.trim() }
                .filter { p ->
                    p.isNotBlank() &&
                        !p.equals("Bangladesh", ignoreCase = true) &&
                        !p.all(Char::isDigit)
                }
                .take(4)
                .joinToString(", ")
            sanitizeAddressForDisplay(parts.ifBlank { displayName })?.let { return it }
        }
        return null
    }

    private suspend fun hasAuthenticatedWebSession(
        probeClient: OkHttpClient,
        base: String
    ): Boolean {
        val checkPaths = listOf("objects", "payments/subscriptions", "payments/checkout")
        val hit = raceFirstNonNull(checkPaths) { path ->
            val ok = runCatching {
                val req = Request.Builder()
                    .url("$base/$path")
                    .get()
                    .header("Accept", "text/html,application/json")
                    .build()
                probeClient.newCall(req).execute().use { resp ->
                    if (resp.code == 200) {
                        val body = resp.body?.string().orEmpty()
                        val lower = body.lowercase(Locale.US)
                        val isLoginPage = lower.contains("authentication/store") ||
                            ((lower.contains("type=\"password\"") || lower.contains("type='password'")) &&
                                (lower.contains("name=\"login\"") || lower.contains("action=\"${base.lowercase(Locale.US)}/login")))
                        !isLoginPage
                    } else if (resp.code in 300..399) {
                        val loc = resp.header("Location").orEmpty().lowercase(Locale.US)
                        loc.isNotBlank() &&
                            loc != base.lowercase(Locale.US) &&
                            loc != "${base.lowercase(Locale.US)}/" &&
                            !loc.contains("/login") &&
                            !loc.contains("/authentication/create") &&
                            (loc.contains("paystation") || loc.contains("payments/") || loc.contains("objects") || loc.contains("/admin"))
                    } else {
                        false
                    }
                }
            }.getOrDefault(false)
            if (ok) path else null
        }
        return hit != null
    }

    suspend fun ensureWebSession(
        gatewayUrl: String,
        identifier: String,
        password: String,
        apiHash: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (isTraccarSessionHash(apiHash) || isGpsServerNetSessionHash(apiHash) || isWebCookieSessionHash(apiHash) || isCustomEndpointSessionHash(apiHash)) {
            return@withContext true
        }
        val base = gatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
        val existingCookies = getSessionCookieHeaders(base)
        val hasSessionCookie = existingCookies.any { it.contains("laravel_session", ignoreCase = true) }
        val lastVerifiedAt = verifiedWebSessionHosts[base] ?: 0L
        if (hasSessionCookie && (System.currentTimeMillis() - lastVerifiedAt < 900_000L)) {
            return@withContext true
        }
        coalesceInFlight("ensureWebSession|$base|${identifier.trim()}") {
            Result.success(ensureWebSessionInternal(base, identifier, password, apiHash))
        }.getOrDefault(false)
    }

    private suspend fun ensureWebSessionInternal(
        base: String,
        identifier: String,
        password: String,
        apiHash: String
    ): Boolean {
        val now = System.currentTimeMillis()
        val existingCookies = getSessionCookieHeaders(base)
        val hasSessionCookie = existingCookies.any { it.contains("laravel_session", ignoreCase = true) }
        val lastVerifiedAt = verifiedWebSessionHosts[base] ?: 0L

        val noRedirectClient = client.newBuilder()
            .dispatcher(fastBillingDispatcher)
            .cookieJar(sessionCookieJar)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        if (hasSessionCookie && (now - lastVerifiedAt < 900_000L)) {
            return true
        }
        if (hasSessionCookie && hasAuthenticatedWebSession(noRedirectClient, base)) {
            verifiedWebSessionHosts[base] = System.currentTimeMillis()
            return true
        }

        val sessionClient = client.newBuilder()
            .dispatcher(fastBillingDispatcher)
            .cookieJar(sessionCookieJar)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        val baseHost = base.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: ""
        // Try hash login endpoint if server exposes one, then verify actual auth (never trust unauthenticated cookies)
        if (apiHash.isNotBlank() && !isUnsupportedApiPath(baseHost, "login_with_hash")) {
            val encodedHash = android.net.Uri.encode(apiHash)
            runCatching {
                val req = Request.Builder().url("$base/login_with_hash?hash=$encodedHash").get().build()
                sessionClient.newCall(req).execute().use { resp ->
                    if (resp.code == 404 && baseHost.isNotBlank()) {
                        markUnsupportedApiPath(baseHost, "login_with_hash")
                    }
                }
            }
            if (hasAuthenticatedWebSession(noRedirectClient, base)) {
                verifiedWebSessionHosts[base] = System.currentTimeMillis()
                return true
            }
        }

        val cleanId = identifier.trim()
        if (cleanId.isBlank() || password.isBlank()) return false

        // Standard GPSWOX / Laravel CSRF web login: inspect actual form action & input names (e.g., /authentication/store + name="login")
        val loginPages = listOf("$base/login", "$base/authentication/create", base)
        val seenPages = HashSet<String>()
        for (loginPageUrl in loginPages) {
            val pageHttpUrl = loginPageUrl.toHttpUrlOrNull() ?: continue
            val outcome = fetchLandingPageFollowingMetaRedirects(pageHttpUrl) ?: continue
            if (outcome.code !in 200..299) continue
            val finalUrlStr = outcome.finalUrl.toString()
            if (!seenPages.add(finalUrlStr)) continue
            val html = outcome.body
            if (!html.contains("type=\"password\"", ignoreCase = true) &&
                !html.contains("type='password'", ignoreCase = true)
            ) {
                if (hasAuthenticatedWebSession(noRedirectClient, base)) {
                    verifiedWebSessionHosts[base] = System.currentTimeMillis()
                    return true
                }
                continue
            }

            val formMatches = Regex("""<form\b[\s\S]*?</form>""", RegexOption.IGNORE_CASE).findAll(html)
            val loginFormHtml = formMatches.firstOrNull {
                it.value.contains("type=\"password\"", ignoreCase = true) ||
                    it.value.contains("type='password'", ignoreCase = true)
            }?.value ?: html

            val csrfToken = Regex(
                """name=["']_token["'][^>]*value=["']([^"']+)["']""",
                RegexOption.IGNORE_CASE
            ).find(loginFormHtml)?.groupValues?.getOrNull(1)
                ?: Regex(
                    """value=["']([^"']+)["'][^>]*name=["']_token["']""",
                    RegexOption.IGNORE_CASE
                ).find(loginFormHtml)?.groupValues?.getOrNull(1)
                ?: Regex(
                    """name=["']csrf-token["'][^>]*content=["']([^"']+)["']""",
                    RegexOption.IGNORE_CASE
                ).find(html)?.groupValues?.getOrNull(1)
                ?: ""

            val rawAction = Regex(
                """<form[^>]*action=["']([^"']*)["']""",
                RegexOption.IGNORE_CASE
            ).find(loginFormHtml)?.groupValues?.getOrNull(1)
            val postTargetUrl = if (!rawAction.isNullOrBlank()) {
                outcome.finalUrl.resolve(rawAction) ?: outcome.finalUrl
            } else {
                outcome.finalUrl
            }

            val inputRegex = Regex("""<input\b([^>]+)>""", RegexOption.IGNORE_CASE)
            val hiddenInputs = LinkedHashMap<String, String>()
            var discoveredUserField: String? = null
            var discoveredPasswordField: String? = null
            var discoveredRememberField: String? = null
            for (m in inputRegex.findAll(loginFormHtml)) {
                val attrs = m.groupValues[1]
                val name = Regex("""name=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(attrs)?.groupValues?.getOrNull(1) ?: continue
                val type = Regex("""type=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(attrs)?.groupValues?.getOrNull(1)?.lowercase(Locale.US) ?: "text"
                val value = Regex("""value=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
                    .find(attrs)?.groupValues?.getOrNull(1) ?: ""
                when {
                    type == "hidden" -> hiddenInputs[name] = value
                    type == "password" && discoveredPasswordField == null -> discoveredPasswordField = name
                    type == "checkbox" && name.contains("remember", ignoreCase = true) -> discoveredRememberField = name
                    (type == "text" || type == "email" || type == "tel") &&
                        discoveredUserField == null &&
                        !name.contains("captcha", ignoreCase = true) -> {
                        discoveredUserField = name
                    }
                }
            }

            val candidateUserFields = buildList {
                if (!discoveredUserField.isNullOrBlank()) add(discoveredUserField)
                add("login")
                add("email")
                add("username")
            }.distinct()
            val pwField = discoveredPasswordField ?: "password"
            val rememberField = discoveredRememberField ?: "remember_me"
            val originHeader = "${outcome.finalUrl.scheme}://${outcome.finalUrl.host}" +
                if ((outcome.finalUrl.scheme == "https" && outcome.finalUrl.port == 443) ||
                    (outcome.finalUrl.scheme == "http" && outcome.finalUrl.port == 80)
                ) "" else ":${outcome.finalUrl.port}"

            for (userField in candidateUserFields) {
                val formBuilder = FormBody.Builder().apply {
                    hiddenInputs.forEach { (k, v) -> add(k, v) }
                    if (csrfToken.isNotBlank() && !hiddenInputs.containsKey("_token")) {
                        add("_token", csrfToken)
                    }
                    add(userField, cleanId)
                    add(pwField, password)
                    if (!hiddenInputs.containsKey(rememberField)) {
                        add(rememberField, "1")
                    }
                }
                val reqBuilder = Request.Builder()
                    .url(postTargetUrl)
                    .post(formBuilder.build())
                    .header("Origin", originHeader)
                    .header("Referer", finalUrlStr)
                    .header("Accept", "text/html,application/json")
                if (csrfToken.isNotBlank()) {
                    reqBuilder.header("X-CSRF-TOKEN", csrfToken)
                }
                extractDecodedXsrfToken(postTargetUrl)?.let { xsrf ->
                    reqBuilder.header("X-XSRF-TOKEN", xsrf)
                }
                val postSucceeded = runCatching {
                    sessionClient.newCall(reqBuilder.build()).execute().use { resp ->
                        val body = resp.body?.string().orEmpty().lowercase(Locale.US)
                        val finalPath = resp.request.url.encodedPath.lowercase(Locale.US)
                        resp.isSuccessful &&
                            !body.contains("type=\"password\"") &&
                            !body.contains("type='password'") &&
                            !finalPath.contains("/login") &&
                            !finalPath.contains("/authentication/create")
                    }
                }.getOrDefault(false)

                if (postSucceeded || hasAuthenticatedWebSession(noRedirectClient, base)) {
                    verifiedWebSessionHosts[base] = System.currentTimeMillis()
                    return true
                }
                if (!discoveredUserField.isNullOrBlank()) break
            }
        }
        return false
    }

    suspend fun changePassword(
        gatewayUrl: String,
        apiHash: String,
        identifier: String,
        currentPassword: String,
        newPassword: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanNew = newPassword
            if (cleanNew.length < 6) {
                throw IllegalArgumentException("Password must be at least 6 characters long.")
            }
            val base = gatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
            val cleanId = identifier.trim()

            // Verify current password first if provided and server supports login verification
            var activeHash = apiHash.trim()
            if (currentPassword.isNotBlank() && cleanId.isNotBlank()) {
                val verifyLogin = login(base, cleanId, currentPassword)
                verifyLogin.onSuccess { refreshedHash ->
                    if (refreshedHash.isNotBlank()) {
                        activeHash = refreshedHash
                    }
                }.onFailure { err ->
                    val msg = err.message.orEmpty()
                    if (msg.contains("password", ignoreCase = true) ||
                        msg.contains("credential", ignoreCase = true) ||
                        msg.contains("wrong", ignoreCase = true) ||
                        msg.contains("invalid", ignoreCase = true)
                    ) {
                        throw IllegalStateException("Current password is incorrect.")
                    }
                }
            }

            if (activeHash.isBlank()) {
                throw IllegalStateException("Active login session missing. Please sign in again.")
            }

            var explicitServerError: String? = null
            val apiEndpoints = listOf(
                "api/change_password",
                "api/user/change_password",
                "api/edit_user",
                "api/update_user",
                "api/my_account_settings/update"
            )

            val apiClient = client.newBuilder()
                .cookieJar(sessionCookieJar)
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()

            val commonFields = buildMap {
                put("user_api_hash", activeHash)
                put("password", cleanNew)
                put("password_confirmation", cleanNew)
                put("new_password", cleanNew)
                put("new_password_confirmation", cleanNew)
                if (currentPassword.isNotBlank()) {
                    put("old_password", currentPassword)
                    put("current_password", currentPassword)
                }
                if (cleanId.contains("@")) {
                    put("email", cleanId)
                }
            }

            for (ep in apiEndpoints) {
                val url = "$base/$ep".toHttpUrlOrNull() ?: continue
                val postForm = FormBody.Builder().apply {
                    commonFields.forEach { (k, v) -> add(k, v) }
                }.build()
                val postReq = Request.Builder()
                    .url(url)
                    .post(postForm)
                    .header("Accept", "application/json")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .build()

                val postOutcome = runCatching {
                    apiClient.newCall(postReq).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        evaluatePasswordChangeJsonResponse(resp.code, body)
                    }
                }.getOrNull()

                if (postOutcome != null) {
                    if (postOutcome.isSuccess) {
                        return@runCatching postOutcome.getOrThrow()
                    }
                    val errText = postOutcome.exceptionOrNull()?.message.orEmpty()
                    if (isMeaningfulPasswordServerError(errText)) {
                        explicitServerError = errText
                    }
                }

                // Some GPSWOX servers accept GET for change_password / edit_user
                val getUrl = url.newBuilder().apply {
                    commonFields.forEach { (k, v) -> addQueryParameter(k, v) }
                }.build()
                val getReq = Request.Builder()
                    .url(getUrl)
                    .get()
                    .header("Accept", "application/json")
                    .build()
                val getOutcome = runCatching {
                    apiClient.newCall(getReq).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        evaluatePasswordChangeJsonResponse(resp.code, body)
                    }
                }.getOrNull()

                if (getOutcome != null) {
                    if (getOutcome.isSuccess) {
                        return@runCatching getOutcome.getOrThrow()
                    }
                    val errText = getOutcome.exceptionOrNull()?.message.orEmpty()
                    if (isMeaningfulPasswordServerError(errText)) {
                        explicitServerError = errText
                    }
                }
            }

            // Web-session fallback: GPSWOX Laravel account settings form
            val hasWebSession = ensureWebSession(
                gatewayUrl = base,
                identifier = cleanId,
                password = currentPassword,
                apiHash = activeHash
            )
            if (hasWebSession) {
                val editPages = listOf(
                    "my_account_settings/edit",
                    "my_account/edit",
                    "change_password",
                    "account",
                    "profile"
                )
                for (page in editPages) {
                    val pageUrl = "$base/$page"
                    val html = runCatching {
                        val req = Request.Builder()
                            .url(pageUrl)
                            .get()
                            .header("Accept", "text/html,application/json")
                            .build()
                        apiClient.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                        }
                    }.getOrDefault("")

                    if (html.isBlank()) continue
                    if (!html.contains("name=\"password\"", ignoreCase = true) &&
                        !html.contains("name='password'", ignoreCase = true) &&
                        !html.contains("password_confirmation", ignoreCase = true)
                    ) {
                        continue
                    }

                    val tokenMatch = Regex(
                        """name=["']_token["'][^>]*value=["']([^"']+)["']""",
                        RegexOption.IGNORE_CASE
                    ).find(html) ?: Regex(
                        """value=["']([^"']+)["'][^>]*name=["']_token["']""",
                        RegexOption.IGNORE_CASE
                    ).find(html)
                    val csrfToken = tokenMatch?.groupValues?.getOrNull(1).orEmpty()

                    val preservedFields = extractHtmlFormFields(html)
                    val actionTargets = buildList {
                        val actionMatch = Regex(
                            """<form[^>]*action=["']([^"']+)["']""",
                            RegexOption.IGNORE_CASE
                        ).find(html)
                        val rawAction = actionMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
                        if (rawAction.isNotBlank()) {
                            val resolved = when {
                                rawAction.startsWith("http://", true) || rawAction.startsWith("https://", true) -> rawAction
                                rawAction.startsWith("/") -> "$base$rawAction"
                                else -> "$base/$rawAction"
                            }
                            add(resolved)
                        }
                        add("$base/my_account_settings/update")
                        add("$base/my_account/update")
                        add("$base/change_password")
                        add(pageUrl)
                    }.distinct()

                    for (targetUrl in actionTargets) {
                        val form = FormBody.Builder().apply {
                            if (csrfToken.isNotBlank()) add("_token", csrfToken)
                            preservedFields.forEach { (k, v) -> add(k, v) }
                            add("password", cleanNew)
                            add("password_confirmation", cleanNew)
                            if (currentPassword.isNotBlank()) {
                                add("old_password", currentPassword)
                                add("current_password", currentPassword)
                            }
                        }.build()

                        val submitReq = Request.Builder()
                            .url(targetUrl)
                            .post(form)
                            .header("Referer", pageUrl)
                            .header("Accept", "application/json, text/html")
                            .header("X-Requested-With", "XMLHttpRequest")
                            .build()

                        val webOutcome = runCatching {
                            apiClient.newCall(submitReq).execute().use { resp ->
                                val raw = resp.body?.string().orEmpty()
                                val trimmed = raw.trim()
                                if (trimmed.startsWith("{")) {
                                    evaluatePasswordChangeJsonResponse(resp.code, trimmed)
                                } else {
                                    val finalPath = resp.request.url.encodedPath.lowercase(Locale.US)
                                    val hasHtmlErrors = trimmed.contains("is-invalid", true) ||
                                        trimmed.contains("alert-danger", true) ||
                                        trimmed.contains("the given data was invalid", true)
                                    val hasHtmlSuccess = trimmed.contains("successfully", true) ||
                                        trimmed.contains("password changed", true) ||
                                        trimmed.contains("password updated", true)
                                    if (resp.isSuccessful && !hasHtmlErrors && (hasHtmlSuccess || !finalPath.contains("login"))) {
                                        Result.success("Password updated successfully.")
                                    } else {
                                        Result.failure(IllegalStateException("HTTP ${resp.code}"))
                                    }
                                }
                            }
                        }.getOrNull()

                        if (webOutcome != null && webOutcome.isSuccess) {
                            return@runCatching webOutcome.getOrThrow()
                        }
                    }
                }
            }

            throw IllegalStateException(
                explicitServerError
                    ?: "Automatic password change is disabled on this server. Tap Security Portal below to change it."
            )
        }
    }

    internal fun evaluatePasswordChangeJsonResponse(
        httpCode: Int,
        rawBody: String
    ): Result<String> {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalStateException("HTTP $httpCode"))
        }
        val json = runCatching { JSONObject(trimmed) }.getOrElse {
            return Result.failure(IllegalStateException("Non-JSON HTTP $httpCode"))
        }
        val statusNum = if (json.has("status")) json.optInt("status", -1) else -1
        val successBool = json.optBoolean("success", false) || json.optBoolean("status", false)
        val extractedErr = extractErrorMessage(json)
        val msg = json.optString("message").takeIf { it.isNotBlank() && it != "null" }

        val looksSuccessful = (httpCode in 200..299) && (
            statusNum == 1 ||
                successBool ||
                (statusNum != 0 && (json.has("user_api_hash") || (msg != null && (
                    msg.contains("success", ignoreCase = true) ||
                        msg.contains("updated", ignoreCase = true) ||
                        msg.contains("changed", ignoreCase = true) ||
                        msg.contains("saved", ignoreCase = true)
                    ))))
            )
        if (looksSuccessful) {
            return Result.success(msg ?: "Password updated successfully.")
        }
        val errText = extractedErr ?: "Server returned HTTP $httpCode"
        return Result.failure(IllegalStateException(errText))
    }

    private fun isMeaningfulPasswordServerError(errText: String): Boolean {
        if (errText.isBlank()) return false
        val lower = errText.lowercase(Locale.US)
        if (lower.startsWith("http 404") || lower.startsWith("http 405") ||
            lower.startsWith("non-json") || lower.contains("not found") ||
            lower.contains("method not allowed")
        ) {
            return false
        }
        return true
    }

    private fun extractHtmlFormFields(html: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        val inputRegex = Regex("""<input\b([^>]+)>""", RegexOption.IGNORE_CASE)
        val nameRegex = Regex("""name=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val valueRegex = Regex("""value=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
        val typeRegex = Regex("""type=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        for (match in inputRegex.findAll(html)) {
            val attrs = match.groupValues[1]
            val name = nameRegex.find(attrs)?.groupValues?.getOrNull(1) ?: continue
            val type = typeRegex.find(attrs)?.groupValues?.getOrNull(1)?.lowercase(Locale.US) ?: "text"
            if (name == "_token" || name == "_method" || name.contains("password", ignoreCase = true)) continue
            if (type in setOf("submit", "button", "reset", "file", "image", "password")) continue
            if (type in setOf("checkbox", "radio") && !attrs.contains("checked", ignoreCase = true)) continue
            val value = valueRegex.find(attrs)?.groupValues?.getOrNull(1) ?: ""
            if (!map.containsKey(name)) {
                map[name] = value
            }
        }
        return map
    }

    private fun isExternalGatewayUrl(candidateUrl: String?, baseUrl: String): Boolean {
        val baseHost = baseUrl.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: return false
        val targetHost = candidateUrl?.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: return false
        return targetHost != baseHost && !targetHost.endsWith(".$baseHost")
    }

    private fun markUnsupportedApiPath(host: String, path: String) {
        unsupportedApiPathsByHost.getOrPut(host) { ConcurrentHashMap.newKeySet() }.add(path)
    }

    private fun isUnsupportedApiPath(host: String, path: String): Boolean {
        return unsupportedApiPathsByHost[host]?.contains(path) == true
    }

    private data class SingleApiCallResult(
        val resolvedUrl: String? = null,
        val httpCode: Int = 0,
        val serverMessage: String? = null,
        val rejectedMonthlyMismatch: Boolean = false,
        val rejectedMismatchUrl: String? = null
    )

    private inline fun <T> executeCallWithCancellation(
        okClient: OkHttpClient,
        request: Request,
        cancellationJob: kotlinx.coroutines.Job?,
        block: (okhttp3.Response) -> T
    ): T {
        val call = okClient.newCall(request)
        val handle = cancellationJob?.invokeOnCompletion { cause ->
            if (cause != null) {
                runCatching { call.cancel() }
            }
        }
        return try {
            call.execute().use(block)
        } finally {
            handle?.dispose()
        }
    }

    private fun extractHtmlStringsFromJson(node: Any?, out: MutableList<String>) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val child = node.opt(key)
                    if (child is String) {
                        val trimmed = child.trim()
                        val lk = key.lowercase(Locale.US)
                        if (trimmed.isNotEmpty() && (
                                trimmed.contains("<form", ignoreCase = true) ||
                                    trimmed.contains("http", ignoreCase = true) ||
                                    lk in setOf("html", "form", "content", "body", "view", "redirect_form", "checkout_html", "payment_html")
                                )
                        ) {
                            out += trimmed
                        }
                    } else if (child is JSONObject || child is JSONArray) {
                        extractHtmlStringsFromJson(child, out)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractHtmlStringsFromJson(node.opt(i), out)
                }
            }
        }
    }

    private fun resolveSameHostCandidateIfPossible(
        probeClient: OkHttpClient,
        candidateUrl: String,
        base: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int?,
        expectedMonthlyTotal: Double? = null,
        cancellationJob: kotlinx.coroutines.Job? = null,
        outMonthlyMismatch: java.util.concurrent.atomic.AtomicBoolean? = null
    ): String? {
        if (isNonBillingPortalUrl(candidateUrl, base)) return null
        if (isExternalGatewayUrl(candidateUrl, base)) return candidateUrl
        val httpUrl = candidateUrl.toHttpUrlOrNull() ?: return null
        val blockedPathRef = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val mismatchRef = java.util.concurrent.atomic.AtomicBoolean(false)
        val followed = probePaymentCandidate(
            probeClient = probeClient,
            httpUrl = httpUrl,
            base = base,
            acceptHtmlPage = false,
            vehicles = vehicles,
            periodMonths = periodMonths,
            formResolutionDepth = 2,
            expectedMonthlyTotal = expectedMonthlyTotal,
            cancellationJob = cancellationJob,
            outBlockedPath = blockedPathRef,
            outMonthlyMismatch = mismatchRef
        )
        if (!followed.isNullOrBlank() && !isNonBillingPortalUrl(followed, base)) {
            return followed
        }
        if (mismatchRef.get()) {
            outMonthlyMismatch?.set(true)
            return null
        }
        return if (blockedPathRef.get() != null) null else candidateUrl
    }

    private data class InvoiceMeta(
        val amount: Double? = null,
        val months: Int? = null,
        val periodText: String? = null
    )

    internal fun isLikelyMonthlyInvoiceMismatch(
        periodMonths: Int?,
        expectedMonthlyTotal: Double?,
        detectedAmount: Double? = null,
        detectedMonths: Int? = null,
        detectedPeriodText: String? = null
    ): Boolean {
        if ((periodMonths ?: 1) < 12) return false
        val lowerText = detectedPeriodText.orEmpty().lowercase(Locale.US)
        val textMentionsYearly = lowerText.contains("12") ||
            lowerText.contains("year") ||
            lowerText.contains("annual") ||
            lowerText.contains("১২") ||
            lowerText.contains("বছর") ||
            lowerText.contains("বার্ষিক") ||
            lowerText.contains("বাৎসরিক")
        if (detectedMonths != null && detectedMonths in 1..2 && !textMentionsYearly) {
            return true
        }
        val textMentionsMonthlyOnly = !textMentionsYearly && (
            lowerText.contains("1 month") ||
                lowerText.contains("1month") ||
                lowerText == "month" ||
                lowerText == "monthly" ||
                lowerText.contains("monthly") ||
                lowerText.contains("১ মাস") ||
                lowerText.contains("মাসিক")
            )
        if (textMentionsMonthlyOnly) {
            return true
        }
        if (expectedMonthlyTotal != null && expectedMonthlyTotal > 0.0 &&
            detectedAmount != null && detectedAmount > 0.0 &&
            detectedAmount <= expectedMonthlyTotal * 2.5
        ) {
            return true
        }
        return false
    }

    private fun extractInvoiceMetadataFromJson(node: Any?): InvoiceMeta {
        var foundAmount: Double? = null
        var foundMonths: Int? = null
        val textParts = mutableListOf<String>()

        fun inspectObj(obj: JSONObject) {
            if (foundAmount == null) {
                foundAmount = firstFlexibleDouble(
                    obj,
                    "total_amount",
                    "payable_amount",
                    "payment_amount",
                    "invoice_amount",
                    "amount",
                    "total",
                    "bill_amount",
                    "price",
                    "fee",
                    "subtotal"
                )?.takeIf { it > 0.0 }
            }
            if (foundMonths == null) {
                val explicitMonths = listOf("duration_months", "months", "period_months", "billing_months")
                    .firstNotNullOfOrNull { key ->
                        optFlexibleDouble(obj, key)?.roundToInt()?.takeIf { it > 0 }
                    }
                if (explicitMonths != null) {
                    foundMonths = explicitMonths
                } else {
                    val durType = obj.optString("duration_type").lowercase(Locale.US)
                    val durVal = obj.optInt("duration_value", -1)
                    if (durType.startsWith("month") && durVal > 0) {
                        foundMonths = durVal
                    } else if (durType.startsWith("year") && durVal > 0) {
                        foundMonths = durVal * 12
                    }
                }
            }
            listOf(
                "billing_cycle",
                "cycle",
                "duration",
                "duration_text",
                "plan_name",
                "plan_title",
                "title",
                "description",
                "plan_type",
                "period"
            ).forEach { key ->
                val rawVal = obj.optString(key).trim()
                if (rawVal.isNotBlank() && !rawVal.equals("null", ignoreCase = true)) {
                    textParts += rawVal
                }
            }
        }

        when (node) {
            is JSONObject -> {
                inspectObj(node)
                listOf("data", "invoice", "order", "payment", "plan", "billing", "subscription").forEach { nestedKey ->
                    node.optJSONObject(nestedKey)?.let { inspectObj(it) }
                }
            }
            is JSONArray -> {
                for (i in 0 until minOf(node.length(), 4)) {
                    node.optJSONObject(i)?.let { inspectObj(it) }
                }
            }
        }
        return InvoiceMeta(
            amount = foundAmount,
            months = foundMonths,
            periodText = textParts.takeIf { it.isNotEmpty() }?.joinToString(" ")
        )
    }

    internal fun extractAmountHintFromCheckoutBody(rawBody: String): Double? {
        if (rawBody.isBlank()) return null
        val trimmed = rawBody.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val json = extractJsonValueLenient(trimmed)
            extractInvoiceMetadataFromJson(json).amount?.let { return it }
        }
        val jsonAmountRegex = Regex(
            """"(?:total_amount|payable_amount|payment_amount|invoice_amount|amount|total)"\s*:\s*"?([0-9][0-9,]*(?:\.[0-9]+)?)"?""",
            RegexOption.IGNORE_CASE
        )
        jsonAmountRegex.findAll(rawBody).forEach { m ->
            val parsed = m.groupValues[1].replace(",", "").toDoubleOrNull()
            if (parsed != null && parsed > 0.0) return parsed
        }
        val textOnly = rawBody
            .replace(Regex("""<script\b[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("""<style\b[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace(Regex("""\s+"""), " ")
        val currencyAmountRegex = Regex(
            """(?:(?:grand\s*)?total(?:\s*amount)?\s*[:=\-]?\s*(?:bdt|tk\.?|taka|৳)?\s*|(?:bdt|tk\.?|taka|৳)\s*[:=\-]?\s*)([0-9][0-9,]*(?:\.[0-9]+)?)""",
            RegexOption.IGNORE_CASE
        )
        val matches = currencyAmountRegex.findAll(textOnly)
            .mapNotNull { it.groupValues[1].replace(",", "").toDoubleOrNull()?.takeIf { v -> v > 0.0 } }
            .toList()
        return matches.maxOrNull()
    }

    private fun extractPeriodTextHintFromCheckoutBody(rawBody: String): String? {
        if (rawBody.isBlank()) return null
        val textOnly = rawBody
            .replace(Regex("""<script\b[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("""<style\b[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace(Regex("""\s+"""), " ")
            .lowercase(Locale.US)
        val mentionsYearly = textOnly.contains("12 month") ||
            textOnly.contains("12month") ||
            textOnly.contains("1 year") ||
            textOnly.contains("yearly") ||
            textOnly.contains("annual") ||
            textOnly.contains("১২ মাস") ||
            textOnly.contains("১ বছর")
        if (mentionsYearly) return "12 months"
        val mentionsMonthly = textOnly.contains("1 month") ||
            textOnly.contains("1month") ||
            textOnly.contains("per month") ||
            textOnly.contains("monthly") ||
            textOnly.contains("১ মাস") ||
            textOnly.contains("মাসিক")
        return if (mentionsMonthly) "1 month" else null
    }

    private fun inspectExternalCheckoutMonthlyMismatch(
        apiClient: OkHttpClient,
        checkoutUrl: String,
        periodMonths: Int?,
        expectedMonthlyTotal: Double?,
        cancellationJob: kotlinx.coroutines.Job? = null
    ): Boolean {
        if ((periodMonths ?: 1) < 12) return false
        if (expectedMonthlyTotal == null || expectedMonthlyTotal <= 0.0) return false
        val httpUrl = checkoutUrl.toHttpUrlOrNull() ?: return false
        val inspectClient = apiClient.newBuilder()
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(1500, TimeUnit.MILLISECONDS)
            .callTimeout(1800, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        return runCatching {
            val req = Request.Builder()
                .url(httpUrl)
                .get()
                .header("Accept", "text/html,application/json")
                .build()
            executeCallWithCancellation(inspectClient, req, cancellationJob) { resp ->
                if (!resp.isSuccessful) return@executeCallWithCancellation false
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return@executeCallWithCancellation false
                val amount = extractAmountHintFromCheckoutBody(raw)
                val periodHint = extractPeriodTextHintFromCheckoutBody(raw)
                isLikelyMonthlyInvoiceMismatch(
                    periodMonths = periodMonths,
                    expectedMonthlyTotal = expectedMonthlyTotal,
                    detectedAmount = amount,
                    detectedPeriodText = periodHint
                )
            }
        }.getOrDefault(false)
    }

    private fun callSingleApiPaymentEndpoint(
        apiClient: OkHttpClient,
        base: String,
        path: String,
        params: List<Pair<String, String>>,
        isPost: Boolean,
        vehicles: List<FleetVehicle>,
        periodMonths: Int?,
        jsonBody: String? = null,
        expectedMonthlyTotal: Double? = null,
        cancellationJob: kotlinx.coroutines.Job? = null
    ): SingleApiCallResult {
        val urlBuilder = "$base/$path".toHttpUrlOrNull()?.newBuilder() ?: return SingleApiCallResult()
        urlBuilder.addQueryParameter("lang", "en")
        if (!isPost && jsonBody == null) {
            params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        } else {
            params.firstOrNull { it.first == "user_api_hash" }?.let {
                urlBuilder.addQueryParameter("user_api_hash", it.second)
            }
        }
        val body: okhttp3.RequestBody? = when {
            jsonBody != null -> {
                val mediaType = okhttp3.MediaType.Companion.run { "application/json; charset=utf-8".toMediaType() }
                okhttp3.RequestBody.Companion.run { jsonBody.toRequestBody(mediaType) }
            }
            isPost -> FormBody.Builder().apply {
                params.forEach { (k, v) -> add(k, v) }
            }.build()
            else -> null
        }

        val reqBuilder = Request.Builder()
            .url(urlBuilder.build())
            .cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
            .header("Accept", "application/json, text/html")
        if (body != null) reqBuilder.post(body) else reqBuilder.get()

        fun validateResolvedCandidate(
            resolved: String,
            httpCode: Int,
            meta: InvoiceMeta = InvoiceMeta()
        ): SingleApiCallResult {
            val jsonMismatch = isLikelyMonthlyInvoiceMismatch(
                periodMonths = periodMonths,
                expectedMonthlyTotal = expectedMonthlyTotal,
                detectedAmount = meta.amount,
                detectedMonths = meta.months,
                detectedPeriodText = meta.periodText
            )
            if (jsonMismatch) {
                return SingleApiCallResult(
                    httpCode = httpCode,
                    rejectedMonthlyMismatch = true,
                    rejectedMismatchUrl = resolved
                )
            }
            val shouldInspectRemote = (periodMonths ?: 1) >= 12 &&
                expectedMonthlyTotal != null &&
                expectedMonthlyTotal > 0.0 &&
                meta.amount == null &&
                meta.months == null &&
                isExternalGatewayUrl(resolved, base)
            if (shouldInspectRemote && inspectExternalCheckoutMonthlyMismatch(
                    apiClient = apiClient,
                    checkoutUrl = resolved,
                    periodMonths = periodMonths,
                    expectedMonthlyTotal = expectedMonthlyTotal,
                    cancellationJob = cancellationJob
                )
            ) {
                return SingleApiCallResult(
                    httpCode = httpCode,
                    rejectedMonthlyMismatch = true,
                    rejectedMismatchUrl = resolved
                )
            }
            return SingleApiCallResult(resolvedUrl = resolved, httpCode = httpCode)
        }

        return runCatching {
            executeCallWithCancellation(apiClient, reqBuilder.build(), cancellationJob) { resp ->
                val code = resp.code
                if (code in 300..399) {
                    val loc = resp.header("Location")
                    val normalized = normalizePaymentUrl(loc, base)
                    if (!normalized.isNullOrBlank() && !isNonBillingPortalUrl(normalized, base)) {
                        val sameHostMismatch = java.util.concurrent.atomic.AtomicBoolean(false)
                        val resolved = resolveSameHostCandidateIfPossible(
                            probeClient = apiClient,
                            candidateUrl = normalized,
                            base = base,
                            vehicles = vehicles,
                            periodMonths = periodMonths,
                            expectedMonthlyTotal = expectedMonthlyTotal,
                            cancellationJob = cancellationJob,
                            outMonthlyMismatch = sameHostMismatch
                        )
                        if (!resolved.isNullOrBlank()) {
                            return@runCatching validateResolvedCandidate(resolved, code)
                        }
                        if (sameHostMismatch.get()) {
                            return@runCatching SingleApiCallResult(httpCode = code, rejectedMonthlyMismatch = true)
                        }
                    }
                    return@runCatching SingleApiCallResult(httpCode = code)
                }
                val raw = resp.body?.string()?.replace("\uFEFF", "")?.trim().orEmpty()
                if (code == 404 || code == 405) {
                    return@runCatching SingleApiCallResult(httpCode = code)
                }
                if (code == 429) {
                    return@runCatching SingleApiCallResult(
                        httpCode = 429,
                        serverMessage = "Server rate limit reached. Please wait a few seconds and retry."
                    )
                }
                val parsedJson = extractJsonValueLenient(raw)
                if (parsedJson != null) {
                    val meta = extractInvoiceMetadataFromJson(parsedJson)
                    val url = extractPaymentUrlFromJson(parsedJson, base)
                    if (!url.isNullOrBlank()) {
                        val sameHostMismatch = java.util.concurrent.atomic.AtomicBoolean(false)
                        val resolved = resolveSameHostCandidateIfPossible(
                            probeClient = apiClient,
                            candidateUrl = url,
                            base = base,
                            vehicles = vehicles,
                            periodMonths = periodMonths,
                            expectedMonthlyTotal = expectedMonthlyTotal,
                            cancellationJob = cancellationJob,
                            outMonthlyMismatch = sameHostMismatch
                        )
                        if (!resolved.isNullOrBlank()) {
                            return@runCatching validateResolvedCandidate(resolved, code, meta)
                        }
                        if (sameHostMismatch.get()) {
                            return@runCatching SingleApiCallResult(httpCode = code, rejectedMonthlyMismatch = true)
                        }
                    }
                    extractExternalGatewayFromHtml(raw, base)?.let { ext ->
                        if (!isNonBillingPortalUrl(ext, base)) {
                            return@runCatching validateResolvedCandidate(ext, code, meta)
                        }
                    }
                    val embeddedHtmlSnippets = mutableListOf<String>()
                    extractHtmlStringsFromJson(parsedJson, embeddedHtmlSnippets)
                    for (snippet in embeddedHtmlSnippets) {
                        extractExternalGatewayFromHtml(snippet, base)?.let { ext ->
                            if (!isNonBillingPortalUrl(ext, base)) {
                                return@runCatching validateResolvedCandidate(ext, code, meta)
                            }
                        }
                        val baseHostForPlan = base.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: ""
                        val isYearForPlan = (periodMonths ?: 1) >= 12
                        val planForForm = discoveredPlanIdsByHost["$baseHostForPlan|${if (isYearForPlan) "1y" else "1m"}"]
                        val snippetForms = BillingFormParser.extractBillingFormSubmissions(
                            html = snippet,
                            pageUrl = resp.request.url.toString(),
                            baseGatewayUrl = base,
                            vehicles = vehicles,
                            periodMonths = periodMonths,
                            serverPlanId = planForForm
                        )
                        for (form in snippetForms.take(2)) {
                            if (isNonBillingPortalUrl(form.actionUrl, base)) continue
                            val submitted = submitBillingForm(
                                probeClient = apiClient,
                                form = form,
                                base = base,
                                refererUrl = resp.request.url.toString(),
                                vehicles = vehicles,
                                periodMonths = periodMonths,
                                nextDepth = 1,
                                allowHtmlPageFallback = false,
                                expectedMonthlyTotal = expectedMonthlyTotal
                            )
                            if (!submitted.isNullOrBlank() && !isNonBillingPortalUrl(submitted, base)) {
                                return@runCatching validateResolvedCandidate(submitted, code, meta)
                            }
                        }
                    }
                    val errMsg = (parsedJson as? JSONObject)?.let { obj ->
                        extractErrorMessage(obj)
                            ?: obj.optJSONObject("data")?.let { extractErrorMessage(it) }
                    }
                    return@runCatching SingleApiCallResult(httpCode = code, serverMessage = errMsg)
                }
                if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
                    val direct = normalizePaymentUrl(raw.lineSequence().firstOrNull()?.trim(), base)
                    if (!direct.isNullOrBlank() && !isNonBillingPortalUrl(direct, base)) {
                        val sameHostMismatch = java.util.concurrent.atomic.AtomicBoolean(false)
                        val resolved = resolveSameHostCandidateIfPossible(
                            probeClient = apiClient,
                            candidateUrl = direct,
                            base = base,
                            vehicles = vehicles,
                            periodMonths = periodMonths,
                            expectedMonthlyTotal = expectedMonthlyTotal,
                            cancellationJob = cancellationJob,
                            outMonthlyMismatch = sameHostMismatch
                        )
                        if (!resolved.isNullOrBlank()) {
                            return@runCatching validateResolvedCandidate(resolved, code)
                        }
                        if (sameHostMismatch.get()) {
                            return@runCatching SingleApiCallResult(httpCode = code, rejectedMonthlyMismatch = true)
                        }
                    }
                }
                if (resp.isSuccessful && raw.isNotBlank()) {
                    extractExternalGatewayFromHtml(raw, base)?.let { ext ->
                        if (!isNonBillingPortalUrl(ext, base)) {
                            return@runCatching validateResolvedCandidate(ext, code)
                        }
                    }
                    val baseHostForPlan = base.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: ""
                    val isYearForPlan = (periodMonths ?: 1) >= 12
                    capturePlanIdsFromBillingHtml(raw, baseHostForPlan)
                    val planForForm = discoveredPlanIdsByHost["$baseHostForPlan|${if (isYearForPlan) "1y" else "1m"}"]
                    val forms = BillingFormParser.extractBillingFormSubmissions(
                        html = raw,
                        pageUrl = resp.request.url.toString(),
                        baseGatewayUrl = base,
                        vehicles = vehicles,
                        periodMonths = periodMonths,
                        serverPlanId = planForForm
                    )
                    for (form in forms.take(2)) {
                        if (isNonBillingPortalUrl(form.actionUrl, base)) continue
                        val submitted = submitBillingForm(
                            probeClient = apiClient,
                            form = form,
                            base = base,
                            refererUrl = resp.request.url.toString(),
                            vehicles = vehicles,
                            periodMonths = periodMonths,
                            nextDepth = 1,
                            allowHtmlPageFallback = false,
                            expectedMonthlyTotal = expectedMonthlyTotal
                        )
                        if (!submitted.isNullOrBlank() && !isNonBillingPortalUrl(submitted, base)) {
                            return@runCatching validateResolvedCandidate(submitted, code)
                        }
                    }
                }
                val fallbackMsg = if (code in 400..599 && raw.length in 3..200 &&
                    !raw.contains("<html", ignoreCase = true) && !raw.contains("<!doctype", ignoreCase = true)
                ) {
                    raw
                } else null
                SingleApiCallResult(httpCode = code, serverMessage = fallbackMsg)
            }
        }.getOrElse { SingleApiCallResult() }
    }

    suspend fun resolveDirectApiPaymentGatewayOutcome(
        gatewayUrl: String,
        apiHash: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int? = null,
        expectedMonthlyTotal: Double? = null,
        excludeAttemptKeys: Set<String> = emptySet()
    ): DirectPaymentGatewayOutcome = withContext(Dispatchers.IO) {
        val cleanVehicles = vehicles.filter { it.id > 0L }.distinctBy { it.id }
        val base = gatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
        val primaryVehicle = cleanVehicles.firstOrNull()
        val idsCsv = cleanVehicles.joinToString(",") { it.id.toString() }
        val baseHost = base.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: ""

        // Only short-circuit immediately if the device already carries an external payment gateway URL.
        if (excludeAttemptKeys.isEmpty() && cleanVehicles.size == 1 && (periodMonths == null || periodMonths <= 1)) {
            normalizePaymentUrl(primaryVehicle?.paymentUrl, base)?.let { direct ->
                if (isExternalGatewayUrl(direct, base)) {
                    return@withContext DirectPaymentGatewayOutcome(url = direct, usedExternalGateway = true)
                }
            }
        }

        val cacheKey = "$base|${if (idsCsv.isBlank()) "all" else idsCsv}|${periodMonths ?: 0}"
        val now = System.currentTimeMillis()
        if (excludeAttemptKeys.isEmpty()) {
            paymentUrlCache[cacheKey]?.let { (ts, cachedUrl) ->
                if (now - ts < 180_000L) {
                    return@withContext DirectPaymentGatewayOutcome(
                        url = cachedUrl,
                        usedExternalGateway = isExternalGatewayUrl(cachedUrl, base)
                    )
                }
            }
        }

        val hasRealApiHash = apiHash.isNotBlank() &&
            !isWebCookieSessionHash(apiHash) &&
            !isTraccarSessionHash(apiHash) &&
            !isGpsServerNetSessionHash(apiHash) &&
            !isCustomEndpointSessionHash(apiHash)

        if (!hasRealApiHash) {
            return@withContext DirectPaymentGatewayOutcome()
        }

        // Fast dedicated API client: tight timeouts + shared high-concurrency dispatcher (24 req/host)
        val apiPayClient = client.newBuilder()
            .dispatcher(fastBillingDispatcher)
            .cookieJar(sessionCookieJar)
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(5000, TimeUnit.MILLISECONDS)
            .writeTimeout(4000, TimeUnit.MILLISECONDS)
            .callTimeout(6000, TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        val capturedServerError = java.util.concurrent.atomic.AtomicReference<String?>(null)
        var payBillNotFound = false
        val payBillResponded = java.util.concurrent.atomic.AtomicBoolean(false)
        val lastNon404HttpCode = AtomicInteger(0)
        val saw404Count = AtomicInteger(0)
        val completedCalls = AtomicInteger(0)
        val abortFallbackFlag = java.util.concurrent.atomic.AtomicBoolean(false)

        fun hasExistingTokenOrPlanParams(url: String): Boolean {
            val lower = url.lowercase(Locale.US)
            return lower.contains("token=") ||
                lower.contains("signature=") ||
                lower.contains("invoice=") ||
                lower.contains("order_id=") ||
                lower.contains("payment_id=") ||
                lower.contains("plan_id=") ||
                lower.contains("hash=")
        }

        fun finalizeUrlOutcome(resolved: String, winningAttempt: ApiPayAttempt? = null): DirectPaymentGatewayOutcome {
            val finalized = if (isExternalGatewayUrl(resolved, base) || hasExistingTokenOrPlanParams(resolved)) {
                resolved
            } else {
                appendPaymentParams(resolved, base, vehicles, periodMonths)
            }
            paymentUrlCache[cacheKey] = System.currentTimeMillis() to finalized
            PerformanceUtils.enforceMapCapacity(paymentUrlCache, 60)
            return DirectPaymentGatewayOutcome(
                url = finalized,
                usedExternalGateway = isExternalGatewayUrl(finalized, base),
                payBillEndpointAvailable = payBillResponded.get(),
                winningAttemptKey = winningAttempt?.key()
            )
        }

        val isYearly = (periodMonths ?: 1) >= 12
        val lastPlanDiscoveryAt = planDiscoveryAttemptedAtByHost[baseHost] ?: 0L
        if (isYearly && baseHost.isNotBlank() &&
            excludeAttemptKeys.isEmpty() &&
            discoveredPlanIdsByHost["$baseHost|1y"] == null &&
            (System.currentTimeMillis() - lastPlanDiscoveryAt > 180_000L)
        ) {
            withTimeoutOrNull(450L) {
                ensureDiscoveredPlanIdsForHost(apiPayClient, base, baseHost, apiHash, cleanVehicles)
            }
        }
        val discoveredPlanId = discoveredPlanIdsByHost["$baseHost|${if (isYearly) "1y" else "1m"}"]
        val sawMonthlyMismatch = java.util.concurrent.atomic.AtomicBoolean(false)
        val monthlyFallbackUrlRef = java.util.concurrent.atomic.AtomicReference<String?>(null)

        fun ApiPayAttempt.isExcluded(): Boolean =
            excludeAttemptKeys.isNotEmpty() &&
                (key() in excludeAttemptKeys || "MODE:${mode.name}" in excludeAttemptKeys)

        fun runPayAttempt(
            attempt: ApiPayAttempt,
            cancellationJob: kotlinx.coroutines.Job?
        ): SingleApiCallResult {
            val params = BillingFormParser.buildCleanApiPaymentParams(
                apiHash = apiHash,
                vehicles = cleanVehicles,
                periodMonths = periodMonths,
                mode = attempt.mode,
                includePostArrayAliases = attempt.isPost,
                serverPlanId = discoveredPlanId
            )
            val jsonPayload = if (attempt.useJsonBody) {
                BillingFormParser.buildCleanApiPaymentJson(
                    apiHash = apiHash,
                    vehicles = cleanVehicles,
                    periodMonths = periodMonths,
                    gateway = if (attempt.mode == BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION ||
                        attempt.mode == BillingFormParser.ApiPayParamMode.MULTI_DEVICES_PAYSTATION ||
                        attempt.mode == BillingFormParser.ApiPayParamMode.MULTI_ARRAY_IDS ||
                        attempt.mode == BillingFormParser.ApiPayParamMode.MULTI_CSV_DEVICES ||
                        attempt.mode == BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS ||
                        attempt.mode == BillingFormParser.ApiPayParamMode.YEARLY_DAYS_AND_YEARS ||
                        attempt.mode == BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT ||
                        attempt.mode == BillingFormParser.ApiPayParamMode.YEARLY_SINGULAR_TEXT
                    ) "paystation" else null,
                    serverPlanId = discoveredPlanId
                )
            } else null

            val res = callSingleApiPaymentEndpoint(
                apiClient = apiPayClient,
                base = base,
                path = "api/pay_bill",
                params = params,
                isPost = attempt.isPost,
                vehicles = cleanVehicles,
                periodMonths = periodMonths,
                jsonBody = jsonPayload,
                expectedMonthlyTotal = expectedMonthlyTotal,
                cancellationJob = cancellationJob
            )
            completedCalls.incrementAndGet()
            if (!res.resolvedUrl.isNullOrBlank()) {
                payBillResponded.set(true)
                return res
            }
            if (res.rejectedMonthlyMismatch) {
                payBillResponded.set(true)
                sawMonthlyMismatch.set(true)
                res.rejectedMismatchUrl?.let { monthlyFallbackUrlRef.compareAndSet(null, it) }
                return res
            }
            if (res.httpCode != 0 && res.httpCode != 404) {
                payBillResponded.set(true)
                lastNon404HttpCode.compareAndSet(0, res.httpCode)
                lastNon404HttpCode.set(res.httpCode)
            }
            if (!res.serverMessage.isNullOrBlank()) {
                capturedServerError.compareAndSet(null, res.serverMessage)
            }
            if (res.httpCode == 401 || res.httpCode == 429) {
                abortFallbackFlag.set(true)
            } else if (res.httpCode == 404) {
                saw404Count.incrementAndGet()
            }
            return res
        }

        suspend fun racePayAttemptBatch(
            batch: List<ApiPayAttempt>
        ): Pair<ApiPayAttempt, SingleApiCallResult>? = coroutineScope {
            if (batch.isEmpty()) return@coroutineScope null
            val winner = CompletableDeferred<Pair<ApiPayAttempt, SingleApiCallResult>?>()
            val remaining = AtomicInteger(batch.size)
            val jobs = batch.map { attempt ->
                launch {
                    val callJob = coroutineContext[kotlinx.coroutines.Job]
                    val res = runCatching { runPayAttempt(attempt, callJob) }.getOrNull()
                    if (res != null && !res.resolvedUrl.isNullOrBlank()) {
                        winner.complete(attempt to res)
                    } else if (res != null && (res.httpCode == 401 || res.httpCode == 429)) {
                        winner.complete(attempt to res)
                    } else if (remaining.decrementAndGet() == 0) {
                        winner.complete(null)
                    }
                }
            }
            try {
                winner.await()
            } finally {
                jobs.forEach { it.cancel() }
            }
        }

        // Phase 1: Query `api/pay_bill` using cached winning strategy first (1 RTT), then max 2 concurrent rounds
        if (!isUnsupportedApiPath(baseHost, "api/pay_bill")) {
            val strategyKey = "$baseHost|${if (cleanVehicles.size > 1) "multi" else "single"}|${if (isYearly) "1y" else "1m"}"
            val cachedStrategy = resolvedPayBillStrategyByHost[strategyKey]?.takeUnless { it.isExcluded() }
            if (cachedStrategy != null) {
                val res = runPayAttempt(cachedStrategy, coroutineContext[kotlinx.coroutines.Job])
                if (!res.resolvedUrl.isNullOrBlank()) {
                    return@withContext finalizeUrlOutcome(res.resolvedUrl, cachedStrategy)
                }
                if (res.httpCode == 401 || res.httpCode == 429) {
                    return@withContext DirectPaymentGatewayOutcome(
                        serverError = capturedServerError.get() ?: res.serverMessage,
                        payBillEndpointAvailable = true,
                        abortFallback = true
                    )
                }
                // Evict stale winning strategy (including if it produced a 1-month mismatch!) and continue
                resolvedPayBillStrategyByHost.remove(strategyKey, cachedStrategy)
            }

            val batches: List<List<ApiPayAttempt>> = if (cleanVehicles.size <= 1) {
                if (!isYearly) {
                    listOf(
                        // Round 1 (1 month): standard MINIMAL_MONTHS GET/POST concurrent race
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MINIMAL_MONTHS, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MINIMAL_MONTHS, isPost = true)
                        ),
                        // Round 2: ALL remaining single-vehicle 1-month encodings concurrently in 1 RTT
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.DURATION_VALUE_TYPE, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.FULL_COMPAT, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.TEXT_PERIOD, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_DEVICE_ID_ONLY, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.LEGACY_MINIMAL, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.DURATION_VALUE_TYPE, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.FULL_COMPAT, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.LEGACY_MINIMAL, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = true, useJsonBody = true)
                        )
                    )
                } else if (excludeAttemptKeys.isNotEmpty()) {
                    // Mismatch recovery mode: test one distinct untried yearly grammar per 1-RTT mini-batch
                    listOf(
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = true, useJsonBody = true)
                        ),
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = true, useJsonBody = true)
                        ),
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_SINGULAR_TEXT, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_SINGULAR_TEXT, isPost = false)
                        ),
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.DURATION_VALUE_TYPE, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.DURATION_VALUE_TYPE, isPost = false)
                        ),
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_DAYS_AND_YEARS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_DAYS_AND_YEARS, isPost = false)
                        ),
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MINIMAL_MONTHS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MINIMAL_MONTHS, isPost = false)
                        ),
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.TEXT_PERIOD, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.FULL_COMPAT, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = true)
                        )
                    )
                } else if (!discoveredPlanId.isNullOrBlank() && expectedMonthlyTotal == null) {
                    listOf(
                        // Round 1 (discovered plan_id without rate threshold): explicit plan_id + yearly metadata
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = false)
                        ),
                        // Round 2: clean months=12, days=365, and all remaining yearly encodings concurrently in 1 RTT
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_DAYS_AND_YEARS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_SINGULAR_TEXT, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_SINGULAR_TEXT, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.DURATION_VALUE_TYPE, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.TEXT_PERIOD, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.FULL_COMPAT, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.DURATION_VALUE_TYPE, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.FULL_COMPAT, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.TEXT_PERIOD, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = true, useJsonBody = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = true, useJsonBody = true)
                        ),
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MINIMAL_MONTHS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MINIMAL_MONTHS, isPost = false)
                        )
                    )
                } else {
                    listOf(
                        // Round 1 (1 year): race pure clean months=12 / duration_value=12 cleanly (no duration_value=1 collision!)
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = false)
                        ),
                        // Round 2 (1 year): ALL remaining yearly encodings concurrently in 1 RTT
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_SINGULAR_TEXT, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_SINGULAR_TEXT, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_DAYS_AND_YEARS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_DAYS_AND_YEARS, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.DURATION_VALUE_TYPE, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.TEXT_PERIOD, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.FULL_COMPAT, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.DURATION_VALUE_TYPE, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.FULL_COMPAT, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.TEXT_PERIOD, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = false),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = true, useJsonBody = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = true, useJsonBody = true)
                        ),
                        // Round 3: minimal months=12 fallback
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MINIMAL_MONTHS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MINIMAL_MONTHS, isPost = false)
                        )
                    )
                }
            } else if (isYearly && excludeAttemptKeys.isNotEmpty()) {
                // Multi-vehicle mismatch recovery: test distinct yearly encodings one grammar at a time
                listOf(
                    listOf(
                        ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = true),
                        ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = true, useJsonBody = true)
                    ),
                    listOf(
                        ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = true),
                        ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = true, useJsonBody = true)
                    ),
                    listOf(
                        ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_SINGULAR_TEXT, isPost = true)
                    ),
                    listOf(
                        ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_DEVICES_PAYSTATION, isPost = true),
                        ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_ARRAY_IDS, isPost = true),
                        ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_CSV_DEVICES, isPost = true)
                    ),
                    listOf(
                        ApiPayAttempt(BillingFormParser.ApiPayParamMode.DURATION_VALUE_TYPE, isPost = true),
                        ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_DAYS_AND_YEARS, isPost = true),
                        ApiPayAttempt(BillingFormParser.ApiPayParamMode.MINIMAL_MONTHS, isPost = true)
                    )
                )
            } else {
                listOf(
                    // Round 1: mutually-disjoint multi-device encodings concurrently -> resolves in 1 RTT
                    if (isYearly) {
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_DAYS_AND_YEARS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_SINGULAR_DEVICE_ID_ARRAY, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_ARRAY_IDS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_CSV_DEVICE_IDS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_CSV_DEVICES, isPost = true)
                        )
                    } else {
                        listOf(
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_DEVICES_PAYSTATION, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_ARRAY_DEVICES, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_SINGULAR_DEVICE_ID_ARRAY, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_ARRAY_IDS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_CSV_DEVICE_IDS, isPost = true),
                            ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_CSV_DEVICES, isPost = true)
                        )
                    },
                    // Round 2: ALL remaining multi-vehicle & all-vehicles formats concurrently in 1 RTT
                    buildList {
                        if (isYearly) {
                            add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = true))
                            add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_SINGULAR_TEXT, isPost = true))
                            add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = true, useJsonBody = true))
                        }
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = true))
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_EXPLICIT, isPost = true, useJsonBody = true))
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = true, useJsonBody = true))
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION, isPost = true, useJsonBody = true))
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_DEVICES_PAYSTATION, isPost = true))
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION, isPost = true))
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.FULL_COMPAT, isPost = true))
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.TEXT_PERIOD, isPost = true))
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.DURATION_VALUE_TYPE, isPost = true))
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_ARRAY_DEVICES, isPost = true))
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_DEVICE_COMMA, isPost = true))
                        add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.MINIMAL_MONTHS, isPost = true))
                        if (idsCsv.length <= 2500) {
                            add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_CSV_DEVICE_IDS, isPost = false))
                            add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.MULTI_CSV_DEVICES, isPost = false))
                            add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.GATEWAY_PAYSTATION, isPost = false))
                            if (isYearly) {
                                add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.YEARLY_CLEAN_MONTHS, isPost = false))
                            }
                            if (cleanVehicles.size <= 30) {
                                add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC, isPost = false))
                                add(ApiPayAttempt(BillingFormParser.ApiPayParamMode.FULL_COMPAT, isPost = false))
                            }
                        }
                    }
                )
            }

            for (rawBatch in batches) {
                val filteredBatch = rawBatch.filterNot { it == cachedStrategy || it.isExcluded() }
                if (filteredBatch.isEmpty()) continue
                val hit = racePayAttemptBatch(filteredBatch)
                if (hit != null) {
                    val (winningAttempt, res) = hit
                    if (!res.resolvedUrl.isNullOrBlank()) {
                        resolvedPayBillStrategyByHost[strategyKey] = winningAttempt
                        PerformanceUtils.enforceMapCapacity(resolvedPayBillStrategyByHost, 40)
                        return@withContext finalizeUrlOutcome(res.resolvedUrl, winningAttempt)
                    }
                    if (res.httpCode == 401 || res.httpCode == 429) {
                        return@withContext DirectPaymentGatewayOutcome(
                            serverError = capturedServerError.get() ?: res.serverMessage,
                            payBillEndpointAvailable = true,
                            abortFallback = true
                        )
                    }
                }
                if (abortFallbackFlag.get()) {
                    return@withContext DirectPaymentGatewayOutcome(
                        serverError = capturedServerError.get(),
                        payBillEndpointAvailable = true,
                        abortFallback = true
                    )
                }
                val s404 = saw404Count.get()
                val totalDone = completedCalls.get()
                if (s404 >= 2 && totalDone == s404) {
                    payBillNotFound = true
                    markUnsupportedApiPath(baseHost, "api/pay_bill")
                    break
                }
            }

            // If `api/pay_bill` exists on this server (did NOT 404), do NOT waste 60/min quota probing 404s!
            if (!payBillNotFound) {
                if (sawMonthlyMismatch.get()) {
                    resolvedPayBillStrategyByHost.remove(strategyKey)
                    paymentUrlCache.remove(cacheKey)
                }
                val effectiveErr = capturedServerError.get()
                    ?: lastNon404HttpCode.get().takeIf { it in 400..599 }?.let { "HTTP $it" }
                return@withContext DirectPaymentGatewayOutcome(
                    serverError = effectiveErr,
                    payBillEndpointAvailable = true,
                    monthlyMismatchDetected = sawMonthlyMismatch.get(),
                    fallbackMonthlyUrl = monthlyFallbackUrlRef.get()
                )
            }
        }

        // Phase 1B: Custom non-moveongps servers where `api/pay_bill` is 404 — probe other API routes concurrently in batches of 6
        val fallbackApiEndpoints = listOf(
            "api/get_payment_link",
            "api/get_payment_url",
            "api/payment_link",
            "api/payment_url",
            "api/pay_now",
            "api/pay",
            "api/create_payment",
            "api/checkout",
            "api/paystation",
            "api/paystation/init",
            "api/payments/create",
            "api/payments/pay",
            "api/subscriptions/renew",
            "api/subscriptions/pay",
            "api/billing/pay",
            "api/payment_gateway",
            "api/get_device_plans",
            "api/get_user_data"
        ).filterNot { isUnsupportedApiPath(baseHost, it) }

        val candidates = fallbackApiEndpoints.flatMap { p -> listOf(p to false, p to true) }
        for (chunk in candidates.chunked(12)) {
            val hit = raceFirstNonNull(chunk) { (path, isPost) ->
                val params = BillingFormParser.buildCleanApiPaymentParams(
                    apiHash = apiHash,
                    vehicles = cleanVehicles,
                    periodMonths = periodMonths,
                    mode = if (cleanVehicles.size > 1) {
                        BillingFormParser.ApiPayParamMode.MULTI_CSV_DEVICE_IDS
                    } else {
                        BillingFormParser.ApiPayParamMode.CLEAN_NUMERIC
                    }
                )
                val res = callSingleApiPaymentEndpoint(
                    apiClient = apiPayClient,
                    base = base,
                    path = path,
                    params = params,
                    isPost = isPost,
                    vehicles = cleanVehicles,
                    periodMonths = periodMonths,
                    expectedMonthlyTotal = expectedMonthlyTotal,
                    cancellationJob = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
                )
                if (res.httpCode == 404) {
                    markUnsupportedApiPath(baseHost, path)
                }
                if (res.rejectedMonthlyMismatch) {
                    sawMonthlyMismatch.set(true)
                    res.rejectedMismatchUrl?.let { monthlyFallbackUrlRef.compareAndSet(null, it) }
                }
                if (!res.serverMessage.isNullOrBlank()) {
                    capturedServerError.compareAndSet(null, res.serverMessage)
                }
                res.resolvedUrl
            }
            if (!hit.isNullOrBlank()) {
                return@withContext finalizeUrlOutcome(hit)
            }
        }

        DirectPaymentGatewayOutcome(
            serverError = capturedServerError.get(),
            payBillEndpointAvailable = payBillResponded.get(),
            monthlyMismatchDetected = sawMonthlyMismatch.get(),
            fallbackMonthlyUrl = monthlyFallbackUrlRef.get()
        )
    }

    suspend fun resolvePortalWebPaymentGatewayOutcome(
        gatewayUrl: String,
        apiHash: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int? = null,
        priorServerError: String? = null,
        allowPortalShellFallback: Boolean = false,
        expectedMonthlyTotal: Double? = null,
        skipDirectCheckoutWhenYearlyMismatch: Boolean = false
    ): DirectPaymentGatewayOutcome = withContext(Dispatchers.IO) {
        val cleanVehicles = vehicles.filter { it.id > 0L }.distinctBy { it.id }
        val base = gatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
        val idsCsv = cleanVehicles.joinToString(",") { it.id.toString() }
        val cacheKey = "$base|${if (idsCsv.isBlank()) "all" else idsCsv}|${periodMonths ?: 0}"

        val probeClient = client.newBuilder()
            .dispatcher(fastBillingDispatcher)
            .cookieJar(sessionCookieJar)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        val baseHost = base.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: ""
        val isYearlyWeb = (periodMonths ?: 1) >= 12
        var discoveredWebPlanId = discoveredPlanIdsByHost["$baseHost|${if (isYearlyWeb) "1y" else "1m"}"]

        // Build compact query string (supports up to 400+ vehicles without omitting device IDs on >10 vehicles!)
        val compactQs = BillingFormParser.buildCompactWebPaymentParams(
            apiHash = apiHash,
            vehicles = cleanVehicles,
            periodMonths = periodMonths,
            serverPlanId = discoveredWebPlanId
        ).joinToString("&") { (k, v) -> "${android.net.Uri.encode(k)}=${android.net.Uri.encode(v)}" }

        val subscriptionCandidates = listOf(
            "payments/subscriptions",
            "device_plans",
            "subscriptions",
            "billing"
        ).filterNot { isUnsupportedApiPath(baseHost, it) }
        val subscriptionPaths = buildList {
            subscriptionCandidates.forEach { rel ->
                if (compactQs.isNotBlank() && compactQs.length <= 3500) {
                    add("$rel?$compactQs")
                } else {
                    add(rel)
                }
            }
        }
        val subscriptionResult = raceFirstNonNull(subscriptionPaths) { rel ->
            val httpUrl = "$base/$rel".toHttpUrlOrNull() ?: return@raceFirstNonNull null
            probePaymentCandidate(
                probeClient = probeClient,
                httpUrl = httpUrl,
                base = base,
                acceptHtmlPage = false,
                vehicles = cleanVehicles,
                periodMonths = periodMonths,
                expectedMonthlyTotal = expectedMonthlyTotal,
                cancellationJob = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
            )
        }
        if (!subscriptionResult.isNullOrBlank()) {
            val finalized = appendPaymentParams(subscriptionResult, base, cleanVehicles, periodMonths)
            paymentUrlCache[cacheKey] = System.currentTimeMillis() to finalized
            PerformanceUtils.enforceMapCapacity(paymentUrlCache, 60)
            return@withContext DirectPaymentGatewayOutcome(
                url = finalized,
                usedExternalGateway = isExternalGatewayUrl(finalized, base)
            )
        }

        // Re-check if Batch 2A HTML scraping just discovered a yearly plan_id
        if (isYearlyWeb && discoveredWebPlanId.isNullOrBlank()) {
            discoveredWebPlanId = discoveredPlanIdsByHost["$baseHost|1y"]
        }

        // Batch 2B: probe direct checkout/gateway routes (skip blind bare checkout GET when WebView SPA already proved 1m unless a 1y plan_id is known)
        val shouldRunBatch2B = !(skipDirectCheckoutWhenYearlyMismatch && isYearlyWeb && discoveredWebPlanId.isNullOrBlank())
        if (shouldRunBatch2B) {
            val directCandidates = listOf(
                "paystation",
                "payments/checkout?gateway=paystation",
                "payments/checkout?gateway=global_track_security",
                "payments/checkout",
                "payments/global-track-security",
                "payments/global_track_security",
                "global-track-security",
                "global_track_security",
                "payments/order",
                "payments/pay",
                "subscriptions/pay",
                "billing/pay",
                "payments",
                "checkout",
                "pay"
            ).filterNot { isUnsupportedApiPath(baseHost, it.substringBefore('?')) }

            data class WebProbeCandidate(
                val relPath: String,
                val postBody: okhttp3.RequestBody? = null
            )

            val directWebProbes = buildList {
                if (cleanVehicles.isNotEmpty()) {
                    val formBody = FormBody.Builder().apply {
                        if (apiHash.isNotBlank()) add("user_api_hash", apiHash)
                        if (cleanVehicles.size == 1) {
                            add("device_id", cleanVehicles.first().id.toString())
                        } else {
                            cleanVehicles.forEach { add("devices[]", it.id.toString()) }
                        }
                        if (periodMonths != null && periodMonths > 0) {
                            val yearsCount = (periodMonths / 12).coerceAtLeast(1).toString()
                            add("months", periodMonths.toString())
                            add("duration_months", periodMonths.toString())
                            add("period", periodMonths.toString())
                            add("duration", if (isYearlyWeb) periodMonths.toString() else "month")
                            add("duration_type", if (isYearlyWeb) "months" else "months")
                            add("duration_value", periodMonths.toString())
                            add("billing_cycle", if (isYearlyWeb) "yearly" else "monthly")
                            if (isYearlyWeb) {
                                add("years", yearsCount)
                                add("yearly", "1")
                                add("is_yearly", "1")
                            }
                        }
                        if (!discoveredWebPlanId.isNullOrBlank()) {
                            add("plan_id", discoveredWebPlanId)
                        }
                        add("gateway", "paystation")
                    }.build()
                    listOf("payments/checkout?gateway=paystation", "payments/checkout", "payments/subscriptions")
                        .filterNot { isUnsupportedApiPath(baseHost, it.substringBefore('?')) }
                        .forEach { rel -> add(WebProbeCandidate(rel, postBody = formBody)) }
                }
                directCandidates.forEach { rel ->
                    val fullRel = if (compactQs.isNotBlank() && compactQs.length <= 3500) {
                        val sep = if (rel.contains('?')) "&" else "?"
                        "$rel$sep$compactQs"
                    } else {
                        rel
                    }
                    add(WebProbeCandidate(fullRel, postBody = null))
                }
            }
            val directWebResult = raceFirstNonNull(directWebProbes) { probe ->
                val httpUrl = "$base/${probe.relPath}".toHttpUrlOrNull() ?: return@raceFirstNonNull null
                probePaymentCandidate(
                    probeClient = probeClient,
                    httpUrl = httpUrl,
                    base = base,
                    acceptHtmlPage = false,
                    postBody = probe.postBody,
                    vehicles = cleanVehicles,
                    periodMonths = periodMonths,
                    expectedMonthlyTotal = expectedMonthlyTotal,
                    cancellationJob = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
                )
            }
            if (!directWebResult.isNullOrBlank()) {
                val finalized = appendPaymentParams(directWebResult, base, cleanVehicles, periodMonths)
                paymentUrlCache[cacheKey] = System.currentTimeMillis() to finalized
                PerformanceUtils.enforceMapCapacity(paymentUrlCache, 60)
                return@withContext DirectPaymentGatewayOutcome(
                    url = finalized,
                    usedExternalGateway = isExternalGatewayUrl(finalized, base)
                )
            }
        }

        // If `api/pay_bill` exists on this server or returned a concrete error, never fall back into /objects
        // navbar discovery or /payments/subscriptions shell fallbacks that open /objects in WebView.
        if (!allowPortalShellFallback || !priorServerError.isNullOrBlank()) {
            return@withContext DirectPaymentGatewayOutcome(serverError = priorServerError)
        }

        // Batch 2C (only when shell fallback is explicitly permitted): inspect /objects and /admin navigation HTML
        val discoveredFromPortal = discoverPaymentUrlFromPortalPages(
            probeClient = probeClient,
            base = base,
            vehicles = vehicles,
            periodMonths = periodMonths,
            expectedMonthlyTotal = expectedMonthlyTotal
        )
        if (!discoveredFromPortal.isNullOrBlank()) {
            val finalized = appendPaymentParams(discoveredFromPortal, base, vehicles, periodMonths)
            paymentUrlCache[cacheKey] = System.currentTimeMillis() to finalized
            PerformanceUtils.enforceMapCapacity(paymentUrlCache, 60)
            return@withContext DirectPaymentGatewayOutcome(
                url = finalized,
                usedExternalGateway = isExternalGatewayUrl(finalized, base)
            )
        }

        // Batch 3 (only on custom non-API servers): accept verified HTTP 200 portal billing routes
        val reachablePortalRoute = raceFirstNonNull(
            listOf("payments/subscriptions", "device_plans", "payments/checkout", "billing", "subscriptions")
        ) { path ->
            val candidateUrl = "$base/$path".toHttpUrlOrNull() ?: return@raceFirstNonNull null
            runCatching {
                val req = Request.Builder()
                    .url(candidateUrl)
                    .get()
                    .header("Accept", "text/html")
                    .build()
                probeClient.newCall(req).execute().use { resp ->
                    when (resp.code) {
                        200 -> {
                            val html = resp.body?.string().orEmpty()
                            if (isActionableBillingHtml(html, base)) "$base/$path" else null
                        }
                        in 300..399 -> {
                            val loc = resp.header("Location").orEmpty()
                            val resolvedLoc = candidateUrl.resolve(loc)?.toString() ?: normalizePaymentUrl(loc, base)
                            if (!resolvedLoc.isNullOrBlank() && !isNonBillingPortalUrl(resolvedLoc, base)) {
                                resolvedLoc
                            } else null
                        }
                        else -> null
                    }
                }
            }.getOrNull()
        }
        if (!reachablePortalRoute.isNullOrBlank()) {
            val finalized = appendPaymentParams(reachablePortalRoute, base, vehicles, periodMonths)
            return@withContext DirectPaymentGatewayOutcome(
                url = finalized,
                usedExternalGateway = isExternalGatewayUrl(finalized, base)
            )
        }

        DirectPaymentGatewayOutcome(serverError = priorServerError)
    }

    suspend fun verifyAndResolveSameHostCheckoutUrl(
        gatewayUrl: String,
        candidateUrl: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int? = null,
        expectedMonthlyTotal: Double? = null
    ): SameHostCheckoutResolution = withContext(Dispatchers.IO) {
        val base = gatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
        if (isExternalGatewayUrl(candidateUrl, base)) {
            return@withContext SameHostCheckoutResolution.ResolvedUrl(candidateUrl, isExternalGateway = true)
        }
        if (isNonBillingPortalUrl(candidateUrl, base)) {
            val path = candidateUrl.toHttpUrlOrNull()?.encodedPath?.ifBlank { "/objects" } ?: "/objects"
            return@withContext SameHostCheckoutResolution.BlockedPortalShell(path)
        }
        val probeClient = client.newBuilder()
            .dispatcher(fastBillingDispatcher)
            .cookieJar(sessionCookieJar)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .callTimeout(9, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        val httpUrl = candidateUrl.toHttpUrlOrNull()
            ?: return@withContext SameHostCheckoutResolution.ResolvedUrl(candidateUrl, isExternalGateway = false)

        // Follow redirects/forms using authenticated web session cookies to reach PayStation directly or catch /objects trap
        val blockedPathRef = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val mismatchRef = java.util.concurrent.atomic.AtomicBoolean(false)
        val resolved = probePaymentCandidate(
            probeClient = probeClient,
            httpUrl = httpUrl,
            base = base,
            acceptHtmlPage = true,
            vehicles = vehicles,
            periodMonths = periodMonths,
            formResolutionDepth = 2,
            expectedMonthlyTotal = expectedMonthlyTotal,
            outBlockedPath = blockedPathRef,
            outMonthlyMismatch = mismatchRef
        )
        if (!resolved.isNullOrBlank() && !isNonBillingPortalUrl(resolved, base)) {
            val isExt = isExternalGatewayUrl(resolved, base)
            return@withContext SameHostCheckoutResolution.ResolvedUrl(resolved, isExternalGateway = isExt)
        }
        if (mismatchRef.get()) {
            return@withContext SameHostCheckoutResolution.RejectedMonthlyMismatch
        }

        val blockedPath = blockedPathRef.get()
        SameHostCheckoutResolution.BlockedPortalShell(blockedPath ?: "/objects")
    }

    suspend fun resolveDirectPaymentGatewayUrl(
        gatewayUrl: String,
        apiHash: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int? = null
    ): String? {
        val apiOutcome = resolveDirectApiPaymentGatewayOutcome(gatewayUrl, apiHash, vehicles, periodMonths)
        if (!apiOutcome.url.isNullOrBlank()) return apiOutcome.url
        val webOutcome = resolvePortalWebPaymentGatewayOutcome(
            gatewayUrl = gatewayUrl,
            apiHash = apiHash,
            vehicles = vehicles,
            periodMonths = periodMonths,
            priorServerError = apiOutcome.serverError
        )
        return webOutcome.url
    }

    private fun discoverPaymentUrlFromPortalPages(
        probeClient: OkHttpClient,
        base: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int?,
        expectedMonthlyTotal: Double? = null
    ): String? {
        for (portalPath in listOf("objects", "admin")) {
            val pageUrl = "$base/$portalPath"
            val html = runCatching {
                val req = Request.Builder()
                    .url(pageUrl)
                    .get()
                    .header("Accept", "text/html")
                    .build()
                probeClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
            if (html.isBlank()) continue
            val external = extractExternalGatewayFromHtml(html, base)
            if (!external.isNullOrBlank() && !isNonBillingPortalUrl(external, base)) {
                val isMismatch = (periodMonths ?: 1) >= 12 &&
                    expectedMonthlyTotal != null &&
                    expectedMonthlyTotal > 0.0 &&
                    inspectExternalCheckoutMonthlyMismatch(probeClient, external, periodMonths, expectedMonthlyTotal)
                if (!isMismatch) return external
            }
            val candidateLink = extractBestPortalCheckoutLinkFromHtml(
                html = html,
                pageUrl = pageUrl,
                base = base,
                vehicles = vehicles,
                periodMonths = periodMonths
            ) ?: continue
            val parameterized = appendPaymentParams(candidateLink, base, vehicles, periodMonths)
            val httpCandidate = parameterized.toHttpUrlOrNull() ?: continue
            val resolved = probePaymentCandidate(
                probeClient = probeClient,
                httpUrl = httpCandidate,
                base = base,
                acceptHtmlPage = false,
                vehicles = vehicles,
                periodMonths = periodMonths,
                expectedMonthlyTotal = expectedMonthlyTotal
            )
            if (!resolved.isNullOrBlank() && !isNonBillingPortalUrl(resolved, base)) {
                return resolved
            }
        }
        return null
    }

    suspend fun resolvePaymentUrl(
        gatewayUrl: String,
        apiHash: String,
        vehicle: FleetVehicle? = null,
        periodMonths: Int? = null
    ): String = withContext(Dispatchers.IO) {
        val base = gatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
        val vehicles = listOfNotNull(vehicle)
        resolveDirectPaymentGatewayUrl(base, apiHash, vehicles, periodMonths)
            ?: "$base/payments/subscriptions"
    }

    suspend fun resolveMultiPaymentUrl(
        gatewayUrl: String,
        apiHash: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int? = null
    ): String {
        val base = gatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
        return resolveDirectPaymentGatewayUrl(base, apiHash, vehicles, periodMonths)
            ?: "$base/payments/subscriptions"
    }

    internal fun appendPaymentParams(
        url: String,
        base: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int?
    ): String {
        val parsed = url.toHttpUrlOrNull() ?: return url
        val baseHost = base.toHttpUrlOrNull()?.host?.lowercase(Locale.US)
        // Do not alter signed/tokenized external payment gateway URLs
        if (baseHost != null && !parsed.host.equals(baseHost, ignoreCase = true)) {
            return url
        }
        val builder = parsed.newBuilder()
        var modified = false
        val idsCsv = vehicles.joinToString(",") { it.id.toString() }
        if (vehicles.size > 1) {
            if (parsed.queryParameter("device_id") != null) {
                builder.removeAllQueryParameters("device_id")
                modified = true
            }
            if (parsed.queryParameter("device_ids") != idsCsv) {
                builder.removeAllQueryParameters("device_ids")
                builder.addQueryParameter("device_ids", idsCsv)
                modified = true
            }
            if (vehicles.size <= 60) {
                val existingDevicesArr = parsed.queryParameterValues("devices[]")
                val targetIds = vehicles.map { it.id.toString() }
                if (existingDevicesArr != targetIds) {
                    builder.removeAllQueryParameters("devices[]")
                    targetIds.forEach { builder.addQueryParameter("devices[]", it) }
                    modified = true
                }
            }
        } else if (vehicles.size == 1) {
            val singleId = vehicles.first().id.toString()
            if (parsed.queryParameter("device_id") != singleId) {
                builder.removeAllQueryParameters("device_id")
                builder.addQueryParameter("device_id", singleId)
                modified = true
            }
        }
        if (periodMonths != null && periodMonths > 0) {
            val isYear = periodMonths >= 12
            val yearsCount = (periodMonths / 12).coerceAtLeast(1).toString()
            val monthsStr = periodMonths.toString()
            fun upsertParam(key: String, value: String) {
                if (parsed.queryParameter(key) != value) {
                    builder.removeAllQueryParameters(key)
                    builder.addQueryParameter(key, value)
                    modified = true
                }
            }
            upsertParam("months", monthsStr)
            upsertParam("month", monthsStr)
            upsertParam("period", monthsStr)
            upsertParam("duration_months", monthsStr)
            upsertParam("duration", if (isYear) "year" else "month")
            upsertParam("duration_type", if (isYear) "years" else "months")
            upsertParam("duration_value", if (isYear) yearsCount else monthsStr)
            upsertParam("billing_cycle", if (isYear) "yearly" else "monthly")
            upsertParam("plan_type", if (isYear) "yearly" else "monthly")
            upsertParam("type", if (isYear) "yearly" else "monthly")
            if (isYear) {
                upsertParam("year", yearsCount)
                upsertParam("years", yearsCount)
                upsertParam("yearly", "1")
                upsertParam("is_yearly", "1")
                upsertParam("annual", "1")
                upsertParam("is_annual", "1")
            }
            val cleanBaseHost = baseHost?.removePrefix("www.") ?: ""
            val discoveredPlan = discoveredPlanIdsByHost["$cleanBaseHost|${if (isYear) "1y" else "1m"}"]
            if (!discoveredPlan.isNullOrBlank()) {
                upsertParam("plan_id", discoveredPlan)
                upsertParam("device_plan_id", discoveredPlan)
                upsertParam("billing_plan_id", discoveredPlan)
            }
        }
        return if (modified) builder.build().toString() else url
    }

    suspend fun fetchDeviceMonthlyRates(
        gatewayUrl: String,
        apiHash: String
    ): Map<Long, Double> = fetchBillingRatesResult(gatewayUrl, apiHash).deviceRates

    suspend fun fetchBillingRatesResult(
        gatewayUrl: String,
        apiHash: String,
        vehicles: List<FleetVehicle> = emptyList()
    ): BillingRatesResult = withContext(Dispatchers.IO) {
        if (apiHash.isBlank() || isTraccarSessionHash(apiHash) || isGpsServerNetSessionHash(apiHash) || isCustomEndpointSessionHash(apiHash)) {
            return@withContext BillingRatesResult()
        }
        val base = gatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
        val rateCacheKey = "$base|${apiHash.take(24)}"
        billingRatesCache[rateCacheKey]?.let { (ts, cached) ->
            if (System.currentTimeMillis() - ts < 180_000L) {
                return@withContext cached
            }
        }
        val baseHost = base.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: ""
        val rateClient = client.newBuilder()
            .dispatcher(fastBillingDispatcher)
            .cookieJar(sessionCookieJar)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .build()
        val apiPaths = listOf(
            "api/get_user_data",
            "api/get_device_plans",
            "api/device_plans",
            "api/get_plans",
            "api/plans",
            "api/billing_plans",
            "api/get_billing_plans",
            "api/billing",
            "api/subscriptions",
            "api/billing/devices",
            "api/subscriptions/devices",
            "api/payments",
            "api/paystation",
            "api/user_data"
        ).filterNot { isUnsupportedApiPath(baseHost, it) }
        val collected = java.util.concurrent.ConcurrentHashMap<Long, Double>()
        val accountDefaultRef = java.util.concurrent.atomic.AtomicReference<Double?>(null)
        val isWebCookie = isWebCookieSessionHash(apiHash)
        val firstVehicleId = vehicles.firstOrNull { it.id > 0L }?.id

        fun tryRateEndpoint(path: String): Boolean {
            val httpUrl = "$base/$path".toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("lang", "en")
                ?.apply {
                    if (!isWebCookie) addQueryParameter("user_api_hash", apiHash)
                    if (firstVehicleId != null && (path.contains("plan") || path.contains("billing") || path.contains("subscri"))) {
                        addQueryParameter("device_id", firstVehicleId.toString())
                    }
                }
                ?.build() ?: return false
            runCatching {
                val request = Request.Builder()
                    .url(httpUrl)
                    .get()
                    .header("Accept", "application/json")
                    .build()
                rateClient.newCall(request).execute().use { response ->
                    if (response.code == 404) {
                        markUnsupportedApiPath(baseHost, path)
                        return@use
                    }
                    if (!response.isSuccessful) return@use
                    val body = response.body?.string().orEmpty()
                    if (!body.trimStart().startsWith("{") && !body.trimStart().startsWith("[")) return@use
                    val localMap = mutableMapOf<Long, Double>()
                    val parsedDefault = extractRatesFromJsonBody(body, localMap, vehicles, baseHost)
                    if (localMap.isNotEmpty()) collected.putAll(localMap)
                    if (parsedDefault != null) accountDefaultRef.compareAndSet(null, parsedDefault)
                }
            }
            return collected.isNotEmpty() || accountDefaultRef.get() != null
        }

        val firstPath = apiPaths.firstOrNull()
        val restPaths = if (apiPaths.size > 1) apiPaths.drop(1) else emptyList()
        if (firstPath != null) {
            tryRateEndpoint(firstPath)
        }
        if (collected.isEmpty() && accountDefaultRef.get() == null && restPaths.isNotEmpty()) {
            raceFirstNonNull(restPaths) { path ->
                if (tryRateEndpoint(path)) path else null
            }
        } else if (baseHost.isNotBlank() && discoveredPlanIdsByHost["$baseHost|1y"] == null) {
            // Even when get_user_data provided a default rate, still fetch plan IDs in parallel for 1m/1y Pay Bill
            val planPaths = listOf(
                "api/get_device_plans",
                "api/device_plans",
                "api/get_plans",
                "api/plans",
                "api/billing_plans",
                "api/get_billing_plans"
            ).filterNot { isUnsupportedApiPath(baseHost, it) }
            if (planPaths.isNotEmpty()) {
                raceFirstNonNull(planPaths) { path ->
                    tryRateEndpoint(path)
                    if (discoveredPlanIdsByHost["$baseHost|1y"] != null) path else null
                }
            }
        }
        var accountDefaultRate: Double? = accountDefaultRef.get()

        val hasLaravelCookie = getSessionCookieHeaders(base).any { it.contains("laravel_session", ignoreCase = true) }
        val shouldCheckWebBillingHtml = (collected.isEmpty() && accountDefaultRate == null) ||
            (baseHost.isNotBlank() && discoveredPlanIdsByHost["$baseHost|1y"] == null && (hasLaravelCookie || isWebCookie))
        if (shouldCheckWebBillingHtml) {
            val webPaths = listOf("payments/subscriptions", "device_plans", "subscriptions", "billing", "payments", "paybill")
                .filterNot { isUnsupportedApiPath(baseHost, it) }
            for (path in webPaths) {
                val httpUrl = "$base/$path".toHttpUrlOrNull()?.newBuilder()
                    ?.apply { if (!isWebCookie) addQueryParameter("user_api_hash", apiHash) }
                    ?.build() ?: continue
                runCatching {
                    val request = Request.Builder()
                        .url(httpUrl)
                        .get()
                        .header("Accept", "text/html,application/json")
                        .build()
                    rateClient.newCall(request).execute().use { response ->
                        if (response.code == 404 || response.code == 403) {
                            markUnsupportedApiPath(baseHost, path)
                            return@use
                        }
                        if (!response.isSuccessful) return@use
                        val body = response.body?.string().orEmpty()
                        if (body.isBlank()) return@use
                        val trimmed = body.trimStart()
                        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                            val parsedDefault = extractRatesFromJsonBody(body, collected, vehicles, baseHost)
                            if (parsedDefault != null && accountDefaultRate == null) {
                                accountDefaultRate = parsedDefault
                            }
                        } else {
                            if (baseHost.isNotBlank()) {
                                capturePlanIdsFromBillingHtml(body, baseHost)
                            }
                            val htmlDefault = extractRatesFromBillingHtml(body, collected, vehicles)
                            if (htmlDefault != null && accountDefaultRate == null) {
                                accountDefaultRate = htmlDefault
                            }
                        }
                    }
                }
                if ((collected.isNotEmpty() || accountDefaultRate != null) &&
                    (baseHost.isBlank() || discoveredPlanIdsByHost["$baseHost|1y"] != null)
                ) break
            }
            if (baseHost.isNotBlank() && (hasLaravelCookie || isWebCookie)) {
                planDiscoveryAttemptedAtByHost[baseHost] = System.currentTimeMillis()
            }
        }

        BillingRatesResult(
            deviceRates = collected.toMap(),
            accountDefaultRate = accountDefaultRate
        ).also { result ->
            // Only cache once rates are populated AND either yearly plan discovery ran (cookie or found)
            val planDiscoveryDone = baseHost.isBlank() ||
                discoveredPlanIdsByHost["$baseHost|1y"] != null ||
                hasLaravelCookie ||
                isWebCookie ||
                planDiscoveryAttemptedAtByHost.containsKey(baseHost)
            if (planDiscoveryDone && (result.deviceRates.isNotEmpty() || result.accountDefaultRate != null)) {
                billingRatesCache[rateCacheKey] = System.currentTimeMillis() to result
                PerformanceUtils.enforceMapCapacity(billingRatesCache, 24)
            }
        }
    }

    private fun extractRatesFromJsonBody(
        body: String,
        out: MutableMap<Long, Double>,
        vehicles: List<FleetVehicle> = emptyList(),
        baseHost: String = ""
    ): Double? {
        val trimmed = body.trim()
        var accountDefault: Double? = null
        when {
            trimmed.startsWith("[") -> {
                val arr = JSONArray(trimmed)
                extractRatesFromArray(arr, out, vehicles = vehicles)
                if (baseHost.isNotBlank()) capturePlanIdsFromArray(arr, baseHost)
            }
            trimmed.startsWith("{") -> {
                val root = JSONObject(trimmed)
                val dataObj = root.optJSONObject("data")
                val userObj = root.optJSONObject("user") ?: dataObj?.optJSONObject("user")
                val planObj = root.optJSONObject("plan")
                    ?: root.optJSONObject("billing_plan")
                    ?: dataObj?.optJSONObject("plan")
                    ?: dataObj?.optJSONObject("billing_plan")
                    ?: userObj?.optJSONObject("plan")
                    ?: userObj?.optJSONObject("billing_plan")

                val defaultPrice = listOfNotNull(root, dataObj, userObj, planObj).firstNotNullOfOrNull { src ->
                    firstFlexibleDouble(
                        src,
                        "monthly_price",
                        "monthly_fee",
                        "monthly_bill",
                        "monthly_amount",
                        "default_price",
                        "plan_price",
                        "billing_price",
                        "subscription_price",
                        "device_price",
                        "per_month",
                        "price"
                    )?.takeIf { it > 0.0 }?.let { raw ->
                        normalizePlanMonthlyRate(src, raw)
                    }
                }
                accountDefault = defaultPrice

                val listKeys = listOf("items", "data", "plans", "device_plans", "billing_plans", "packages", "devices", "subscriptions", "objects")
                val planArrayKeys = setOf("plans", "device_plans", "billing_plans", "packages", "data", "items", "subscriptions")
                for (key in listKeys) {
                    val arr = root.optJSONArray(key) ?: continue
                    extractRatesFromArray(arr, out, defaultPrice, vehicles)
                    if (baseHost.isNotBlank() && key in planArrayKeys) {
                        capturePlanIdsFromArray(arr, baseHost)
                    }
                }
                if (dataObj != null) {
                    for (key in listKeys) {
                        val arr = dataObj.optJSONArray(key) ?: continue
                        extractRatesFromArray(arr, out, defaultPrice, vehicles)
                        if (baseHost.isNotBlank() && key in planArrayKeys) {
                            capturePlanIdsFromArray(arr, baseHost)
                        }
                    }
                }
            }
        }
        return accountDefault
    }

    private suspend fun ensureDiscoveredPlanIdsForHost(
        apiClient: OkHttpClient,
        base: String,
        baseHost: String,
        apiHash: String,
        vehicles: List<FleetVehicle>
    ) {
        if (baseHost.isBlank() || apiHash.isBlank()) return
        planDiscoveryAttemptedAtByHost[baseHost] = System.currentTimeMillis()
        val firstVehicleId = vehicles.firstOrNull { it.id > 0L }?.id
        val fastPlanClient = apiClient.newBuilder()
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(1500, TimeUnit.MILLISECONDS)
            .callTimeout(1800, TimeUnit.MILLISECONDS)
            .build()
        val candidatePaths = listOf(
            "api/get_device_plans",
            "api/device_plans",
            "api/get_plans",
            "api/plans",
            "api/billing_plans",
            "api/get_billing_plans"
        ).filterNot { isUnsupportedApiPath(baseHost, it) }
        if (candidatePaths.isNotEmpty()) {
            raceFirstNonNull(candidatePaths) { path ->
                val httpUrl = "$base/$path".toHttpUrlOrNull()?.newBuilder()
                    ?.addQueryParameter("lang", "en")
                    ?.addQueryParameter("user_api_hash", apiHash)
                    ?.apply {
                        if (firstVehicleId != null) {
                            addQueryParameter("device_id", firstVehicleId.toString())
                        }
                    }
                    ?.build() ?: return@raceFirstNonNull null
                runCatching {
                    val req = Request.Builder()
                        .url(httpUrl)
                        .get()
                        .header("Accept", "application/json")
                        .build()
                    executeCallWithCancellation(
                        fastPlanClient,
                        req,
                        kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
                    ) { resp ->
                        if (resp.code == 404 || resp.code == 403) {
                            markUnsupportedApiPath(baseHost, path)
                            return@runCatching null
                        }
                        if (!resp.isSuccessful) return@runCatching null
                        val body = resp.body?.string().orEmpty().trim()
                        if (body.startsWith("{") || body.startsWith("[")) {
                            extractRatesFromJsonBody(body, mutableMapOf(), vehicles, baseHost)
                        }
                        discoveredPlanIdsByHost["$baseHost|1y"]
                    }
                }.getOrNull()
            }
        }
        val hasSessionCookie = getSessionCookieHeaders(base).any { it.contains("laravel_session", ignoreCase = true) }
        if (discoveredPlanIdsByHost["$baseHost|1y"] == null && (hasSessionCookie || isWebCookieSessionHash(apiHash))) {
            val webPlanPaths = listOf("payments/subscriptions", "device_plans", "billing")
                .filterNot { isUnsupportedApiPath(baseHost, it) }
            if (webPlanPaths.isNotEmpty()) {
                raceFirstNonNull(webPlanPaths) { path ->
                    val httpUrl = "$base/$path".toHttpUrlOrNull()?.newBuilder()
                        ?.addQueryParameter("user_api_hash", apiHash)
                        ?.apply {
                            if (firstVehicleId != null) addQueryParameter("device_id", firstVehicleId.toString())
                        }
                        ?.build() ?: return@raceFirstNonNull null
                    runCatching {
                        val req = Request.Builder()
                            .url(httpUrl)
                            .get()
                            .header("Accept", "text/html,application/json")
                            .build()
                        executeCallWithCancellation(
                            fastPlanClient,
                            req,
                            kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
                        ) { resp ->
                            if (resp.code == 404 || resp.code == 403) {
                                markUnsupportedApiPath(baseHost, path)
                                return@runCatching null
                            }
                            if (!resp.isSuccessful) return@runCatching null
                            val body = resp.body?.string().orEmpty()
                            if (body.isNotBlank()) {
                                val trimmed = body.trimStart()
                                if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                                    extractRatesFromJsonBody(trimmed, mutableMapOf(), vehicles, baseHost)
                                } else {
                                    capturePlanIdsFromBillingHtml(body, baseHost)
                                }
                            }
                            discoveredPlanIdsByHost["$baseHost|1y"]
                        }
                    }.getOrNull()
                }
            }
        }
    }

    internal fun capturePlanIdsFromBillingHtml(html: String, baseHost: String) {
        if (html.isBlank() || baseHost.isBlank()) return
        fun recordPlanByText(planId: String, combinedRaw: String) {
            val cleanId = planId.trim()
            if (cleanId.isBlank()) return
            val combined = combinedRaw.lowercase(Locale.US)
            if (combined.contains("12 month") || combined.contains("12month") || combined.contains("1 year") ||
                combined.contains("1year") || combined.contains("yearly") || combined.contains("annual") ||
                combined.contains("১২ মাস") || combined.contains("১ বছর") || combined.contains("বার্ষিক") ||
                combined.contains("বাৎসরিক") ||
                combined.contains("data-months=\"12\"") || combined.contains("data-months='12'") ||
                combined.contains("data-duration=\"year\"") || combined.contains("data-duration='year'")
            ) {
                discoveredPlanIdsByHost.putIfAbsent("$baseHost|1y", cleanId)
            } else if ((combined.contains("1 month") || combined.contains("1month") || combined.contains("monthly") ||
                    combined.contains("১ মাস") || combined.contains("মাসিক") ||
                    combined.contains("data-months=\"1\"") || combined.contains("data-months='1'")) &&
                !combined.contains("12") && !combined.contains("year") && !combined.contains("annual")
            ) {
                discoveredPlanIdsByHost.putIfAbsent("$baseHost|1m", cleanId)
            }
        }

        val selectRegex = Regex(
            """<select\b([^>]*)>(.*?)</select>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val optionRegex = Regex(
            """<option\b([^>]*)>(.*?)</option>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        for (sm in selectRegex.findAll(html)) {
            val sAttrs = sm.groupValues[1].lowercase(Locale.US)
            if (!sAttrs.contains("plan") && !sAttrs.contains("package") && !sAttrs.contains("subscription")) continue
            for (om in optionRegex.findAll(sm.groupValues[2])) {
                val oAttrs = om.groupValues[1]
                val label = om.groupValues[2].replace(Regex("<[^>]+>"), " ")
                val valMatch = Regex("""value\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(oAttrs)
                val planId = valMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
                recordPlanByText(planId, "$label $oAttrs")
            }
        }

        // Capture <input type="radio" name="plan_id|device_plan_id|billing_plan_id|plan" value="...">
        val radioRegex = Regex("""<input\b([^>]*\btype\s*=\s*["']?radio["']?[^>]*)>([^<]{0,200})""", RegexOption.IGNORE_CASE)
        for (rm in radioRegex.findAll(html)) {
            val attrs = rm.groupValues[1]
            val lowerAttrs = attrs.lowercase(Locale.US)
            if (!lowerAttrs.contains("plan") && !lowerAttrs.contains("package") && !lowerAttrs.contains("subscription")) continue
            val valMatch = Regex("""value\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(attrs) ?: continue
            recordPlanByText(valMatch.groupValues[1], "$attrs ${rm.groupValues[2]}")
        }

        // Capture <form> blocks with hidden <input name="plan_id|plan|device_plan_id|billing_plan_id" value="...">
        val formRegex = Regex("""<form\b([^>]*)>(.*?)</form>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val hiddenPlanInputRegex = Regex(
            """<input\b[^>]*name\s*=\s*["'](?:plan_id|device_plan_id|billing_plan_id|plan)["'][^>]*value\s*=\s*["']([^"']+)["']|<input\b[^>]*value\s*=\s*["']([^"']+)["'][^>]*name\s*=\s*["'](?:plan_id|device_plan_id|billing_plan_id|plan)["']""",
            RegexOption.IGNORE_CASE
        )
        for (fm in formRegex.findAll(html)) {
            val formBody = fm.groupValues[2]
            val hiddenMatch = hiddenPlanInputRegex.find(formBody) ?: continue
            val planId = hiddenMatch.groupValues[1].ifBlank { hiddenMatch.groupValues[2] }.trim()
            val formText = formBody.replace(Regex("<[^>]+>"), " ")
            recordPlanByText(planId, "${fm.groupValues[1]} $formText")
        }

        // Capture data-plan-id="..." or href="...plan_id=..."
        val dataPlanRegex = Regex("""<(?:a|button|div|li|label)\b([^>]*data-plan-id\s*=\s*["']([^"']+)["'][^>]*)>(.*?)</(?:a|button|div|li|label)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        for (dm in dataPlanRegex.findAll(html)) {
            val text = dm.groupValues[3].replace(Regex("<[^>]+>"), " ")
            recordPlanByText(dm.groupValues[2], "${dm.groupValues[1]} $text")
        }
        val hrefPlanRegex = Regex("""<(?:a|button)\b([^>]*href\s*=\s*["'][^"']*[?&](?:plan_id|device_plan_id|billing_plan_id)=([^"'&\s]+)[^"']*["'][^>]*)>(.*?)</(?:a|button)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        for (hm in hrefPlanRegex.findAll(html)) {
            val text = hm.groupValues[3].replace(Regex("<[^>]+>"), " ")
            recordPlanByText(hm.groupValues[2], "${hm.groupValues[1]} $text")
        }
    }

    private fun capturePlanIdsFromArray(arr: JSONArray, baseHost: String) {
        for (i in 0 until arr.length()) {
            val rawItem = arr.optJSONObject(i) ?: continue
            val item = rawItem.optJSONObject("plan") ?: rawItem
            val planId = item.optString("plan_id").ifBlank {
                item.optString("device_plan_id").ifBlank {
                    item.optString("billing_plan_id").ifBlank {
                        item.optLong("id", -1L).takeIf { it > 0L }?.toString()
                            ?: item.optString("id").takeIf { it.isNotBlank() && !it.equals("null", true) }
                            ?: ""
                    }
                }
            }.trim()
            if (planId.isBlank() || item.has("imei")) continue
            val durType = item.optString("duration_type").lowercase(Locale.US)
            val durVal = optFlexibleDouble(item, "duration_value")?.roundToInt() ?: -1
            val months = optFlexibleDouble(item, "months")?.roundToInt() ?: -1
            val days = optFlexibleDouble(item, "days")?.roundToInt() ?: -1
            val period = optFlexibleDouble(item, "period")?.roundToInt() ?: -1
            val duration = optFlexibleDouble(item, "duration")?.roundToInt() ?: -1
            val title = listOf(
                item.optString("title"),
                item.optString("name"),
                item.optString("label"),
                item.optString("plan_name"),
                item.optString("description"),
                item.optString("duration"),
                item.optString("billing_cycle"),
                item.optString("interval"),
                item.optString("cycle")
            ).joinToString(" ").lowercase(Locale.US)
            val isYearPlan = (durType.startsWith("year") && (durVal < 0 || durVal >= 1)) ||
                (durType.startsWith("month") && durVal >= 12) ||
                (durType.startsWith("day") && durVal >= 360) ||
                months >= 12 ||
                period >= 12 ||
                duration >= 12 ||
                days >= 360 ||
                title.contains("year") ||
                title.contains("12 month") ||
                title.contains("12month") ||
                title.contains("12m") ||
                title.contains("1y") ||
                title.contains("annual") ||
                title.contains("১ বছর") ||
                title.contains("১২ মাস") ||
                title.contains("বার্ষিক") ||
                title.contains("বাৎসরিক")
            val isMonthPlan = (!isYearPlan) && (
                (durType.startsWith("month") && (durVal < 0 || durVal == 1)) ||
                    (durType.startsWith("day") && durVal in 28..31) ||
                    months == 1 ||
                    period == 1 ||
                    duration == 1 ||
                    days in 28..31 ||
                    title.contains("1 month") ||
                    title.contains("1month") ||
                    title.contains("monthly") ||
                    title.contains("১ মাস") ||
                    title.contains("মাসিক")
                )
            if (isYearPlan) {
                discoveredPlanIdsByHost.putIfAbsent("$baseHost|1y", planId)
            } else if (isMonthPlan) {
                discoveredPlanIdsByHost.putIfAbsent("$baseHost|1m", planId)
            }
        }
    }

    private fun extractRatesFromArray(
        arr: JSONArray,
        out: MutableMap<Long, Double>,
        fallbackPrice: Double? = null,
        vehicles: List<FleetVehicle> = emptyList()
    ) {
        val vehicleIds = vehicles.map { it.id }.toHashSet()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val directPrice = firstFlexibleDouble(
                item,
                "monthly_price",
                "monthly_fee",
                "monthly_bill",
                "monthly_amount",
                "monthly_rate",
                "plan_price",
                "billing_price",
                "subscription_price",
                "renewal_price",
                "per_month",
                "device_price",
                "price",
                "fee",
                "amount"
            )?.takeIf { it > 0.0 }?.let { normalizePlanMonthlyRate(item, it) }
                ?: extractMonthlyBillAmount(item, item.optJSONObject("device_data"))

            val price = directPrice ?: fallbackPrice ?: continue
            if (price <= 0.0) continue

            val imei = item.optString("imei").trim()
            val name = item.optString("name").ifBlank { item.optString("device_name") }.trim()
            val candidateId = item.optLong("device_id", -1L).takeIf { it > 0L }
                ?: item.optLong("id", -1L).takeIf { id ->
                    id > 0L && (
                        id in vehicleIds ||
                            item.has("imei") ||
                            item.has("device_id") ||
                            item.has("expiration_date") ||
                            item.has("device_name") ||
                            item.has("monthly_price") ||
                            item.has("plan_price")
                        )
                }
                ?: vehicles.firstOrNull { v ->
                    (imei.isNotBlank() && v.imei.equals(imei, ignoreCase = true)) ||
                        (name.isNotBlank() && v.name.equals(name, ignoreCase = true))
                }?.id

            if (candidateId != null && candidateId > 0L) {
                out[candidateId] = price
            }
        }
    }

    private fun extractRatesFromBillingHtml(
        html: String,
        out: MutableMap<Long, Double>,
        vehicles: List<FleetVehicle>
    ): Double? {
        // Match data-device-id="123" ... data-price="100"
        val attrPattern = Regex(
            """data-(?:device-)?id=["'](\d+)["'][^>]{0,300}?data-(?:price|monthly|amount|fee)=["'](\d+(?:\.\d+)?)["']""",
            RegexOption.IGNORE_CASE
        )
        attrPattern.findAll(html).forEach { m ->
            val id = m.groupValues[1].toLongOrNull()
            val price = m.groupValues[2].toDoubleOrNull()
            if (id != null && price != null && price > 0.0) {
                out[id] = price
            }
        }
        // Match ৳100 / 100 per month inside the same row as a vehicle name or IMEI
        val rowRegex = Regex("""<tr\b[^>]*>(.*?)</tr>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val rateRegex = Regex(
            """(?:৳|TK|BDT)\s*([0-9]+(?:\.[0-9]+)?)|([0-9]+(?:\.[0-9]+)?)\s*(?:৳|TK|BDT)?\s*(?:per\s*month|/month|/mo)""",
            RegexOption.IGNORE_CASE
        )
        for (rowMatch in rowRegex.findAll(html)) {
            val rowHtml = rowMatch.groupValues[1]
            val rateMatch = rateRegex.find(rowHtml) ?: continue
            val amountStr = rateMatch.groupValues[1].ifBlank { rateMatch.groupValues[2] }
            val price = amountStr.toDoubleOrNull()?.takeIf { it > 0.0 } ?: continue
            val matchedVehicle = vehicles.firstOrNull { v ->
                (v.imei.isNotBlank() && rowHtml.contains(v.imei, ignoreCase = true)) ||
                    (v.name.isNotBlank() && rowHtml.contains(v.name, ignoreCase = true)) ||
                    rowHtml.contains("device_id=${v.id}") ||
                    rowHtml.contains("data-id=\"${v.id}\"")
            }
            if (matchedVehicle != null) {
                out[matchedVehicle.id] = price
            }
        }
        val singleDefault = rateRegex.find(html)?.let { m ->
            m.groupValues[1].ifBlank { m.groupValues[2] }.toDoubleOrNull()?.takeIf { it > 0.0 }
        }
        return if (out.isEmpty()) singleDefault else null
    }

    private suspend fun <T> raceFirstNonNull(
        items: List<T>,
        probe: suspend (T) -> String?
    ): String? = coroutineScope {
        if (items.isEmpty()) return@coroutineScope null
        val winner = CompletableDeferred<String?>()
        val remaining = AtomicInteger(items.size)
        val jobs = items.map { item ->
            launch {
                val candidate = runCatching { probe(item) }.getOrNull()
                if (!candidate.isNullOrBlank()) {
                    winner.complete(candidate)
                } else if (remaining.decrementAndGet() == 0) {
                    winner.complete(null)
                }
            }
        }
        try {
            winner.await()
        } finally {
            jobs.forEach { it.cancel() }
        }
    }

    internal fun isActionableBillingHtml(html: String, base: String): Boolean {
        if (html.isBlank()) return false
        val lower = html.lowercase(Locale.US)
        val hasShellRedirect = Regex(
            """(?:window\.location(?:\.href)?|location\.replace)\s*(?:=|\()\s*["'][^"']*/(?:objects|admin|login)(?:[/?#"']|$)""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(html) || Regex(
            """http-equiv=["']refresh["'][^>]*url=[^"']*/(?:objects|admin|login)(?:[/?#"']|$)""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(html)
        if (hasShellRedirect) return false

        val looksObjectsMapShell = (lower.contains("id=\"map\"") || lower.contains("id='map'")) &&
            lower.contains("objects") &&
            lower.contains("events") &&
            lower.contains("history") &&
            !lower.contains("paystation") &&
            !lower.contains("payments/checkout")
        if (looksObjectsMapShell) return false

        if (extractExternalGatewayFromHtml(html, base) != null) return true
        val hasGatewayMention = lower.contains("paystation") ||
            lower.contains("sslcommerz") ||
            lower.contains("global track security") ||
            lower.contains("global_track_security") ||
            lower.contains("global-track-security") ||
            lower.contains("bkash") ||
            lower.contains("nagad")
        if (hasGatewayMention) return true

        val hasBillingForm = Regex(
            """<form\b[^>]*action=["'][^"']*(?:checkout|payment|subscri|paystation|billing|order|pay)[^"']*["']""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(html) || (
            lower.contains("<form") &&
                !lower.contains("authentication/store") &&
                !lower.contains("type=\"password\"") &&
                (lower.contains("plan_id") || lower.contains("months") || lower.contains("billing_cycle") || lower.contains("renewal"))
            )
        return hasBillingForm
    }

    private fun probePaymentCandidate(
        probeClient: OkHttpClient,
        httpUrl: okhttp3.HttpUrl,
        base: String,
        acceptHtmlPage: Boolean,
        postBody: okhttp3.RequestBody? = null,
        vehicles: List<FleetVehicle> = emptyList(),
        periodMonths: Int? = null,
        formResolutionDepth: Int = 2,
        refererUrl: String? = null,
        csrfToken: String? = null,
        expectedMonthlyTotal: Double? = null,
        cancellationJob: kotlinx.coroutines.Job? = null,
        outBlockedPath: java.util.concurrent.atomic.AtomicReference<String?>? = null,
        outMonthlyMismatch: java.util.concurrent.atomic.AtomicBoolean? = null
    ): String? = runCatching {
        val baseHost = base.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: ""
        fun passesYearlyAmountCheck(candidateUrl: String, meta: InvoiceMeta = InvoiceMeta()): Boolean {
            if (isLikelyMonthlyInvoiceMismatch(
                    periodMonths = periodMonths,
                    expectedMonthlyTotal = expectedMonthlyTotal,
                    detectedAmount = meta.amount,
                    detectedMonths = meta.months,
                    detectedPeriodText = meta.periodText
                )
            ) {
                outMonthlyMismatch?.set(true)
                return false
            }
            val shouldInspectRemote = (periodMonths ?: 1) >= 12 &&
                expectedMonthlyTotal != null &&
                expectedMonthlyTotal > 0.0 &&
                meta.amount == null &&
                meta.months == null &&
                isExternalGatewayUrl(candidateUrl, base)
            if (shouldInspectRemote && inspectExternalCheckoutMonthlyMismatch(
                    apiClient = probeClient,
                    checkoutUrl = candidateUrl,
                    periodMonths = periodMonths,
                    expectedMonthlyTotal = expectedMonthlyTotal,
                    cancellationJob = cancellationJob
                )
            ) {
                outMonthlyMismatch?.set(true)
                return false
            }
            return true
        }

        var currentUrl = httpUrl
        var currentBody = postBody
        for (hop in 0 until 5) {
            if (isNonBillingPortalUrl(currentUrl.toString(), base)) {
                return@runCatching null
            }
            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("Accept", "application/json, text/html")
            if (!refererUrl.isNullOrBlank() && hop == 0) {
                reqBuilder.header("Referer", refererUrl)
            }
            if (!csrfToken.isNullOrBlank() && hop == 0) {
                reqBuilder.header("X-CSRF-TOKEN", csrfToken)
            }
            if (currentBody != null) {
                reqBuilder.post(currentBody)
            } else {
                reqBuilder.get()
            }
            executeCallWithCancellation(probeClient, reqBuilder.build(), cancellationJob) { response ->
                if (response.code == 404 && hop == 0 && baseHost.isNotBlank()) {
                    val rel = currentUrl.encodedPath.trimStart('/')
                    if (rel.isNotBlank()) markUnsupportedApiPath(baseHost, rel)
                    return@runCatching null
                }
                if (response.code in 300..399) {
                    val location = response.header("Location")
                    val normalized = normalizePaymentUrl(location, base)
                    if (normalized == null || isNonBillingPortalUrl(normalized, base)) {
                        val locStr = location.orEmpty()
                        val resolvedLoc = currentUrl.resolve(locStr)?.toString()
                            ?: if (locStr.startsWith("/")) "$base$locStr" else locStr
                        val locPath = resolvedLoc.toHttpUrlOrNull()?.encodedPath?.lowercase(Locale.US)?.trimEnd('/').orEmpty()
                        if (locPath == "/objects" || locPath.startsWith("/objects/") || locPath == "/admin") {
                            outBlockedPath?.compareAndSet(null, locPath)
                        }
                        return@runCatching null
                    }
                    val nextHttpUrl = normalized.toHttpUrlOrNull() ?: return@runCatching normalized
                    val targetHost = nextHttpUrl.host.lowercase(Locale.US).removePrefix("www.")
                    // External payment gateway (e.g., PayStation / SSLCommerz / bKash) -> validate & return!
                    if (baseHost.isNotBlank() && targetHost != baseHost && !targetHost.endsWith(".$baseHost")) {
                        return@runCatching if (passesYearlyAmountCheck(normalized)) normalized else null
                    }
                    currentUrl = nextHttpUrl
                    currentBody = null
                    return@executeCallWithCancellation
                }
                if (response.code == 405 && currentBody != null) {
                    // Abort POST so submitBillingForm falls back to GET with full encoded form fields
                    return@runCatching null
                }
                if (!response.isSuccessful) {
                    return@runCatching null
                }
                val raw = response.body?.string()?.trim().orEmpty()
                if (raw.isBlank()) return@runCatching null

                if (raw.startsWith("{") || raw.startsWith("[")) {
                    val parsed = runCatching { JSONTokener(raw).nextValue() }.getOrNull()
                    val candidate = extractPaymentUrlFromJson(parsed, base)
                        ?: extractExternalGatewayFromHtml(raw, base)
                        ?: return@runCatching null
                    val meta = extractInvoiceMetadataFromJson(parsed)
                    return@runCatching if (passesYearlyAmountCheck(candidate, meta)) candidate else null
                }
                if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
                    normalizePaymentUrl(raw.lineSequence().firstOrNull()?.trim(), base)?.let { candidate ->
                        return@runCatching if (passesYearlyAmountCheck(candidate)) candidate else null
                    }
                }

                val lower = raw.lowercase(Locale.US)
                val looksHtml = lower.contains("<html") || lower.contains("<!doctype") || lower.contains("<form") || lower.contains("<script")
                val hasLoginAction = lower.contains("authentication/store") ||
                    ((lower.contains("name=\"password\"") || lower.contains("type=\"password\"")) &&
                        (lower.contains("name=\"login\"") || lower.contains("<title>login")))
                val looksLikeLoginOrError = hasLoginAction ||
                    lower.contains("404 not found") ||
                    lower.contains("page not found") ||
                    lower.contains("could not be found") ||
                    lower.contains("page you are looking for") ||
                    lower.contains("whoops, looks like something went wrong")
                if (looksHtml && !looksLikeLoginOrError && !isNonBillingPortalUrl(currentUrl.toString(), base)) {
                    if (baseHost.isNotBlank()) {
                        capturePlanIdsFromBillingHtml(raw, baseHost)
                    }
                    val isYearProbe = (periodMonths ?: 1) >= 12
                    val probePlanId = discoveredPlanIdsByHost["$baseHost|${if (isYearProbe) "1y" else "1m"}"]
                    val forms = if (formResolutionDepth > 0) {
                        BillingFormParser.extractBillingFormSubmissions(
                            html = raw,
                            pageUrl = currentUrl.toString(),
                            baseGatewayUrl = base,
                            vehicles = vehicles,
                            periodMonths = periodMonths,
                            serverPlanId = probePlanId
                        )
                    } else {
                        emptyList()
                    }
                    if (forms.isNotEmpty()) {
                        for (form in forms.take(3)) {
                            if (isNonBillingPortalUrl(form.actionUrl, base)) continue
                            val formMismatchRef = java.util.concurrent.atomic.AtomicBoolean(false)
                            val submitted = submitBillingForm(
                                probeClient = probeClient,
                                form = form,
                                base = base,
                                refererUrl = currentUrl.toString(),
                                vehicles = vehicles,
                                periodMonths = periodMonths,
                                nextDepth = formResolutionDepth - 1,
                                allowHtmlPageFallback = acceptHtmlPage,
                                expectedMonthlyTotal = expectedMonthlyTotal,
                                outMonthlyMismatch = formMismatchRef
                            )
                            if (formMismatchRef.get()) {
                                outMonthlyMismatch?.set(true)
                            }
                            if (!submitted.isNullOrBlank() && !isNonBillingPortalUrl(submitted, base)) {
                                return@runCatching submitted
                            }
                        }
                    }
                    extractExternalGatewayFromHtml(raw, base)?.let { ext ->
                        if (!isNonBillingPortalUrl(ext, base) && passesYearlyAmountCheck(ext)) return@runCatching ext
                    }
                    if (formResolutionDepth > 0) {
                        extractBestPortalCheckoutLinkFromHtml(
                            html = raw,
                            pageUrl = currentUrl.toString(),
                            base = base,
                            vehicles = vehicles,
                            periodMonths = periodMonths
                        )?.let { checkoutHref ->
                            val parameterized = appendPaymentParams(checkoutHref, base, vehicles, periodMonths)
                            val linkHttp = parameterized.toHttpUrlOrNull()
                            if (linkHttp != null &&
                                !isNonBillingPortalUrl(parameterized, base) &&
                                linkHttp.encodedPath != currentUrl.encodedPath
                            ) {
                                val followed = probePaymentCandidate(
                                    probeClient = probeClient,
                                    httpUrl = linkHttp,
                                    base = base,
                                    acceptHtmlPage = acceptHtmlPage,
                                    vehicles = vehicles,
                                    periodMonths = periodMonths,
                                    formResolutionDepth = (formResolutionDepth - 1).coerceAtLeast(0),
                                    refererUrl = currentUrl.toString(),
                                    expectedMonthlyTotal = expectedMonthlyTotal,
                                    cancellationJob = cancellationJob,
                                    outMonthlyMismatch = outMonthlyMismatch
                                )
                                if (!followed.isNullOrBlank() && !isNonBillingPortalUrl(followed, base)) {
                                    return@runCatching followed
                                }
                            }
                        }
                    }
                    if (acceptHtmlPage && isActionableBillingHtml(raw, base)) {
                        return@runCatching currentUrl.toString()
                    }
                }
                return@runCatching null
            }
        }
        null
    }.getOrNull()

    private fun submitBillingForm(
        probeClient: OkHttpClient,
        form: BillingFormSubmission,
        base: String,
        refererUrl: String,
        vehicles: List<FleetVehicle> = emptyList(),
        periodMonths: Int? = null,
        nextDepth: Int = 1,
        allowHtmlPageFallback: Boolean = true,
        expectedMonthlyTotal: Double? = null,
        outMonthlyMismatch: java.util.concurrent.atomic.AtomicBoolean? = null
    ): String? {
        if (isNonBillingPortalUrl(form.actionUrl, base)) return null
        val actionHttp = form.actionUrl.toHttpUrlOrNull() ?: return null
        val getUrl = actionHttp.newBuilder().apply {
            form.fields.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        val actionIsCheckout = actionHttp.encodedPath.contains("checkout", ignoreCase = true) ||
            actionHttp.encodedPath.contains("paystation", ignoreCase = true) ||
            actionHttp.encodedPath.contains("global", ignoreCase = true)
        val allowCheckoutHtml = actionIsCheckout && allowHtmlPageFallback

        if (!form.method.equals("POST", ignoreCase = true)) {
            return probePaymentCandidate(
                probeClient = probeClient,
                httpUrl = getUrl,
                base = base,
                acceptHtmlPage = allowCheckoutHtml,
                postBody = null,
                vehicles = vehicles,
                periodMonths = periodMonths,
                formResolutionDepth = nextDepth.coerceAtLeast(0),
                refererUrl = refererUrl,
                csrfToken = form.csrfToken,
                expectedMonthlyTotal = expectedMonthlyTotal,
                outMonthlyMismatch = outMonthlyMismatch
            )
        }

        val postBody = FormBody.Builder().apply {
            form.fields.forEach { (k, v) -> add(k, v) }
        }.build()
        return probePaymentCandidate(
            probeClient = probeClient,
            httpUrl = actionHttp,
            base = base,
            acceptHtmlPage = allowCheckoutHtml,
            postBody = postBody,
            vehicles = vehicles,
            periodMonths = periodMonths,
            formResolutionDepth = nextDepth.coerceAtLeast(0),
            refererUrl = refererUrl,
            csrfToken = form.csrfToken,
            expectedMonthlyTotal = expectedMonthlyTotal,
            outMonthlyMismatch = outMonthlyMismatch
        ) ?: probePaymentCandidate(
            probeClient = probeClient,
            httpUrl = getUrl,
            base = base,
            acceptHtmlPage = allowCheckoutHtml,
            postBody = null,
            vehicles = vehicles,
            periodMonths = periodMonths,
            formResolutionDepth = nextDepth.coerceAtLeast(0),
            refererUrl = refererUrl,
            csrfToken = form.csrfToken,
            expectedMonthlyTotal = expectedMonthlyTotal,
            outMonthlyMismatch = outMonthlyMismatch
        )
    }

    internal fun extractBestPortalCheckoutLinkFromHtml(
        html: String,
        pageUrl: String,
        base: String,
        vehicles: List<FleetVehicle> = emptyList(),
        periodMonths: Int? = null
    ): String? {
        val tagRegex = Regex(
            """<(?:a|button|li|div|span)\b([^>]*)>(.*?)</(?:a|button|li|div|span)>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val urlAttrRegex = Regex(
            """\b(?:data-url|data-href|data-link|href|action)\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        val onclickUrlRegex = Regex(
            """\bonclick\s*=\s*["'][^"']*?(https?://[^"'\s)]+|/[a-zA-Z0-9_/\-.?=&%]+)[^"']*["']""",
            RegexOption.IGNORE_CASE
        )
        val wantYear = (periodMonths ?: 1) >= 12
        var bestScore = 0
        var bestResolved: String? = null

        fun scoreCandidate(rawTarget: String, contextText: String) {
            if (rawTarget.isBlank() || rawTarget.startsWith("#") || rawTarget.startsWith("javascript:", true)) return
            val resolved = pageUrl.toHttpUrlOrNull()?.resolve(rawTarget)?.toString()
                ?: normalizePaymentUrl(rawTarget, base)
                ?: return
            if (isNonBillingPortalUrl(resolved, base)) return
            val targetLower = resolved.lowercase(Locale.US)
            val ctxLower = contextText.replace(Regex("<[^>]+>"), " ").lowercase(Locale.US)
            val combined = "$targetLower $ctxLower"

            val looksBilling = targetLower.contains("paystation") ||
                targetLower.contains("payments/checkout") ||
                targetLower.contains("payments/subscriptions") ||
                targetLower.contains("device_plans") ||
                targetLower.contains("/subscriptions") ||
                targetLower.contains("/billing") ||
                targetLower.contains("global-track") ||
                targetLower.contains("global_track") ||
                targetLower.contains("sslcommerz") ||
                targetLower.contains("bkash") ||
                combined.contains("pay bill") ||
                combined.contains("pay now") ||
                combined.contains("topup") ||
                combined.contains("top-up") ||
                combined.contains("recharge") ||
                combined.contains("renew") ||
                combined.contains("subscription")
            if (!looksBilling) return

            var score = 10
            if (targetLower.contains("paystation") || combined.contains("global track security")) score += 160
            if (targetLower.contains("payments/checkout")) score += 120
            if (targetLower.contains("payments/subscriptions") || targetLower.contains("device_plans")) score += 60
            if (wantYear) {
                if (combined.contains("12") || combined.contains("year") || combined.contains("annual") || combined.contains("20%")) score += 70
                if (combined.contains("1 month") || combined.contains("monthly")) score -= 35
            } else {
                if (combined.contains("1 month") || combined.contains("monthly") || combined.contains("1m")) score += 50
                if (combined.contains("12 month") || combined.contains("yearly") || combined.contains("annual")) score -= 35
            }
            if (vehicles.size == 1 && combined.contains(vehicles.first().id.toString())) score += 40
            if (score > bestScore) {
                bestScore = score
                bestResolved = resolved
            }
        }

        for (m in tagRegex.findAll(html)) {
            val attrs = m.groupValues[1]
            val inner = m.groupValues[2]
            val ctx = "$attrs $inner"
            for (u in urlAttrRegex.findAll(attrs)) {
                scoreCandidate(u.groupValues[1].trim(), ctx)
            }
            for (o in onclickUrlRegex.findAll(attrs)) {
                scoreCandidate(o.groupValues[1].trim(), ctx)
            }
        }
        if (bestResolved == null) {
            val attrRegex = Regex(
                """(?:href|data-url|data-href|action)\s*=\s*["']([^"']*(?:payments/checkout|payments/subscriptions|device_plans|subscriptions|billing|paystation|global[-_]?track[-_]?security)[^"']*)["']""",
                RegexOption.IGNORE_CASE
            )
            for (m in attrRegex.findAll(html)) {
                scoreCandidate(m.groupValues[1].trim(), "")
            }
        }
        return bestResolved
    }

    private fun extractExternalGatewayFromHtml(html: String, base: String): String? {
        val unescaped = html
            .replace("\\u002F", "/", ignoreCase = true)
            .replace("\\/", "/")
            .replace("&amp;", "&")
        val gatewayPattern = Regex(
            """https?://[^\s"'<>\\]*(?:paystation|sslcommerz|bkash|nagad|aamarpay|shurjopay|uddoktapay|stripe\.com|paypal\.com)[^\s"'<>\\]*""",
            RegexOption.IGNORE_CASE
        )
        gatewayPattern.find(unescaped)?.value?.trimEnd(',', ';', ')', '"', '\'', '\\')?.let { match ->
            normalizePaymentUrl(match, base)?.let { return it }
        }
        val metaRefresh = Regex("""http-equiv=["']refresh["'][^>]*content=["'][^"']*url=([^"';\s>]+)""", RegexOption.IGNORE_CASE)
            .find(unescaped)?.groupValues?.getOrNull(1)
        normalizePaymentUrl(metaRefresh, base)?.let { return it }
        val jsRedirect = Regex("""(?:window\.location(?:\.href)?|location\.replace)\s*(?:=|\()\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(unescaped)?.groupValues?.getOrNull(1)
        normalizePaymentUrl(jsRedirect, base)?.let { target ->
            val lower = target.lowercase(Locale.US)
            if (lower.contains("pay") || lower.contains("checkout") || lower.contains("gateway") || lower.contains("bill")) {
                return target
            }
        }
        return null
    }

    private fun extractPaymentUrlFromObject(obj: JSONObject): String? {
        for (key in PAYMENT_URL_PRIORITY_KEYS) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.optString(key).trim()
            if (value.isNotBlank() && !value.equals("null", ignoreCase = true)) {
                return value
            }
        }
        return null
    }

    private fun firstFlexibleDouble(obj: JSONObject, vararg keys: String): Double? {
        for (key in keys) {
            val parsed = optFlexibleDouble(obj, key)
            if (parsed != null) return parsed
        }
        return null
    }

    private fun optFlexibleDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val raw = obj.opt(key)
        return when (raw) {
            is Number -> raw.toDouble().takeIf { !it.isNaN() && !it.isInfinite() }
            is String -> parseDistanceStringKm(raw)
            else -> null
        }
    }

    private fun extractErrorMessage(json: JSONObject): String? {
        for (k in listOf("message", "msg", "error", "detail", "error_description", "reason")) {
            val valStr = json.optString(k).takeIf { it.isNotBlank() && it != "null" }
            if (valStr != null) return valStr
        }
        val errorsArr = json.optJSONArray("errors")
        if (errorsArr != null && errorsArr.length() > 0) {
            val first = errorsArr.optString(0).takeIf { it.isNotBlank() && it != "null" }
            if (first != null) return first
        }
        val errorsObj = json.optJSONObject("errors")
        if (errorsObj != null) {
            val keys = errorsObj.keys()
            if (keys.hasNext()) {
                val firstKey = keys.next()
                val arr = errorsObj.optJSONArray(firstKey)
                if (arr != null && arr.length() > 0) {
                    return arr.optString(0)
                }
                return errorsObj.optString(firstKey)
            }
        }
        val errorsStr = (json.opt("errors") as? String)?.takeIf { it.isNotBlank() && it != "null" }
        if (errorsStr != null) return errorsStr
        val warningsArr = json.optJSONArray("warnings")
        if (warningsArr != null && warningsArr.length() > 0) {
            val firstWarn = warningsArr.optString(0).takeIf { it.isNotBlank() && it != "null" }
            if (firstWarn != null) return firstWarn
        }
        return null
    }

    companion object {
        const val TRACCAR_TOKEN_PREFIX = "traccar_session:"
        const val GPSSERVER_TOKEN_PREFIX = "gpsserver_session:"
        const val WEB_COOKIE_SESSION_PREFIX = "web_cookie_session:"
        const val CUSTOM_ENDPOINT_PREFIX = "custom_endpoint:"
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        private val COORD_ONLY_REGEX = Regex(
            """^(?:lat(?:itude)?\s*[:=]?\s*)?-?\d+(?:\.\d+)?(?:\s*°\s*[NS])?\s*[,;\s]\s*(?:lon(?:g|gitude)?\s*[:=]?\s*|lng\s*[:=]?\s*)?-?\d+(?:\.\d+)?(?:\s*°\s*[EW])?$""",
            RegexOption.IGNORE_CASE
        )
        private val INLINE_COORD_PAIR_REGEX = Regex("""-?\d{1,3}\.\d{3,}\s*,\s*-?\d{1,3}\.\d{3,}""")
        private val PLUS_CODE_ONLY_REGEX = Regex(
            """^[23456789CFGHJMPQRVWX]{2,8}\+[23456789CFGHJMPQRVWX]{2,4}$""",
            RegexOption.IGNORE_CASE
        )
        private val LEADING_PLUS_CODE_REGEX = Regex(
            """^(?:[23456789CFGHJMPQRVWX]{2,8}\+[23456789CFGHJMPQRVWX]{2,4})(?:\s*,\s*|\s+)""",
            RegexOption.IGNORE_CASE
        )
        private val NUMBER_REGEX = Regex("""-?\d+(?:,\d{3})*(?:\.\d+)?""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val INVALID_ADDRESS_PLACEHOLDERS = setOf(
            "-", "--", "---", "—", "null", "undefined", "n/a", "na", "unknown", "none", "0",
            "location unavailable", "address unavailable", "unknown location", "লোকেশন পাওয়া যায়নি",
            "loading", "loading...", "resolving..."
        )

        @Volatile
        private var sharedHttpCacheDir: java.io.File? = null

        fun configureHttpCache(cacheDir: java.io.File?) {
            if (cacheDir != null) {
                sharedHttpCacheDir = cacheDir
            }
        }

        private val PLAYBACK_DATE_PATTERNS = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "dd-MM-yyyy HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss",
            "dd MMM yyyy HH:mm:ss",
            "dd MMM yyyy h:mm:ss a",
            "yyyy-MM-dd h:mm:ss a",
            "HH:mm:ss",
            "h:mm:ss a"
        )

        private val EXPIRY_DATE_PATTERNS = listOf("yyyy-MM-dd", "dd-MM-yyyy", "yyyy/MM/dd")

        private val threadLocalFormatters = object : ThreadLocal<MutableMap<String, java.text.SimpleDateFormat>>() {
            override fun initialValue(): MutableMap<String, java.text.SimpleDateFormat> = HashMap()
        }

        internal fun getThreadLocalDateFormat(pattern: String): java.text.SimpleDateFormat {
            val map = threadLocalFormatters.get() ?: HashMap<String, java.text.SimpleDateFormat>().also {
                threadLocalFormatters.set(it)
            }
            return map.getOrPut(pattern) {
                java.text.SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
            }
        }

        internal fun parseTimestampCached(raw: String): Long? {
            val clean = raw.trim().replace(",", " ").replace(WHITESPACE_REGEX, " ")
            if (clean.isBlank()) return null
            for (p in PLAYBACK_DATE_PATTERNS) {
                val parsed = runCatching { getThreadLocalDateFormat(p).parse(clean) }.getOrNull()
                if (parsed != null) return parsed.time
            }
            return null
        }

        fun isValidAddressString(raw: String?): Boolean {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isBlank()) return false
            val lower = trimmed.lowercase(Locale.US)
            if (lower in setOf("-", "--", "---", "—", "null", "undefined", "n/a", "na", "unknown", "none", "0")) {
                return false
            }
            if (trimmed.all { it == '-' || it == '—' || it == '.' || it.isWhitespace() }) {
                return false
            }
            return true
        }

        fun isCoordinateOnlyAddress(address: String): Boolean {
            return COORD_ONLY_REGEX.matches(address.trim())
        }

        fun isCodeOnlyAddress(address: String): Boolean {
            val trimmed = address.trim()
            if (trimmed.isBlank()) return true
            if (isCoordinateOnlyAddress(trimmed)) return true
            if (PLUS_CODE_ONLY_REGEX.matches(trimmed)) return true
            if (INLINE_COORD_PAIR_REGEX.matches(trimmed)) return true
            if (trimmed.all { it.isDigit() || it.isWhitespace() || it in ".,-+°:;()/" }) return true
            return false
        }

        /**
         * Strips Google Plus Codes, coordinate tokens, and code-only strings so vehicle locations
         * always render human-readable road, neighborhood/village, upazila, and district details.
         */
        fun sanitizeAddressForDisplay(rawAddress: String?): String? {
            var working = rawAddress?.trim()?.replace(WHITESPACE_REGEX, " ").orEmpty()
            if (!isValidAddressString(working)) return null
            if (working.lowercase(Locale.US) in INVALID_ADDRESS_PLACEHOLDERS) return null
            if (isCodeOnlyAddress(working)) return null

            working = working.replace(LEADING_PLUS_CODE_REGEX, "").trim()
            val cleanedParts = working.split(',')
                .map { seg ->
                    seg.trim()
                        .replace(LEADING_PLUS_CODE_REGEX, "")
                        .replace(INLINE_COORD_PAIR_REGEX, "")
                        .trim()
                }
                .filter { part ->
                    part.isNotBlank() &&
                        !isCodeOnlyAddress(part) &&
                        part.lowercase(Locale.US) !in INVALID_ADDRESS_PLACEHOLDERS
                }

            val joined = cleanedParts.joinToString(", ").replace(WHITESPACE_REGEX, " ").trim()
            if (joined.isBlank()) return null
            if (joined.lowercase(Locale.US) in INVALID_ADDRESS_PLACEHOLDERS) return null
            if (isCodeOnlyAddress(joined)) return null
            return joined
        }

        fun parseDistanceStringKm(raw: String?): Double? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            val match = NUMBER_REGEX.find(trimmed) ?: return null
            val number = match.value.replace(",", "").toDoubleOrNull() ?: return null
            val lower = trimmed.lowercase(Locale.US)
            return when {
                lower.contains("km") -> number
                lower.contains("mi") -> number * 1.60934
                Regex("""\b\d+(?:\.\d+)?\s*m\b""").containsMatchIn(lower) -> number / 1000.0
                else -> number
            }
        }

        fun parseDurationLabelToMillis(raw: String?): Long {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isBlank()) return 0L
            var totalSeconds = 0L
            val tokenRegex = Regex("""(\d+)\s*(d|day|days|h|hr|hrs|hour|hours|m|min|mins|minute|minutes|s|sec|secs|second|seconds)""", RegexOption.IGNORE_CASE)
            var matched = false
            for (m in tokenRegex.findAll(trimmed)) {
                val n = m.groupValues[1].toLongOrNull() ?: continue
                matched = true
                when (m.groupValues[2].lowercase(Locale.US).first()) {
                    'd' -> totalSeconds += n * 86_400L
                    'h' -> totalSeconds += n * 3_600L
                    'm' -> totalSeconds += n * 60L
                    's' -> totalSeconds += n
                }
            }
            if (matched) return totalSeconds * 1000L
            val colonParts = trimmed.split(':').mapNotNull { it.trim().toLongOrNull() }
            if (colonParts.size == 3) {
                return (colonParts[0] * 3600L + colonParts[1] * 60L + colonParts[2]) * 1000L
            }
            if (colonParts.size == 2) {
                return (colonParts[0] * 60L + colonParts[1]) * 1000L
            }
            return 0L
        }

        fun formatDurationHourMin(millis: Long): String {
            if (millis <= 0L) return "0m"
            val totalSeconds = millis / 1000L
            val hours = totalSeconds / 3600L
            val mins = (totalSeconds % 3600L) / 60L
            val secs = totalSeconds % 60L
            return when {
                hours > 0 -> "${hours}h ${mins}m"
                mins > 0 -> "${mins}m"
                else -> "${secs}s"
            }
        }

        fun formatDurationCompactStatic(millis: Long): String {
            val totalSec = (millis / 1000L).coerceAtLeast(0L)
            if (totalSec <= 0L) return "0m"
            val hours = totalSec / 3600L
            val mins = (totalSec % 3600L) / 60L
            val secs = totalSec % 60L
            return when {
                hours > 0 -> String.format(Locale.US, "%dh %02dm %02ds", hours, mins, secs)
                mins > 0 -> String.format(Locale.US, "%dm %02ds", mins, secs)
                else -> "${secs}s"
            }
        }

        fun computePlaybackEngineHoursMillis(summary: VehiclePlaybackSummary): Long {
            val serverMoveMs = parseDurationLabelToMillis(summary.moveDuration)
            val serverIdleMs = parseDurationLabelToMillis(summary.idleDuration)
            var rawDriveMs = 0L
            var rawIdleMs = 0L
            var rawAccOnMs = 0L
            val points = summary.points
            if (points.size >= 2) {
                val timestamps = points.map { parseTimestampCached(it.time) }
                for (i in 0 until points.lastIndex) {
                    val pt = points[i]
                    val t1 = timestamps[i]
                    val t2 = timestamps[i + 1]
                    val dt = if (t1 != null && t2 != null && t2 > t1) {
                        (t2 - t1).coerceAtMost(30 * 60_000L)
                    } else {
                        10_000L
                    }
                    if (pt.engineOn == true) {
                        rawAccOnMs += dt
                    }
                    when {
                        pt.speedKmh > 4 -> rawDriveMs += dt
                        (pt.speedKmh in 1..4) || (pt.speedKmh <= 1 && pt.engineOn == true) -> rawIdleMs += dt
                    }
                }
            }
            val driveMs = if (serverMoveMs > 0L) serverMoveMs else rawDriveMs
            val idleMs = if (serverIdleMs > 0L) serverIdleMs else rawIdleMs
            val combined = driveMs + idleMs
            return if (combined > 0L) combined else rawAccOnMs
        }

        fun computePlaybackEngineHoursLabel(summary: VehiclePlaybackSummary): String {
            return formatDurationCompactStatic(computePlaybackEngineHoursMillis(summary))
        }

        fun summarizeEngineOnOffCounts(summary: VehiclePlaybackSummary): Pair<Int, Int> {
            val points = summary.points
            if (points.isEmpty()) return 0 to 0
            val timestamps = points.map { parseTimestampCached(it.time) }
            val engineStates = BooleanArray(points.size)
            var lastKnownState = false
            for (i in points.indices) {
                val pt = points[i]
                val resolved = when {
                    pt.engineOn != null -> pt.engineOn
                    pt.speedKmh > 1 -> true
                    else -> lastKnownState && pt.speedKmh > 0
                }
                engineStates[i] = resolved
                lastKnownState = resolved
            }
            var scanIdx = 0
            while (scanIdx < points.size) {
                if (!engineStates[scanIdx]) {
                    var runEnd = scanIdx
                    while (runEnd + 1 < points.size && !engineStates[runEnd + 1]) {
                        runEnd++
                    }
                    val hasExplicitOff = (scanIdx..runEnd).any { points[it].engineOn == false }
                    if (!hasExplicitOff && scanIdx > 0 && runEnd < points.lastIndex) {
                        val tStart = timestamps[scanIdx]
                        val tAfter = timestamps[runEnd + 1]
                        val gap = if (tStart != null && tAfter != null && tAfter >= tStart) tAfter - tStart else Long.MAX_VALUE
                        if (gap < 90_000L) {
                            for (k in scanIdx..runEnd) engineStates[k] = true
                        }
                    }
                    scanIdx = runEnd + 1
                } else {
                    scanIdx++
                }
            }
            var onCount = 0
            var offCount = 0
            var idx = 0
            while (idx < points.size) {
                val isOn = engineStates[idx]
                var endIdx = idx
                while (endIdx + 1 < points.size && engineStates[endIdx + 1] == isOn) {
                    endIdx++
                }
                if (isOn) onCount++ else offCount++
                idx = endIdx + 1
            }
            return onCount to offCount
        }

        fun cleanAndNormalizePlaybackPoints(rawPoints: List<PlaybackPoint>): List<PlaybackPoint> {
            if (rawPoints.isEmpty()) return emptyList()
            val valid = rawPoints.filter { pt ->
                pt.latitude.isFinite() &&
                    pt.longitude.isFinite() &&
                    pt.latitude in -90.0..90.0 &&
                    pt.longitude in -180.0..180.0 &&
                    (abs(pt.latitude) > 0.0001 || abs(pt.longitude) > 0.0001)
            }
            if (valid.size <= 1) return valid

            val timed = valid.mapIndexed { idx, pt ->
                Triple(idx, parseTimestampCached(pt.time), pt)
            }
            val validDateCount = timed.count { (_, ms, _) -> ms != null && ms > 1_000_000_000_000L }
            val ordered = if (validDateCount >= (valid.size * 2) / 3) {
                timed.sortedWith(
                    compareBy<Triple<Int, Long?, PlaybackPoint>> { it.second ?: Long.MAX_VALUE }
                        .thenBy { it.first }
                )
            } else {
                timed
            }

            // 1. Deduplicate identical timestamps / repeated adjacent GPS coordinates
            val deduped = ArrayList<Triple<Long?, PlaybackPoint, Int>>(ordered.size)
            for ((_, ms, pt) in ordered) {
                if (deduped.isEmpty()) {
                    deduped.add(Triple(ms, pt, 1))
                    continue
                }
                val lastIdx = deduped.lastIndex
                val (prevMs, prevPt, prevSameCount) = deduped[lastIdx]
                val sameTime = (ms != null && prevMs != null && ms == prevMs) ||
                    (pt.time.isNotBlank() && pt.time == prevPt.time)
                val dist = haversineMeters(prevPt.latitude, prevPt.longitude, pt.latitude, pt.longitude)
                if (sameTime && dist < 80.0) {
                    val chosen = when {
                        pt.speedKmh > prevPt.speedKmh -> pt
                        pt.engineOn != null && prevPt.engineOn == null -> pt
                        else -> prevPt
                    }
                    deduped[lastIdx] = Triple(prevMs ?: ms, chosen, prevSameCount)
                } else if (dist < 1.5 && pt.speedKmh <= 1 && prevPt.speedKmh <= 1 && pt.engineOn == prevPt.engineOn) {
                    // Preserve start and latest end of a stationary run so stop duration remains accurate
                    if (prevSameCount >= 2) {
                        deduped[lastIdx] = Triple(ms, pt, prevSameCount + 1)
                    } else {
                        deduped.add(Triple(ms, pt, 2))
                    }
                } else {
                    deduped.add(Triple(ms, pt, 1))
                }
            }

            // 2. Remove single-point GPS bounce V-spikes that jump out and immediately snap back
            val pts = deduped.map { it.second }.toMutableList()
            val times = deduped.map { it.first }.toMutableList()
            if (pts.size >= 3) {
                var i = 1
                while (i < pts.lastIndex) {
                    val prev = pts[i - 1]
                    val cur = pts[i]
                    val next = pts[i + 1]
                    val d1 = haversineMeters(prev.latitude, prev.longitude, cur.latitude, cur.longitude)
                    val d2 = haversineMeters(cur.latitude, cur.longitude, next.latitude, next.longitude)
                    val dDirect = haversineMeters(prev.latitude, prev.longitude, next.latitude, next.longitude)
                    val tPrev = times[i - 1]
                    val tCur = times[i]
                    val dtSec = if (tPrev != null && tCur != null && tCur > tPrev) ((tCur - tPrev) / 1000.0).coerceAtLeast(1.0) else null
                    val impliedKmh = if (dtSec != null) (d1 / dtSec) * 3.6 else 0.0
                    val isVSpike = (d1 > 160.0 && d2 > 160.0 && dDirect < 85.0) ||
                        (dtSec != null && impliedKmh > 220.0 && dDirect < d1 * 0.45)
                    if (isVSpike) {
                        pts.removeAt(i)
                        times.removeAt(i)
                    } else {
                        i++
                    }
                }
            }
            return pts
        }

        fun computePathDistanceKm(points: List<PlaybackPoint>): Double {
            if (points.size < 2) return 0.0
            var totalMeters = 0.0
            for (i in 1 until points.size) {
                val p1 = points[i - 1]
                val p2 = points[i]
                totalMeters += haversineMeters(p1.latitude, p1.longitude, p2.latitude, p2.longitude)
            }
            return totalMeters / 1000.0
        }

        private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return r * c
        }

        fun isExpirationDatePast(rawDate: String?, referenceTimeMillis: Long = System.currentTimeMillis()): Boolean {
            val days = computeDaysUntilExpiry(rawDate, referenceTimeMillis) ?: return false
            return days < 0L
        }

        fun computeDaysUntilExpiry(rawDate: String?, referenceTimeMillis: Long = System.currentTimeMillis()): Long? {
            val trimmed = rawDate?.trim().orEmpty()
            if (trimmed.isBlank() || trimmed.startsWith("0000-00-00") || trimmed.equals("never", ignoreCase = true)) {
                return null
            }
            val datePart = trimmed.substringBefore("T").substringBefore(" ").trim()
            val parsedDate = EXPIRY_DATE_PATTERNS.firstNotNullOfOrNull { pattern ->
                runCatching { getThreadLocalDateFormat(pattern).parse(datePart) }.getOrNull()
            } ?: return null
            val dayFmt = getThreadLocalDateFormat("yyyy-MM-dd")
            val normalizedExp = runCatching { dayFmt.parse(dayFmt.format(parsedDate)) }.getOrNull() ?: return null
            val todayDate = runCatching { dayFmt.parse(dayFmt.format(java.util.Date(referenceTimeMillis))) }.getOrNull() ?: return null
            return java.util.concurrent.TimeUnit.MILLISECONDS.toDays(normalizedExp.time - todayDate.time)
        }

        fun isWithinPayBillWindow(
            vehicle: FleetVehicle,
            referenceTimeMillis: Long = System.currentTimeMillis()
        ): Boolean {
            if (vehicle.isExpired) return true
            val daysLeft = computeDaysUntilExpiry(vehicle.expirationDate, referenceTimeMillis) ?: return false
            return daysLeft <= 3L
        }

        fun formatExpiredDateDdMmYyyy(rawDate: String?): String? {
            val trimmed = rawDate?.trim().orEmpty()
            if (trimmed.isBlank() || trimmed.startsWith("0000-00-00") || trimmed.equals("never", ignoreCase = true)) {
                return null
            }
            val datePart = trimmed.substringBefore("T").substringBefore(" ").trim()
            val parsedDate = EXPIRY_DATE_PATTERNS.firstNotNullOfOrNull { pattern ->
                runCatching { getThreadLocalDateFormat(pattern).parse(datePart) }.getOrNull()
            } ?: return null
            return getThreadLocalDateFormat("dd-MM-yyyy").format(parsedDate)
        }

        fun formatExpiredDateDdMmmYyyy(rawDate: String?): String? {
            val trimmed = rawDate?.trim().orEmpty()
            if (trimmed.isBlank() || trimmed.startsWith("0000-00-00") || trimmed.equals("never", ignoreCase = true)) {
                return null
            }
            val datePart = trimmed.substringBefore("T").substringBefore(" ").trim()
            val parsedDate = EXPIRY_DATE_PATTERNS.firstNotNullOfOrNull { pattern ->
                runCatching { getThreadLocalDateFormat(pattern).parse(datePart) }.getOrNull()
            } ?: return null
            return getThreadLocalDateFormat("dd MMM yyyy").format(parsedDate)
        }

        fun computeDueBillMonths(
            rawDate: String?,
            referenceTimeMillis: Long = System.currentTimeMillis()
        ): Long? {
            val daysLeft = computeDaysUntilExpiry(rawDate, referenceTimeMillis) ?: return null
            if (daysLeft >= 0L) return null
            val overdueDays = -daysLeft
            return ((overdueDays - 1L) / 30L) + 1L
        }

        fun formatDueBillLabel(
            rawDate: String?,
            referenceTimeMillis: Long = System.currentTimeMillis()
        ): String? {
            val months = computeDueBillMonths(rawDate, referenceTimeMillis) ?: return null
            return if (months == 1L) "Due bill 1 month" else "Due bill $months months"
        }

        internal val PAYMENT_URL_PRIORITY_KEYS = listOf(
            "payment_url",
            "paymentUrl",
            "payment_link",
            "paymentLink",
            "api_payment_link",
            "api_payment_url",
            "pay_url",
            "payUrl",
            "pay_link",
            "payLink",
            "paystation_url",
            "paystationUrl",
            "payStationUrl",
            "checkout_url",
            "checkoutUrl",
            "invoice_url",
            "invoiceUrl",
            "renew_url",
            "renewUrl",
            "billing_url",
            "billingUrl",
            "subscription_url",
            "subscriptionUrl",
            "payment_gateway_url",
            "paymentGatewayUrl",
            "gateway_url",
            "gatewayUrl",
            "redirect_url",
            "redirectUrl",
            "redirect_to",
            "checkout_link",
            "invoice_link",
            "action_url",
            "payment",
            "target_url",
            "targetUrl",
            "redirect",
            "checkout",
            "gateway"
        )

        internal fun isNonBillingPortalUrl(url: String?, baseGatewayUrl: String): Boolean {
            val trimmed = url?.trim().orEmpty()
            if (trimmed.isBlank()) return true
            val parsed = trimmed.toHttpUrlOrNull() ?: return false
            val baseHost = baseGatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
                .toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.removePrefix("www.") ?: return false
            val urlHost = parsed.host.lowercase(Locale.US).removePrefix("www.")
            if (urlHost != baseHost && !urlHost.endsWith(".$baseHost")) return false
            val path = parsed.encodedPath.lowercase(Locale.US).trimEnd('/')
            return path.isBlank() ||
                path == "/objects" ||
                path.startsWith("/objects/") ||
                path == "/admin" ||
                (path.startsWith("/admin/") && !path.contains("payment") && !path.contains("checkout")) ||
                path == "/login" ||
                path == "/signin" ||
                path == "/logout" ||
                path == "/register" ||
                path == "/dashboard" ||
                path == "/events" ||
                path == "/history" ||
                path == "/reports" ||
                path.startsWith("/authentication") ||
                path.startsWith("/password_reminder") ||
                path.startsWith("/password/remind")
        }

        internal fun normalizePaymentUrl(raw: String?, baseGatewayUrl: String): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isBlank()) return null
            val lower = trimmed.lowercase(Locale.US)
            if (lower in setOf("null", "false", "true", "#", "none", "undefined")) return null
            if (trimmed.any {
                    it == '<' || it == '>' || it == '{' || it == '}' ||
                        it == '\'' || it == '"' || it == '\n' || it == '\r' ||
                        it == '\t' || it == ';' || it == '`' || it.isWhitespace()
                }
            ) {
                return null
            }
            if (lower.contains("window.") || lower.contains("document.") ||
                lower.startsWith("javascript:") || lower.startsWith("data:")
            ) {
                return null
            }
            if (lower.endsWith("/login") || lower.contains("/login?") || lower.endsWith("/signin") || lower.contains("/password/remind")) {
                return null
            }
            val cleanBase = baseGatewayUrl.trim().trimEnd('/').ifBlank { PRIMARY_PORTAL_URL }
            val resolved = when {
                lower.startsWith("http://") || lower.startsWith("https://") -> trimmed
                trimmed.startsWith("//") -> "https:$trimmed"
                trimmed.startsWith("/") -> "$cleanBase$trimmed"
                trimmed.contains("/") -> "$cleanBase/$trimmed"
                else -> null
            } ?: return null
            if (resolved.toHttpUrlOrNull() == null) return null
            if (isNonBillingPortalUrl(resolved, cleanBase)) return null
            return resolved
        }

        internal fun extractPaymentUrlFromJson(
            node: Any?,
            baseGatewayUrl: String,
            parentKey: String = ""
        ): String? {
            when (node) {
                is JSONObject -> {
                    for (key in PAYMENT_URL_PRIORITY_KEYS) {
                        if (node.has(key) && !node.isNull(key)) {
                            val candidate = node.optString(key)
                            normalizePaymentUrl(candidate, baseGatewayUrl)?.let { return it }
                        }
                    }
                    val dataStr = node.opt("data") as? String
                    if (!dataStr.isNullOrBlank()) {
                        normalizePaymentUrl(dataStr, baseGatewayUrl)?.let { return it }
                    }
                    val parentLooksPayment = parentKey.lowercase(Locale.US).let { p ->
                        p.contains("pay") || p.contains("bill") || p.contains("subscri") ||
                            p.contains("renew") || p.contains("invoice") || p.contains("checkout") ||
                            p.contains("gateway")
                    }
                    if (parentLooksPayment) {
                        listOf("url", "link", "href").forEach { genericKey ->
                            if (node.has(genericKey) && !node.isNull(genericKey)) {
                                normalizePaymentUrl(node.optString(genericKey), baseGatewayUrl)?.let { return it }
                            }
                        }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val child = node.opt(key)
                        if (child is String) {
                            val lowerKey = key.lowercase(Locale.US)
                            val lowerVal = child.lowercase(Locale.US)
                            val keyLooksLikeLink = lowerKey in setOf("url", "link", "href", "action") ||
                                lowerKey.contains("url") || lowerKey.contains("link") ||
                                lowerKey.contains("redirect") || lowerKey.contains("checkout")
                            val valLooksGateway = lowerVal.contains("pay") || lowerVal.contains("bill") ||
                                lowerVal.contains("renew") || lowerVal.contains("subscri") ||
                                lowerVal.contains("checkout") || lowerVal.contains("invoice") ||
                                lowerVal.contains("gateway") || lowerVal.contains("paystation") ||
                                lowerVal.contains("sslcommerz") || lowerVal.contains("bkash") ||
                                lowerVal.contains("nagad") || lowerVal.contains("aamarpay") ||
                                lowerVal.contains("uddoktapay") || lowerVal.contains("shurjopay") ||
                                lowerVal.contains("stripe") || lowerVal.contains("paypal")
                            if (keyLooksLikeLink || valLooksGateway) {
                                normalizePaymentUrl(child, baseGatewayUrl)?.let { return it }
                            }
                        } else if (child is JSONObject || child is JSONArray) {
                            extractPaymentUrlFromJson(child, baseGatewayUrl, key)?.let { return it }
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        extractPaymentUrlFromJson(node.opt(i), baseGatewayUrl, parentKey)?.let { return it }
                    }
                }
            }
            return null
        }
    }
}
