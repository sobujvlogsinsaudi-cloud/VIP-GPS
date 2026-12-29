package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.FleetVehicle
import com.example.ui.PaymentCheckoutState
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

@Composable
internal fun PaymentCheckoutDialog(
    state: PaymentCheckoutState,
    isBangla: Boolean,
    isDarkTheme: Boolean,
    onRetry: (List<FleetVehicle>, Int?) -> Unit,
    onGatewayPageError: (List<FleetVehicle>, Int?, String) -> Unit,
    onPaymentCompleted: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (state is PaymentCheckoutState.Idle) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true
        )
    ) {
        val palette = if (isDarkTheme) DarkSettingsPalette else LightSettingsPalette
        val primaryCrimson = if (isDarkTheme) Color(0xFFE0313D) else Color(0xFFC81E2B)
        var webViewRef by remember { mutableStateOf<WebView?>(null) }

        val titleLabel = when (state) {
            is PaymentCheckoutState.Resolving -> state.label
            is PaymentCheckoutState.Ready -> state.label
            is PaymentCheckoutState.Unavailable -> if (isBangla) "Global Track Security গেটওয়ে" else "Global Track Security Gateway"
            PaymentCheckoutState.Idle -> ""
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bg)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Minimal dedicated checkout header (no portal tabs or URL bars)
            Surface(
                color = palette.headerBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("payment_checkout_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isBangla) "পিছনে যান" else "Back",
                                tint = palette.textPrimary
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = if (isBangla) "সিকিউর পেমেন্ট" else "Secure payment",
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (isBangla) "Global Track Security • পেমেন্ট গেটওয়ে" else "Global Track Security • Payment Gateway",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (titleLabel.isNotBlank()) {
                                Text(
                                    text = titleLabel,
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (state is PaymentCheckoutState.Ready) {
                            IconButton(
                                onClick = { webViewRef?.reload() },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("payment_checkout_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = if (isBangla) "রিলোড" else "Reload",
                                    tint = palette.textPrimary
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = palette.divider)
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (state) {
                    is PaymentCheckoutState.Resolving -> {
                        BackHandler(onBack = onDismiss)
                        ResolvingCheckoutView(
                            label = state.label,
                            isBangla = isBangla,
                            palette = palette,
                            accentColor = primaryCrimson
                        )
                    }

                    is PaymentCheckoutState.Ready -> {
                        DirectGatewayWebCheckout(
                            state = state,
                            isBangla = isBangla,
                            palette = palette,
                            accentColor = primaryCrimson,
                            onWebViewReady = { webViewRef = it },
                            onGatewayPageError = { reason ->
                                onGatewayPageError(state.vehicles, state.periodMonths, reason)
                            },
                            onPaymentCompleted = onPaymentCompleted,
                            onShowMessage = onShowMessage,
                            onDismiss = onDismiss
                        )
                    }

                    is PaymentCheckoutState.Unavailable -> {
                        BackHandler(onBack = onDismiss)
                        UnavailableCheckoutView(
                            message = state.message,
                            isBangla = isBangla,
                            palette = palette,
                            accentColor = primaryCrimson,
                            onRetry = { onRetry(state.vehicles, state.periodMonths) },
                            onClose = onDismiss
                        )
                    }

                    PaymentCheckoutState.Idle -> Unit
                }
            }
        }
    }
}

@Composable
private fun ResolvingCheckoutView(
    label: String,
    isBangla: Boolean,
    palette: SettingsPalette,
    accentColor: Color
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.cardBorder),
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(
                    color = accentColor,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(42.dp)
                )
                Text(
                    text = if (isBangla) "পেমেন্ট গেটওয়েতে নেওয়া হচ্ছে..." else "Connecting to payment gateway...",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isBangla) {
                        "$label এর জন্য সার্ভার থেকে সরাসরি পেমেন্ট লিংক আনা হচ্ছে।"
                    } else {
                        "Fetching direct checkout link from server backend for $label."
                    },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 13.5.sp,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun UnavailableCheckoutView(
    message: String,
    isBangla: Boolean,
    palette: SettingsPalette,
    accentColor: Color,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.cardBorder),
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.12f),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Text(
                    text = if (isBangla) "পেমেন্ট গেটওয়ে চালু করা যায়নি" else "Payment Gateway Unavailable",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = message,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("payment_checkout_retry_button")
                ) {
                    Text(
                        text = if (isBangla) "আবার চেষ্টা করুন" else "Retry Payment Gateway",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp
                    )
                }

                OutlinedButton(
                    onClick = onClose,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, palette.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("payment_checkout_close_button")
                ) {
                    Text(
                        text = if (isBangla) "বন্ধ করুন" else "Close",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = palette.textPrimary
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DirectGatewayWebCheckout(
    state: PaymentCheckoutState.Ready,
    isBangla: Boolean,
    palette: SettingsPalette,
    accentColor: Color,
    onWebViewReady: (WebView) -> Unit,
    onGatewayPageError: (String) -> Unit,
    onPaymentCompleted: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var loadProgress by remember(state.checkoutUrl) { mutableIntStateOf(0) }
    var isLoading by remember(state.checkoutUrl) { mutableStateOf(true) }
    var completionNotified by remember(state.checkoutUrl) { mutableStateOf(false) }
    var webViewAlive by remember { mutableStateOf(true) }

    val webView = remember(context) {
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
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    setSupportMultipleWindows(true)
                    javaScriptCanOpenWindowsAutomatically = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    com.example.ui.components.WebViewSecurityHelper.hardenWebSettings(this, allowGeolocation = false)
                }
                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(this, true)
            }
        }.getOrNull()
    }

    if (webView == null) {
        LaunchedEffect(state.checkoutUrl) {
            onGatewayPageError(
                if (isBangla) {
                    "এই ডিভাইসে WebView চালু করা যাচ্ছে না। দয়া করে Android System WebView আপডেট করুন।"
                } else {
                    "WebView is unavailable on this device. Please enable Android System WebView."
                }
            )
        }
        return
    }

    BackHandler {
        val canStepBack = webViewAlive && runCatching { webView.canGoBack() }.getOrDefault(false)
        if (canStepBack) {
            runCatching { webView.goBack() }
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(webView) {
        onWebViewReady(webView)
    }

    DisposableEffect(webView) {
        onDispose {
            val wasAlive = webViewAlive
            webViewAlive = false
            if (wasAlive) {
                runCatching {
                    webView.stopLoading()
                    webView.loadUrl("about:blank")
                    webView.clearHistory()
                    webView.removeAllViews()
                    (webView.parent as? ViewGroup)?.removeView(webView)
                    webView.destroy()
                }
            }
        }
    }

    LaunchedEffect(state.checkoutUrl, state.sessionCookies, state.cookieBaseUrl) {
        if (!webViewAlive) return@LaunchedEffect
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(webView, true)
            if (state.sessionCookies.isNotEmpty() && state.cookieBaseUrl.isNotBlank()) {
                state.sessionCookies.forEach { cookieHeader ->
                    cookieManager.setCookie(state.cookieBaseUrl, cookieHeader)
                }
                cookieManager.flush()
            }
            webView.loadUrl(state.checkoutUrl)
        }
    }

    val handleExternalScheme: (String) -> Boolean = { url ->
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase().orEmpty()
        if (scheme == "http" || scheme == "https" || scheme == "about" || scheme.isBlank()) {
            false
        } else if (com.example.ui.components.WebViewSecurityHelper.isBlockedDangerousScheme(scheme)) {
            true
        } else {
            if (scheme == "intent") {
                val handled = runCatching {
                    val intent = com.example.ui.components.WebViewSecurityHelper.buildSafeExternalIntent(url)
                        ?: return@runCatching false
                    val fallback = intent.getStringExtra("browser_fallback_url")
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        true
                    } else if (com.example.ui.components.WebViewSecurityHelper.isSafeHttpOrHttpsUrl(fallback) && fallback != null) {
                        webView.loadUrl(fallback)
                        true
                    } else {
                        false
                    }
                }.getOrDefault(false)
                if (!handled) {
                    onShowMessage(
                        if (isBangla) "পেমেন্ট অ্যাপ ওপেন করা যায়নি" else "Unable to open wallet app"
                    )
                }
            } else {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, parsed).apply {
                            addCategory(Intent.CATEGORY_BROWSABLE)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }.onFailure {
                    onShowMessage(
                        if (isBangla) "সংশ্লিষ্ট পেমেন্ট অ্যাপ ইনস্টল করা নেই" else "Required payment app is not installed"
                    )
                }
            }
            true
        }
    }

    webView.webChromeClient = remember(webView) {
        object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                loadProgress = newProgress
                isLoading = newProgress in 1..99
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val tempWebView = runCatching {
                    WebView(context).apply {
                        com.example.ui.components.WebViewSecurityHelper.hardenWebSettings(settings, allowGeolocation = false)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                popupView: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val target = request?.url?.toString().orEmpty()
                                if (target.isNotBlank() && !handleExternalScheme(target) && webViewAlive) {
                                    runCatching { webView.loadUrl(target) }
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
                transport.webView = tempWebView
                resultMsg.sendToTarget()
                return true
            }
        }
    }

    webView.webViewClient = remember(state.checkoutUrl) {
        object : WebViewClient() {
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
                onGatewayPageError(state.checkoutUrl)
                return true
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val target = request?.url?.toString().orEmpty()
                if (target.isBlank()) return false
                return handleExternalScheme(target)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                isLoading = true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                isLoading = false
                loadProgress = 100
                val current = url.orEmpty().lowercase()
                if (!completionNotified && (
                        current.contains("payment/success") ||
                            current.contains("payment_success") ||
                            current.contains("status=success") ||
                            current.contains("transaction_status=success") ||
                            current.contains("paid=1") ||
                            current.contains("invoice/paid")
                        )
                ) {
                    completionNotified = true
                    onPaymentCompleted()
                }
                if (webViewAlive) {
                    if (isSamePortalHostForCheckout(url, state.cookieBaseUrl)) {
                        val loginRedirectJs = buildPortalLoginRedirectJs(
                            targetCheckoutUrl = state.checkoutUrl,
                            identifier = state.autoLoginIdentifier,
                            password = state.autoLoginPassword
                        )
                        runCatching { view?.evaluateJavascript(loginRedirectJs, null) }
                        if (state.vehicles.isNotEmpty() || (state.periodMonths != null && state.periodMonths > 0)) {
                            val helperJs = buildBillingCheckoutHelperJs(
                                vehicles = state.vehicles,
                                periodMonths = state.periodMonths
                            )
                            runCatching { view?.evaluateJavascript(helperJs, null) }
                        }
                    }
                    runCatching {
                        view?.evaluateJavascript(
                            "(function(){var t=(document.body&&document.body.innerText||'').toLowerCase();" +
                                "return t.indexOf('sorry, the page you are looking for could not be found')!==-1||" +
                                "t.indexOf('the page you are looking for could not be found')!==-1||" +
                                "t.indexOf('404 not found')!==-1||" +
                                "(document.title||'').toLowerCase().indexOf('page not found')!==-1;})();"
                        ) { raw ->
                            if (raw == "true") {
                                onGatewayPageError(
                                    if (isBangla) {
                                        "সার্ভারের পেমেন্ট গেটওয়ে পেজটি পাওয়া যায়নি (404)। সার্ভারে পেমেন্ট API/রাউট কনফিগারেশন যাচাই করুন।"
                                    } else {
                                        "The server payment gateway endpoint returned Page Not Found (404). Please check the server payment configuration."
                                    }
                                )
                            }
                        }
                    }
                }
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) {
                    val code = errorResponse?.statusCode ?: 404
                    onGatewayPageError(
                        if (isBangla) {
                            "পেমেন্ট গেটওয়ে রেসপন্স এরর ($code)। দয়া করে আবার চেষ্টা করুন।"
                        } else {
                            "Payment gateway returned HTTP error ($code). Please verify server setup and retry."
                        }
                    )
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    val desc = error?.description?.toString().orEmpty()
                    onGatewayPageError(
                        if (isBangla) {
                            "পেমেন্ট গেটওয়ের সাথে সংযোগ ব্যর্থ হয়েছে${if (desc.isNotBlank()) ": $desc" else ""}।"
                        } else {
                            "Failed to connect to payment gateway${if (desc.isNotBlank()) ": $desc" else ""}."
                        }
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.cardBg)
    ) {
        AndroidView(
            factory = { webView },
            modifier = Modifier
                .fillMaxSize()
                .testTag("payment_checkout_webview")
        )
        if (isLoading && loadProgress in 0..99) {
            LinearProgressIndicator(
                progress = { (loadProgress / 100f).coerceIn(0.05f, 1f) },
                color = accentColor,
                trackColor = palette.divider,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.TopCenter)
            )
        }
    }
}

internal fun isSamePortalHostForCheckout(pageUrl: String?, portalBaseUrl: String): Boolean {
    val pageHost = runCatching { java.net.URI(pageUrl.orEmpty()).host?.lowercase()?.removePrefix("www.") }
        .getOrNull()?.takeIf { it.isNotBlank() } ?: return false
    val baseHost = runCatching { java.net.URI(portalBaseUrl).host?.lowercase()?.removePrefix("www.") }
        .getOrNull()?.takeIf { it.isNotBlank() } ?: return false
    return pageHost == baseHost || pageHost.endsWith(".$baseHost")
}

internal fun buildBillingCheckoutHelperJs(
    vehicles: List<FleetVehicle>,
    periodMonths: Int?
): String {
    fun escapeJsonString(raw: String): String = buildString(raw.length + 4) {
        append('"')
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '<' -> append("\\u003C")
                '>' -> append("\\u003E")
                else -> append(ch)
            }
        }
        append('"')
    }
    val idsJson = vehicles.joinToString(",", prefix = "[", postfix = "]") { escapeJsonString(it.id.toString()) }
    val imeisJson = vehicles.mapNotNull { it.imei.trim().takeIf { s -> s.isNotBlank() } }
        .joinToString(",", prefix = "[", postfix = "]") { escapeJsonString(it) }
    val monthsVal = (periodMonths ?: 1).coerceAtLeast(1)
    return """
(function() {
  try {
    var targetIds = $idsJson;
    var targetImeis = $imeisJson;
    var targetMonths = $monthsVal;
    var applyKey = targetIds.join(',') + '|' + targetMonths + '|' + window.location.pathname;
    if (window.__vipGpsCheckoutApplied === applyKey) return;
    window.__vipGpsCheckoutApplied = applyKey;

    function fireEvents(el) {
      try {
        el.dispatchEvent(new Event('input', { bubbles: true }));
        el.dispatchEvent(new Event('change', { bubbles: true }));
      } catch (e) {}
    }

    function applySelections() {
      if (targetIds.length > 0) {
        var idSet = {};
        for (var i = 0; i < targetIds.length; i++) idSet[String(targetIds[i])] = true;
        var imeiSet = {};
        for (var j = 0; j < targetImeis.length; j++) imeiSet[String(targetImeis[j]).toLowerCase()] = true;

        var deviceCheckboxes = [];
        var cbs = document.querySelectorAll('input[type="checkbox"]');
        for (var k = 0; k < cbs.length; k++) {
          var cb = cbs[k];
          var name = (cb.getAttribute('name') || '').toLowerCase();
          var val = String(cb.value || '').trim();
          var dataId = String(cb.getAttribute('data-id') || cb.getAttribute('data-device-id') || '').trim();
          var row = cb.closest ? cb.closest('tr, .device-row, .vehicle-item, label, li, .card') : null;
          var rowId = row ? String(row.getAttribute('data-id') || row.getAttribute('data-device-id') || '').trim() : '';
          var rowText = row ? (row.innerText || '').toLowerCase() : '';
          var isDeviceBox = name.indexOf('device') !== -1 || name.indexOf('vehicle') !== -1 ||
            name.indexOf('object') !== -1 || name === 'ids[]' || name === 'ids' ||
            !!idSet[val] || !!idSet[dataId] || !!idSet[rowId];
          if (!isDeviceBox) continue;
          var matched = !!idSet[val] || !!idSet[dataId] || !!idSet[rowId];
          if (!matched && targetImeis.length > 0 && rowText) {
            for (var im in imeiSet) {
              if (rowText.indexOf(im) !== -1) { matched = true; break; }
            }
          }
          deviceCheckboxes.push({ cb: cb, matched: matched });
        }
        var anyMatched = false;
        for (var m = 0; m < deviceCheckboxes.length; m++) {
          if (deviceCheckboxes[m].matched) { anyMatched = true; break; }
        }
        if (anyMatched) {
          for (var n = 0; n < deviceCheckboxes.length; n++) {
            var entry = deviceCheckboxes[n];
            if (entry.cb.checked !== entry.matched) {
              entry.cb.checked = entry.matched;
              fireEvents(entry.cb);
            }
          }
        }

        var multiSelects = document.querySelectorAll('select[multiple]');
        for (var s = 0; s < multiSelects.length; s++) {
          var sel = multiSelects[s];
          var sName = (sel.getAttribute('name') || '').toLowerCase();
          if (sName.indexOf('device') === -1 && sName.indexOf('vehicle') === -1 && sName.indexOf('object') === -1) continue;
          var opts = sel.options;
          var selMatched = false;
          for (var o = 0; o < opts.length; o++) {
            if (idSet[String(opts[o].value || '').trim()]) { selMatched = true; break; }
          }
          if (selMatched) {
            for (var o2 = 0; o2 < opts.length; o2++) {
              opts[o2].selected = !!idSet[String(opts[o2].value || '').trim()];
            }
            fireEvents(sel);
          }
        }

        var hiddenIds = document.querySelectorAll('input[name="device_ids"], input[name="devices"]');
        for (var h = 0; h < hiddenIds.length; h++) {
          hiddenIds[h].value = targetIds.join(',');
          fireEvents(hiddenIds[h]);
        }
      }

      if (targetMonths > 0) {
        var wantYear = targetMonths >= 12;
        function optionMatches(valStr, textStr, el) {
          var v = (valStr || '').trim().toLowerCase();
          var t = (textStr || '').trim().toLowerCase();
          var dm = el && el.getAttribute ? (el.getAttribute('data-months') || el.getAttribute('data-duration') || el.getAttribute('data-period') || '') : '';
          var c = v + ' ' + t + ' ' + String(dm).toLowerCase();
          if (wantYear) {
            if (String(dm) === '12' || String(dm) === String(targetMonths)) return 100;
            if (v === '12' || v === 'year' || v === 'yearly' || v === 'annual' || v === '1y') return 90;
            if (/(12\s*month|1\s*year|whole\s*year|yearly|annual|১২\s*মাস|১\s*বছর|20%)/.test(c)) return 80;
            return -1;
          } else {
            if (/(12\s*month|year|yearly|annual|১২\s*মাস|বছর)/.test(c)) return -1;
            if (String(dm) === '1') return 100;
            if (v === '1' || v === 'month' || v === 'monthly' || v === '1m') return 90;
            if (/(1\s*month|monthly|per\s*month|১\s*মাস)/.test(c)) return 80;
            return -1;
          }
        }

        var selects = document.querySelectorAll('select:not([multiple])');
        for (var ps = 0; ps < selects.length; ps++) {
          var pSel = selects[ps];
          var bestIdx = -1;
          var bestScore = -1;
          for (var po = 0; po < pSel.options.length; po++) {
            var opt = pSel.options[po];
            var sc = optionMatches(opt.value, opt.text, opt);
            if (sc > bestScore) { bestScore = sc; bestIdx = po; }
          }
          if (bestIdx >= 0 && pSel.selectedIndex !== bestIdx) {
            pSel.selectedIndex = bestIdx;
            pSel.value = pSel.options[bestIdx].value;
            fireEvents(pSel);
          }
        }

        var radios = document.querySelectorAll('input[type="radio"]');
        var bestRadio = null;
        var bestRadioScore = -1;
        for (var r = 0; r < radios.length; r++) {
          var rad = radios[r];
          var rWrap = rad.closest ? rad.closest('label, .form-check, .radio, .plan-card, tr, li, div') : null;
          var rText = rWrap ? (rWrap.innerText || '') : '';
          var rScore = optionMatches(rad.value, rText, rad);
          if (rScore > bestRadioScore) { bestRadioScore = rScore; bestRadio = rad; }
        }
        if (bestRadio && !bestRadio.checked) {
          bestRadio.checked = true;
          fireEvents(bestRadio);
          try { bestRadio.click(); } catch (e) {}
        }

        var planControls = document.querySelectorAll('[data-months], [data-duration], [data-plan-id], button[data-period], a[data-period], .plan-option, .nav-link');
        var bestBtn = null;
        var bestBtnScore = -1;
        for (var b = 0; b < planControls.length; b++) {
          var btn = planControls[b];
          var bScore = optionMatches(btn.getAttribute('data-value') || btn.getAttribute('data-months') || '', btn.innerText || '', btn);
          if (bScore > bestBtnScore) { bestBtnScore = bScore; bestBtn = btn; }
        }
        if (bestBtn && bestBtnScore >= 80 && !(bestBtn.className || '').toLowerCase().includes('active')) {
          try { bestBtn.click(); } catch (e) {}
        }
      }

      // Prefer Global Track Security / PayStation gateway option when billing page offers multiple gateways
      function gwScore(txt) {
        var c = (txt || '').toLowerCase();
        if (c.indexOf('global track security') !== -1 || c.indexOf('global_track_security') !== -1 || c.indexOf('global-track-security') !== -1) return 150;
        if (c.indexOf('global track') !== -1) return 130;
        if (c.indexOf('paystation') !== -1) return 120;
        return -1;
      }
      var gwSelects = document.querySelectorAll('select[name*="gateway"], select[name*="method"], select[name*="provider"], select[name*="channel"]');
      for (var gs = 0; gs < gwSelects.length; gs++) {
        var gSel = gwSelects[gs];
        var gBest = -1;
        var gIdx = -1;
        for (var go = 0; go < gSel.options.length; go++) {
          var scGw = gwScore(gSel.options[go].value + ' ' + gSel.options[go].text);
          if (scGw > gBest) { gBest = scGw; gIdx = go; }
        }
        if (gIdx >= 0 && gSel.selectedIndex !== gIdx) {
          gSel.selectedIndex = gIdx;
          gSel.value = gSel.options[gIdx].value;
          fireEvents(gSel);
        }
      }
      var gwRadios = document.querySelectorAll('input[type="radio"]');
      var bestGwRadio = null;
      var bestGwScore = -1;
      for (var gr = 0; gr < gwRadios.length; gr++) {
        var grad = gwRadios[gr];
        var gWrap = grad.closest ? grad.closest('label, .form-check, .radio, .gateway-card, li, div') : null;
        var gTxt = (grad.value || '') + ' ' + (gWrap ? (gWrap.innerText || '') : '');
        var gSc = gwScore(gTxt);
        if (gSc > bestGwScore) { bestGwScore = gSc; bestGwRadio = grad; }
      }
      if (bestGwRadio && !bestGwRadio.checked) {
        bestGwRadio.checked = true;
        fireEvents(bestGwRadio);
        try { bestGwRadio.click(); } catch (e) {}
      }
    }

    applySelections();
    setTimeout(applySelections, 450);
  } catch (e) {}
})();
""".trimIndent()
}

internal fun buildPortalLoginRedirectJs(
    targetCheckoutUrl: String,
    identifier: String,
    password: String
): String {
    fun esc(raw: String): String = buildString(raw.length + 4) {
        append('"')
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '<' -> append("\\u003C")
                '>' -> append("\\u003E")
                else -> append(ch)
            }
        }
        append('"')
    }
    return """
(function() {
  try {
    var targetCheckout = ${esc(targetCheckoutUrl)};
    var userId = ${esc(identifier)};
    var passVal = ${esc(password)};
    var path = (window.location.pathname || '').toLowerCase();
    var passInput = document.querySelector('input[type="password"]');
    if (passInput && userId && passVal) {
      if (window.__vipGpsAutoLoginSubmitted) return;
      window.__vipGpsAutoLoginSubmitted = true;
      var form = passInput.closest ? passInput.closest('form') : document.querySelector('form');
      var userInput = (form || document).querySelector('input[name="login"], input[name="email"], input[name="username"], input[type="email"], input[type="text"]');
      if (userInput) {
        userInput.value = userId;
        userInput.dispatchEvent(new Event('input', { bubbles: true }));
        userInput.dispatchEvent(new Event('change', { bubbles: true }));
      }
      passInput.value = passVal;
      passInput.dispatchEvent(new Event('input', { bubbles: true }));
      passInput.dispatchEvent(new Event('change', { bubbles: true }));
      var rem = (form || document).querySelector('input[name="remember_me"], input[name="remember"]');
      if (rem) rem.checked = true;
      if (form) {
        setTimeout(function() { try { form.submit(); } catch (e) {} }, 120);
      }
      return;
    }
    var isBillingPage = path.indexOf('/payment') !== -1 || path.indexOf('/subscri') !== -1 ||
      path.indexOf('/billing') !== -1 || path.indexOf('/checkout') !== -1 || path.indexOf('/pay') !== -1;
    if (!isBillingPage && targetCheckout && !window.__vipGpsRedirectedToCheckout) {
      window.__vipGpsRedirectedToCheckout = true;
      window.location.href = targetCheckout;
    }
  } catch (e) {}
})();
""".trimIndent()
}


