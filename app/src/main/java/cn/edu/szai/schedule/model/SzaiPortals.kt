package cn.edu.szai.schedule.model

import java.net.URI

/** The school's fusion portal publishes “我的课表” directly on its home page. */
object SzaiPortals {
    private const val HOST = "ehall.szai.edu.cn"
    private const val HOME_PATH = "/new/indexszai.html"
    private const val ALTERNATE_PATH = "/new/index.html"
    private val absoluteScheme = Regex("^[a-zA-Z][a-zA-Z0-9.+-]*://")
    private val missingPageTitle = Regex(
        """^(?:HTTP(?:\s+Status)?\s+)?404(?=$|[\s:：—–_-]|页面|错误)""",
        RegexOption.IGNORE_CASE
    )

    val primary = PortalPreset(
        id = "fusion_schedule",
        title = "融合服务平台 · 我的课表",
        subtitle = "登录后在首页找到「我的课表」，再点底部抓取",
        url = "https://$HOST$HOME_PATH",
        badge = "推荐",
        accentHex = 0xFF007AFF
    )

    private val alternate = PortalPreset(
        id = "ehall_home",
        title = "融合服务平台首页",
        subtitle = "推荐入口打不开时，从学校门户首页进入",
        url = "https://$HOST$ALTERNATE_PATH",
        badge = "备用",
        accentHex = 0xFF5856D6
    )

    val presets = listOf(
        primary,
        PortalPreset(
            id = "ehall",
            title = "统一身份认证",
            subtitle = "登录后返回融合服务平台，查看「我的课表」",
            url = "https://$HOST/login?service=${primary.url}",
            badge = "登录",
            accentHex = 0xFF34C759
        ),
        alternate,
        PortalPreset(
            id = "vpn",
            title = "校外远程接入 (VPN)",
            subtitle = "校外无法访问时，通过学校 VPN 进入校内系统",
            url = "https://vpn.szai.edu.cn",
            badge = "校外",
            accentHex = 0xFFAF52DE
        ),
        PortalPreset(
            id = "portal_home",
            title = "苏州农职院官网",
            subtitle = "从学校官网查看校历、教务通知与远程接入入口",
            url = "https://www.szai.edu.cn/",
            badge = "官网",
            accentHex = 0xFFFF9500
        )
    )

    fun normalizeUrl(input: String): String? {
        val raw = input.trim()
        val url = if (absoluteScheme.containsMatchIn(raw)) raw else "https://$raw"
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", true) && !uri.scheme.equals("http", true)) return null
        if (uri.host.isNullOrEmpty() || uri.userInfo != null || uri.rawAuthority.endsWith(':')) return null
        if (uri.port != -1 && uri.port !in 1..65535) return null
        return url
    }

    private fun portalUri(url: String): URI? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", true) || uri.host == null) return null
        if ((uri.port != -1 && uri.port != 443) || uri.userInfo != null) return null
        return uri
    }

    fun isHome(url: String): Boolean {
        val uri = portalUri(url) ?: return false
        return uri.host.equals(HOST, true) && (uri.path == HOME_PATH || uri.path == ALTERNATE_PATH)
    }

    fun isMissingPageTitle(title: String): Boolean = missingPageTitle.containsMatchIn(title.trim())

    /** Keep HTTP failures separate from UI state, which is reset on navigation. */
    class MainFrameErrors {
        private var pending: Pair<String, Int>? = null

        fun received(url: String, status: Int, mainFrame: Boolean) {
            if (mainFrame) pending = url.substringBefore('#') to status
        }

        fun finished(url: String): Int? {
            val failure = pending
            pending = null
            return failure?.takeIf { it.first == url.substringBefore('#') }?.second
        }
    }

    /** One automatic recovery per WebView. A redirect back to a broken page must not loop. */
    class Recovery {
        private var recovered = false

        fun fallbackFor(url: String, status: Int, mainFrame: Boolean): String? {
            if (!mainFrame || recovered || (status != 404 && status != 410)) return null
            val uri = portalUri(url) ?: return null
            val onPortal = uri.host.equals(HOST, true)
            val target = when {
                onPortal && uri.path == HOME_PATH -> alternate.url
                // Existing bookmarks and portal links may still point at the retired app.
                (onPortal || uri.host.equals("ehallapp.szai.edu.cn", true)) &&
                    uri.path.startsWith("/jwapp/sys/wdkb/") -> primary.url
                else -> return null
            }
            recovered = true
            return target
        }
    }
}
