package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.LocalLedgerColors
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID
import java.util.WeakHashMap

/**
 * Sandboxed WebView ad units isolated from RupeeLedger's encrypted database,
 * Android Keystore, DataStore, and authentication state:
 * - Zero JavaScriptInterface bridges; local file/content/geolocation/WebSQL access disabled
 * - Genuine Android Chrome mobile User-Agent + cookies + DOM storage
 * - Staggered slot mount & active slot budgeting so Chromium's shared renderer process
 *   is never overloaded by multiple simultaneous scroll/tab WebViews
 * - Coalesced renderer crash recovery (av_browser_terminator code -1) with delayed backoff
 *   and clean fallback when the device/emulator WebView renderer cannot sustain ad scripts
 */
private object AdScriptTemplates {
    const val PUBLISHER_BASE_URL = "https://rupeeledger.app/"
    const val SLOT_BOTTOM_BANNER = "bottom_banner_320x50"
    const val SLOT_INLINE_BANNER = "inline_banner_320x50"
    const val SLOT_SPONSORED_DUAL = "sponsored_dual_card"

    fun banner320x50Html(): String = """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <style>
            * { box-sizing: border-box; }
            html, body {
              margin: 0;
              padding: 0;
              width: 100%;
              height: 50px;
              overflow: hidden;
              background: transparent;
              display: flex;
              align-items: center;
              justify-content: center;
            }
            .ad-wrap {
              width: 320px;
              height: 50px;
              display: flex;
              align-items: center;
              justify-content: center;
              overflow: hidden;
            }
            iframe, img {
              border: 0;
              display: block;
              margin: 0 auto;
              max-width: 100%;
            }
          </style>
        </head>
        <body>
          <div class="ad-wrap">
            <script>
              atOptions = {
                'key' : 'c7c796829b41cf3d0167ca593007b9f2',
                'format' : 'iframe',
                'height' : 50,
                'width' : 320,
                'params' : {}
              };
            </script>
            <script data-cfasync="false" src="https://bicea.org/22/c7c796829b41cf3d0167ca593007b9f2"></script>
          </div>
        </body>
        </html>
    """.trimIndent()

    /**
     * Hosts both user ad scripts inside a single lightweight WebView so every inline
     * sponsored card displays the 320x50 creative alongside the secondary afders.org script cleanly.
     */
    fun dualSponsoredHtml(): String = """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <style>
            * { box-sizing: border-box; }
            html, body {
              margin: 0;
              padding: 4px 0;
              width: 100%;
              min-height: 92px;
              overflow-x: hidden;
              background: transparent;
              display: flex;
              flex-direction: column;
              align-items: center;
              justify-content: center;
              gap: 6px;
            }
            .banner-slot {
              width: 320px;
              min-height: 50px;
              display: flex;
              align-items: center;
              justify-content: center;
            }
            .secondary-slot {
              width: 100%;
              display: flex;
              align-items: center;
              justify-content: center;
            }
            iframe, img, ins {
              border: 0;
              display: block;
              margin: 0 auto;
              max-width: 100%;
            }
          </style>
        </head>
        <body>
          <div class="banner-slot">
            <script>
              atOptions = {
                'key' : 'c7c796829b41cf3d0167ca593007b9f2',
                'format' : 'iframe',
                'height' : 50,
                'width' : 320,
                'params' : {}
              };
            </script>
            <script data-cfasync="false" src="https://bicea.org/22/c7c796829b41cf3d0167ca593007b9f2"></script>
          </div>
          <div class="secondary-slot">
            <script data-cfasync="false" src="https://afders.org/1/237adf9112c9a2da791698a2391c4df1"></script>
          </div>
        </body>
        </html>
    """.trimIndent()
}

private object WebViewSeedSanitizer {
    @Volatile
    private var sanitized = false

    fun sanitizeOnce(context: Context) {
        if (sanitized) return
        synchronized(this) {
            if (sanitized) return
            sanitized = true
            runCatching {
                val webViewDir = File(context.applicationInfo.dataDir, "app_webview")
                if (webViewDir.isDirectory) {
                    listOf("variations_seed", "variations_seed_new", "variations_stamp").forEach { name ->
                        val file = File(webViewDir, name)
                        if (file.exists()) {
                            file.delete()
                        }
                    }
                }
            }
        }
    }
}

/**
 * Coordinates the single shared Chromium renderer process across all mounted ad WebViews:
 * - Coalesces simultaneous `onRenderProcessGone` callbacks from multiple visible WebViews
 *   triggered by the same renderer crash into one crash event.
 * - Limits simultaneous active WebViews to prevent renderer OOM/SIGKILL (code -1).
 * - Trips circuit breaker cleanly after 2 distinct renderer crashes in a session.
 */
private object AdRendererCircuitBreaker {
    private const val MAX_RENDERER_CRASH_EVENTS = 2
    private const val CRASH_COALESCE_WINDOW_MS = 2_500L
    private const val MAX_CONCURRENT_WEBVIEWS = 2

    private val lock = Any()
    private var rendererCrashEvents = 0
    private var lastCrashEventMillis = 0L
    private val destroyedViews = WeakHashMap<WebView, Boolean>()
    private val activeSlots = linkedSetOf<String>()

    fun isGloballyDisabled(): Boolean = synchronized(lock) {
        rendererCrashEvents >= MAX_RENDERER_CRASH_EVENTS
    }

    fun tryAcquireSlot(slotKey: String): Boolean = synchronized(lock) {
        if (rendererCrashEvents >= MAX_RENDERER_CRASH_EVENTS) return@synchronized false
        if (slotKey in activeSlots) return@synchronized true
        if (activeSlots.size >= MAX_CONCURRENT_WEBVIEWS) return@synchronized false
        activeSlots.add(slotKey)
        true
    }

    fun releaseSlot(slotKey: String) {
        synchronized(lock) {
            activeSlots.remove(slotKey)
        }
    }

    fun recordRendererCrash(slotKey: String): Boolean = synchronized(lock) {
        activeSlots.remove(slotKey)
        val now = System.currentTimeMillis()
        if (now - lastCrashEventMillis > CRASH_COALESCE_WINDOW_MS) {
            rendererCrashEvents++
            lastCrashEventMillis = now
        }
        rendererCrashEvents < MAX_RENDERER_CRASH_EVENTS
    }

    fun markDestroyed(webView: WebView): Boolean = synchronized(lock) {
        if (destroyedViews.containsKey(webView)) {
            false
        } else {
            destroyedViews[webView] = true
            true
        }
    }
}

private fun openSafeExternalUrl(context: Context, uri: Uri?) {
    if (uri == null) return
    val scheme = uri.scheme?.lowercase() ?: return
    if (scheme != "https" && scheme != "http") return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun safelyDestroyWebView(webView: WebView?, rendererDead: Boolean = false) {
    if (webView == null) return
    if (!AdRendererCircuitBreaker.markDestroyed(webView)) return
    runCatching {
        if (!rendererDead) {
            webView.stopLoading()
            webView.onPause()
            webView.loadUrl("about:blank")
        }
        webView.webChromeClient = null
        webView.webViewClient = WebViewClient()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.removeAllViews()
        webView.destroy()
    }
}

private fun loadAdCreative(
    webView: WebView,
    slotId: String,
    html: String
) {
    runCatching {
        val publisherUrl = "${AdScriptTemplates.PUBLISHER_BASE_URL}ad/$slotId"
        webView.stopLoading()
        webView.loadDataWithBaseURL(
            publisherUrl,
            html,
            "text/html",
            "UTF-8",
            null
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createSandboxedAdWebView(
    context: Context,
    slotId: String,
    initialHtml: String,
    backgroundColorArgb: Int,
    onLoaded: () -> Unit,
    onRendererCrashed: (canRecover: Boolean) -> Unit
): WebView {
    WebViewSeedSanitizer.sanitizeOnce(context)
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        // Use standard View rendering without forcing heavy software tile allocations,
        // and prevent Android from killing the renderer when a slot scrolls offscreen.
        setLayerType(View.LAYER_TYPE_NONE, null)
        setBackgroundColor(backgroundColorArgb)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = WebView.OVER_SCROLL_NEVER

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        }

        // Ad networks require first-party & third-party cookies to serve iframe creatives
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)
        }

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = false
            loadsImagesAutomatically = true
            blockNetworkImage = false
            blockNetworkLoads = false
            useWideViewPort = true
            loadWithOverviewMode = true
            textZoom = 100
            mediaPlaybackRequiresUserGesture = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = false
            }

            // Present as standard Android Chrome Mobile browser (remove "; wv" token)
            val defaultUa = userAgentString.orEmpty()
            val cleanedUa = defaultUa
                .replace("; wv)", ")")
                .replace("; wv;", ";")
            if (cleanedUa.isNotBlank()) {
                userAgentString = cleanedUa
            }

            // Lock down local device storage & file surfaces
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            saveFormData = false
            @Suppress("DEPRECATION")
            setGeolocationEnabled(false)
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false

            // Allow HTTPS ad wrappers to render third-party HTTP creative images/iframes
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        webChromeClient = WebChromeClient()

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return true
                val scheme = uri.scheme?.lowercase()
                if (scheme != "https" && scheme != "http") {
                    return true
                }
                // User tapped an ad link (main frame or inside an iframe) -> open in external browser
                if (request.hasGesture()) {
                    openSafeExternalUrl(context, uri)
                    return true
                }
                // Allow all sub-frame / iframe loads so ad network creatives render completely
                if (!request.isForMainFrame) {
                    return false
                }
                // Prevent unsolicited top-frame hijacks away from our publisher wrapper
                val host = uri.host.orEmpty().lowercase()
                val allowed = host == "rupeeledger.app" || host.endsWith(".rupeeledger.app")
                return !allowed
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                onLoaded()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                // Keep slot mounted gracefully on transient network failure
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                val canRecover = AdRendererCircuitBreaker.recordRendererCrash(slotId)
                safelyDestroyWebView(view, rendererDead = true)
                onRendererCrashed(canRecover)
                return true
            }
        }

        onResume()
        resumeTimers()
        loadAdCreative(this, slotId, initialHtml)
    }
}

@Composable
private fun SandboxedAdWebViewBox(
    slotId: String,
    htmlProvider: () -> String,
    height: Dp,
    maxWidth: Dp? = null,
    backgroundColorArgb: Int,
    testTag: String,
    staggerMountMs: Long = 0L,
    onPermanentlyUnavailable: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val slotInstanceId = remember(slotId) { "${slotId}_${UUID.randomUUID()}" }
    var recoveryInstance by remember(slotId) { mutableIntStateOf(0) }
    var pendingRecovery by remember(slotId) { mutableStateOf(false) }
    var slotAcquired by remember(slotId) { mutableStateOf(false) }
    var hasLoadedOnce by remember(slotId) { mutableStateOf(false) }
    var webViewRef by remember(slotId, recoveryInstance) { mutableStateOf<WebView?>(null) }

    // Stagger slot mounting and enforce concurrent WebView budget so scrolling
    // or multi-slot screens never overwhelm Chromium's single renderer process.
    LaunchedEffect(slotInstanceId, recoveryInstance, pendingRecovery) {
        if (AdRendererCircuitBreaker.isGloballyDisabled()) {
            slotAcquired = false
            onPermanentlyUnavailable()
            return@LaunchedEffect
        }
        if (pendingRecovery) {
            delay(1_800L)
            if (AdRendererCircuitBreaker.isGloballyDisabled()) {
                onPermanentlyUnavailable()
                return@LaunchedEffect
            }
            pendingRecovery = false
            recoveryInstance++
            return@LaunchedEffect
        }
        if (staggerMountMs > 0L && recoveryInstance == 0) {
            delay(staggerMountMs)
        }
        slotAcquired = AdRendererCircuitBreaker.tryAcquireSlot(slotInstanceId)
    }

    DisposableEffect(slotInstanceId) {
        onDispose {
            AdRendererCircuitBreaker.releaseSlot(slotInstanceId)
        }
    }

    // Sync WebView lifecycle with foreground/background transitions
    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    runCatching {
                        webViewRef?.onResume()
                        webViewRef?.resumeTimers()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    runCatching { webViewRef?.onPause() }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val boxMod = if (maxWidth != null) {
        modifier.widthIn(max = maxWidth).fillMaxWidth().height(height)
    } else {
        modifier.fillMaxWidth().height(height)
    }

    Box(
        modifier = boxMod.testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (!hasLoadedOnce) {
            Text(
                text = "Ad",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            )
        }
        if (slotAcquired && !pendingRecovery && !AdRendererCircuitBreaker.isGloballyDisabled()) {
            key(slotId, recoveryInstance) {
                AndroidView(
                    factory = { ctx ->
                        createSandboxedAdWebView(
                            context = ctx,
                            slotId = slotId,
                            initialHtml = htmlProvider(),
                            backgroundColorArgb = backgroundColorArgb,
                            onLoaded = { hasLoadedOnce = true },
                            onRendererCrashed = { canRecover ->
                                AdRendererCircuitBreaker.releaseSlot(slotInstanceId)
                                webViewRef = null
                                slotAcquired = false
                                hasLoadedOnce = false
                                if (canRecover) {
                                    pendingRecovery = true
                                } else {
                                    onPermanentlyUnavailable()
                                }
                            }
                        ).also { created ->
                            webViewRef = created
                        }
                    },
                    update = { view ->
                        view.setBackgroundColor(backgroundColorArgb)
                    },
                    onRelease = { view ->
                        if (webViewRef === view) {
                            webViewRef = null
                        }
                        safelyDestroyWebView(view, rendererDead = false)
                    },
                    modifier = if (maxWidth != null) {
                        Modifier.widthIn(max = maxWidth).fillMaxWidth().height(height)
                    } else {
                        Modifier.fillMaxWidth().height(height)
                    }
                )
            }
        }
    }
}

/**
 * Persistent 320x50 Banner Ad bar docked cleanly above the bottom navigation bar.
 */
@Composable
fun BottomBannerAdBar(
    modifier: Modifier = Modifier
) {
    var hidden by remember {
        mutableStateOf(AdRendererCircuitBreaker.isGloballyDisabled())
    }
    if (hidden) return

    val ledgerColors = LocalLedgerColors.current
    val containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val containerArgb = if (containerColor.alpha == 0f) Color.TRANSPARENT else containerColor.toArgb()

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .testTag("bottom_banner_ad_bar")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(containerColor)
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                SandboxedAdWebViewBox(
                    slotId = AdScriptTemplates.SLOT_BOTTOM_BANNER,
                    htmlProvider = AdScriptTemplates::banner320x50Html,
                    height = 50.dp,
                    maxWidth = 320.dp,
                    backgroundColorArgb = containerArgb,
                    testTag = "ad_unit_banner_320x50",
                    staggerMountMs = 0L,
                    onPermanentlyUnavailable = { hidden = true }
                )
            }
        }
    }
}

/**
 * Compact inline 320x50 banner card for open/empty spaces in lists, calendars,
 * budgets, loans, and recurring schedules.
 */
@Composable
fun InlineBannerAdCard(
    slotTag: String = AdScriptTemplates.SLOT_INLINE_BANNER,
    modifier: Modifier = Modifier
) {
    var hidden by remember(slotTag) {
        mutableStateOf(AdRendererCircuitBreaker.isGloballyDisabled())
    }
    if (hidden) return

    val ledgerColors = LocalLedgerColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceArgb = if (surfaceColor.alpha == 0f) Color.TRANSPARENT else surfaceColor.toArgb()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = surfaceColor,
        border = BorderStroke(1.dp, ledgerColors.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("inline_banner_ad_$slotTag")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "Sponsored",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                SandboxedAdWebViewBox(
                    slotId = slotTag,
                    htmlProvider = AdScriptTemplates::banner320x50Html,
                    height = 52.dp,
                    maxWidth = 320.dp,
                    backgroundColorArgb = surfaceArgb,
                    testTag = "ad_unit_inline_$slotTag",
                    staggerMountMs = 220L,
                    onPermanentlyUnavailable = { hidden = true }
                )
            }
        }
    }
}

/**
 * Bounded Sponsored card hosting both the primary banner and secondary afders.org script
 * cleanly inside open areas of Transactions, Stats, Accounts, and Settings screens.
 */
@Composable
fun SponsoredScriptAdCard(
    slotTag: String = AdScriptTemplates.SLOT_SPONSORED_DUAL,
    modifier: Modifier = Modifier
) {
    var hidden by remember(slotTag) {
        mutableStateOf(AdRendererCircuitBreaker.isGloballyDisabled())
    }
    if (hidden) return

    val ledgerColors = LocalLedgerColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceArgb = if (surfaceColor.alpha == 0f) Color.TRANSPARENT else surfaceColor.toArgb()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = surfaceColor,
        border = BorderStroke(1.dp, ledgerColors.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("sponsored_script_ad_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "Sponsored",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                SandboxedAdWebViewBox(
                    slotId = slotTag,
                    htmlProvider = AdScriptTemplates::dualSponsoredHtml,
                    height = 100.dp,
                    maxWidth = null,
                    backgroundColorArgb = surfaceArgb,
                    testTag = "ad_unit_secondary_script",
                    staggerMountMs = 280L,
                    onPermanentlyUnavailable = { hidden = true }
                )
            }
        }
    }
}
