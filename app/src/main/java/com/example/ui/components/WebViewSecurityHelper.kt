package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.webkit.WebSettings

/**
 * Shared WebView hardening & navigation validation helpers so embedded web portals, maps,
 * and payment gateways stay protected against local file access, intent redirection, and unsafe URI schemes.
 */
object WebViewSecurityHelper {

    private val DANGEROUS_SCHEMES = setOf(
        "file",
        "content",
        "javascript",
        "vbscript",
        "data"
    )

    private val ALLOWED_EXTERNAL_SCHEMES = setOf(
        "tel",
        "mailto",
        "sms",
        "geo",
        "whatsapp",
        "bkash",
        "nagad",
        "rocket",
        "upay",
        "sslcommerz",
        "market"
    )

    @Suppress("DEPRECATION")
    fun hardenWebSettings(settings: WebSettings, allowGeolocation: Boolean = false) {
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.allowFileAccessFromFileURLs = false
        settings.allowUniversalAccessFromFileURLs = false
        settings.savePassword = false
        settings.saveFormData = false
        settings.setGeolocationEnabled(allowGeolocation)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { settings.safeBrowsingEnabled = true }
        }
    }

    fun isSafeHttpOrHttpsUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val parsed = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase().orEmpty()
        return (scheme == "http" || scheme == "https") && !parsed.host.isNullOrBlank()
    }

    fun isBlockedDangerousScheme(scheme: String?): Boolean {
        val clean = scheme?.trim()?.lowercase().orEmpty()
        return clean in DANGEROUS_SCHEMES
    }

    fun isAllowedExternalScheme(scheme: String?): Boolean {
        val clean = scheme?.trim()?.lowercase().orEmpty()
        return clean in ALLOWED_EXTERNAL_SCHEMES
    }

    /**
     * Parses an `intent://` URI while neutralizing Android Intent Redirection attack vectors:
     * strips explicit component/selector targets and URI grant flags, and enforces BROWSABLE category.
     */
    fun buildSafeExternalIntent(rawIntentUrl: String): Intent? {
        return runCatching {
            val parsed = Intent.parseUri(rawIntentUrl, Intent.URI_INTENT_SCHEME)
            parsed.component = null
            parsed.selector = null
            parsed.addCategory(Intent.CATEGORY_BROWSABLE)
            parsed.flags = (
                parsed.flags and
                    Intent.FLAG_GRANT_READ_URI_PERMISSION.inv() and
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION.inv()
                )
            parsed.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val dataScheme = parsed.data?.scheme?.lowercase()
            if (isBlockedDangerousScheme(dataScheme)) {
                null
            } else {
                parsed
            }
        }.getOrNull()
    }
}
