package cn.edu.szai.schedule.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopMac
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import cn.edu.szai.schedule.model.DefaultSzaiData
import cn.edu.szai.schedule.model.ParseResult
import cn.edu.szai.schedule.model.SzaiPortals
import cn.edu.szai.schedule.parser.WebViewExtractorJs
import cn.edu.szai.schedule.ui.components.AppleInsetGroupedSection
import cn.edu.szai.schedule.ui.components.AppleSettingsRow
import cn.edu.szai.schedule.ui.components.AppleSheetHeader
import cn.edu.szai.schedule.ui.components.AppleSheetShape
import cn.edu.szai.schedule.ui.theme.AppleTheme
import kotlinx.coroutines.delay

private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EduWebViewImportScreen(
    initialUrl: String,
    initialTitle: String,
    onClose: () -> Unit,
    onExtractPayload: (payloadJson: String, onDone: (ParseResult) -> Unit) -> Unit
) {
    val colors = AppleTheme.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var addressInput by remember { mutableStateOf(initialUrl) }
    var pageTitle by remember { mutableStateOf(initialTitle) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var desktopMode by remember { mutableStateOf(false) }
    var isExtracting by remember { mutableStateOf(false) }
    var sniffedNotice by remember { mutableStateOf<String?>(null) }
    var diagnosticBanner by remember { mutableStateOf<String?>(null) }
    var loadFailure by remember { mutableStateOf<String?>(null) }
    var showQuickPortals by remember { mutableStateOf(false) }

    BackHandler(enabled = !showQuickPortals) {
        if (canGoBack) webViewRef?.goBack() else onClose()
    }

    fun failPage(message: String) {
        isLoading = false
        isExtracting = false
        sniffedNotice = null
        diagnosticBanner = null
        loadFailure = message
    }

    val triggerExtraction: () -> Unit = {
        val wv = webViewRef
        if (wv != null && !isLoading && !isExtracting && loadFailure == null) {
            isExtracting = true
            diagnosticBanner = null
            sniffedNotice = null
            wv.evaluateJavascript(WebViewExtractorJs.ASYNC_EXTRACTOR_JS, null)
        }
    }

    LaunchedEffect(isExtracting) {
        if (isExtracting) {
            delay(45_000L)
            isExtracting = false
            diagnosticBanner = "抓取超时。请确认已登录并能看到课表，再点抓取重试。"
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isExtracting = false
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("SzaiBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        // =====================================================================
        // SAFARI-INSPIRED TOP ADDRESS BAR
        // =====================================================================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.secondaryBackground)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "完成",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.systemBlue
                )
            }

            Spacer(Modifier.width(6.dp))

            // Safari Capsule Address Input
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(35.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.segmentedTrack)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (currentUrl.startsWith("https")) colors.systemGreen else colors.secondaryLabel,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(6.dp))
                BasicTextField(
                    value = addressInput,
                    onValueChange = { addressInput = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = colors.label,
                        fontSize = 13.sp
                    ),
                    cursorBrush = SolidColor(colors.systemBlue),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            focusManager.clearFocus()
                            val target = SzaiPortals.normalizeUrl(addressInput)
                            if (target != null) {
                                webViewRef?.loadUrl(target)
                            } else {
                                diagnosticBanner = "请输入有效的 HTTP 或 HTTPS 网址。"
                            }
                        }
                    ),
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                    contentDescription = "刷新",
                    tint = colors.secondaryLabel,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable {
                            if (isLoading) webViewRef?.stopLoading() else webViewRef?.reload()
                        }
                )
            }
        }

        // Ultra-thin Apple Blue Progress Bar
        if (isLoading && loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                color = colors.systemBlue,
                trackColor = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        } else {
            HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
        }

        // =====================================================================
        // WEBVIEW CANVAS (EXPLICIT MATCH_PARENT TO PREVENT COMPOSE BLANK SURFACE)
        // =====================================================================
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.WHITE)

                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        // Enable multi-window so <a target="_blank"> in SZAI fusion portal is caught cleanly
                        settings.setSupportMultipleWindows(true)
                        settings.cacheMode = WebSettings.LOAD_DEFAULT

                        // Strip "; wv" token so campus WAF & Wisedu Ehall treat WebView as standard Chrome
                        val cleanMobileUa = settings.userAgentString
                            .replace("; wv", "")
                            .replace("Version/4.0 ", "")
                        settings.userAgentString = cleanMobileUa
                        tag = cleanMobileUa

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onTimetableSniffed(url: String, size: Int) {
                                    post {
                                        if (!isExtracting && loadFailure == null && url.isNotBlank() && size > 0) {
                                            diagnosticBanner = null
                                            sniffedNotice = "已自动捕获教务课表数据，点击即可预览导入"
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun onExtractedPayload(payloadJson: String) {
                                    post {
                                        if (!isExtracting || loadFailure != null) return@post
                                        sniffedNotice = null
                                        if (payloadJson.isBlank()) {
                                            isExtracting = false
                                            diagnosticBanner = "页面尚未加载完成或无法读取内容，请稍候重试。"
                                        } else {
                                            onExtractPayload(payloadJson) { result ->
                                                isExtracting = false
                                                if (result.courses.isEmpty()) {
                                                    diagnosticBanner = result.diagnostic.ifBlank {
                                                        "暂未识别到课表，请确认已登录成功并进入「我的课表」页面后再试。"
                                                    }
                                                } else {
                                                    sniffedNotice = null
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            "SzaiBridge"
                        )

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                                isLoading = newProgress < 100
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                if (!title.isNullOrBlank()) pageTitle = title
                            }

                            // Intercept <a target="_blank"> & window.open() in SZAI fusion portal!
                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val tempWebView = WebView(ctx).apply {
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            v: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val target = request?.url?.toString()
                                            if (!target.isNullOrBlank() &&
                                                (target.startsWith("http://", true) || target.startsWith("https://", true))
                                            ) {
                                                view?.loadUrl(target)
                                            }
                                            v?.destroy()
                                            return true
                                        }
                                    }
                                }
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                transport.webView = tempWebView
                                resultMsg.sendToTarget()
                                return true
                            }

                            override fun onJsAlert(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?
                            ): Boolean {
                                if (!message.isNullOrBlank()) {
                                    diagnosticBanner = message
                                }
                                result?.confirm()
                                return true
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            private val recovery = SzaiPortals.Recovery()
                            private val mainFrame = SzaiPortals.MainFrameErrors()

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val target = request?.url?.toString() ?: return false
                                // Keep all http/https navigation inside WebView natively (preserves CAS SSO redirects & cookies)
                                if (target.startsWith("http://", true) || target.startsWith("https://", true)) {
                                    return false
                                }
                                // Safely absorb custom app schemes (cpdaily://, weixin://, intent://) so they never show blank error pages
                                return true
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoading = true
                                isExtracting = false
                                pageTitle = initialTitle
                                loadFailure = null
                                sniffedNotice = null
                                diagnosticBanner = null
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    addressInput = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                val activeUrl = view?.url?.substringBefore('#')
                                if (activeUrl != null && activeUrl != url?.substringBefore('#')) return
                                isLoading = false
                                CookieManager.getInstance().flush()
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    addressInput = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                // WebView also calls onPageFinished after HTTP and transport failures.
                                if (loadFailure != null) return
                                val status = mainFrame.finished(currentUrl)
                                if (view != null && (status != null || SzaiPortals.isMissingPageTitle(pageTitle))) {
                                    showPageError(view, currentUrl, status ?: 404)
                                    return
                                }
                                view?.evaluateJavascript(WebViewExtractorJs.MOBILE_LAYOUT_FIX_JS, null)
                                view?.evaluateJavascript(WebViewExtractorJs.SNIFFER_JS, null)

                                if (SzaiPortals.isHome(url.orEmpty()) && sniffedNotice == null) {
                                    diagnosticBanner = "请在网页中登录，看到「我的课表」后点底部抓取。"
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView,
                                request: WebResourceRequest,
                                errorResponse: WebResourceResponse
                            ) {
                                // Chromium can report an HTTP response before onPageStarted.
                                // Resolve it at onPageFinished, after verifying the active document.
                                mainFrame.received(request.url.toString(), errorResponse.statusCode, request.isForMainFrame)
                            }

                            private fun showPageError(view: WebView, failedUrl: String, status: Int) {
                                failPage("页面无法打开（$status）。请切换入口或稍后重试。")
                                val next = recovery.fallbackFor(failedUrl, status, mainFrame = true) ?: return
                                view.post {
                                    if (view === webViewRef && loadFailure != null &&
                                        (view.url ?: currentUrl).substringBefore('#') == failedUrl.substringBefore('#')
                                    ) {
                                        view.loadUrl(next)
                                    }
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    failPage("页面无法打开（${error?.description ?: "网络超时"}）。请检查网络，校外可尝试学校 VPN。")
                                }
                            }
                        }

                        loadUrl(initialUrl)
                        webViewRef = this
                    }
                }
            )

            // Floating Smart Sniffed Banner
            androidx.compose.animation.AnimatedVisibility(
                visible = sniffedNotice != null && diagnosticBanner == null && loadFailure == null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = colors.systemGreen,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { triggerExtraction() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = sniffedNotice.orEmpty(),
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "抓取",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Helpful Diagnostic Card when extraction finds 0 courses or network fails
            androidx.compose.animation.AnimatedVisibility(
                visible = diagnosticBanner != null || loadFailure != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = colors.glassSurface,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.75.dp, colors.glassBorder, RoundedCornerShape(15.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(13.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = loadFailure ?: diagnosticBanner.orEmpty(),
                            color = colors.label,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        if (loadFailure != null) {
                            Text(
                                text = "切换入口",
                                color = colors.systemBlue,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { showQuickPortals = true }
                                    .padding(6.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭提示",
                                tint = colors.secondaryLabel,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { diagnosticBanner = null }
                            )
                        }
                    }
                }
            }
        }

        // =====================================================================
        // SOLID BOTTOM SAFARI ACTION BAR
        // =====================================================================
        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.secondaryBackground)
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ToolbarIconBtn(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                enabled = canGoBack,
                onClick = { webViewRef?.goBack() }
            )
            ToolbarIconBtn(
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                enabled = canGoForward,
                onClick = { webViewRef?.goForward() }
            )
            // Quick Portals switcher
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showQuickPortals = true }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = "苏农入口",
                    tint = colors.systemBlue,
                    modifier = Modifier.size(19.dp)
                )
                Text("入口", fontSize = 9.5.sp, color = colors.systemBlue, fontWeight = FontWeight.Medium)
            }
            // Desktop / Mobile UA Toggle
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (desktopMode) colors.systemBlue.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable {
                        val next = !desktopMode
                        desktopMode = next
                        webViewRef?.let { wv ->
                            val mobileUa = (wv.tag as? String) ?: wv.settings.userAgentString
                            wv.settings.userAgentString = if (next) DESKTOP_UA else mobileUa
                            wv.reload()
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = if (desktopMode) Icons.Rounded.DesktopMac else Icons.Rounded.Smartphone,
                    contentDescription = "切换电脑版",
                    tint = if (desktopMode) colors.systemBlue else colors.secondaryLabel,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = if (desktopMode) "电脑版" else "手机版",
                    fontSize = 9.5.sp,
                    color = if (desktopMode) colors.systemBlue else colors.secondaryLabel,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(Modifier.width(4.dp))

            // Primary Apple Blue Extraction Button
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(39.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (loadFailure == null) colors.systemBlue else colors.tertiaryLabel)
                    .clickable(enabled = !isLoading && !isExtracting && loadFailure == null) { triggerExtraction() }
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isExtracting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "正在抓取...",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "抓取当前页课表",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    // Quick Switch SZAI Portal Bottom Sheet
    if (showQuickPortals) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showQuickPortals = false },
            sheetState = sheetState,
            shape = AppleSheetShape,
            containerColor = colors.background,
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp)
            ) {
                AppleSheetHeader(
                    title = "切换苏农官方入口",
                    cancelText = "关闭",
                    onCancel = { showQuickPortals = false }
                )
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppleInsetGroupedSection {
                        DefaultSzaiData.szaiPortals.forEachIndexed { idx, preset ->
                            AppleSettingsRow(
                                title = preset.title,
                                subtitle = preset.url,
                                showDivider = idx < DefaultSzaiData.szaiPortals.lastIndex,
                                onClick = {
                                    showQuickPortals = false
                                    diagnosticBanner = null
                                    sniffedNotice = null
                                    webViewRef?.loadUrl(preset.url)
                                }
                            )
                        }
                    }
                    AppleInsetGroupedSection {
                        AppleSettingsRow(
                            title = "用手机系统浏览器打开当前页",
                            subtitle = "如内置页受限，可在外部浏览器保存课表网页后导入",
                            icon = Icons.Rounded.OpenInBrowser,
                            iconBgColor = colors.systemBlue,
                            showDivider = false,
                            onClick = {
                                showQuickPortals = false
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                                } catch (_: Exception) {}
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = AppleTheme.colors
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) colors.systemBlue else colors.tertiaryLabel,
            modifier = Modifier.size(20.dp)
        )
    }
}
