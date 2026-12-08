package cn.edu.szai.schedule.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopMac
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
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
import cn.edu.szai.schedule.parser.WebViewExtractorJs
import cn.edu.szai.schedule.ui.components.AppleInsetGroupedSection
import cn.edu.szai.schedule.ui.components.AppleSettingsRow
import cn.edu.szai.schedule.ui.components.AppleSheetHeader
import cn.edu.szai.schedule.ui.components.AppleSheetShape
import cn.edu.szai.schedule.ui.theme.AppleTheme
import com.google.gson.JsonParser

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
    var showQuickPortals by remember { mutableStateOf(false) }

    val triggerExtraction: () -> Unit = {
        val wv = webViewRef
        if (wv != null && !isExtracting) {
            isExtracting = true
            diagnosticBanner = null
            wv.evaluateJavascript(WebViewExtractorJs.EXTRACTOR_JS) { rawResult ->
                val unescapedJson = decodeJsStringResult(rawResult)
                if (unescapedJson.isNullOrBlank()) {
                    isExtracting = false
                    diagnosticBanner = "页面尚未加载完成或无法读取内容，请等待加载完成后重试。"
                } else {
                    onExtractPayload(unescapedJson) { result ->
                        isExtracting = false
                        if (result.courses.isEmpty()) {
                            diagnosticBanner = result.diagnostic.ifBlank {
                                "暂未识别到课表，请确认已打开「我的课表」页面或切换电脑版后重试。"
                            }
                        } else {
                            sniffedNotice = null
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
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
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.systemBlue
                )
            }

            Spacer(Modifier.width(6.dp))

            // Safari Capsule Address Input
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(12.dp))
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
                        fontSize = 13.5.sp
                    ),
                    cursorBrush = SolidColor(colors.systemBlue),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            focusManager.clearFocus()
                            val target = addressInput.trim().let {
                                if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "https://$it"
                            }
                            webViewRef?.loadUrl(target)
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
        // WEBVIEW CANVAS + FLOATING SMART SNIFFER / DIAGNOSTIC BANNERS
        // =====================================================================
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.setSupportMultipleWindows(false)

                        val defaultMobileUa = settings.userAgentString
                        tag = defaultMobileUa

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onTimetableSniffed(url: String, size: Int) {
                                    post {
                                        sniffedNotice = "已自动捕获教务课表接口数据，点击即可预览导入"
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
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoading = true
                                diagnosticBanner = null
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    addressInput = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                view?.evaluateJavascript(WebViewExtractorJs.SNIFFER_JS, null)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    addressInput = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                view?.evaluateJavascript(WebViewExtractorJs.SNIFFER_JS, null)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    diagnosticBanner = "页面暂时无法打开：${error?.description ?: "网络连接失败"}。若您当前不在校园网内，请点左下角「入口」切换校外 WebVPN 访问。"
                                }
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?
                            ) {
                                handler?.cancel()
                                diagnosticBanner = "该页面 HTTPS 证书校验未通过，为保护您的账号安全已拦截。建议改用学校官方融合门户或 WebVPN 入口访问。"
                            }
                        }

                        loadUrl(initialUrl)
                        webViewRef = this
                    }
                }
            )

            // Floating Smart Sniffed Banner
            androidx.compose.animation.AnimatedVisibility(
                visible = sniffedNotice != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.systemGreen,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { triggerExtraction() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = sniffedNotice.orEmpty(),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "导入",
                            color = Color.White,
                            fontSize = 13.sp,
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
                visible = diagnosticBanner != null && sniffedNotice == null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.glassSurface,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.75.dp, colors.glassBorder, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = diagnosticBanner.orEmpty(),
                            color = colors.label,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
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

        // =====================================================================
        // SAFARI BOTTOM FROSTED ACTION BAR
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
                    imageVector = Icons.Rounded.MenuBook,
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
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.systemBlue)
                    .clickable(enabled = !isExtracting) { triggerExtraction() }
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isExtracting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "正在识别...",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "抓取当前页课表",
                        color = Color.White,
                        fontSize = 13.5.sp,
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
                Column(modifier = Modifier.padding(16.dp)) {
                    AppleInsetGroupedSection {
                        DefaultSzaiData.szaiPortals.forEachIndexed { idx, preset ->
                            AppleSettingsRow(
                                title = preset.title,
                                subtitle = preset.url,
                                showDivider = idx < DefaultSzaiData.szaiPortals.lastIndex,
                                onClick = {
                                    showQuickPortals = false
                                    webViewRef?.loadUrl(preset.url)
                                }
                            )
                        }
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

/** Properly decodes the JSON-encoded string returned by Android WebView.evaluateJavascript. */
private fun decodeJsStringResult(raw: String?): String? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return try {
        val el = JsonParser.parseString(raw)
        if (el.isJsonPrimitive && el.asJsonPrimitive.isString) el.asString else raw
    } catch (_: Exception) {
        raw.trim('"')
    }
}
