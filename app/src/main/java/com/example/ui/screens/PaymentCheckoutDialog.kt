package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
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
import androidx.compose.runtime.rememberUpdatedState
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
import kotlin.coroutines.resume
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun PaymentCheckoutDialog(
    state: PaymentCheckoutState,
    isBangla: Boolean,
    isDarkTheme: Boolean,
    onRetry: (List<FleetVehicle>, Int?) -> Unit,
    onGatewayPageError: (List<FleetVehicle>, Int?, String) -> Unit,
    onMonthlyMismatchFallback: (List<FleetVehicle>, Int?, Double) -> Unit = { _, _, _ -> },
    onOpenFallbackMonthlyUrl: (List<FleetVehicle>, Int?, String) -> Unit = { _, _, _ -> },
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
        val context = LocalContext.current
        var webViewRef by remember { mutableStateOf<WebView?>(null) }
        val bridgeHolder = remember { CheckoutPortalBridgeHolder() }
        var sharedWebView by remember(context) { mutableStateOf<WebView?>(null) }
        val shouldPrewarmWebView = state is PaymentCheckoutState.Resolving || state is PaymentCheckoutState.Ready

        LaunchedEffect(shouldPrewarmWebView) {
            if (shouldPrewarmWebView && sharedWebView == null) {
                sharedWebView = createConfiguredCheckoutWebView(context, bridgeHolder)
            }
        }

        DisposableEffect(context) {
            onDispose {
                sharedWebView?.let { destroyCheckoutWebView(it) }
                sharedWebView = null
                webViewRef = null
            }
        }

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
                            prewarmedWebView = sharedWebView,
                            bridgeHolder = bridgeHolder,
                            onWebViewReady = {
                                sharedWebView = it
                                webViewRef = it
                            },
                            onWebViewDestroyed = {
                                if (sharedWebView === it) {
                                    sharedWebView = null
                                }
                                if (webViewRef === it) {
                                    webViewRef = null
                                }
                            },
                            onGatewayPageError = { reason ->
                                onGatewayPageError(state.vehicles, state.periodMonths, reason)
                            },
                            onMonthlyMismatchFallback = { detectedAmount ->
                                onMonthlyMismatchFallback(state.vehicles, state.periodMonths, detectedAmount)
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
                            hasMonthlyFallbackUrl = !state.fallbackMonthlyUrl.isNullOrBlank(),
                            onRetry = { onRetry(state.vehicles, state.periodMonths) },
                            onOpenMonthlyFallback = {
                                val fallbackUrl = state.fallbackMonthlyUrl
                                if (!fallbackUrl.isNullOrBlank()) {
                                    onOpenFallbackMonthlyUrl(state.vehicles, state.periodMonths, fallbackUrl)
                                }
                            },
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
    hasMonthlyFallbackUrl: Boolean = false,
    onRetry: () -> Unit,
    onOpenMonthlyFallback: () -> Unit = {},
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

                if (hasMonthlyFallbackUrl) {
                    OutlinedButton(
                        onClick = onOpenMonthlyFallback,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, accentColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("payment_checkout_open_monthly_fallback_button")
                    ) {
                        Text(
                            text = if (isBangla) "১ মাসের বিল PayStation-এ খুলুন" else "Pay 1-Month Bill on PayStation",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = accentColor
                        )
                    }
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
    prewarmedWebView: WebView?,
    bridgeHolder: CheckoutPortalBridgeHolder,
    onWebViewReady: (WebView) -> Unit,
    onWebViewDestroyed: (WebView) -> Unit,
    onGatewayPageError: (String) -> Unit,
    onMonthlyMismatchFallback: (Double) -> Unit,
    onPaymentCompleted: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var loadProgress by remember(state.checkoutUrl) { mutableIntStateOf(0) }
    var isLoading by remember(state.checkoutUrl) { mutableStateOf(true) }
    var completionNotified by remember(state.checkoutUrl) { mutableStateOf(false) }
    var mismatchNotified by remember(state.checkoutUrl) { mutableStateOf(false) }
    var webViewAlive by remember { mutableStateOf(true) }
    val latestOnGatewayPageError by rememberUpdatedState(onGatewayPageError)
    val latestOnMonthlyMismatchFallback by rememberUpdatedState(onMonthlyMismatchFallback)
    val latestState by rememberUpdatedState(state)
    val latestIsBangla by rememberUpdatedState(isBangla)

    val webView = remember(context) {
        prewarmedWebView ?: createConfiguredCheckoutWebView(context, bridgeHolder)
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

    DisposableEffect(webView) {
        bridgeHolder.onBlocked = { blockedPath ->
            webView.post {
                if (!webViewAlive) return@post
                val cleanPath = blockedPath?.trim().orEmpty().ifBlank { "/objects" }
                latestOnGatewayPageError(
                    if (latestIsBangla) {
                        "সার্ভার থেকে এই অ্যাকাউন্টের পেমেন্ট লিংকটি সরাসরি পেমেন্ট গেটওয়েতে না গিয়ে $cleanPath পেজে রিডাইরেক্ট হচ্ছে। দয়া করে সার্ভারে PayStation / পেমেন্ট পারমিশন যাচাই করে আবার চেষ্টা করুন।"
                    } else {
                        "The server redirected billing back to $cleanPath instead of opening the PayStation gateway. Please check the account billing permission or server gateway configuration and retry."
                    }
                )
            }
        }
        bridgeHolder.onYearlyAmountMismatch = { detectedAmount ->
            webView.post {
                if (!webViewAlive || mismatchNotified) return@post
                val cur = latestState
                if ((cur.periodMonths ?: 1) >= 12 && !cur.usedWebFallback) {
                    mismatchNotified = true
                    latestOnMonthlyMismatchFallback(detectedAmount)
                }
            }
        }
        onDispose {
            bridgeHolder.onBlocked = null
            bridgeHolder.onYearlyAmountMismatch = null
            runCatching { webView.stopLoading() }
        }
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

    LaunchedEffect(state.checkoutUrl, state.sessionCookies, state.cookieBaseUrl) {
        if (!webViewAlive) return@LaunchedEffect
        runCatching {
            val samePortalHost = isSamePortalHostForCheckout(state.checkoutUrl, state.cookieBaseUrl)
            if (samePortalHost && state.sessionCookies.isNotEmpty() && state.cookieBaseUrl.isNotBlank()) {
                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(webView, true)
                val targetCookieUrls = buildList {
                    add(state.cookieBaseUrl)
                    if (state.checkoutUrl != state.cookieBaseUrl) {
                        add(state.checkoutUrl)
                    }
                }
                coroutineScope {
                    state.sessionCookies.flatMap { cookieHeader ->
                        targetCookieUrls.map { cookieUrl ->
                            async {
                                setCookieAsync(cookieManager, cookieUrl, cookieHeader)
                            }
                        }
                    }.awaitAll()
                }
                cookieManager.flush()
            }
            if (webViewAlive) {
                webView.loadUrl(state.checkoutUrl)
            }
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
                if (view != null) {
                    destroyCheckoutWebView(view)
                    onWebViewDestroyed(view)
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
                        val helperJs = buildBillingCheckoutHelperJs(
                            vehicles = state.vehicles,
                            periodMonths = state.periodMonths
                        )
                        runCatching { view?.evaluateJavascript(helperJs, null) }
                    } else if ((state.periodMonths ?: 1) >= 12 && !state.usedWebFallback) {
                        val amountCheckJs = buildPayStationAmountCheckJs(state.expectedMonthlyTotal)
                        runCatching { view?.evaluateJavascript(amountCheckJs, null) }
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
            factory = {
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView
            },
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

private class CheckoutPortalBridgeHolder(
    @Volatile var onBlocked: ((String?) -> Unit)? = null,
    @Volatile var onYearlyAmountMismatch: ((Double) -> Unit)? = null
)

@SuppressLint("SetJavaScriptEnabled")
private fun createConfiguredCheckoutWebView(
    context: android.content.Context,
    bridgeHolder: CheckoutPortalBridgeHolder
): WebView? = runCatching {
    WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            loadsImagesAutomatically = true
            blockNetworkImage = false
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
        addJavascriptInterface(
            object {
                @JavascriptInterface
                fun onPortalShellBlocked(blockedPath: String?) {
                    bridgeHolder.onBlocked?.invoke(blockedPath)
                }

                @JavascriptInterface
                fun onYearlyAmountMismatch(detectedAmount: Double) {
                    bridgeHolder.onYearlyAmountMismatch?.invoke(detectedAmount)
                }
            },
            "VipGpsCheckoutBridge"
        )
    }
}.getOrNull()

private fun destroyCheckoutWebView(webView: WebView) {
    runCatching {
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.clearHistory()
        webView.removeAllViews()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
    }
}

private suspend fun setCookieAsync(cookieManager: CookieManager, url: String, value: String) {
    withTimeoutOrNull(300L) {
        suspendCancellableCoroutine { cont ->
            cookieManager.setCookie(url, value) {
                if (cont.isActive) cont.resume(Unit)
            }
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
    var path = (window.location.pathname || '').toLowerCase();
    var isAdminOrObjects = path === '' || path === '/' || path === '/objects' || path.indexOf('/objects/') === 0 ||
      path === '/admin' || (path.indexOf('/admin/') === 0 && path.indexOf('payment') === -1 && path.indexOf('checkout') === -1);
    var isBillingPage = !isAdminOrObjects && (path.indexOf('/payment') !== -1 || path.indexOf('/subscri') !== -1 ||
      path.indexOf('/billing') !== -1 || path.indexOf('/checkout') !== -1 || path.indexOf('/pay') !== -1 ||
      path.indexOf('device_plans') !== -1 || path.indexOf('global-track-security') !== -1 ||
      path.indexOf('global_track_security') !== -1);

    function findActiveBillingModal() {
      var modals = document.querySelectorAll('.modal.in, .modal.show');
      for (var mi = 0; mi < modals.length; mi++) {
        var mod = modals[mi];
        var mHtml = ((mod.innerHTML || '') + ' ' + (mod.innerText || '')).toLowerCase();
        if (mHtml.indexOf('payment') !== -1 || mHtml.indexOf('checkout') !== -1 ||
            mHtml.indexOf('paystation') !== -1 || mHtml.indexOf('global track') !== -1 ||
            mHtml.indexOf('subscri') !== -1 || mHtml.indexOf('plan') !== -1) {
          return mod;
        }
      }
      return null;
    }

    var activeBillingModal = isAdminOrObjects ? findActiveBillingModal() : null;

    function unblockBillingLoadingCurtain() {
      try {
        activeBillingModal = isAdminOrObjects ? findActiveBillingModal() : null;
        var hasContent = !!document.querySelector('form, table, .panel, .modal.in, .modal.show, .card, select, button, a[href*="pay"], a[href*="checkout"]');
        if (!isBillingPage && !activeBillingModal && !hasContent) return;
        if ((isBillingPage || activeBillingModal) && !document.getElementById('__vipGpsHideLoader')) {
          var hideLoaderCss = document.createElement('style');
          hideLoaderCss.id = '__vipGpsHideLoader';
          hideLoaderCss.textContent = '#loading,.loading-overlay,.preloader,.page-loader{display:none!important;visibility:hidden!important;opacity:0!important;pointer-events:none!important}';
          (document.head || document.documentElement).appendChild(hideLoaderCss);
        }
        var curtains = document.querySelectorAll('#loading, .loading-overlay, .preloader, .page-loader');
        for (var ci = 0; ci < curtains.length; ci++) {
          var el = curtains[ci];
          if (!el) continue;
          el.style.setProperty('display', 'none', 'important');
          el.style.setProperty('visibility', 'hidden', 'important');
          el.style.setProperty('opacity', '0', 'important');
          el.style.setProperty('pointer-events', 'none', 'important');
        }
        if (document.body) document.body.classList.remove('loading');
        if (isBillingPage && document.querySelectorAll('link[rel="stylesheet"], style').length === 0 && !document.getElementById('__vipGpsFallbackCss')) {
          var st = document.createElement('style');
          st.id = '__vipGpsFallbackCss';
          st.textContent = 'body{font-family:sans-serif;padding:16px;background:#fff;color:#111;margin:0}form{display:flex;flex-direction:column;gap:12px}select,input,button,a.btn{font-size:15px;padding:10px 14px;border-radius:8px}button,.btn{background:#c81e2b;color:#fff;border:none;text-decoration:none;text-align:center;cursor:pointer}';
          (document.head || document.documentElement).appendChild(st);
        }
      } catch (e) {}
    }

    var applyKey = targetIds.join(',') + '|' + targetMonths + '|' + window.location.pathname + '|' + window.location.search + '|' + (activeBillingModal ? 'modal' : 'page');

    function fireEvents(el) {
      try {
        el.dispatchEvent(new Event('input', { bubbles: true }));
        el.dispatchEvent(new Event('change', { bubbles: true }));
      } catch (e) {}
    }

    function applySelections() {
      unblockBillingLoadingCurtain();
      if (!isBillingPage && !activeBillingModal) return;
      var rootScope = activeBillingModal || document;
      if (targetIds.length > 0) {
        var idSet = {};
        for (var i = 0; i < targetIds.length; i++) idSet[String(targetIds[i])] = true;
        var imeiSet = {};
        for (var j = 0; j < targetImeis.length; j++) imeiSet[String(targetImeis[j]).toLowerCase()] = true;

        var deviceCheckboxes = [];
        var cbs = rootScope.querySelectorAll('input[type="checkbox"]');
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

        var multiSelects = rootScope.querySelectorAll('select[multiple]');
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
            var changed = false;
            for (var o2 = 0; o2 < opts.length; o2++) {
              var wantSel = !!idSet[String(opts[o2].value || '').trim()];
              if (opts[o2].selected !== wantSel) {
                opts[o2].selected = wantSel;
                changed = true;
              }
            }
            if (changed) fireEvents(sel);
          }
        }

        var hiddenIds = rootScope.querySelectorAll('input[name="device_ids"], input[name="devices"]');
        for (var h = 0; h < hiddenIds.length; h++) {
          hiddenIds[h].value = targetIds.join(',');
          fireEvents(hiddenIds[h]);
        }
      }

      if (targetMonths > 0) {
        var wantYear = targetMonths >= 12;
        var yearsCount = Math.max(1, Math.floor(targetMonths / 12));
        var dtEl = rootScope.querySelector('input[name="duration_type"], select[name="duration_type"]');
        var curDt = dtEl ? String(dtEl.value || '').toLowerCase() : '';
        var keepMonthUnit = wantYear && curDt.indexOf('month') === 0;
        var hiddenPeriodUpdates = {
          months: String(targetMonths),
          duration_months: String(targetMonths),
          period: String(targetMonths),
          duration: wantYear ? (keepMonthUnit ? String(targetMonths) : 'year') : 'month',
          duration_type: wantYear ? (keepMonthUnit ? 'months' : 'years') : 'months',
          duration_value: wantYear ? (keepMonthUnit ? String(targetMonths) : String(yearsCount)) : String(targetMonths),
          billing_cycle: wantYear ? 'yearly' : 'monthly',
          years: wantYear ? String(yearsCount) : '0',
          yearly: wantYear ? '1' : '0',
          is_yearly: wantYear ? '1' : '0'
        };
        for (var pKey in hiddenPeriodUpdates) {
          var hInputs = rootScope.querySelectorAll('input[type="hidden"][name="' + pKey + '"]');
          for (var hi = 0; hi < hInputs.length; hi++) {
            if (hInputs[hi].value !== hiddenPeriodUpdates[pKey]) {
              hInputs[hi].value = hiddenPeriodUpdates[pKey];
              fireEvents(hInputs[hi]);
            }
          }
        }
        function optionMatches(valStr, textStr, el) {
          var v = (valStr || '').trim().toLowerCase();
          var t = (textStr || '').trim().toLowerCase();
          var dm = el && el.getAttribute ? (el.getAttribute('data-months') || el.getAttribute('data-duration') || el.getAttribute('data-period') || '') : '';
          var c = v + ' ' + t + ' ' + String(dm).toLowerCase();
          if (wantYear) {
            if (String(dm) === '12' || String(dm) === String(targetMonths)) return 100;
            if (v === '12' || v === 'year' || v === 'yearly' || v === 'annual' || v === '1y' || v === '1year' || v === '1_year' || v === '12m' || v === '365') return 90;
            if (/(12\s*month|1\s*year|1year|whole\s*year|yearly|annual|১২\s*মাস|১\s*বছর|বার্ষিক|বাৎসরিক|20%)/.test(c)) return 80;
            return -1;
          } else {
            if (/(12\s*month|year|yearly|annual|১২\s*মাস|বছর|বার্ষিক|বাৎসরিক)/.test(c)) return -1;
            if (String(dm) === '1') return 100;
            if (v === '1' || v === 'month' || v === 'monthly' || v === '1m' || v === '1month') return 90;
            if (/(1\s*month|1month|monthly|per\s*month|১\s*মাস|মাসিক)/.test(c)) return 80;
            return -1;
          }
        }

        var selects = rootScope.querySelectorAll('select:not([multiple])');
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

        var radios = rootScope.querySelectorAll('input[type="radio"]');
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

        var planControls = rootScope.querySelectorAll('[data-months], [data-duration], [data-plan-id], button[data-period], a[data-period], .plan-option, .plan-card, .nav-link, [role="tab"]');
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
      var gwSelects = rootScope.querySelectorAll('select[name*="gateway"], select[name*="method"], select[name*="provider"], select[name*="channel"]');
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
      var gwRadios = rootScope.querySelectorAll('input[type="radio"]');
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

      var gwCards = rootScope.querySelectorAll('.gateway-card, .payment-method, [data-gateway], [data-method], .nav-link, a[href*="checkout"], a[href*="paystation"]');
      var bestCard = null;
      var bestCardScore = -1;
      for (var gc = 0; gc < gwCards.length; gc++) {
        var card = gwCards[gc];
        var cTxt = (card.getAttribute('href') || '') + ' ' + (card.getAttribute('data-gateway') || '') + ' ' + (card.getAttribute('data-method') || '') + ' ' + (card.innerText || '');
        var cSc = gwScore(cTxt);
        if (cSc > bestCardScore) { bestCardScore = cSc; bestCard = card; }
      }
      if (bestCard && bestCardScore >= 120) {
        var innerRad = bestCard.querySelector ? bestCard.querySelector('input[type="radio"]') : null;
        if (innerRad && !innerRad.checked) {
          innerRad.checked = true;
          fireEvents(innerRad);
          try { innerRad.click(); } catch (e) {}
        } else if ((bestCard.className || '').toLowerCase().indexOf('nav-link') !== -1 || bestCard.getAttribute('data-toggle') === 'tab' || bestCard.getAttribute('data-bs-toggle') === 'tab') {
          if ((bestCard.className || '').toLowerCase().indexOf('active') === -1) {
            try { bestCard.click(); } catch (e) {}
          }
        }
        bestCard.style.outline = '2px solid #16A34A';
      }
    }

    function tryAutoAdvanceToGateway() {
      try {
        unblockBillingLoadingCurtain();
        if (!isBillingPage && !activeBillingModal) return;
        var rootScope = activeBillingModal || document;
        var advKey = '__vipGpsAutoAdv_' + applyKey;
        try {
          if (window.sessionStorage.getItem(advKey)) return;
        } catch (e) {}
        var submitCandidates = rootScope.querySelectorAll(
          'a[href*="payments/checkout"], a[href*="paystation"], button[data-gateway], ' +
          'a[href*="global-track"], a[href*="global_track"], ' +
          'form[action*="checkout"] button[type="submit"], form[action*="checkout"] input[type="submit"], ' +
          'form[action*="pay"] button[type="submit"], form[action*="pay"] input[type="submit"], ' +
          'form[action*="subscri"] button[type="submit"], form[action*="subscri"] input[type="submit"]'
        );
        var bestAction = null;
        var bestActionScore = -1;
        for (var sa = 0; sa < submitCandidates.length; sa++) {
          var act = submitCandidates[sa];
          var formWrap = act.closest ? act.closest('form') : null;
          var formText = formWrap ? ((formWrap.getAttribute('action') || '') + ' ' + (formWrap.innerText || '')) : '';
          var txt = ((act.getAttribute('href') || '') + ' ' + (act.innerText || act.value || '') + ' ' +
            (act.getAttribute('data-gateway') || '') + ' ' + formText).toLowerCase();
          if (txt.indexOf('cancel') !== -1 || txt.indexOf('back') !== -1 || txt.indexOf('close') !== -1 || txt.indexOf('logout') !== -1 || txt.indexOf('delete') !== -1) continue;
          var sc = 10;
          if (txt.indexOf('global track security') !== -1 || txt.indexOf('paystation') !== -1) sc += 150;
          if (txt.indexOf('payments/checkout') !== -1 || txt.indexOf('checkout') !== -1) sc += 100;
          if (targetMonths >= 12) {
            if (/(12|year|annual|১\s*বছর|১২\s*মাস|বার্ষিক)/.test(txt)) sc += 80;
            else if (/(1\s*month|monthly|১\s*মাস|মাসিক)/.test(txt)) sc -= 120;
          } else if (targetMonths === 1) {
            if (/(1\s*month|monthly|১\s*মাস|মাসিক)/.test(txt) && !/(12|year|annual|বছর)/.test(txt)) sc += 60;
            else if (/(12\s*month|1\s*year|yearly|annual|১\s*বছর|১২\s*মাস)/.test(txt)) sc -= 120;
          }
          if (sc > bestActionScore) { bestActionScore = sc; bestAction = act; }
        }
        if (bestAction && bestActionScore >= 100) {
          try { window.sessionStorage.setItem(advKey, '1'); } catch (e) {}
          bestAction.click();
        }
      } catch (e) {}
    }

    if (isBillingPage || activeBillingModal) {
      if (window.__vipGpsCheckoutApplied !== applyKey) {
        window.__vipGpsCheckoutApplied = applyKey;
        applySelections();
        setTimeout(applySelections, 450);
      }
    }
    setTimeout(function() {
      applySelections();
      tryAutoAdvanceToGateway();
    }, 950);
    setTimeout(function() {
      applySelections();
      tryAutoAdvanceToGateway();
    }, 2000);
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
    var isAdminOrObjects = path === '' || path === '/' || path === '/objects' || path.indexOf('/objects/') === 0 ||
      path === '/admin' || (path.indexOf('/admin/') === 0 && path.indexOf('payment') === -1 && path.indexOf('checkout') === -1);
    var isBillingPage = !isAdminOrObjects && (path.indexOf('/payment') !== -1 || path.indexOf('/subscri') !== -1 ||
      path.indexOf('/billing') !== -1 || path.indexOf('/checkout') !== -1 || path.indexOf('/pay') !== -1 ||
      path.indexOf('device_plans') !== -1 || path.indexOf('global-track-security') !== -1 ||
      path.indexOf('global_track_security') !== -1);

    function unblockLoadingCurtain(forceHide) {
      try {
        var curtains = document.querySelectorAll('#loading, .loading-overlay, .preloader, .page-loader');
        var hasContent = !!document.querySelector('form, table, .panel, .modal.in, .modal.show, .card, select, button, a[href*="pay"], a[href*="checkout"]');
        if (forceHide || isBillingPage || (path.indexOf('/objects') === -1 && hasContent)) {
          if (forceHide && !document.getElementById('__vipGpsHideLoader')) {
            var hideCss = document.createElement('style');
            hideCss.id = '__vipGpsHideLoader';
            hideCss.textContent = '#loading,.loading-overlay,.preloader,.page-loader{display:none!important;visibility:hidden!important;opacity:0!important;pointer-events:none!important}';
            (document.head || document.documentElement).appendChild(hideCss);
          }
          for (var ci = 0; ci < curtains.length; ci++) {
            var el = curtains[ci];
            if (!el) continue;
            el.style.setProperty('display', 'none', 'important');
            el.style.setProperty('visibility', 'hidden', 'important');
            el.style.setProperty('opacity', '0', 'important');
            el.style.setProperty('pointer-events', 'none', 'important');
          }
          if (document.body) document.body.classList.remove('loading');
        }
      } catch (e) {}
    }

    if (isBillingPage) {
      unblockLoadingCurtain(true);
      setTimeout(function() { unblockLoadingCurtain(true); }, 450);
      setTimeout(function() { unblockLoadingCurtain(true); }, 1200);
      setTimeout(function() { unblockLoadingCurtain(true); }, 2400);
    }

    function isVisibleLoginInput(el) {
      if (!el || el.disabled) return false;
      var style = window.getComputedStyle ? window.getComputedStyle(el) : null;
      if (style && (style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0')) return false;
      var rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
      if (!(el.offsetParent !== null || (rect && rect.width > 0 && rect.height > 0))) return false;
      var modal = el.closest ? el.closest('.modal') : null;
      if (modal && !modal.classList.contains('in') && !modal.classList.contains('show')) return false;
      var form = el.closest ? el.closest('form') : null;
      var action = form ? (form.getAttribute('action') || '').toLowerCase() : '';
      var isLoginRoute = path === '' || path === '/' || path.indexOf('login') !== -1 || path.indexOf('auth') !== -1 ||
        action.indexOf('auth') !== -1 || action.indexOf('login') !== -1;
      if (isLoginRoute) return true;
      return !!(form && form.querySelector('input[name="login"], input[name="email"], input[name="username"]'));
    }

    function setReactSafe(el, value) {
      if (!el) return;
      try {
        var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
        if (setter) setter.call(el, value); else el.value = value;
      } catch (e) {
        el.value = value;
      }
      try {
        el.dispatchEvent(new Event('input', { bubbles: true }));
        el.dispatchEvent(new Event('change', { bubbles: true }));
      } catch (e) {}
    }

    var passInputs = document.querySelectorAll('input[type="password"]');
    var passInput = null;
    for (var pi = 0; pi < passInputs.length; pi++) {
      if (isVisibleLoginInput(passInputs[pi])) { passInput = passInputs[pi]; break; }
    }

    if (passInput && userId && passVal) {
      if (window.__vipGpsAutoLoginSubmitted) return;
      window.__vipGpsAutoLoginSubmitted = true;
      unblockLoadingCurtain(true);
      var form = passInput.closest ? passInput.closest('form') : document.querySelector('form');
      var userInput = (form || document).querySelector('input[name="login"], input[name="email"], input[name="username"], input[type="email"], input[type="text"]');
      if (userInput) setReactSafe(userInput, userId);
      setReactSafe(passInput, passVal);
      var rem = (form || document).querySelector('input[name="remember_me"], input[name="remember"]');
      if (rem) rem.checked = true;
      setTimeout(function() {
        try {
          var submitBtn = form ? form.querySelector('button[type="submit"], input[type="submit"]') : null;
          if (submitBtn) {
            submitBtn.click();
          } else if (form) {
            if (typeof form.requestSubmit === 'function') form.requestSubmit(); else form.submit();
          }
        } catch (e) {}
      }, 150);
      return;
    }

    var targetIsPortalShell = !targetCheckout || /\/(?:objects|admin|login)(?:[/?#]|$)/i.test(targetCheckout);
    function hasOpenBillingModalNow() {
      var modals = document.querySelectorAll('.modal.in, .modal.show');
      for (var mi = 0; mi < modals.length; mi++) {
        var mod = modals[mi];
        var mTxt = ((mod.innerHTML || '') + ' ' + (mod.innerText || '')).toLowerCase();
        if (mTxt.indexOf('payment') !== -1 || mTxt.indexOf('checkout') !== -1 ||
            mTxt.indexOf('paystation') !== -1 || mTxt.indexOf('global track') !== -1 ||
            mTxt.indexOf('subscri') !== -1 || mTxt.indexOf('plan') !== -1) {
          return true;
        }
      }
      return false;
    }

    function findBestDomBillingTrigger() {
      var els = document.querySelectorAll('a, button, li, [data-url], [data-href], [data-modal], [onclick]');
      var bestUrl = null;
      var bestEl = null;
      var bestScore = 0;
      for (var i = 0; i < els.length; i++) {
        var el = els[i];
        var rawCandidates = [
          el.getAttribute('data-url') || '',
          el.getAttribute('data-href') || '',
          el.getAttribute('href') || ''
        ];
        var dm = (el.getAttribute('data-modal') || '').toLowerCase();
        var oc = el.getAttribute('onclick') || '';
        var ocMatch = oc.match(/https?:\/\/[^"'\s)]+|\/[a-zA-Z0-9_/\-.?=&%]+/);
        if (ocMatch && ocMatch[0]) rawCandidates.push(ocMatch[0]);
        var txt = (el.innerText || el.textContent || '').toLowerCase();
        for (var ci = 0; ci < rawCandidates.length; ci++) {
          var raw = (rawCandidates[ci] || '').trim();
          if (!raw || raw === '#' || raw.toLowerCase().indexOf('javascript:') === 0) continue;
          var low = raw.toLowerCase();
          if (/\/(?:objects|admin|login|logout|events|history|reports)(?:[/?#]|$)/i.test(low)) continue;
          var sc = 0;
          if (low.indexOf('paystation') !== -1 || txt.indexOf('paystation') !== -1 || txt.indexOf('global track') !== -1) sc += 160;
          if (low.indexOf('payments/checkout') !== -1) sc += 130;
          if (low.indexOf('payments/subscriptions') !== -1 || low.indexOf('device_plans') !== -1) sc += 90;
          if (low.indexOf('subscri') !== -1 || low.indexOf('payment') !== -1 || low.indexOf('billing') !== -1 || low.indexOf('checkout') !== -1) sc += 60;
          if (dm.indexOf('subscri') !== -1 || dm.indexOf('payment') !== -1 || dm.indexOf('billing') !== -1 || dm.indexOf('plan') !== -1) sc += 40;
          if (txt.indexOf('pay bill') !== -1 || txt.indexOf('subscription') !== -1 || txt.indexOf('billing') !== -1 || txt.indexOf('renew') !== -1) sc += 30;
          if (sc > bestScore) {
            bestScore = sc;
            bestUrl = raw;
            bestEl = el;
          }
        }
      }
      return bestScore >= 60 ? { url: bestUrl, el: bestEl } : null;
    }

    function probeBillingRoutesInWebView(onDone) {
      if (typeof window.fetch !== 'function') { onDone(false); return; }
      var routes = ['payments/subscriptions', 'payments/checkout', 'device_plans', 'subscriptions', 'billing'];
      var idx = 0;
      function nextRoute() {
        if (idx >= routes.length) { onDone(false); return; }
        var route = routes[idx++];
        var url = window.location.origin + '/' + route;
        window.fetch(url, { credentials: 'include', redirect: 'follow' })
          .then(function(resp) {
            var finalUrl = (resp && resp.url) ? String(resp.url) : '';
            var isPortal = !finalUrl || /\/(?:objects|admin|login)(?:[/?#]|$)/i.test(finalUrl);
            if (resp && resp.ok && !isPortal) {
              return resp.text().then(function(html) {
                var ext = html.match(/https?:\/\/[^\s"'<>]*(?:paystation|sslcommerz|bkash|nagad|aamarpay|shurjopay|uddoktapay)[^\s"'<>]*/i);
                if (ext && ext[0]) {
                  window.location.href = ext[0];
                  onDone(true);
                  return;
                }
                window.location.href = finalUrl;
                onDone(true);
              });
            }
            nextRoute();
          })
          .catch(function() { nextRoute(); });
      }
      nextRoute();
    }

    if (!isBillingPage && !hasOpenBillingModalNow() && !window.__vipGpsRedirectedToCheckout) {
      window.__vipGpsRedirectedToCheckout = true;
      var attemptKey = '__vipGpsCheckoutAttempts';
      var attempts = 0;
      try { attempts = parseInt(window.sessionStorage.getItem(attemptKey) || '0', 10) || 0; } catch (e) {}

      var domHit = findBestDomBillingTrigger();
      var gModal = window['$' + 'modal'];
      if (attempts === 0 && !targetIsPortalShell) {
        try { window.sessionStorage.setItem(attemptKey, '1'); } catch (e) {}
        window.location.href = targetCheckout;
        return;
      }

      if (attempts === 1) {
        try { window.sessionStorage.setItem(attemptKey, '2'); } catch (e) {}
        if (domHit && domHit.url) {
          var triedDomKey = '__vipGpsTriedDom_' + domHit.url;
          var alreadyDom = false;
          try { alreadyDom = !!window.sessionStorage.getItem(triedDomKey); } catch (e) {}
          if (!alreadyDom) {
            try { window.sessionStorage.setItem(triedDomKey, '1'); } catch (e) {}
            if (gModal && typeof gModal.getModalContent === 'function') {
              unblockLoadingCurtain(true);
              try { gModal.getModalContent({ url: domHit.url }); } catch (e) {}
            } else if (domHit.el) {
              try { domHit.el.click(); } catch (e) {}
            } else {
              window.location.href = domHit.url;
              return;
            }
          }
        }
        probeBillingRoutesInWebView(function(navigated) {
          if (!navigated) {
            setTimeout(function() {
              if (!hasOpenBillingModalNow() && isAdminOrObjects && window.VipGpsCheckoutBridge && typeof window.VipGpsCheckoutBridge.onPortalShellBlocked === 'function') {
                window.VipGpsCheckoutBridge.onPortalShellBlocked(window.location.pathname || '/objects');
              }
            }, 3500);
          }
        });
        return;
      }

      unblockLoadingCurtain(true);
      setTimeout(function() { unblockLoadingCurtain(true); }, 1000);
      probeBillingRoutesInWebView(function(navigated) {
        if (!navigated) {
          setTimeout(function() {
            if (!hasOpenBillingModalNow() && isAdminOrObjects && window.VipGpsCheckoutBridge && typeof window.VipGpsCheckoutBridge.onPortalShellBlocked === 'function') {
              window.VipGpsCheckoutBridge.onPortalShellBlocked(window.location.pathname || '/objects');
            }
          }, 2500);
        }
      });
    }
  } catch (e) {}
})();
""".trimIndent()
}

internal fun buildPayStationAmountCheckJs(expectedMonthlyTotal: Double? = null): String {
    val maxMonthlyThreshold = ((expectedMonthlyTotal ?: 0.0).coerceAtLeast(0.0)) * 2.5
    return """
(function() {
  try {
    var threshold = $maxMonthlyThreshold;
    var observer = null;
    function scanCheckoutAmount() {
      try {
        if (window.__vipGpsYearlyCheckDone) {
          if (observer) { try { observer.disconnect(); } catch (e) {} }
          return;
        }
        var text = (document.body && document.body.innerText) ? document.body.innerText : '';
        if (!text || text.length < 4) return;
        var totalRe = /(?:grand\s*total|net\s*payable|payable\s*amount|total\s*amount|total|মোট)[\s\S]{0,48}(?:bdt|tk\.?|taka|৳)?\s*([0-9][0-9,]*(?:\.[0-9]+)?)/gi;
        var totalVals = [];
        var m;
        while ((m = totalRe.exec(text)) !== null) {
          var v = parseFloat(String(m[1]).replace(/,/g, ''));
          if (!isNaN(v) && v >= 1) totalVals.push(v);
        }
        var detected = null;
        if (totalVals.length > 0) {
          detected = Math.max.apply(null, totalVals);
        } else {
          var curRe = /(?:bdt|tk\.?|taka|৳)\s*([0-9][0-9,]*(?:\.[0-9]+)?)|([0-9][0-9,]*(?:\.[0-9]+)?)\s*(?:bdt|tk\.?|taka|৳)/gi;
          var curVals = [];
          while ((m = curRe.exec(text)) !== null) {
            var raw = m[1] || m[2] || '';
            var cv = parseFloat(String(raw).replace(/,/g, ''));
            if (!isNaN(cv) && cv >= 1) curVals.push(cv);
          }
          if (curVals.length > 0) {
            detected = Math.max.apply(null, curVals);
          }
        }
        var hasMonthOnlyText = /(?:1\s*month|1month|per\s*month|monthly|১\s*মাস|মাসিক)/i.test(text) &&
          !/(?:12\s*month|12month|1\s*year|1year|yearly|annual|১২\s*মাস|১\s*বছর|বার্ষিক|বাৎসরিক)/i.test(text);
        var amountLooksMonthly = (threshold > 0 && detected !== null && detected > 0 && detected <= threshold);
        var textLooksMonthly = hasMonthOnlyText && (threshold <= 0 || detected === null || detected <= threshold);
        if (amountLooksMonthly || textLooksMonthly) {
          window.__vipGpsYearlyCheckDone = true;
          if (observer) { try { observer.disconnect(); } catch (e) {} }
          if (window.VipGpsCheckoutBridge && typeof window.VipGpsCheckoutBridge.onYearlyAmountMismatch === 'function') {
            window.VipGpsCheckoutBridge.onYearlyAmountMismatch(detected !== null && detected > 0 ? detected : 0);
          }
        } else if (threshold > 0 && detected !== null && detected > threshold) {
          window.__vipGpsYearlyCheckDone = true;
          if (observer) { try { observer.disconnect(); } catch (e) {} }
        }
      } catch (e) {}
    }
    scanCheckoutAmount();
    if (typeof MutationObserver === 'function') {
      var target = document.body || document.documentElement;
      if (target) {
        observer = new MutationObserver(function() { scanCheckoutAmount(); });
        observer.observe(target, { childList: true, subtree: true, characterData: true });
        setTimeout(function() { if (observer) { try { observer.disconnect(); } catch (e) {} } }, 8000);
      }
    }
    [150, 500, 1100, 2000, 3200, 4500].forEach(function(ms) {
      setTimeout(scanCheckoutAmount, ms);
    });
  } catch (e) {}
})();
""".trimIndent()
}




