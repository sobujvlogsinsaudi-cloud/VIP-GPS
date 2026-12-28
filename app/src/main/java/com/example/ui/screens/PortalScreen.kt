package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.theme.AppIcons
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.PRIMARY_PORTAL_URL
import com.example.data.PortalPreferences
import com.example.data.WebViewStatus
import com.example.data.sanitizePortalTitle
import com.example.ui.WebViewCommand
import com.example.ui.components.WebViewSecurityHelper
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.flow.SharedFlow

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PortalScreen(
    isVisible: Boolean,
    preferences: PortalPreferences,
    status: WebViewStatus,
    isOnline: Boolean,
    commands: SharedFlow<WebViewCommand>,
    isApiAuthenticated: Boolean = true,
    pendingPortalUrl: Pair<Long, String>? = null,
    onConsumePendingPortalUrl: () -> Unit = {},
    pendingAutoLogin: com.example.ui.PortalAutoLoginPayload? = null,
    onConsumePendingAutoLogin: () -> Unit = {},
    onPortalApiHashCaptured: (String, String, String?) -> Unit = { _, _, _ -> },
    onSyncWebUserAgent: (String) -> Unit = {},
    onSignOut: (() -> Unit)? = null,
    onUpdateStatus: ((WebViewStatus) -> WebViewStatus) -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onToggleFullscreen: (Boolean) -> Unit,
    onOpenHome: () -> Unit,
    onSwitchToDeviceGps: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val isBangla = preferences.appLanguage.contains("বাংলা")
    val latestIsApiAuthenticated by rememberUpdatedState(isApiAuthenticated)
    val latestPendingAutoLogin by rememberUpdatedState(pendingAutoLogin)
    val latestOnConsumePendingAutoLogin by rememberUpdatedState(onConsumePendingAutoLogin)
    val latestOnPortalApiHashCaptured by rememberUpdatedState(onPortalApiHashCaptured)
    val latestOnSyncWebUserAgent by rememberUpdatedState(onSyncWebUserAgent)
    var lastEmittedProbeKey by remember { mutableStateOf("") }
    var lastProbeEmitMillis by remember { mutableStateOf(0L) }

    var menuExpanded by remember { mutableStateOf(false) }
    var webViewRecreateKey by remember { mutableIntStateOf(0) }
    var webViewAlive by remember(webViewRecreateKey) { mutableStateOf(true) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var appliedDesktopMode by remember { mutableStateOf<Boolean?>(null) }
    var attemptedAutoLoginSeq by remember { mutableStateOf<Long?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingGeoRequest by remember {
        mutableStateOf<Pair<String, GeolocationPermissions.Callback>?>(null)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileCallback = null
    }

    val geoPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        pendingGeoRequest?.let { (origin, callback) ->
            callback.invoke(origin, granted, false)
        }
        pendingGeoRequest = null
    }

    BackHandler(enabled = isVisible && status.canGoBack && webViewAlive && webViewRef != null) {
        runCatching { webViewRef?.goBack() }
    }

    val webView = remember(webViewRecreateKey) {
        runCatching {
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    setSupportMultipleWindows(true)
                    javaScriptCanOpenWindowsAutomatically = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    loadsImagesAutomatically = true
                    blockNetworkImage = false
                    WebViewSecurityHelper.hardenWebSettings(this, allowGeolocation = true)
                }
                runCatching {
                    val allowCookies = preferences.persistentCookies || !latestIsApiAuthenticated
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(allowCookies)
                    cookieManager.setAcceptThirdPartyCookies(this, allowCookies)
                }

                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        onUpdateStatus { current ->
                            current.copy(
                                currentUrl = url ?: current.currentUrl,
                                isLoading = true,
                                errorMessage = null,
                                canGoBack = view?.canGoBack() ?: false,
                                canGoForward = view?.canGoForward() ?: false
                            )
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        runCatching { CookieManager.getInstance().flush() }
                        val resolvedUrl = url ?: view?.url
                        if (shouldApplyPortalBranding(resolvedUrl, preferences.gatewayUrl)) {
                            view?.evaluateJavascript(VIP_GPS_WEB_BRANDING_JS, null)
                        }
                        val autoLogin = latestPendingAutoLogin
                        if (view != null &&
                            autoLogin != null &&
                            attemptedAutoLoginSeq != autoLogin.requestSeq &&
                            !resolvedUrl.isNullOrBlank() &&
                            isSamePortalOrigin(resolvedUrl, autoLogin.portalUrl)
                        ) {
                            val js = buildPortalAutoLoginJs(autoLogin.identifier, autoLogin.password)
                            view.evaluateJavascript(js) { rawOutcome ->
                                val outcome = decodeJsEvalString(rawOutcome)
                                if (outcome == "FILLED_AND_SUBMITTED" || outcome == "FILLED_CAPTCHA_PRESENT") {
                                    attemptedAutoLoginSeq = autoLogin.requestSeq
                                    latestOnConsumePendingAutoLogin()
                                } else if (outcome == "NO_FORM" && !latestIsApiAuthenticated) {
                                    runPortalSessionProbe(
                                        view = view,
                                        resolvedUrl = resolvedUrl,
                                        onUa = latestOnSyncWebUserAgent,
                                        canEmit = { key ->
                                            val now = System.currentTimeMillis()
                                            if (key == lastEmittedProbeKey && (now - lastProbeEmitMillis) < 5_000L) {
                                                false
                                            } else {
                                                lastEmittedProbeKey = key
                                                lastProbeEmitMillis = now
                                                true
                                            }
                                        },
                                        onCaptured = latestOnPortalApiHashCaptured
                                    )
                                }
                            }
                        } else if (view != null && !resolvedUrl.isNullOrBlank() && !latestIsApiAuthenticated) {
                            runPortalSessionProbe(
                                view = view,
                                resolvedUrl = resolvedUrl,
                                onUa = latestOnSyncWebUserAgent,
                                canEmit = { key ->
                                    val now = System.currentTimeMillis()
                                    if (key == lastEmittedProbeKey && (now - lastProbeEmitMillis) < 5_000L) {
                                        false
                                    } else {
                                        lastEmittedProbeKey = key
                                        lastProbeEmitMillis = now
                                        true
                                    }
                                },
                                onCaptured = latestOnPortalApiHashCaptured
                            )
                        }
                        onUpdateStatus { current ->
                            current.copy(
                                currentUrl = url ?: current.currentUrl,
                                pageTitle = sanitizePortalTitle(view?.title ?: current.pageTitle),
                                isLoading = false,
                                progress = 100,
                                canGoBack = view?.canGoBack() ?: false,
                                canGoForward = view?.canGoForward() ?: false
                            )
                        }
                    }

                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                        super.doUpdateVisitedHistory(view, url, isReload)
                        val resolvedUrl = url ?: view?.url
                        if (view != null && !resolvedUrl.isNullOrBlank() && !latestIsApiAuthenticated) {
                            runPortalSessionProbe(
                                view = view,
                                resolvedUrl = resolvedUrl,
                                onUa = latestOnSyncWebUserAgent,
                                canEmit = { key ->
                                    val now = System.currentTimeMillis()
                                    if (key == lastEmittedProbeKey && (now - lastProbeEmitMillis) < 5_000L) {
                                        false
                                    } else {
                                        lastEmittedProbeKey = key
                                        lastProbeEmitMillis = now
                                        true
                                    }
                                },
                                onCaptured = latestOnPortalApiHashCaptured
                            )
                        }
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        if (request?.isForMainFrame == true) {
                            val description = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                ?: if (isBangla) "সংযোগ ত্রুটি" else "Connection error"
                            onUpdateStatus { current ->
                                current.copy(
                                    isLoading = false,
                                    errorMessage = description
                                )
                            }
                        }
                    }

                    override fun onReceivedSslError(
                        view: WebView?,
                        handler: android.webkit.SslErrorHandler?,
                        error: android.net.http.SslError?
                    ) {
                        handler?.cancel()
                        onUpdateStatus { current ->
                            current.copy(
                                isLoading = false,
                                errorMessage = if (isBangla) {
                                    "এই সার্ভারের SSL সিকিউরিটি সার্টিফিকেট বৈধ নয়। নিরাপদ সংযোগ বা সার্ভার লিংক (http/https) যাচাই করুন।"
                                } else {
                                    "This server's SSL security certificate is invalid. Check the http/https Server Link."
                                }
                            )
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: android.webkit.RenderProcessGoneDetail?
                    ): Boolean {
                        webViewAlive = false
                        if (webViewRef === view) {
                            webViewRef = null
                        }
                        runCatching {
                            view?.stopLoading()
                            view?.removeAllViews()
                            (view?.parent as? ViewGroup)?.removeView(view)
                            view?.destroy()
                        }
                        onUpdateStatus { current ->
                            current.copy(
                                isLoading = false,
                                errorMessage = if (isBangla) "ওয়েব পেজ রিলোড হচ্ছে..." else "Reloading portal view..."
                            )
                        }
                        webViewRecreateKey += 1
                        return true
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val uri = request?.url ?: return false
                        val urlStr = uri.toString()
                        val scheme = uri.scheme?.lowercase() ?: return true
                        if (scheme == "http" || scheme == "https") {
                            return false
                        }
                        if (WebViewSecurityHelper.isBlockedDangerousScheme(scheme)) {
                            return true
                        }
                        if (scheme == "intent") {
                            val handled = runCatching {
                                val parsedIntent = WebViewSecurityHelper.buildSafeExternalIntent(urlStr)
                                    ?: return@runCatching false
                                if (parsedIntent.resolveActivity(context.packageManager) != null) {
                                    context.startActivity(parsedIntent)
                                    true
                                } else {
                                    val fallbackUrl = parsedIntent.getStringExtra("browser_fallback_url")
                                    if (WebViewSecurityHelper.isSafeHttpOrHttpsUrl(fallbackUrl) && fallbackUrl != null) {
                                        view?.loadUrl(fallbackUrl)
                                        true
                                    } else {
                                        false
                                    }
                                }
                            }.getOrDefault(false)
                            if (handled) return true
                        }
                        if (WebViewSecurityHelper.isAllowedExternalScheme(scheme)) {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                                    addCategory(Intent.CATEGORY_BROWSABLE)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        }
                        return true
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?
                    ): Boolean {
                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                        val popupWebView = runCatching {
                            WebView(context).apply {
                                WebViewSecurityHelper.hardenWebSettings(settings, allowGeolocation = false)
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        popupView: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val targetUrl = request?.url?.toString() ?: return true
                                        val scheme = request.url?.scheme?.lowercase().orEmpty()
                                        if (scheme == "http" || scheme == "https") {
                                            if (webViewAlive) {
                                                runCatching { view?.loadUrl(targetUrl) }
                                            }
                                        } else if (!WebViewSecurityHelper.isBlockedDangerousScheme(scheme) &&
                                            WebViewSecurityHelper.isAllowedExternalScheme(scheme)
                                        ) {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, request.url).apply {
                                                        addCategory(Intent.CATEGORY_BROWSABLE)
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                )
                                            }
                                        }
                                        runCatching { popupView?.destroy() }
                                        return true
                                    }

                                    override fun onRenderProcessGone(
                                        popupView: WebView?,
                                        detail: android.webkit.RenderProcessGoneDetail?
                                    ): Boolean {
                                        runCatching { popupView?.destroy() }
                                        return true
                                    }
                                }
                            }
                        }.getOrNull() ?: return false
                        transport.webView = popupWebView
                        resultMsg.sendToTarget()
                        return true
                    }
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onUpdateStatus { current ->
                            current.copy(
                                progress = newProgress,
                                isLoading = newProgress < 100
                            )
                        }
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        if (!title.isNullOrBlank()) {
                            onUpdateStatus { current ->
                                current.copy(pageTitle = sanitizePortalTitle(title))
                            }
                        }
                    }

                    override fun onShowFileChooser(
                        webView: WebView?,
                        filePathCallback: ValueCallback<Array<Uri>>?,
                        fileChooserParams: FileChooserParams?
                    ): Boolean {
                        pendingFileCallback?.onReceiveValue(null)
                        pendingFileCallback = filePathCallback
                        val mimeTypes = fileChooserParams?.acceptTypes
                            ?.filter { it.isNotBlank() }
                            ?.toTypedArray()
                            ?.takeIf { it.isNotEmpty() }
                            ?: arrayOf("*/*")
                        filePickerLauncher.launch(mimeTypes)
                        return true
                    }

                    override fun onGeolocationPermissionsShowPrompt(
                        origin: String?,
                        callback: GeolocationPermissions.Callback?
                    ) {
                        if (origin == null || callback == null) return
                        val originUri = runCatching { Uri.parse(origin) }.getOrNull()
                        val originHost = originUri?.host.orEmpty()
                        val gatewayHost = runCatching { Uri.parse(preferences.gatewayUrl).host.orEmpty() }.getOrNull().orEmpty()
                        val isTrustedOrigin = originUri?.scheme.equals("https", ignoreCase = true) ||
                            (originHost.isNotBlank() && originHost.equals(gatewayHost, ignoreCase = true))
                        if (!isTrustedOrigin) {
                            callback.invoke(origin, false, false)
                            return
                        }
                        val hasFine = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        val hasCoarse = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasFine || hasCoarse) {
                            callback.invoke(origin, true, false)
                        } else {
                            pendingGeoRequest = origin to callback
                            geoPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    }
                }

                setDownloadListener { downloadUrl, userAgent, contentDisposition, mimeType, _ ->
                    val uri = runCatching { Uri.parse(downloadUrl) }.getOrNull() ?: return@setDownloadListener
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    if (scheme != "http" && scheme != "https") {
                        return@setDownloadListener
                    }

                    val guessedName = URLUtil.guessFileName(downloadUrl, contentDisposition, mimeType)
                    val safeName = guessedName.ifBlank { "download.bin" }.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val enqueued = runCatching {
                        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                            ?: throw IllegalStateException("DownloadManager unavailable")
                        val request = DownloadManager.Request(uri).apply {
                            if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
                            val cookies = runCatching { CookieManager.getInstance().getCookie(downloadUrl) }.getOrNull()
                            if (!cookies.isNullOrBlank()) addRequestHeader("Cookie", cookies)
                            if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                            setTitle(safeName)
                            setDescription(if (isBangla) "VIP GPS থেকে ডাউনলোড হচ্ছে" else "Downloading from VIP GPS")
                            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName)
                            setAllowedOverMetered(true)
                            setAllowedOverRoaming(true)
                        }
                        dm.enqueue(request)
                        true
                    }.getOrDefault(false)

                    if (enqueued) {
                        onShowMessage(
                            if (isBangla) "$safeName ডাউনলোড হচ্ছে..." else "Downloading $safeName..."
                        )
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, uri).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        }
                    }
                }

                val initialTarget = pendingPortalUrl?.second?.takeIf { it.isNotBlank() }
                    ?: preferences.activePortalUrl.ifBlank { PRIMARY_PORTAL_URL }
                loadUrl(initialTarget)
            }
        }.getOrNull()
    }

    LaunchedEffect(webView, webViewRecreateKey) {
        appliedDesktopMode = null
        webViewRef = webView
    }

    val defaultUserAgent = remember(context) {
        runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull().orEmpty()
    }

    DisposableEffect(webView) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            pendingGeoRequest = null
            val wasAlive = webViewAlive
            webViewAlive = false
            if (webViewRef === webView) {
                webViewRef = null
            }
            if (wasAlive) {
                runCatching {
                    webView?.apply {
                        stopLoading()
                        loadUrl("about:blank")
                        clearHistory()
                        removeAllViews()
                        (parent as? ViewGroup)?.removeView(this)
                        destroy()
                    }
                }
            }
        }
    }

    LaunchedEffect(webView, preferences.persistentCookies, isApiAuthenticated) {
        val activeWebView = webView ?: return@LaunchedEffect
        if (!webViewAlive) return@LaunchedEffect
        runCatching {
            val allowCookies = preferences.persistentCookies || !isApiAuthenticated
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(allowCookies)
            cm.setAcceptThirdPartyCookies(activeWebView, allowCookies)
        }
    }

    LaunchedEffect(webView, preferences.desktopMode) {
        val activeWebView = webView ?: return@LaunchedEffect
        if (!webViewAlive) return@LaunchedEffect
        runCatching {
            activeWebView.settings.userAgentString = if (preferences.desktopMode) {
                DESKTOP_USER_AGENT
            } else {
                defaultUserAgent.ifBlank { WebSettings.getDefaultUserAgent(context) }
            }
            if (appliedDesktopMode != null && appliedDesktopMode != preferences.desktopMode) {
                activeWebView.reload()
            }
            appliedDesktopMode = preferences.desktopMode
        }
    }

    LaunchedEffect(webView, pendingPortalUrl) {
        val activeWebView = webView ?: return@LaunchedEffect
        if (!webViewAlive) return@LaunchedEffect
        val pending = pendingPortalUrl ?: return@LaunchedEffect
        onUpdateStatus { it.copy(errorMessage = null, isLoading = true) }
        runCatching {
            if (activeWebView.url != pending.second) {
                activeWebView.loadUrl(pending.second)
            }
        }
        onConsumePendingPortalUrl()
    }

    LaunchedEffect(webView, pendingAutoLogin?.requestSeq) {
        val activeWebView = webView ?: return@LaunchedEffect
        val autoLogin = pendingAutoLogin ?: return@LaunchedEffect
        if (!webViewAlive || attemptedAutoLoginSeq == autoLogin.requestSeq) return@LaunchedEffect
        lastEmittedProbeKey = ""
        repeat(4) {
            kotlinx.coroutines.delay(900L)
            if (!webViewAlive || attemptedAutoLoginSeq == autoLogin.requestSeq) return@LaunchedEffect
            val latest = latestPendingAutoLogin ?: return@LaunchedEffect
            if (latest.requestSeq != autoLogin.requestSeq) return@LaunchedEffect
            val curUrl = runCatching { activeWebView.url }.getOrNull().orEmpty()
            if (curUrl.isNotBlank() && isSamePortalOrigin(curUrl, latest.portalUrl)) {
                runCatching {
                    activeWebView.evaluateJavascript(
                        buildPortalAutoLoginJs(latest.identifier, latest.password)
                    ) { rawOutcome ->
                        val outcome = decodeJsEvalString(rawOutcome)
                        if (outcome == "FILLED_AND_SUBMITTED" || outcome == "FILLED_CAPTCHA_PRESENT") {
                            attemptedAutoLoginSeq = latest.requestSeq
                            latestOnConsumePendingAutoLogin()
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(webView, webViewAlive, isVisible, isApiAuthenticated) {
        val activeWebView = webView ?: return@LaunchedEffect
        if (!webViewAlive || !isVisible || isApiAuthenticated) return@LaunchedEffect
        while (webViewAlive && isVisible && !latestIsApiAuthenticated) {
            kotlinx.coroutines.delay(1_200L)
            if (!webViewAlive || !isVisible || latestIsApiAuthenticated) break
            val curUrl = runCatching { activeWebView.url }.getOrNull().orEmpty()
            if (curUrl.isNotBlank() && (curUrl.startsWith("http://") || curUrl.startsWith("https://"))) {
                runCatching {
                    runPortalSessionProbe(
                        view = activeWebView,
                        resolvedUrl = curUrl,
                        onUa = latestOnSyncWebUserAgent,
                        canEmit = { key ->
                            val now = System.currentTimeMillis()
                            if (key == lastEmittedProbeKey && (now - lastProbeEmitMillis) < 5_000L) {
                                false
                            } else {
                                lastEmittedProbeKey = key
                                lastProbeEmitMillis = now
                                true
                            }
                        },
                        onCaptured = latestOnPortalApiHashCaptured
                    )
                }
            }
        }
    }

    LaunchedEffect(webView, commands) {
        val activeWebView = webView ?: return@LaunchedEffect
        commands.collect { command ->
            if (!webViewAlive) return@collect
            runCatching {
                when (command) {
                    is WebViewCommand.LoadUrl -> {
                        onUpdateStatus { it.copy(errorMessage = null, isLoading = true) }
                        activeWebView.loadUrl(command.url)
                    }
                    WebViewCommand.Reload -> {
                        onUpdateStatus { it.copy(errorMessage = null, isLoading = true) }
                        activeWebView.reload()
                    }
                    WebViewCommand.GoBack -> if (activeWebView.canGoBack()) activeWebView.goBack()
                    WebViewCommand.GoForward -> if (activeWebView.canGoForward()) activeWebView.goForward()
                    WebViewCommand.ClearCacheAndCookies -> {
                        activeWebView.clearCache(true)
                        activeWebView.clearHistory()
                        activeWebView.reload()
                    }
                }
            }
        }
    }

    val linkCopiedText = if (isBangla) "পোর্টাল ইউআরএল কপি হয়েছে" else stringResource(R.string.url_copied)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AnimatedVisibility(visible = !preferences.fullscreenPortal) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (status.isSecure) Icons.Filled.Lock else AppIcons.LockOpen,
                            contentDescription = if (isBangla) {
                                if (status.isSecure) "নিরাপদ HTTPS সংযোগ" else "অসুরক্ষিত সংযোগ"
                            } else {
                                stringResource(
                                    if (status.isSecure) R.string.portal_secure_connection
                                    else R.string.portal_unsecure_connection
                                )
                            },
                            tint = if (status.isSecure) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            },
                            modifier = Modifier
                                .padding(start = 8.dp, end = 8.dp)
                                .size(18.dp)
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = status.pageTitle.ifBlank {
                                    if (isBangla) "ওয়েব পোর্টাল" else stringResource(R.string.portal_default_title)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = status.hostLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { if (webViewAlive) runCatching { webView?.goBack() } },
                            enabled = webView != null && webViewAlive && status.canGoBack,
                            modifier = Modifier.testTag("portal_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isBangla) "পিছনে" else stringResource(R.string.portal_back)
                            )
                        }

                        IconButton(
                            onClick = { if (webViewAlive) runCatching { webView?.goForward() } },
                            enabled = webView != null && webViewAlive && status.canGoForward,
                            modifier = Modifier.testTag("portal_forward_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = if (isBangla) "সামনে" else stringResource(R.string.portal_forward)
                            )
                        }

                        IconButton(
                            onClick = {
                                if (webViewAlive) {
                                    webView?.let { activeWebView ->
                                        onUpdateStatus { it.copy(errorMessage = null, isLoading = true) }
                                        runCatching { activeWebView.reload() }
                                    }
                                }
                            },
                            enabled = webView != null && webViewAlive,
                            modifier = Modifier.testTag("portal_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = if (isBangla) "রিফ্রেশ" else stringResource(R.string.portal_refresh)
                            )
                        }

                        IconButton(
                            onClick = {
                                val target = status.currentUrl.ifBlank { PRIMARY_PORTAL_URL }
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(target))
                                    )
                                }
                            },
                            modifier = Modifier.testTag("portal_open_browser_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.OpenInNew,
                                contentDescription = if (isBangla) "ব্রাউজারে খুলুন" else stringResource(R.string.portal_open_external)
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.testTag("portal_more_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = if (isBangla) "আরও অপশন" else stringResource(R.string.portal_more)
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isBangla) "প্রাইমারি পোর্টাল" else stringResource(R.string.portal_home)) },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Home, contentDescription = null)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenHome()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        val desktopLabel = if (isBangla) "ডেস্কটপ মোড" else stringResource(R.string.portal_desktop_mode)
                                        Text(
                                            if (preferences.desktopMode) {
                                                "$desktopLabel ✓"
                                            } else {
                                                desktopLabel
                                            }
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(AppIcons.DesktopWindows, contentDescription = null)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onToggleDesktopMode(!preferences.desktopMode)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBangla) "ফুলস্ক্রিন" else stringResource(R.string.portal_fullscreen_enter)) },
                                    leadingIcon = {
                                        Icon(AppIcons.Fullscreen, contentDescription = null)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onToggleFullscreen(true)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBangla) "ইউআরএল কপি" else stringResource(R.string.portal_copy_url)) },
                                    leadingIcon = {
                                        Icon(AppIcons.ContentCopy, contentDescription = null)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        clipboardManager.setText(AnnotatedString(status.currentUrl))
                                        onShowMessage(linkCopiedText)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBangla) "ব্রাউজারে খুলুন" else stringResource(R.string.portal_open_external)) },
                                    leadingIcon = {
                                        Icon(
                                            AppIcons.OpenInNew,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse(status.currentUrl)
                                                )
                                            )
                                        }
                                    }
                                )
                                if (!isApiAuthenticated && onSignOut != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (isBangla) "অ্যাকাউন্ট / সার্ভার পরিবর্তন" else "Switch Account / Sign Out"
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                AppIcons.Logout,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onSignOut()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (status.isLoading && status.progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { status.progress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    } else if (status.isLoading) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = !isOnline) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isBangla) {
                            "অফলাইন — আপনি ডিভাইস জিপিএস ব্যবহার করে ট্র্যাকিং চালু রাখতে পারেন"
                        } else {
                            stringResource(R.string.portal_offline_banner)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (webView != null && webViewAlive) {
                key(webViewRecreateKey) {
                    AndroidView(
                        factory = { webView },
                        update = { view ->
                            view.visibility = if (isVisible) android.view.View.VISIBLE else android.view.View.GONE
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                PortalErrorOverlay(
                    errorDetail = if (isBangla) {
                        "এই ডিভাইসে অ্যান্ড্রয়েড সিস্টেম ওয়েবভিউ পাওয়া যাচ্ছে না।"
                    } else {
                        "Android System WebView is currently unavailable on this device."
                    },
                    onRetry = { onSwitchToDeviceGps() },
                    onOpenDeviceGps = onSwitchToDeviceGps,
                    isBangla = isBangla
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = webView != null && webViewAlive && status.errorMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                PortalErrorOverlay(
                    errorDetail = status.errorMessage.orEmpty(),
                    onRetry = {
                        if (webViewAlive) {
                            webView?.let { activeWebView ->
                                onUpdateStatus { it.copy(errorMessage = null, isLoading = true) }
                                runCatching { activeWebView.reload() }
                            }
                        } else {
                            webViewRecreateKey += 1
                        }
                    },
                    onOpenDeviceGps = onSwitchToDeviceGps,
                    isBangla = isBangla
                )
            }

            if (preferences.fullscreenPortal) {
                SmallFloatingActionButton(
                    onClick = { onToggleFullscreen(false) },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .testTag("portal_exit_fullscreen_button")
                ) {
                    Icon(
                        imageVector = AppIcons.FullscreenExit,
                        contentDescription = if (isBangla) "ফুলস্ক্রিন থেকে বের হন" else stringResource(R.string.portal_fullscreen_exit)
                    )
                }
            }
        }
    }
}

@Composable
private fun PortalErrorOverlay(
    errorDetail: String,
    onRetry: () -> Unit,
    onOpenDeviceGps: () -> Unit,
    isBangla: Boolean = false
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.widthIn(max = 460.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_banner),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.surfaceContainer
                                    )
                                )
                            )
                    )
                }

                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.tertiaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = if (isBangla) "পোর্টালে সংযোগ করা যাচ্ছে না" else stringResource(R.string.portal_error_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = if (isBangla) {
                            "ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন, অথবা নিচের ডিভাইস জিপিএস ব্যবহার করুন।"
                        } else {
                            stringResource(R.string.portal_error_subtitle)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (errorDetail.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = errorDetail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = onRetry,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("portal_retry_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isBangla) "পোর্টালে আবার চেষ্টা করুন" else stringResource(R.string.portal_retry))
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = onOpenDeviceGps,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("portal_error_gps_button")
                    ) {
                        Icon(AppIcons.MyLocation, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isBangla) "ডিভাইস জিপিএস খুলুন" else stringResource(R.string.portal_switch_to_gps))
                    }
                }
            }
        }
    }
}

internal fun shouldApplyPortalBranding(pageUrl: String?, gatewayUrl: String): Boolean {
    if (pageUrl.isNullOrBlank()) return false
    val parsedPage = runCatching { java.net.URI(pageUrl) }.getOrNull() ?: return false
    val pageHost = parsedPage.host?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotBlank() }
        ?: return false
    val portalHost = runCatching {
        java.net.URI(PRIMARY_PORTAL_URL).host
    }.getOrNull()?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotBlank() }
        ?: "moveongps.com"
    val configuredHost = runCatching {
        java.net.URI(gatewayUrl.ifBlank { PRIMARY_PORTAL_URL }).host
    }.getOrNull()?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotBlank() }
        ?: portalHost
    val isPrimaryPortalHost = pageHost == portalHost || pageHost.endsWith(".$portalHost")
    if (!isPrimaryPortalHost || configuredHost != portalHost) return false

    val fullLower = pageUrl.lowercase()
    val paymentHints = listOf(
        "paystation",
        "payment",
        "pay_bill",
        "paybill",
        "checkout",
        "bkash",
        "nagad",
        "rocket",
        "upay",
        "sslcommerz",
        "aamarpay",
        "shurjopay",
        "stripe",
        "paypal",
        "razorpay",
        "invoice",
        "billing",
        "subscriptions",
        "renew"
    )
    return paymentHints.none { fullLower.contains(it) }
}

private val VIP_GPS_WEB_BRANDING_JS = """
(function() {
  try {
    var hrefLower = (window.location.href || '').toLowerCase();
    if (/(paystation|payment|pay_bill|paybill|checkout|bkash|nagad|rocket|upay|sslcommerz|aamarpay|shurjopay|stripe|paypal|razorpay|invoice|billing)/.test(hrefLower)) {
      return;
    }
    document.title = 'VIP GPS Portal';
    var replaceRegex = /(global\s*track\s*vts|moveon\s*gps|moveongps\.com)/gi;
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null, false);
    var node;
    while ((node = walker.nextNode())) {
      if (node.nodeValue && replaceRegex.test(node.nodeValue)) {
        node.nodeValue = node.nodeValue.replace(replaceRegex, 'VIP GPS');
      }
    }
    var paymentImgRegex = /(pay|bank|card|bkash|nagad|rocket|upay|visa|master|amex|unionpay|nexus|wallet|mfs|gateway|checkout|billing|method)/i;
    function isPaymentLogo(img) {
      var meta = ((img.getAttribute('src') || '') + ' ' + (img.getAttribute('alt') || '') + ' ' + (img.className || '')).toLowerCase();
      if (paymentImgRegex.test(meta)) return true;
      var p = img.closest ? img.closest('[class*="pay"],[id*="pay"],[class*="bank"],[class*="card"],[class*="gateway"],[class*="mfs"],[class*="method"]') : null;
      return !!p;
    }
    var hasLoginForm = document.querySelector('input[type="password"]') !== null;
    if (hasLoginForm) {
      document.documentElement.style.background = '#0E1014';
      document.body.style.backgroundImage = 'none';
      document.body.style.backgroundColor = '#0E1014';
      var imgs = document.querySelectorAll('img');
      imgs.forEach(function(img) {
        if (isPaymentLogo(img)) return;
        var src = (img.getAttribute('src') || '').toLowerCase();
        var alt = (img.getAttribute('alt') || '').toLowerCase();
        if (src.indexOf('logo') !== -1 || src.indexOf('banner') !== -1 || src.indexOf('bg') !== -1 || alt.indexOf('global') !== -1 || alt.indexOf('moveon') !== -1 || img.clientHeight > 140) {
          img.style.display = 'none';
        }
      });
      if (!document.getElementById('vip-gps-portal-banner')) {
        var banner = document.createElement('div');
        banner.id = 'vip-gps-portal-banner';
        banner.style.cssText = 'text-align:center;padding:24px 16px 12px 16px;font-family:sans-serif;color:#ffffff;';
        banner.innerHTML = '<div style="display:inline-block;padding:8px 18px;border-radius:12px;background:linear-gradient(135deg,#E52D27,#B31924);font-weight:800;font-size:24px;letter-spacing:2px;box-shadow:0 6px 20px rgba(229,45,39,0.4);">VIP GPS</div><div style="margin-top:4px;font-size:11px;color:#E2E8F0;letter-spacing:0.6px;font-weight:600;">Global Track Scrutiny</div><div style="margin-top:4px;font-size:12px;color:#00D2B8;letter-spacing:1px;font-weight:600;">ANY VEHICLE • ANY COUNTRY</div>';
        document.body.insertBefore(banner, document.body.firstChild);
      }
    } else {
      var brandImgs = document.querySelectorAll('.navbar-brand img, img[src*="moveon"], img[alt*="moveon"], img[src*="global"], img[alt*="global"]');
      brandImgs.forEach(function(img) {
        if (isPaymentLogo(img)) return;
        var badge = document.createElement('span');
        badge.textContent = 'VIP GPS';
        badge.style.cssText = 'font-weight:800;font-size:16px;color:#E52D27;letter-spacing:1px;padding:2px 8px;';
        if (img.parentNode) img.parentNode.replaceChild(badge, img);
      });
    }
  } catch (e) {}
})();
""".trimIndent()

internal fun isSamePortalOrigin(pageUrl: String, expectedPortalUrl: String): Boolean {
    val pageHost = runCatching { java.net.URI(pageUrl).host?.lowercase()?.removePrefix("www.") }.getOrNull()
        ?.takeIf { it.isNotBlank() } ?: return false
    val expectedHost = runCatching { java.net.URI(expectedPortalUrl).host?.lowercase()?.removePrefix("www.") }.getOrNull()
        ?.takeIf { it.isNotBlank() } ?: return false
    if (pageHost == expectedHost || pageHost.endsWith(".$expectedHost") || expectedHost.endsWith(".$pageHost")) {
        return true
    }
    fun rootDomain(host: String): String {
        val parts = host.split('.').filter { it.isNotBlank() }
        if (parts.size <= 2) return host
        val secondLast = parts[parts.size - 2]
        return if (secondLast in setOf("com", "co", "net", "org", "gov", "edu", "ac") && parts.size >= 3) {
            parts.takeLast(3).joinToString(".")
        } else {
            parts.takeLast(2).joinToString(".")
        }
    }
    return rootDomain(pageHost) == rootDomain(expectedHost)
}

private fun escapeJsString(value: String): String =
    value
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("<", "\\u003C")
        .replace(">", "\\u003E")

private fun buildPortalAutoLoginJs(identifier: String, password: String): String {
    val jsId = escapeJsString(identifier)
    val jsPw = escapeJsString(password)
    return """
(function() {
  try {
    var idVal = '$jsId';
    var pwVal = '$jsPw';
    if (!idVal || !pwVal) return 'NO_FORM';
    var pwInputs = Array.prototype.slice.call(document.querySelectorAll('input[type="password"]'))
      .filter(function(el) { return !el.disabled && (el.offsetParent !== null || el.getBoundingClientRect().height > 0); });
    if (pwInputs.length === 0) return 'NO_FORM';
    var pwInput = pwInputs[0];
    function findUserCandidates(rootEl) {
      return Array.prototype.slice.call(
        rootEl.querySelectorAll('input[type="email"],input[type="text"],input[type="tel"],input:not([type])')
      ).filter(function(el) {
        if (el.disabled || el.readOnly) return false;
        var t = (el.type || '').toLowerCase();
        if (t === 'hidden' || t === 'checkbox' || t === 'radio' || t === 'submit' || t === 'button' || t === 'file') return false;
        var meta = ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '') + ' ' + (el.getAttribute('aria-label') || '')).toLowerCase();
        if (meta.indexOf('captcha') !== -1 || meta.indexOf('search') !== -1 || meta.indexOf('otp') !== -1) return false;
        return el.offsetParent !== null || el.getBoundingClientRect().height > 0;
      });
    }
    var scope = pwInput.form || document;
    var candidates = findUserCandidates(scope);
    if (candidates.length === 0 && scope !== document) {
      scope = document;
      candidates = findUserCandidates(document);
    }
    candidates.sort(function(a, b) {
      function score(el) {
        var m = ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '') + ' ' + (el.autocomplete || '')).toLowerCase();
        return /(email|user|login|account|phone|mobile|uid|id)/.test(m) ? 0 : 1;
      }
      return score(a) - score(b);
    });
    var userInput = candidates.length > 0 ? candidates[0] : null;
    if (!userInput) return 'NO_FORM';

    var nativeSetter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
    function setReactSafe(el, val) {
      el.focus();
      if (nativeSetter) nativeSetter.call(el, val); else el.value = val;
      el.dispatchEvent(new Event('input', { bubbles: true }));
      el.dispatchEvent(new Event('change', { bubbles: true }));
      el.dispatchEvent(new Event('blur', { bubbles: true }));
    }
    setReactSafe(userInput, idVal);
    setReactSafe(pwInput, pwVal);

    var formText = (scope.innerText || '').toLowerCase();
    var hasCaptcha = !!scope.querySelector('img[src*="captcha"],[class*="captcha"],[class*="recaptcha"],[class*="turnstile"],[class*="hcaptcha"]') ||
      (formText.indexOf('captcha') !== -1 && scope.querySelectorAll('input').length >= 3);
    if (hasCaptcha) return 'FILLED_CAPTCHA_PRESENT';

    function findSubmitBtn(rootEl) {
      var btn = rootEl.querySelector('button[type="submit"],input[type="submit"]');
      if (btn) return btn;
      var btns = Array.prototype.slice.call(rootEl.querySelectorAll('button,[role="button"],a.btn,input[type="button"]'));
      for (var i = 0; i < btns.length; i++) {
        var txt = ((btns[i].innerText || btns[i].value || '') + '').toLowerCase();
        if (/(sign\s*in|log\s*in|login|submit|enter|continue|লগইন|প্রবেশ)/.test(txt)) {
          return btns[i];
        }
      }
      return null;
    }
    var submitBtn = findSubmitBtn(scope) || (scope !== document ? findSubmitBtn(document) : null);
    setTimeout(function() {
      try {
        if (submitBtn) {
          submitBtn.click();
        } else if (pwInput.form && typeof pwInput.form.requestSubmit === 'function') {
          pwInput.form.requestSubmit();
        } else if (pwInput.form) {
          pwInput.form.submit();
        } else {
          pwInput.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true }));
          pwInput.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true }));
        }
      } catch (e) {}
    }, 180);
    return 'FILLED_AND_SUBMITTED';
  } catch (e) {
    return 'NO_FORM';
  }
})();
""".trimIndent()
}

private fun extractOriginUrl(rawUrl: String): String? {
    val parsed = runCatching { java.net.URI(rawUrl) }.getOrNull() ?: return null
    val scheme = parsed.scheme ?: return null
    val host = parsed.host ?: return null
    val portPart = if (parsed.port > 0 && !(scheme == "https" && parsed.port == 443) && !(scheme == "http" && parsed.port == 80)) {
        ":${parsed.port}"
    } else ""
    return "$scheme://$host$portPart"
}

private fun collectMergedPortalCookies(url1: String, url2: String): String? {
    val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return null
    val seen = LinkedHashMap<String, String>()
    val urls = linkedSetOf(url1, url2)
    extractOriginUrl(url1)?.let { urls.add(it) }
    extractOriginUrl(url2)?.let { urls.add(it) }
    for (u in urls) {
        val raw = runCatching { cm.getCookie(u) }.getOrNull().orEmpty()
        raw.split(';').forEach { part ->
            val eq = part.indexOf('=')
            if (eq > 0) {
                val k = part.substring(0, eq).trim()
                val v = part.substring(eq + 1).trim()
                if (k.isNotEmpty()) seen[k] = v
            }
        }
    }
    if (seen.isEmpty()) return null
    return seen.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

internal fun decodeJsEvalString(rawResult: String?): String {
    val trimmed = rawResult?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed == "null" || trimmed == "undefined") return ""
    val decoded = runCatching {
        org.json.JSONTokener(trimmed).nextValue() as? String
    }.getOrNull()
    if (decoded != null) return decoded.trim()
    return trimmed.removePrefix("\"").removeSuffix("\"")
        .replace("\\/", "/")
        .replace("\\\"", "\"")
        .replace("\\\\", "\\")
        .trim()
}

private fun runPortalSessionProbe(
    view: WebView,
    resolvedUrl: String,
    onUa: (String) -> Unit,
    canEmit: (String) -> Boolean,
    onCaptured: (String, String, String?) -> Unit
) {
    runCatching {
        view.settings.userAgentString?.takeIf { it.isNotBlank() }?.let(onUa)
    }
    view.evaluateJavascript(START_PORTAL_SESSION_PROBE_JS) { rawResult ->
        val decoded = decodeJsEvalString(rawResult)
        if (decoded.isBlank() ||
            decoded == "ON_LOGIN_PAGE" ||
            decoded == "PENDING" ||
            decoded == "NONE" ||
            decoded.equals("null", ignoreCase = true) ||
            decoded.equals("undefined", ignoreCase = true)
        ) {
            return@evaluateJavascript
        }
        val targetPortal = if (decoded.contains("||")) decoded.substringBefore("||").trim() else resolvedUrl
        val token = if (decoded.contains("||")) decoded.substringAfter("||").trim() else decoded
        if (token.length < 8) return@evaluateJavascript
        val dedupKey = "$targetPortal||$token"
        if (!canEmit(dedupKey)) return@evaluateJavascript
        val mergedCookies = collectMergedPortalCookies(resolvedUrl, targetPortal)
        runCatching {
            view.settings.userAgentString?.takeIf { it.isNotBlank() }?.let(onUa)
        }
        onCaptured(targetPortal, token, mergedCookies)
    }
}

private val START_PORTAL_SESSION_PROBE_JS = """
(function() {
  try {
    function installObserver() {
      if (window.__vipGpsObserverInstalled) return;
      window.__vipGpsObserverInstalled = true;
      function hasGpsObjects(data) {
        if (!data) return false;
        function isVehicleObj(o) {
          if (!o || typeof o !== 'object') return false;
          var p = o.position || o.last_position || o.lastPosition || o.location || o.gps || o.d || o;
          if (Array.isArray(p) && p.length >= 4 && typeof p[2] === 'number' && typeof p[3] === 'number') return true;
          var hasLat = (typeof o.lat === 'number' || typeof o.latitude === 'number' || (p && (typeof p.lat === 'number' || typeof p.latitude === 'number')));
          var hasLng = (typeof o.lng === 'number' || typeof o.lon === 'number' || typeof o.longitude === 'number' || (p && (typeof p.lng === 'number' || typeof p.lon === 'number' || typeof p.longitude === 'number')));
          var hasNamed = !!(o.name || o.title || o.plate_number || o.plate || o.imei || o.device_id || o.object_id);
          return (hasLat && hasLng) || (hasNamed && (o.id !== undefined || o.device_id !== undefined || o.imei !== undefined));
        }
        function inspect(node, depth) {
          if (!node || depth > 4) return false;
          if (Array.isArray(node)) {
            if (node.length === 0) return false;
            for (var i = 0; i < Math.min(node.length, 5); i++) {
              var item = node[i];
              if (item && typeof item === 'object') {
                if (Array.isArray(item.items) && inspect(item.items, depth + 1)) return true;
                if (Array.isArray(item.devices) && inspect(item.devices, depth + 1)) return true;
                if (isVehicleObj(item)) return true;
              }
            }
            return false;
          }
          if (typeof node === 'object') {
            var keys = ['items','devices','data','vehicles','objects','units','trackers','rows','list','result','groups'];
            for (var k = 0; k < keys.length; k++) {
              var c = node[keys[k]];
              if (c && inspect(c, depth + 1)) return true;
            }
            var objKeys = Object.keys(node);
            if (objKeys.length > 0 && objKeys.length <= 2000) {
              var hits = 0;
              for (var j = 0; j < Math.min(objKeys.length, 5); j++) {
                var v = node[objKeys[j]];
                if (isVehicleObj(v)) hits++;
              }
              if (hits > 0) return true;
            }
          }
          return false;
        }
        return inspect(data, 0);
      }
      function recordCandidate(urlStr, methodStr, bodyStr, contentTypeStr, authStr, rawText) {
        try {
          if (!urlStr || !rawText) return;
          var parsedUrl = new URL(urlStr, window.location.href);
          if (parsedUrl.origin !== window.location.origin) return;
          var lowerUrl = parsedUrl.href.toLowerCase();
          if (lowerUrl.indexOf('login') !== -1 || lowerUrl.indexOf('auth') !== -1 || lowerUrl.indexOf('password') !== -1) return;
          var trimmed = rawText.trim();
          if (trimmed.charAt(0) !== '{' && trimmed.charAt(0) !== '[') return;
          var json = JSON.parse(trimmed);
          if (!hasGpsObjects(json)) return;
          var payload = {
            url: parsedUrl.href,
            method: (methodStr || 'GET').toUpperCase(),
            body: typeof bodyStr === 'string' ? bodyStr : '',
            contentType: contentTypeStr || '',
            auth: authStr || ''
          };
          var jsonTxt = JSON.stringify(payload);
          var b64 = btoa(unescape(encodeURIComponent(jsonTxt)));
          window.__vipGpsObservedEndpoint = parsedUrl.origin + '||custom_endpoint:' + b64;
        } catch (e) {}
      }
      if (window.fetch) {
        var origFetch = window.fetch;
        window.fetch = function(input, init) {
          var reqUrl = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
          var reqMethod = (init && init.method) || (input && input.method) || 'GET';
          var reqBody = (init && typeof init.body === 'string') ? init.body : '';
          var reqCt = '';
          var reqAuth = '';
          try {
            var h = (init && init.headers) || (input && input.headers);
            if (h && typeof h.get === 'function') {
              reqCt = h.get('Content-Type') || '';
              reqAuth = h.get('Authorization') || '';
            } else if (h && typeof h === 'object') {
              reqCt = h['Content-Type'] || h['content-type'] || '';
              reqAuth = h['Authorization'] || h['authorization'] || '';
            }
          } catch (e) {}
          return origFetch.apply(this, arguments).then(function(res) {
            try {
              if (res && res.ok && (reqMethod.toUpperCase() === 'GET' || reqMethod.toUpperCase() === 'POST')) {
                res.clone().text().then(function(txt) {
                  recordCandidate(res.url || reqUrl, reqMethod, reqBody, reqCt, reqAuth, txt);
                }).catch(function() {});
              }
            } catch (e) {}
            return res;
          });
        };
      }
      if (window.XMLHttpRequest) {
        var origOpen = XMLHttpRequest.prototype.open;
        var origSetHeader = XMLHttpRequest.prototype.setRequestHeader;
        var origSend = XMLHttpRequest.prototype.send;
        XMLHttpRequest.prototype.open = function(method, url) {
          this.__vipMethod = method || 'GET';
          this.__vipUrl = url || '';
          this.__vipHeaders = {};
          return origOpen.apply(this, arguments);
        };
        XMLHttpRequest.prototype.setRequestHeader = function(k, v) {
          if (this.__vipHeaders && k) this.__vipHeaders[String(k).toLowerCase()] = String(v);
          return origSetHeader.apply(this, arguments);
        };
        XMLHttpRequest.prototype.send = function(body) {
          var xhr = this;
          var bodyStr = (typeof body === 'string') ? body : '';
          this.addEventListener('load', function() {
            try {
              if (xhr.status >= 200 && xhr.status < 300) {
                var hdrs = xhr.__vipHeaders || {};
                recordCandidate(xhr.responseURL || xhr.__vipUrl, xhr.__vipMethod, bodyStr, hdrs['content-type'] || '', hdrs['authorization'] || '', xhr.responseText || '');
              }
            } catch (e) {}
          });
          return origSend.apply(this, arguments);
        };
      }
    }
    installObserver();

    var hasPw = Array.prototype.slice.call(document.querySelectorAll('input[type="password"]'))
      .some(function(el) { return !el.disabled && (el.offsetParent !== null || el.getBoundingClientRect().height > 0); });
    if (hasPw) {
      window.__vipGpsLastToken = '';
      window.__vipGpsObservedEndpoint = '';
      return 'ON_LOGIN_PAGE';
    }
    var direct = window.user_api_hash || window.api_hash ||
      localStorage.getItem('user_api_hash') || localStorage.getItem('api_hash') ||
      sessionStorage.getItem('user_api_hash') || sessionStorage.getItem('api_hash') || '';
    if (direct && typeof direct === 'string' && direct.length >= 8) {
      window.__vipGpsLastToken = window.location.origin + '||' + direct;
      return window.__vipGpsLastToken;
    }
    var html = document.documentElement ? document.documentElement.innerHTML : '';
    var m = html.match(/(?:user_api_hash|api_hash)["']?\s*[:=]\s*["']([A-Za-z0-9$.\/_=-]{8,})["']/i);
    if (m && m[1]) {
      window.__vipGpsLastToken = window.location.origin + '||' + m[1];
      return window.__vipGpsLastToken;
    }
    if (window.__vipGpsLastToken) return window.__vipGpsLastToken;
    if (window.__vipGpsObservedEndpoint) return window.__vipGpsObservedEndpoint;

    var now = Date.now();
    if (window.__vipGpsProbeBusy || (window.__vipGpsProbeAt && (now - window.__vipGpsProbeAt) < 4000)) {
      return 'PENDING';
    }
    window.__vipGpsProbeBusy = true;
    window.__vipGpsProbeAt = now;

    var origin = window.location.origin;
    var segs = (window.location.pathname || '/').split('/').filter(Boolean);
    var bases = [origin];
    if (segs.length > 0 && !/^(login|objects|dashboard|home|tracking|authentication|index\.php|signin)$/i.test(segs[0])) {
      bases.unshift(origin + '/' + segs[0]);
    }
    var bearerCand = localStorage.getItem('token') || localStorage.getItem('access_token') ||
      localStorage.getItem('auth_token') || sessionStorage.getItem('token') ||
      sessionStorage.getItem('access_token') || '';
    function hasAnyFleetItem(j) {
      if (!j) return false;
      if (Array.isArray(j)) {
        if (j.length === 0) return false;
        if (j[0] && Array.isArray(j[0].items)) {
          return j.some(function(g) { return Array.isArray(g.items) && g.items.length > 0; });
        }
        return true;
      }
      if (typeof j === 'object') {
        if (j.status === 0) return false;
        var keys = ['items','devices','data','vehicles','objects','units','rows','list','result','groups'];
        for (var i = 0; i < keys.length; i++) {
          var v = j[keys[i]];
          if (Array.isArray(v) && v.length > 0) return true;
        }
      }
      return false;
    }

    (async function() {
      try {
        for (var i = 0; i < bases.length; i++) {
          var b = bases[i];
          try {
            var r1 = await fetch(b + '/api/get_user_data?lang=en', { credentials: 'include' });
            if (r1.ok) {
              var j1 = await r1.json();
              var h1 = (j1 && (j1.user_api_hash || j1.api_hash || (j1.data && (j1.data.user_api_hash || j1.data.api_hash)))) || '';
              if (typeof h1 === 'string' && h1.length >= 8) {
                window.__vipGpsLastToken = b + '||' + h1;
                return;
              }
            }
          } catch (e) {}

          try {
            var r2 = await fetch(b + '/api/get_devices?lang=en', { credentials: 'include' });
            if (r2.ok) {
              var j2 = await r2.json();
              if (hasAnyFleetItem(j2)) {
                window.__vipGpsLastToken = b + '||web_cookie_session:active';
                return;
              }
            }
          } catch (e) {}

          try {
            var rObj = await fetch(b + '/objects/items', {
              credentials: 'include',
              headers: { 'X-Requested-With': 'XMLHttpRequest' }
            });
            if (rObj.ok) {
              var jObj = await rObj.json();
              if (hasAnyFleetItem(jObj)) {
                window.__vipGpsLastToken = b + '||web_cookie_session:active';
                return;
              }
            }
          } catch (e) {}

          try {
            var r3 = await fetch(b + '/api/devices', { credentials: 'include' });
            if (r3.ok) {
              var j3 = await r3.json();
              if (Array.isArray(j3)) {
                var tok = '';
                try {
                  var rt = await fetch(b + '/api/session/token', { method: 'POST', credentials: 'include' });
                  if (rt.ok) {
                    var ttxt = (await rt.text()).trim();
                    if (ttxt && ttxt.indexOf('<') !== 0) tok = ttxt;
                  }
                } catch (e2) {}
                window.__vipGpsLastToken = b + '||traccar_session:' + tok;
                return;
              }
            }
          } catch (e) {}

          try {
            var r4 = await fetch(b + '/func/fn_objects.php', {
              method: 'POST',
              credentials: 'include',
              headers: { 'Content-Type': 'application/x-www-form-urlencoded', 'X-Requested-With': 'XMLHttpRequest' },
              body: 'cmd=load_object_data&page=1&rows=1000'
            });
            if (r4.ok) {
              var t4 = (await r4.text()).trim();
              if (t4 && (t4.charAt(0) === '{' || t4.charAt(0) === '[') && t4.toUpperCase().indexOf('ERROR_') !== 0 && t4 !== '{}' && t4 !== '[]') {
                window.__vipGpsLastToken = b + '||gpsserver_session:session';
                return;
              }
            }
          } catch (e) {}

          var restPaths = ['/api/v1/devices', '/api/vehicles', '/api/objects'];
          for (var rp = 0; rp < restPaths.length; rp++) {
            try {
              var hdrs = { 'X-Requested-With': 'XMLHttpRequest' };
              if (bearerCand && bearerCand.length >= 8) hdrs['Authorization'] = 'Bearer ' + bearerCand;
              var rr = await fetch(b + restPaths[rp], { credentials: 'include', headers: hdrs });
              if (rr.ok) {
                var jr = await rr.json();
                if (hasAnyFleetItem(jr)) {
                  window.__vipGpsLastToken = b + '||' + (bearerCand && bearerCand.length >= 8 ? bearerCand : 'web_cookie_session:active');
                  return;
                }
              }
            } catch (e) {}
          }
        }
      } finally {
        window.__vipGpsProbeBusy = false;
      }
    })();

    return window.__vipGpsObservedEndpoint || 'PENDING';
  } catch (e) {
    return '';
  }
})();
""".trimIndent()

