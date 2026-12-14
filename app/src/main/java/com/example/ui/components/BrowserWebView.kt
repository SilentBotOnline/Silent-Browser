package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.download.DetectedMediaStream
import com.example.data.download.MediaSnifferBridge
import com.example.data.download.SilentDownloadJsBridge
import com.example.data.network.NetworkRequestInterceptor
import com.example.data.privacy.PrivacyEngine
import com.example.model.SafariEngineScripts
import com.example.ui.theme.SilentThemeMode
import com.example.ui.theme.WebViewThemeSyncHelper
import com.example.ui.theme.silentColors
import java.io.ByteArrayInputStream
import java.util.UUID

data class WebViewPageError(
    val url: String,
    val errorCode: Int,
    val description: String,
    val isSslError: Boolean = false,
    val canFallbackToHttp: Boolean = false,
    val isRendererCrash: Boolean = false
)

private sealed interface PendingJsDialog {
    val message: String
    val originUrl: String

    data class Alert(
        override val originUrl: String,
        override val message: String,
        val result: JsResult
    ) : PendingJsDialog

    data class Confirm(
        override val originUrl: String,
        override val message: String,
        val result: JsResult,
        val isBeforeUnload: Boolean = false
    ) : PendingJsDialog

    data class Prompt(
        override val originUrl: String,
        override val message: String,
        val defaultValue: String,
        val result: JsPromptResult
    ) : PendingJsDialog
}

internal object WebViewNavigationHelper {

    fun normalizeTargetUrl(
        rawUrl: String,
        httpsEverywhereEnabled: Boolean,
        bypassHttpsUpgrade: Boolean = false
    ): String {
        val trimmed = rawUrl.trim()
        return if (
            httpsEverywhereEnabled &&
            !bypassHttpsUpgrade &&
            trimmed.startsWith("http://", ignoreCase = true)
        ) {
            "https://" + trimmed.substring(7)
        } else {
            trimmed
        }
    }

    fun buildExternalSchemeIntent(rawUrl: String): Intent? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("file:", ignoreCase = true) ||
            trimmed.startsWith("content:", ignoreCase = true) ||
            trimmed.startsWith("javascript:", ignoreCase = true)
        ) {
            return null
        }
        return runCatching {
            val intent = if (trimmed.startsWith("intent:", ignoreCase = true)) {
                Intent.parseUri(trimmed, Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(trimmed))
            }
            intent.addCategory(Intent.CATEGORY_BROWSABLE)
            intent.component = null
            intent.selector = null
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent
        }.getOrNull()
    }

    fun extractFallbackHttpUrl(intent: Intent?): String? {
        val fallback = intent?.getStringExtra("browser_fallback_url")?.trim() ?: return null
        return if (fallback.startsWith("http://", ignoreCase = true) ||
            fallback.startsWith("https://", ignoreCase = true)
        ) {
            fallback
        } else {
            null
        }
    }

    fun describeSslError(primaryError: Int?): String = when (primaryError) {
        SslError.SSL_EXPIRED -> "Certificate has expired"
        SslError.SSL_IDMISMATCH -> "Hostname mismatch on certificate"
        SslError.SSL_NOTYETVALID -> "Certificate is not yet valid"
        SslError.SSL_UNTRUSTED -> "Untrusted certificate authority"
        SslError.SSL_DATE_INVALID -> "Invalid certificate date"
        else -> "Untrusted TLS certificate"
    }
}

/**
 * Reusable BrowserWebView component that wraps Android's native WebView,
 * providing isolated per-tab state, DNT: 1 / Sec-GPC header attachment,
 * main-frame-only error reporting, strict SSL cancellation, target="_blank" tab opening,
 * safe non-HTTP scheme/intent routing, tracker/scam interception, and crash recovery.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserWebView(
    url: String,
    tabId: String = "default_tab",
    isIncognito: Boolean = false,
    javascriptEnabled: Boolean = true,
    adblockEnabled: Boolean = true,
    fingerprintEnabled: Boolean = true,
    doNotTrackEnabled: Boolean = true,
    httpsEverywhereEnabled: Boolean = true,
    thirdPartyCookiesBlocked: Boolean = true,
    antiScamEnabled: Boolean = true,
    extensionScripts: String = "",
    userAgent: String = "",
    isIphoneSafariProfile: Boolean = false,
    requestDesktopSite: Boolean = false,
    profileFingerprintShim: String = "",
    deviceModeKey: String = "",
    blockPopupsEnabled: Boolean = true,
    isReaderMode: Boolean = false,
    readerFontSize: Int = 18,
    readerTheme: String = "light",
    onProgressChanged: (progress: Int, isLoading: Boolean) -> Unit = { _, _ -> },
    onPageFinished: (url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit = { _, _, _, _ -> },
    onOpenNewTab: (String) -> Unit = {},
    onOpenPrivateTab: (String) -> Unit = {},
    allowedHttpHosts: Set<String> = emptySet(),
    onAllowHttpHost: (String) -> Unit = {},
    onSearchFallback: (String) -> Unit = {},
    onBlockedTracker: (String) -> Unit = {},
    onBlockedThreat: (String) -> Unit = {},
    onDntHeaderAttached: () -> Unit = {},
    onDownloadRequested: (url: String, userAgent: String?, contentDisposition: String?, mimeType: String?, contentLength: Long) -> Unit = { _, _, _, _, _ -> },
    onDownloadWithContext: (url: String, userAgent: String?, contentDisposition: String?, mimeType: String?, contentLength: Long, refererUrl: String, cookieHeader: String?) -> Unit = { url, ua, disp, mime, len, _, _ ->
        onDownloadRequested(url, ua, disp, mime, len)
    },
    onBlobDownloadReady: (fileName: String, mimeType: String, base64Data: String, sourceUrl: String) -> Unit = { _, _, _, _ -> },
    smartVideoSnifferEnabled: Boolean = true,
    onMediaDetected: (DetectedMediaStream) -> Unit = {},
    onWebViewCreated: (WebView) -> Unit = {},
    onRendererRecovered: () -> Unit = {},
    onVerticalScrollDelta: (deltaY: Int, scrollY: Int) -> Unit = { _, _ -> },
    savedState: Bundle? = null,
    backgroundColor: Int = android.graphics.Color.WHITE,
    themeKey: String = "white",
    modifier: Modifier = Modifier
) {
    val silent = MaterialTheme.silentColors
    var renderProcessCrashCount by remember(tabId) { mutableIntStateOf(0) }
    var pendingRecoveryUrl by remember(tabId) { mutableStateOf<String?>(null) }
    var pageError by remember(tabId) { mutableStateOf<WebViewPageError?>(null) }
    var bypassHttpsForUrl by remember(tabId) { mutableStateOf<String?>(null) }
    var longPressedLinkUrl by remember(tabId) { mutableStateOf<String?>(null) }
    var longPressedHitType by remember(tabId) { mutableIntStateOf(WebView.HitTestResult.UNKNOWN_TYPE) }
    var activeWebView by remember(tabId) { mutableStateOf<WebView?>(null) }
    val latestOnVerticalScrollDelta by rememberUpdatedState(onVerticalScrollDelta)

    // External app launch confirmation prompt (intent://, tel:, mailto:, market://)
    var pendingExternalAppRequest by remember(tabId) { mutableStateOf<Pair<String, Intent>?>(null) }

    // On-demand WebRTC camera/microphone permission request
    var pendingWebPermissionDialog by remember(tabId) { mutableStateOf<PermissionRequest?>(null) }
    var activeRuntimeWebPermission by remember(tabId) { mutableStateOf<PermissionRequest?>(null) }
    val webPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val req = activeRuntimeWebPermission
        activeRuntimeWebPermission = null
        if (req != null) {
            val grantedResources = req.resources.filter { res ->
                when (res) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                        grants[Manifest.permission.CAMERA] == true ||
                            ContextCompat.checkSelfPermission(activeWebView?.context ?: return@filter false, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                        grants[Manifest.permission.RECORD_AUDIO] == true ||
                            ContextCompat.checkSelfPermission(activeWebView?.context ?: return@filter false, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    else -> false
                }
            }.toTypedArray()
            if (grantedResources.isNotEmpty()) {
                req.grant(grantedResources)
            } else {
                req.deny()
            }
        }
    }

    // On-demand WebView Geolocation permission request
    var pendingGeoDialog by remember(tabId) { mutableStateOf<Pair<String, GeolocationPermissions.Callback>?>(null) }
    var activeRuntimeGeoRequest by remember(tabId) { mutableStateOf<Pair<String, GeolocationPermissions.Callback>?>(null) }
    val geoPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val req = activeRuntimeGeoRequest
        activeRuntimeGeoRequest = null
        if (req != null) {
            val allowed = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            req.second.invoke(req.first, allowed, false)
        }
    }

    // File upload chooser (zero storage permission via Android Document Picker)
    var pendingFilePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFilePathCallback?.onReceiveValue(if (uris.isNullOrEmpty()) null else uris.toTypedArray())
        pendingFilePathCallback = null
    }

    // Fullscreen custom view holder for HTML5 video
    var customFullscreenView by remember(tabId) { mutableStateOf<View?>(null) }
    var customViewCallback by remember(tabId) { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var pendingJsDialog by remember(tabId) { mutableStateOf<PendingJsDialog?>(null) }
    var jsPromptInput by remember(tabId) { mutableStateOf("") }
    val pendingPopupWebViews = remember(tabId) { mutableListOf<WebView>() }
    val latestOnRendererRecovered by rememberUpdatedState(onRendererRecovered)

    val latestOnProgressChanged by rememberUpdatedState(onProgressChanged)
    val latestOnPageFinished by rememberUpdatedState(onPageFinished)
    val latestOnOpenNewTab by rememberUpdatedState(onOpenNewTab)
    val latestOnOpenPrivateTab by rememberUpdatedState(onOpenPrivateTab)
    val latestAllowedHttpHosts by rememberUpdatedState(allowedHttpHosts)
    val latestOnAllowHttpHost by rememberUpdatedState(onAllowHttpHost)
    val latestOnBlockedTracker by rememberUpdatedState(onBlockedTracker)
    val latestOnBlockedThreat by rememberUpdatedState(onBlockedThreat)
    val latestOnDntHeaderAttached by rememberUpdatedState(onDntHeaderAttached)
    val latestOnDownloadRequested by rememberUpdatedState(onDownloadRequested)
    val latestOnDownloadWithContext by rememberUpdatedState(onDownloadWithContext)
    val latestOnBlobDownloadReady by rememberUpdatedState(onBlobDownloadReady)
    val latestSmartVideoSniffer by rememberUpdatedState(smartVideoSnifferEnabled)
    val latestOnMediaDetected by rememberUpdatedState(onMediaDetected)
    val latestExtensionScripts by rememberUpdatedState(extensionScripts)
    val latestAdblock by rememberUpdatedState(adblockEnabled)
    val latestFingerprint by rememberUpdatedState(fingerprintEnabled)
    val latestDnt by rememberUpdatedState(doNotTrackEnabled)
    val latestHttpsEverywhere by rememberUpdatedState(httpsEverywhereEnabled)
    val latestAntiScam by rememberUpdatedState(antiScamEnabled)
    val latestThirdPartyCookiesBlocked by rememberUpdatedState(thirdPartyCookiesBlocked)
    val latestIncognito by rememberUpdatedState(isIncognito)
    val latestIphoneSafariProfile by rememberUpdatedState(isIphoneSafariProfile)
    val latestRequestDesktopSite by rememberUpdatedState(requestDesktopSite)
    val latestProfileFingerprintShim by rememberUpdatedState(profileFingerprintShim)
    val latestBlockPopups by rememberUpdatedState(blockPopupsEnabled)
    val latestReaderMode by rememberUpdatedState(isReaderMode)
    val latestReaderFontSize by rememberUpdatedState(readerFontSize)
    val latestReaderTheme by rememberUpdatedState(readerTheme)
    val latestThemeState = rememberUpdatedState(SilentThemeMode.fromKey(themeKey))
    var hadReaderModeActive by remember(tabId) { mutableStateOf(false) }

    LaunchedEffect(url) {
        pageError = null
    }

    LaunchedEffect(isReaderMode, readerFontSize, readerTheme, activeWebView) {
        val wv = activeWebView ?: return@LaunchedEffect
        if (isReaderMode || hadReaderModeActive) {
            hadReaderModeActive = isReaderMode
            wv.evaluateJavascript(
                SafariEngineScripts.buildReaderModeScript(
                    enable = isReaderMode,
                    fontSizePx = readerFontSize,
                    themeKey = readerTheme
                ),
                null
            )
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, activeWebView) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = activeWebView ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching {
                    wv.onPause()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, true)
                    }
                }
                Lifecycle.Event.ON_RESUME -> runCatching {
                    wv.onResume()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFilePathCallback?.onReceiveValue(null)
            pendingFilePathCallback = null
            pendingWebPermissionDialog?.deny()
            pendingWebPermissionDialog = null
            activeRuntimeWebPermission?.deny()
            activeRuntimeWebPermission = null
            pendingGeoDialog?.let { it.second.invoke(it.first, false, false) }
            pendingGeoDialog = null
            activeRuntimeGeoRequest?.let { it.second.invoke(it.first, false, false) }
            activeRuntimeGeoRequest = null
            when (val jsDlg = pendingJsDialog) {
                is PendingJsDialog.Alert -> runCatching { jsDlg.result.cancel() }
                is PendingJsDialog.Confirm -> runCatching { jsDlg.result.cancel() }
                is PendingJsDialog.Prompt -> runCatching { jsDlg.result.cancel() }
                null -> Unit
            }
            pendingJsDialog = null
            pendingPopupWebViews.toList().forEach { popup ->
                runCatching {
                    popup.stopLoading()
                    (popup.parent as? ViewGroup)?.removeView(popup)
                    popup.destroy()
                }
            }
            pendingPopupWebViews.clear()
        }
    }

    fun normalizeUrl(rawUrl: String): String {
        val host = PrivacyEngine.extractHost(rawUrl)
        val bypass = (host != null && host in latestAllowedHttpHosts) ||
            (bypassHttpsForUrl != null && rawUrl.equals(bypassHttpsForUrl, ignoreCase = true))
        return WebViewNavigationHelper.normalizeTargetUrl(
            rawUrl = rawUrl,
            httpsEverywhereEnabled = latestHttpsEverywhere,
            bypassHttpsUpgrade = bypass
        )
    }

    fun buildNavigationHeaders(dnt: Boolean): Map<String, String> {
        val headers = PrivacyEngine.buildPrivacyHeaders(dnt).toMutableMap()
        if (latestIphoneSafariProfile) {
            headers.keys.toList().forEach { key ->
                if (key.equals("X-Requested-With", ignoreCase = true) ||
                    key.startsWith("Sec-CH-UA", ignoreCase = true)
                ) {
                    headers.remove(key)
                }
            }
        }
        return headers
    }

    Box(modifier = modifier.fillMaxSize()) {
        key(tabId, renderProcessCrashCount) {
            var lastRequestedUrl by remember { mutableStateOf("") }
            var defaultSystemUserAgent by remember { mutableStateOf("") }
            var lastAppliedTheme by remember { mutableStateOf<SilentThemeMode?>(null) }
            var lastAppliedSafariProfile by remember { mutableStateOf(isIphoneSafariProfile) }
            var lastAppliedDesktopMode by remember { mutableStateOf(requestDesktopSite) }
            var lastAppliedDeviceModeKey by remember { mutableStateOf(deviceModeKey) }

            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("browser_webview"),
                factory = { ctx ->
                    runCatching { WebView.setWebContentsDebuggingEnabled(com.aistudio.silentbrowser.xkpztv.BuildConfig.DEBUG) }
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                        }
                        val initBg = latestThemeState.value.surfaceColorInt
                        setBackgroundColor(if (initBg != 0) initBg else backgroundColor)
                        WebViewThemeSyncHelper.applyTheme(this, latestThemeState.value)
                        lastAppliedTheme = latestThemeState.value

                        runCatching {
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(
                                this,
                                !latestThirdPartyCookiesBlocked && !latestIncognito
                            )
                        }

                        settings.apply {
                            this.javaScriptEnabled = javascriptEnabled
                            domStorageEnabled = true
                            @Suppress("DEPRECATION")
                            databaseEnabled = !latestIncognito
                            allowFileAccess = false
                            allowContentAccess = false
                            @Suppress("DEPRECATION")
                            allowFileAccessFromFileURLs = false
                            @Suppress("DEPRECATION")
                            allowUniversalAccessFromFileURLs = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            setSupportMultipleWindows(true)
                            javaScriptCanOpenWindowsAutomatically = !latestBlockPopups
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            cacheMode = if (latestIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                            @Suppress("DEPRECATION")
                            saveFormData = false
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                safeBrowsingEnabled = latestAntiScam
                            }
                            layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING

                            if (userAgent.isNotBlank()) {
                                userAgentString = userAgent
                            }
                            if (latestIphoneSafariProfile) {
                                runCatching {
                                    if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                                        WebSettingsCompat.setRequestedWithHeaderOriginAllowList(this, emptySet())
                                    }
                                }
                            }
                        }

                        val pendingBlobFileNames = java.util.concurrent.ConcurrentHashMap<String, String>()
                        addJavascriptInterface(
                            SilentDownloadJsBridge(
                                onVideoDetected = { mediaUrl, title, mime, resolution ->
                                    if (latestSmartVideoSniffer) {
                                        val resolvedMime = mime.ifBlank { MediaSnifferBridge.inferMimeTypeFromUrl(mediaUrl) }
                                        latestOnMediaDetected(
                                            DetectedMediaStream(
                                                id = UUID.nameUUIDFromBytes(mediaUrl.toByteArray()).toString(),
                                                url = mediaUrl,
                                                title = title,
                                                mimeType = resolvedMime,
                                                resolutionLabel = resolution,
                                                sourcePageUrl = url
                                            )
                                        )
                                    }
                                },
                                onBlobDataReady = { requestId, fileName, mime, b64 ->
                                    val resolvedName = pendingBlobFileNames.remove(requestId)
                                        ?.takeIf { it.isNotBlank() }
                                        ?: fileName
                                    latestOnBlobDownloadReady(resolvedName, mime, b64, url)
                                }
                            ),
                            MediaSnifferBridge.JS_BRIDGE_NAME
                        )

                        setOnLongClickListener {
                            val result = hitTestResult
                            val linkUrl = when (result.type) {
                                WebView.HitTestResult.SRC_ANCHOR_TYPE,
                                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE,
                                WebView.HitTestResult.IMAGE_TYPE -> result.extra
                                else -> null
                            }
                            if (!linkUrl.isNullOrBlank() &&
                                (linkUrl.startsWith("http://", ignoreCase = true) ||
                                    linkUrl.startsWith("https://", ignoreCase = true))
                            ) {
                                longPressedHitType = result.type
                                longPressedLinkUrl = linkUrl
                                true
                            } else {
                                false
                            }
                        }

                        setDownloadListener { downloadUrl, ua, contentDisposition, mimetype, contentLength ->
                            val cleanUrl = downloadUrl.orEmpty().trim()
                            if (cleanUrl.startsWith("blob:", ignoreCase = true) ||
                                cleanUrl.startsWith("data:", ignoreCase = true)
                            ) {
                                val reqId = UUID.randomUUID().toString()
                                val guessName = com.example.data.download.DownloadManagerEngine
                                    .resolveDownloadFileName("export_file", contentDisposition, mimetype)
                                pendingBlobFileNames[reqId] = guessName
                                evaluateJavascript(
                                    MediaSnifferBridge.buildBlobFetchScript(
                                        blobUrl = cleanUrl,
                                        suggestedFileName = guessName,
                                        fallbackMimeType = mimetype.orEmpty(),
                                        requestId = reqId
                                    ),
                                    null
                                )
                            } else {
                                val cookies = runCatching {
                                    CookieManager.getInstance().getCookie(cleanUrl)
                                }.getOrNull()
                                val referer = this.url ?: url
                                latestOnDownloadWithContext(
                                    cleanUrl,
                                    ua ?: this.settings.userAgentString,
                                    contentDisposition,
                                    mimetype,
                                    contentLength,
                                    referer,
                                    cookies
                                )
                            }
                        }

                        setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                            latestOnVerticalScrollDelta(scrollY - oldScrollY, scrollY)
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString()
                                val decision = PrivacyEngine.evaluateRequest(
                                    url = reqUrl,
                                    adblockEnabled = latestAdblock,
                                    antiScamEnabled = latestAntiScam
                                )
                                if (decision.blocked && (
                                        decision.category == com.example.data.privacy.RequestBlockCategory.SCAM_PHISHING ||
                                            decision.category == com.example.data.privacy.RequestBlockCategory.CRYPTOMINER_BOT
                                        )
                                ) {
                                    latestOnBlockedThreat(reqUrl ?: decision.host)
                                    return if (request?.isForMainFrame == true) {
                                        WebResourceResponse(
                                            "text/html",
                                            "UTF-8",
                                            ByteArrayInputStream(
                                                "<html><body style='background:#FFFFFF;color:#17231C;font-family:sans-serif;padding:24px;'><div style='border:1px solid #E5EAE7;border-radius:12px;padding:20px;background:#F5F7F6;'><h2 style='color:#B42318;margin-top:0;'>Silent Shield Blocked Threat</h2><p>Intercepted <strong>${decision.category.label}</strong> on host <code>${decision.host}</code>.</p><p style='color:#667085;font-size:13px;'>Rule: ${decision.matchedRule}</p></div></body></html>".toByteArray()
                                            )
                                        )
                                    } else {
                                        WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                                    }
                                }
                                if (decision.blocked) {
                                    latestOnBlockedTracker(reqUrl ?: decision.host)
                                    return WebResourceResponse(
                                        "text/plain",
                                        "UTF-8",
                                        ByteArrayInputStream(ByteArray(0))
                                    )
                                }
                                if (latestDnt && reqUrl != null && reqUrl.startsWith("http")) {
                                    NetworkRequestInterceptor.recordWebViewDntRequest()
                                    latestOnDntHeaderAttached()
                                }
                                if (latestSmartVideoSniffer && reqUrl != null &&
                                    MediaSnifferBridge.isDetectableMediaUrl(reqUrl)
                                ) {
                                    latestOnMediaDetected(
                                        DetectedMediaStream(
                                            id = UUID.nameUUIDFromBytes(reqUrl.toByteArray()).toString(),
                                            url = reqUrl,
                                            title = view?.title ?: "Detected Video Stream",
                                            mimeType = MediaSnifferBridge.inferMimeTypeFromUrl(reqUrl),
                                            sourcePageUrl = url
                                        )
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, pageUrl, favicon)
                                if (pageUrl != null && !pageUrl.startsWith("data:")) {
                                    pageError = null
                                }
                                latestOnProgressChanged(15, true)
                                if (latestProfileFingerprintShim.isNotBlank()) {
                                    runCatching { view?.evaluateJavascript(latestProfileFingerprintShim, null) }
                                }
                                if (latestIphoneSafariProfile) {
                                    view?.evaluateJavascript(
                                        SafariEngineScripts.buildSafariShimScript(latestRequestDesktopSite),
                                        null
                                    )
                                }
                                if (latestAdblock) {
                                    view?.evaluateJavascript(PrivacyEngine.AD_BLOCK_COSMETIC_JS, null)
                                }
                                if (latestDnt) {
                                    view?.evaluateJavascript(PrivacyEngine.DNT_NETWORK_INTERCEPTOR_JS, null)
                                }
                                if (latestFingerprint) {
                                    view?.evaluateJavascript(PrivacyEngine.FINGERPRINT_SHIELD_JS, null)
                                }
                                if (latestExtensionScripts.isNotBlank()) {
                                    view?.evaluateJavascript(latestExtensionScripts, null)
                                }
                            }

                            override fun onPageCommitVisible(view: WebView?, pageUrl: String?) {
                                super.onPageCommitVisible(view, pageUrl)
                                view?.let { WebViewThemeSyncHelper.injectColorSchemeCss(it, latestThemeState.value) }
                            }

                            override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                super.onPageFinished(view, pageUrl)
                                view?.let { WebViewThemeSyncHelper.injectColorSchemeCss(it, latestThemeState.value) }
                                latestOnProgressChanged(100, false)
                                latestOnPageFinished(
                                    pageUrl ?: "",
                                    view?.title ?: "",
                                    view?.canGoBack() ?: false,
                                    view?.canGoForward() ?: false
                                )
                                if (latestIphoneSafariProfile) {
                                    view?.evaluateJavascript(
                                        SafariEngineScripts.buildSafariShimScript(latestRequestDesktopSite),
                                        null
                                    )
                                }
                                if (latestAdblock) {
                                    view?.evaluateJavascript(PrivacyEngine.AD_BLOCK_COSMETIC_JS, null)
                                }
                                if (latestDnt) {
                                    view?.evaluateJavascript(PrivacyEngine.DNT_NETWORK_INTERCEPTOR_JS, null)
                                }
                                if (latestFingerprint) {
                                    view?.evaluateJavascript(PrivacyEngine.FINGERPRINT_SHIELD_JS, null)
                                }
                                if (latestExtensionScripts.isNotBlank()) {
                                    view?.evaluateJavascript(latestExtensionScripts, null)
                                }
                                if (latestSmartVideoSniffer) {
                                    view?.evaluateJavascript(MediaSnifferBridge.VIDEO_SNIFFER_JS, null)
                                }
                                if (latestReaderMode) {
                                    hadReaderModeActive = true
                                    view?.evaluateJavascript(
                                        SafariEngineScripts.buildReaderModeScript(
                                            enable = true,
                                            fontSizePx = latestReaderFontSize,
                                            themeKey = latestReaderTheme
                                        ),
                                        null
                                    )
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                super.onReceivedError(view, request, error)
                                // Strictly ignore sub-resource errors (blocked trackers/images/scripts)
                                if (request?.isForMainFrame != true) return

                                val failedUrl = request.url?.toString() ?: url
                                val code = error?.errorCode ?: -1
                                val desc = error?.description?.toString()?.ifBlank { "Unable to reach website" }
                                    ?: "Unable to reach website"
                                Log.w("BrowserWebView", "Main-frame error ($code) for $failedUrl: $desc")
                                latestOnProgressChanged(100, false)
                                val upgradedFromHttp = latestHttpsEverywhere &&
                                    failedUrl.startsWith("https://", ignoreCase = true) &&
                                    (url.startsWith("http://", ignoreCase = true) ||
                                        code == ERROR_CONNECT ||
                                        code == ERROR_FAILED_SSL_HANDSHAKE ||
                                        code == ERROR_TIMEOUT)
                                pageError = WebViewPageError(
                                    url = failedUrl,
                                    errorCode = code,
                                    description = desc,
                                    isSslError = false,
                                    canFallbackToHttp = upgradedFromHttp
                                )
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?
                            ) {
                                super.onReceivedHttpError(view, request, errorResponse)
                                if (request?.isForMainFrame != true) return
                                val statusCode = errorResponse?.statusCode ?: return
                                if (statusCode >= 500) {
                                    Log.w("BrowserWebView", "Main-frame HTTP $statusCode on ${request.url}")
                                }
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?
                            ) {
                                // Play Policy security mandate: NEVER call handler.proceed()
                                handler?.cancel()
                                val failedUrl = error?.url ?: url
                                val primaryErr = error?.primaryError
                                Log.w("BrowserWebView", "Cancelled untrusted SSL handshake ($primaryErr) for $failedUrl")
                                latestOnProgressChanged(100, false)
                                pageError = WebViewPageError(
                                    url = failedUrl,
                                    errorCode = primaryErr ?: -1,
                                    description = WebViewNavigationHelper.describeSslError(primaryErr),
                                    isSslError = true,
                                    canFallbackToHttp = false
                                )
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val urlStr = request?.url?.toString() ?: return false
                                if (latestAntiScam && PrivacyEngine.isScamOrBotThreat(urlStr)) {
                                    latestOnBlockedThreat(urlStr)
                                    return true
                                }
                                if (urlStr.startsWith("file:", ignoreCase = true) ||
                                    urlStr.startsWith("content:", ignoreCase = true)
                                ) {
                                    Log.w("BrowserWebView", "Blocked unsafe local URI navigation: $urlStr")
                                    return true
                                }
                                if (urlStr.startsWith("about:", ignoreCase = true) ||
                                    urlStr.startsWith("data:", ignoreCase = true) ||
                                    urlStr.startsWith("blob:", ignoreCase = true)
                                ) {
                                    return false
                                }
                                if (urlStr.startsWith("http://", ignoreCase = true) ||
                                    urlStr.startsWith("https://", ignoreCase = true)
                                ) {
                                    // Never intercept subframe/iframe navigations cleanly into top-level loadUrl
                                    if (request.isForMainFrame != true) {
                                        return false
                                    }
                                    val target = normalizeUrl(urlStr)
                                    val alreadyHasPrivacyHeaders =
                                        request.requestHeaders?.keys?.any { it.equals("DNT", ignoreCase = true) } == true &&
                                        request.requestHeaders?.keys?.any { it.equals("Sec-GPC", ignoreCase = true) } == true
                                    val isRedirect = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && request.isRedirect
                                    val needsHttpsUpgrade = !target.equals(urlStr, ignoreCase = false)
                                    val isGet = request.method.equals("GET", ignoreCase = true)
                                    if (isGet && !isRedirect && (needsHttpsUpgrade || (latestDnt && !alreadyHasPrivacyHeaders))) {
                                        if (latestDnt) {
                                            val headers = buildNavigationHeaders(true)
                                            NetworkRequestInterceptor.recordWebViewDntRequest()
                                            latestOnDntHeaderAttached()
                                            view?.loadUrl(target, headers)
                                        } else {
                                            view?.loadUrl(target)
                                        }
                                        return true
                                    }
                                    return false
                                }

                                // Non-HTTP schemes: intent://, tel:, mailto:, market://, sms:, etc.
                                val externalIntent = WebViewNavigationHelper.buildExternalSchemeIntent(urlStr)
                                if (externalIntent != null) {
                                    val canResolve = externalIntent.resolveActivity(ctx.packageManager) != null
                                    if (canResolve) {
                                        pendingExternalAppRequest = Pair(urlStr, externalIntent)
                                    } else {
                                        val fallbackUrl = WebViewNavigationHelper.extractFallbackHttpUrl(externalIntent)
                                        if (fallbackUrl != null) {
                                            view?.loadUrl(normalizeUrl(fallbackUrl))
                                        }
                                    }
                                }
                                return true
                            }

                            override fun onReceivedHttpAuthRequest(
                                view: WebView?,
                                handler: android.webkit.HttpAuthHandler?,
                                host: String?,
                                realm: String?
                            ) {
                                val proxySettings = com.example.data.network.ProxyRoutingManager.currentSettings
                                if (
                                    proxySettings.isProxyEnabled &&
                                    (proxySettings.mode == com.example.data.network.ProxyMode.HTTP ||
                                        proxySettings.mode == com.example.data.network.ProxyMode.HTTPS) &&
                                    proxySettings.username.isNotBlank()
                                ) {
                                    handler?.proceed(proxySettings.username, proxySettings.password)
                                } else {
                                    super.onReceivedHttpAuthRequest(view, handler, host, realm)
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    detail?.didCrash() ?: false
                                } else {
                                    true
                                }
                                Log.w(
                                    "BrowserWebView",
                                    "Chromium renderer process exited (didCrash=$didCrash, count=$renderProcessCrashCount)."
                                )
                                val activeUrlSnapshot = view?.url ?: lastRequestedUrl
                                (view?.parent as? ViewGroup)?.removeView(view)
                                try {
                                    view?.stopLoading()
                                    view?.destroy()
                                } catch (_: Throwable) {}
                                latestOnProgressChanged(100, false)

                                if (renderProcessCrashCount >= 2) {
                                    pageError = WebViewPageError(
                                        url = activeUrlSnapshot.ifBlank { url },
                                        errorCode = -1,
                                        description = "Browser tab renderer stopped responding.",
                                        isRendererCrash = true
                                    )
                                } else {
                                    if (!activeUrlSnapshot.isNullOrBlank() && activeUrlSnapshot != "about:blank") {
                                        pendingRecoveryUrl = activeUrlSnapshot
                                    }
                                    latestOnRendererRecovered()
                                }
                                renderProcessCrashCount += 1
                                return true
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                super.onProgressChanged(view, newProgress)
                                latestOnProgressChanged(newProgress, newProgress < 100)
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                super.onReceivedTitle(view, title)
                                if (!title.isNullOrBlank()) {
                                    latestOnPageFinished(
                                        view?.url ?: "",
                                        title,
                                        view?.canGoBack() ?: false,
                                        view?.canGoForward() ?: false
                                    )
                                }
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                if (latestBlockPopups && !isUserGesture) {
                                    return false
                                }
                                val hitTest = view?.hitTestResult
                                val directUrl = if (
                                    hitTest?.type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                                    hitTest?.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                                ) {
                                    hitTest.extra
                                } else {
                                    null
                                }
                                if (!directUrl.isNullOrBlank() &&
                                    (directUrl.startsWith("http://", true) || directUrl.startsWith("https://", true))
                                ) {
                                    latestOnOpenNewTab(directUrl)
                                    return false
                                }

                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                val tempWebView = WebView(ctx).apply {
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            w: WebView?,
                                            req: WebResourceRequest?
                                        ): Boolean {
                                            val target = req?.url?.toString()
                                            if (!target.isNullOrBlank()) {
                                                latestOnOpenNewTab(target)
                                            }
                                            if (w != null) pendingPopupWebViews.remove(w)
                                            runCatching { w?.destroy() }
                                            return true
                                        }

                                        override fun onPageStarted(w: WebView?, u: String?, f: Bitmap?) {
                                            if (!u.isNullOrBlank() && u != "about:blank") {
                                                latestOnOpenNewTab(u)
                                                if (w != null) pendingPopupWebViews.remove(w)
                                                runCatching {
                                                    w?.stopLoading()
                                                    w?.destroy()
                                                }
                                            }
                                        }

                                        override fun onRenderProcessGone(
                                            w: WebView?,
                                            detail: RenderProcessGoneDetail?
                                        ): Boolean {
                                            if (w != null) pendingPopupWebViews.remove(w)
                                            (w?.parent as? ViewGroup)?.removeView(w)
                                            runCatching {
                                                w?.stopLoading()
                                                w?.destroy()
                                            }
                                            return true
                                        }
                                    }
                                }
                                pendingPopupWebViews.add(tempWebView)
                                transport.webView = tempWebView
                                resultMsg.sendToTarget()
                                return true
                            }

                            override fun onJsAlert(
                                view: WebView?,
                                originUrl: String?,
                                message: String?,
                                result: JsResult?
                            ): Boolean {
                                if (result == null) return false
                                when (val prev = pendingJsDialog) {
                                    is PendingJsDialog.Alert -> runCatching { prev.result.cancel() }
                                    is PendingJsDialog.Confirm -> runCatching { prev.result.cancel() }
                                    is PendingJsDialog.Prompt -> runCatching { prev.result.cancel() }
                                    null -> Unit
                                }
                                pendingJsDialog = PendingJsDialog.Alert(
                                    originUrl = originUrl.orEmpty(),
                                    message = message.orEmpty(),
                                    result = result
                                )
                                return true
                            }

                            override fun onJsConfirm(
                                view: WebView?,
                                originUrl: String?,
                                message: String?,
                                result: JsResult?
                            ): Boolean {
                                if (result == null) return false
                                when (val prev = pendingJsDialog) {
                                    is PendingJsDialog.Alert -> runCatching { prev.result.cancel() }
                                    is PendingJsDialog.Confirm -> runCatching { prev.result.cancel() }
                                    is PendingJsDialog.Prompt -> runCatching { prev.result.cancel() }
                                    null -> Unit
                                }
                                pendingJsDialog = PendingJsDialog.Confirm(
                                    originUrl = originUrl.orEmpty(),
                                    message = message.orEmpty(),
                                    result = result,
                                    isBeforeUnload = false
                                )
                                return true
                            }

                            override fun onJsBeforeUnload(
                                view: WebView?,
                                originUrl: String?,
                                message: String?,
                                result: JsResult?
                            ): Boolean {
                                if (result == null) return false
                                when (val prev = pendingJsDialog) {
                                    is PendingJsDialog.Alert -> runCatching { prev.result.cancel() }
                                    is PendingJsDialog.Confirm -> runCatching { prev.result.cancel() }
                                    is PendingJsDialog.Prompt -> runCatching { prev.result.cancel() }
                                    null -> Unit
                                }
                                pendingJsDialog = PendingJsDialog.Confirm(
                                    originUrl = originUrl.orEmpty(),
                                    message = message?.ifBlank { "Leave this page? Unsaved changes may be lost." }
                                        ?: "Leave this page? Unsaved changes may be lost.",
                                    result = result,
                                    isBeforeUnload = true
                                )
                                return true
                            }

                            override fun onJsPrompt(
                                view: WebView?,
                                originUrl: String?,
                                message: String?,
                                defaultValue: String?,
                                result: JsPromptResult?
                            ): Boolean {
                                if (result == null) return false
                                when (val prev = pendingJsDialog) {
                                    is PendingJsDialog.Alert -> runCatching { prev.result.cancel() }
                                    is PendingJsDialog.Confirm -> runCatching { prev.result.cancel() }
                                    is PendingJsDialog.Prompt -> runCatching { prev.result.cancel() }
                                    null -> Unit
                                }
                                jsPromptInput = defaultValue.orEmpty()
                                pendingJsDialog = PendingJsDialog.Prompt(
                                    originUrl = originUrl.orEmpty(),
                                    message = message.orEmpty(),
                                    defaultValue = defaultValue.orEmpty(),
                                    result = result
                                )
                                return true
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                pendingFilePathCallback?.onReceiveValue(null)
                                pendingFilePathCallback = filePathCallback
                                val acceptTypes = fileChooserParams?.acceptTypes
                                    ?.filter { it.isNotBlank() }
                                    ?.toTypedArray()
                                    ?.takeIf { it.isNotEmpty() }
                                    ?: arrayOf("*/*")
                                return try {
                                    fileChooserLauncher.launch(acceptTypes)
                                    true
                                } catch (_: Throwable) {
                                    pendingFilePathCallback?.onReceiveValue(null)
                                    pendingFilePathCallback = null
                                    false
                                }
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (view == null) {
                                    callback?.onCustomViewHidden()
                                    return
                                }
                                customFullscreenView = view
                                customViewCallback = callback
                            }

                            override fun onHideCustomView() {
                                customViewCallback?.onCustomViewHidden()
                                customViewCallback = null
                                customFullscreenView = null
                            }

                            override fun onPermissionRequest(request: PermissionRequest?) {
                                if (request == null) return
                                val originStr = request.origin?.toString().orEmpty()
                                val blockedSite = latestAntiScam && PrivacyEngine.isScamOrBotThreat(originStr)
                                if (blockedSite) {
                                    request.deny()
                                    latestOnBlockedThreat(originStr)
                                    return
                                }
                                val supportedResources = request.resources.filter {
                                    it == PermissionRequest.RESOURCE_VIDEO_CAPTURE ||
                                        it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                                }
                                if (supportedResources.isEmpty()) {
                                    request.deny()
                                    return
                                }
                                pendingWebPermissionDialog?.deny()
                                pendingWebPermissionDialog = request
                            }

                            override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                                if (pendingWebPermissionDialog == request) {
                                    pendingWebPermissionDialog = null
                                }
                                if (activeRuntimeWebPermission == request) {
                                    activeRuntimeWebPermission = null
                                }
                            }

                            override fun onGeolocationPermissionsShowPrompt(
                                origin: String?,
                                callback: GeolocationPermissions.Callback?
                            ) {
                                if (callback == null || origin.isNullOrBlank()) return
                                if (latestFingerprint || latestIncognito || (latestAntiScam && PrivacyEngine.isScamOrBotThreat(origin))) {
                                    callback.invoke(origin, false, false)
                                    return
                                }
                                pendingGeoDialog = Pair(origin, callback)
                            }

                            override fun onGeolocationPermissionsHidePrompt() {
                                pendingGeoDialog?.let { it.second.invoke(it.first, false, false) }
                                pendingGeoDialog = null
                            }
                        }

                        activeWebView = this
                        onWebViewCreated(this)
                        defaultSystemUserAgent = settings.userAgentString ?: ""
                        if (userAgent.isNotBlank()) {
                            settings.userAgentString = userAgent
                        }
                        val recoveryTarget = pendingRecoveryUrl
                        pendingRecoveryUrl = null
                        val restored = if (recoveryTarget == null && savedState != null && !savedState.isEmpty) {
                            restoreState(savedState) != null
                        } else {
                            false
                        }
                        val initialTarget = recoveryTarget ?: url
                        if (restored) {
                            lastRequestedUrl = url
                        } else if (initialTarget.isNotBlank() && initialTarget != "about:blank") {
                            val target = normalizeUrl(initialTarget)
                            lastRequestedUrl = initialTarget
                            val headers = buildNavigationHeaders(latestDnt)
                            if (headers.isNotEmpty()) {
                                NetworkRequestInterceptor.recordWebViewDntRequest()
                                latestOnDntHeaderAttached()
                                loadUrl(target, headers)
                            } else {
                                loadUrl(target)
                            }
                        }
                    }
                },
                update = { webView ->
                    activeWebView = webView
                    onWebViewCreated(webView)
                    val activeTheme = latestThemeState.value
                    if (lastAppliedTheme != activeTheme) {
                        WebViewThemeSyncHelper.applyTheme(webView, activeTheme)
                        lastAppliedTheme = activeTheme
                    } else {
                        webView.setBackgroundColor(activeTheme.surfaceColorInt)
                    }
                    runCatching {
                        CookieManager.getInstance().setAcceptThirdPartyCookies(
                            webView,
                            !thirdPartyCookiesBlocked && !isIncognito
                        )
                    }

                    val desiredUa = if (userAgent.isNotBlank()) userAgent else defaultSystemUserAgent
                    val uaChanged = desiredUa.isNotBlank() && webView.settings.userAgentString != desiredUa
                    if (uaChanged) {
                        webView.settings.userAgentString = desiredUa
                    }
                    if (webView.settings.javaScriptEnabled != javascriptEnabled) {
                        webView.settings.javaScriptEnabled = javascriptEnabled
                    }
                    if (webView.settings.javaScriptCanOpenWindowsAutomatically != !blockPopupsEnabled) {
                        webView.settings.javaScriptCanOpenWindowsAutomatically = !blockPopupsEnabled
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        webView.settings.safeBrowsingEnabled != antiScamEnabled
                    ) {
                        webView.settings.safeBrowsingEnabled = antiScamEnabled
                    }
                    if (isIphoneSafariProfile) {
                        runCatching {
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(webView.settings, emptySet())
                            }
                        }
                    }
                    val targetCacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                    if (webView.settings.cacheMode != targetCacheMode) {
                        webView.settings.cacheMode = targetCacheMode
                    }

                    val identityToggledOnLoadedPage =
                        lastAppliedSafariProfile != isIphoneSafariProfile ||
                            lastAppliedDesktopMode != requestDesktopSite ||
                            lastAppliedDeviceModeKey != deviceModeKey
                    lastAppliedSafariProfile = isIphoneSafariProfile
                    lastAppliedDesktopMode = requestDesktopSite
                    lastAppliedDeviceModeKey = deviceModeKey

                    if (url.isNotBlank() && url != "about:blank" && url != lastRequestedUrl) {
                        val target = normalizeUrl(url)
                        lastRequestedUrl = url
                        if (target != webView.url) {
                            val headers = buildNavigationHeaders(doNotTrackEnabled)
                            if (headers.isNotEmpty()) {
                                NetworkRequestInterceptor.recordWebViewDntRequest()
                                onDntHeaderAttached()
                                webView.loadUrl(target, headers)
                            } else {
                                webView.loadUrl(target)
                            }
                        }
                    } else if (identityToggledOnLoadedPage && !webView.url.isNullOrBlank() && webView.url != "about:blank") {
                        if (latestProfileFingerprintShim.isNotBlank()) {
                            webView.evaluateJavascript(latestProfileFingerprintShim, null)
                        }
                        webView.reload()
                    }
                },
                onRelease = { webView ->
                    try {
                        if (activeWebView == webView) {
                            activeWebView = null
                        }
                        if (latestIncognito) {
                            webView.clearCache(true)
                            webView.clearFormData()
                            webView.clearHistory()
                        }
                        webView.stopLoading()
                        webView.setDownloadListener(null)
                        webView.setOnLongClickListener(null)
                        webView.setOnScrollChangeListener(null)
                        webView.removeJavascriptInterface(MediaSnifferBridge.JS_BRIDGE_NAME)
                        webView.webChromeClient = null
                        webView.webViewClient = WebViewClient()
                        (webView.parent as? ViewGroup)?.removeView(webView)
                        webView.removeAllViews()
                        webView.destroy()
                    } catch (_: Throwable) {}
                }
            )
        }

        // Main-frame Error & SSL Recovery Overlay
        pageError?.let { err ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(silent.screenBackground.copy(alpha = 0.96f))
                    .padding(20.dp)
                    .testTag("webview_error_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = silent.cardBackground,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (err.isSslError) silent.accentError else silent.badgeWarningBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Page Load Error",
                                tint = if (err.isSslError) silent.accentError else silent.accentWarning,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    err.isSslError -> "CONNECTION NOT PRIVATE (TLS BLOCKED)"
                                    err.isRendererCrash -> "TAB RENDERER RECOVERABLE EXIT"
                                    else -> "PAGE COULD NOT BE LOADED"
                                },
                                color = if (err.isSslError) silent.accentError else silent.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Text(
                            text = err.description,
                            color = silent.textSecondary,
                            fontSize = 12.sp
                        )

                        Text(
                            text = err.url,
                            color = silent.textMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    pageError = null
                                    if (err.isRendererCrash) {
                                        pendingRecoveryUrl = err.url
                                        renderProcessCrashCount = 0
                                    } else {
                                        activeWebView?.reload() ?: run {
                                            pendingRecoveryUrl = err.url
                                            renderProcessCrashCount += 1
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = silent.primaryButtonBackground,
                                    contentColor = silent.primaryButtonContent
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("webview_error_retry_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }

                            if (activeWebView?.canGoBack() == true) {
                                OutlinedButton(
                                    onClick = {
                                        pageError = null
                                        activeWebView?.goBack()
                                    },
                                    border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("webview_error_back_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Go Back", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        pageError = null
                                        onSearchFallback(err.url)
                                    },
                                    border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("webview_error_search_button")
                                ) {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Search Web", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }

                        if (err.canFallbackToHttp && !err.isSslError) {
                            val httpUrl = if (err.url.startsWith("https://", ignoreCase = true)) {
                                "http://" + err.url.substring(8)
                            } else {
                                err.url
                            }
                            OutlinedButton(
                                onClick = {
                                    pageError = null
                                    bypassHttpsForUrl = httpUrl
                                    PrivacyEngine.extractHost(httpUrl)?.let { latestOnAllowHttpHost(it) }
                                    activeWebView?.loadUrl(httpUrl)
                                },
                                border = BorderStroke(1.dp, silent.badgeWarningBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("webview_error_http_fallback_button")
                            ) {
                                Text(
                                    text = "Proceed via HTTP (Site Lacks HTTPS)",
                                    color = silent.accentWarning,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        longPressedLinkUrl?.let { linkTarget ->
            val isImageTarget = longPressedHitType == WebView.HitTestResult.IMAGE_TYPE ||
                longPressedHitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
            val isMediaTarget = MediaSnifferBridge.isDetectableMediaUrl(linkTarget)
            val downloadActionLabel = when {
                isMediaTarget -> "Download Video"
                isImageTarget -> "Download Image"
                else -> "Download Link"
            }
            AlertDialog(
                onDismissRequest = { longPressedLinkUrl = null },
                containerColor = silent.cardBackground,
                title = {
                    Text(
                        text = if (isImageTarget) "MEDIA & LINK ACTIONS" else "LINK ACTIONS",
                        color = silent.accentSuccess,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = linkTarget,
                            color = silent.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Button(
                            onClick = {
                                val wv = activeWebView
                                val cookies = runCatching {
                                    CookieManager.getInstance().getCookie(linkTarget)
                                }.getOrNull()
                                longPressedLinkUrl = null
                                latestOnDownloadWithContext(
                                    linkTarget,
                                    wv?.settings?.userAgentString,
                                    null,
                                    if (isMediaTarget) MediaSnifferBridge.inferMimeTypeFromUrl(linkTarget) else null,
                                    0L,
                                    wv?.url ?: url,
                                    cookies
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("context_download_target_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = silent.primaryButtonBackground,
                                contentColor = silent.primaryButtonContent
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(downloadActionLabel, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                longPressedLinkUrl = null
                                latestOnOpenNewTab(linkTarget)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("context_open_new_tab_button"),
                            border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Open in New Tab", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                longPressedLinkUrl = null
                                latestOnOpenPrivateTab(linkTarget)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("context_open_private_tab_button"),
                            border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Open in Private Tab", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                val ctx = activeWebView?.context
                                val clipboard = ctx?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Link URL", linkTarget))
                                if (ctx != null) {
                                    Toast.makeText(ctx, "Link copied to clipboard", Toast.LENGTH_SHORT).show()
                                }
                                longPressedLinkUrl = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("context_copy_link_button"),
                            border = BorderStroke(1.dp, silent.cardBorder),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Copy Link Address", color = silent.textPrimary, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { longPressedLinkUrl = null }) {
                        Text("Close", color = silent.textMuted)
                    }
                }
            )
        }

        pendingExternalAppRequest?.let { (targetUrl, intent) ->
            val fallbackUrl = WebViewNavigationHelper.extractFallbackHttpUrl(intent)
            AlertDialog(
                onDismissRequest = { pendingExternalAppRequest = null },
                containerColor = silent.cardBackground,
                title = {
                    Text(
                        text = "OPEN IN EXTERNAL APP?",
                        color = silent.accentInfo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                },
                text = {
                    Text(
                        text = "This link wants to open another app outside Silent Browser:\n$targetUrl",
                        color = silent.textSecondary,
                        fontSize = 12.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val ctx = activeWebView?.context
                            pendingExternalAppRequest = null
                            val opened = if (ctx != null) {
                                runCatching {
                                    ctx.startActivity(intent)
                                    true
                                }.getOrDefault(false)
                            } else {
                                false
                            }
                            if (!opened && fallbackUrl != null) {
                                activeWebView?.loadUrl(normalizeUrl(fallbackUrl))
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = silent.primaryButtonBackground,
                            contentColor = silent.primaryButtonContent
                        ),
                        modifier = Modifier.testTag("external_app_confirm_button")
                    ) {
                        Text("Open in External App", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            pendingExternalAppRequest = null
                            if (fallbackUrl != null) {
                                activeWebView?.loadUrl(normalizeUrl(fallbackUrl))
                            }
                        },
                        modifier = Modifier.testTag("external_app_cancel_button")
                    ) {
                        Text("Stay Here", color = silent.textSecondary, fontSize = 12.sp)
                    }
                }
            )
        }

        pendingWebPermissionDialog?.let { permReq ->
            val wantsCamera = permReq.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
            val wantsMic = permReq.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
            val resourceSummary = listOfNotNull(
                if (wantsCamera) "Camera" else null,
                if (wantsMic) "Microphone" else null
            ).joinToString(" & ").ifBlank { "Media Device" }
            val originLabel = permReq.origin?.host ?: permReq.origin?.toString() ?: "This website"

            AlertDialog(
                onDismissRequest = {
                    permReq.deny()
                    pendingWebPermissionDialog = null
                },
                containerColor = silent.cardBackground,
                title = {
                    Text(
                        text = "SITE PERMISSION REQUEST",
                        color = silent.accentWarning,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                },
                text = {
                    Text(
                        text = "$originLabel is requesting access to your $resourceSummary.",
                        color = silent.textSecondary,
                        fontSize = 12.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val ctx = activeWebView?.context
                            pendingWebPermissionDialog = null
                            if (ctx == null) {
                                permReq.deny()
                                return@Button
                            }
                            val missingAndroidPerms = mutableListOf<String>()
                            if (wantsCamera && ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                                missingAndroidPerms.add(Manifest.permission.CAMERA)
                            }
                            if (wantsMic && ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                missingAndroidPerms.add(Manifest.permission.RECORD_AUDIO)
                            }
                            if (missingAndroidPerms.isEmpty()) {
                                val grantList = permReq.resources.filter {
                                    it == PermissionRequest.RESOURCE_VIDEO_CAPTURE ||
                                        it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                                }.toTypedArray()
                                if (grantList.isNotEmpty()) permReq.grant(grantList) else permReq.deny()
                            } else {
                                activeRuntimeWebPermission = permReq
                                webPermissionLauncher.launch(missingAndroidPerms.toTypedArray())
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = silent.primaryButtonBackground,
                            contentColor = silent.primaryButtonContent
                        ),
                        modifier = Modifier.testTag("webrtc_permission_allow_button")
                    ) {
                        Text("Allow", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            permReq.deny()
                            pendingWebPermissionDialog = null
                        },
                        modifier = Modifier.testTag("webrtc_permission_deny_button")
                    ) {
                        Text("Block", color = silent.accentError, fontSize = 12.sp)
                    }
                }
            )
        }

        pendingGeoDialog?.let { (origin, callback) ->
            AlertDialog(
                onDismissRequest = {
                    callback.invoke(origin, false, false)
                    pendingGeoDialog = null
                },
                containerColor = silent.cardBackground,
                title = {
                    Text(
                        text = "LOCATION ACCESS REQUEST",
                        color = silent.accentWarning,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                },
                text = {
                    Text(
                        text = "$origin wants to access your device location for this session.",
                        color = silent.textSecondary,
                        fontSize = 12.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val ctx = activeWebView?.context
                            pendingGeoDialog = null
                            if (ctx == null) {
                                callback.invoke(origin, false, false)
                                return@Button
                            }
                            val hasGeo = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                                ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (hasGeo) {
                                callback.invoke(origin, true, false)
                            } else {
                                activeRuntimeGeoRequest = Pair(origin, callback)
                                geoPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    )
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = silent.primaryButtonBackground,
                            contentColor = silent.primaryButtonContent
                        ),
                        modifier = Modifier.testTag("geo_permission_allow_button")
                    ) {
                        Text("Allow Once", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            callback.invoke(origin, false, false)
                            pendingGeoDialog = null
                        },
                        modifier = Modifier.testTag("geo_permission_deny_button")
                    ) {
                        Text("Block", color = silent.accentError, fontSize = 12.sp)
                    }
                }
            )
        }

        pendingJsDialog?.let { jsDialog ->
            val hostLabel = PrivacyEngine.extractHost(jsDialog.originUrl)?.ifBlank { "This page" } ?: "This page"
            AlertDialog(
                onDismissRequest = {
                    when (jsDialog) {
                        is PendingJsDialog.Alert -> runCatching { jsDialog.result.cancel() }
                        is PendingJsDialog.Confirm -> runCatching { jsDialog.result.cancel() }
                        is PendingJsDialog.Prompt -> runCatching { jsDialog.result.cancel() }
                    }
                    pendingJsDialog = null
                },
                containerColor = silent.cardBackground,
                title = {
                    Text(
                        text = "$hostLabel says",
                        color = silent.accentInfo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = jsDialog.message.ifBlank { "Action confirmation requested." },
                            color = silent.textSecondary,
                            fontSize = 12.sp
                        )
                        if (jsDialog is PendingJsDialog.Prompt) {
                            OutlinedTextField(
                                value = jsPromptInput,
                                onValueChange = { jsPromptInput = it },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("webview_js_prompt_input")
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            when (jsDialog) {
                                is PendingJsDialog.Alert -> runCatching { jsDialog.result.confirm() }
                                is PendingJsDialog.Confirm -> runCatching { jsDialog.result.confirm() }
                                is PendingJsDialog.Prompt -> runCatching { jsDialog.result.confirm(jsPromptInput) }
                            }
                            pendingJsDialog = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = silent.primaryButtonBackground,
                            contentColor = silent.primaryButtonContent
                        ),
                        modifier = Modifier.testTag("webview_js_dialog_confirm")
                    ) {
                        Text(
                            text = if (jsDialog is PendingJsDialog.Confirm && jsDialog.isBeforeUnload) "Leave" else "OK",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                },
                dismissButton = if (jsDialog !is PendingJsDialog.Alert) {
                    {
                        TextButton(
                            onClick = {
                                when (jsDialog) {
                                    is PendingJsDialog.Confirm -> runCatching { jsDialog.result.cancel() }
                                    is PendingJsDialog.Prompt -> runCatching { jsDialog.result.cancel() }
                                    is PendingJsDialog.Alert -> Unit
                                }
                                pendingJsDialog = null
                            },
                            modifier = Modifier.testTag("webview_js_dialog_cancel")
                        ) {
                            Text("Cancel", color = silent.textSecondary, fontSize = 12.sp)
                        }
                    }
                } else null
            )
        }

        // Fullscreen HTML5 Video Container
        customFullscreenView?.let { videoView ->
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        (videoView.parent as? ViewGroup)?.removeView(videoView)
                        addView(
                            videoView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
