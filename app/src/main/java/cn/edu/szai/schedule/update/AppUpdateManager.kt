package cn.edu.szai.schedule.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val apkUrl: String,
    val sha256: String = "",
    val fileSizeBytes: Long = 0L,
    val publishedAt: String = "",
    val forceUpdate: Boolean = false,
    val sourceLabel: String = "更新源",
    val preferredMirrorPrefix: String = ""
)

sealed class UpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : UpdateCheckResult()
    data class UpToDate(val latestVersionName: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * Pure Kotlin parser & candidate URL generator supporting:
 *  1. GitHub Releases + China mirror auto-failover ("github:owner/repo")
 *  2. Gitee Releases ("gitee:owner/repo")
 *  3. Standard update.json (Cloud Pages / OSS / local LAN server)
 */
object UpdateFeedParser {

    val GITHUB_MIRROR_PREFIXES = listOf(
        "https://gh-proxy.com/",
        "https://ghproxy.net/"
    )

    /**
     * Expands a user-entered feed string into an ordered list of candidate URLs
     * so Chinese mobile/campus networks seamlessly fail over to fast mirrors.
     */
    fun buildCandidateFeedUrls(rawInput: String): List<Pair<String, String>> {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return emptyList()

        // Shortcut: github:owner/repo
        if (trimmed.startsWith("github:", ignoreCase = true)) {
            val repo = trimmed.substringAfter(":").trim().trim('/')
            val releaseJson = "https://github.com/$repo/releases/latest/download/update.json"
            val apiJson = "https://api.github.com/repos/$repo/releases/latest"
            val jsdelivrJson = "https://cdn.jsdelivr.net/gh/$repo@main/release/update.json"
            return buildList {
                // Fast CDN & China mirrors + direct GitHub fallback
                add(releaseJson to "")
                GITHUB_MIRROR_PREFIXES.forEach { prefix ->
                    add("$prefix$releaseJson" to prefix)
                }
                add(jsdelivrJson to GITHUB_MIRROR_PREFIXES.first())
                add(apiJson to "")
            }
        }

        // Shortcut: gitee:owner/repo
        if (trimmed.startsWith("gitee:", ignoreCase = true)) {
            val repo = trimmed.substringAfter(":").trim().trim('/')
            return listOf("https://gitee.com/api/v5/repos/$repo/releases/latest" to "")
        }

        val normalized = normalizeFeedUrl(trimmed)
        // If user pasted a direct github.com URL, automatically add mirror backups too
        if (normalized.startsWith("https://github.com/", ignoreCase = true) ||
            normalized.startsWith("https://raw.githubusercontent.com/", ignoreCase = true)
        ) {
            return buildList {
                add(normalized to "")
                GITHUB_MIRROR_PREFIXES.forEach { prefix ->
                    add("$prefix$normalized" to prefix)
                }
            }
        }

        return listOf(normalized to "")
    }

    /** Builds ordered APK download candidate URLs with mirror failover for GitHub links. */
    fun buildCandidateDownloadUrls(apkUrl: String, preferredMirrorPrefix: String = ""): List<String> {
        val clean = apkUrl.trim()
        if (clean.isBlank()) return emptyList()

        val isGitHub = clean.startsWith("https://github.com/", ignoreCase = true) ||
            clean.startsWith("https://objects.githubusercontent.com/", ignoreCase = true)
        if (!isGitHub) return listOf(clean)

        val ordered = LinkedHashSet<String>()
        if (preferredMirrorPrefix.isNotBlank()) {
            ordered.add("$preferredMirrorPrefix$clean")
        }
        ordered.add(clean)
        GITHUB_MIRROR_PREFIXES.forEach { prefix ->
            ordered.add("$prefix$clean")
        }
        return ordered.toList()
    }

    fun parseFeedJson(
        rawJson: String,
        feedUrl: String,
        preferredMirrorPrefix: String = ""
    ): AppUpdateInfo? {
        val root = try {
            JsonParser.parseString(rawJson.trim())
        } catch (_: Exception) {
            return null
        }
        if (!root.isJsonObject) return null
        val obj = root.asJsonObject

        // 1. Standard custom update.json
        val directApkUrl = obj.optStr("apkUrl", "downloadUrl", "url")
        if (directApkUrl.isNotBlank() && (obj.has("versionName") || obj.has("versionCode"))) {
            val vCode = obj.optInt("versionCode", 0)
            val vName = obj.optStr("versionName").ifBlank { if (vCode > 0) "v$vCode" else "" }
            if (vName.isBlank()) return null
            val resolvedUrl = resolveUrl(feedUrl, directApkUrl)
            val sourceLabel = when {
                feedUrl.contains("192.168.") || feedUrl.contains("10.") || feedUrl.contains("172.") -> "局域网同步源"
                preferredMirrorPrefix.isNotBlank() || feedUrl.contains("jsdelivr") -> "GitHub 云端加速"
                feedUrl.contains("github.com", true) -> "GitHub 云端"
                else -> "云端更新源"
            }
            return AppUpdateInfo(
                versionCode = vCode,
                versionName = vName.removePrefix("v").removePrefix("V"),
                title = obj.optStr("title").ifBlank { "发现新版本 v${vName.removePrefix("v")}" },
                releaseNotes = obj.optStr("releaseNotes", "changelog", "notes", "description")
                    .ifBlank { "优化使用体验并修复已知问题。" },
                apkUrl = resolvedUrl,
                sha256 = obj.optStr("sha256"),
                fileSizeBytes = obj.optLong("fileSizeBytes", obj.optLong("size", 0L)),
                publishedAt = obj.optStr("publishedAt", "date"),
                forceUpdate = obj.optBool("forceUpdate", false),
                sourceLabel = sourceLabel,
                preferredMirrorPrefix = preferredMirrorPrefix
            )
        }

        // 2. GitHub / Gitee Releases API format (tag_name + assets[])
        val tagName = obj.optStr("tag_name")
        if (tagName.isNotBlank() && obj.has("assets") && obj.get("assets").isJsonArray) {
            val assets = obj.getAsJsonArray("assets")
            var apkDownloadUrl = ""
            var apkSize = 0L
            for (el in assets) {
                if (!el.isJsonObject) continue
                val asset = el.asJsonObject
                val assetName = asset.optStr("name")
                val dl = asset.optStr("browser_download_url")
                if (assetName.endsWith(".apk", ignoreCase = true) || dl.endsWith(".apk", ignoreCase = true)) {
                    apkDownloadUrl = dl
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
            if (apkDownloadUrl.isBlank()) return null

            val cleanVer = tagName.trim().removePrefix("v").removePrefix("V")
            val body = obj.optStr("body").ifBlank { "发布新版本 $tagName" }
            val published = obj.optStr("published_at", "created_at").take(10)
            val isGitee = feedUrl.contains("gitee.com", ignoreCase = true)

            return AppUpdateInfo(
                versionCode = 0, // Compare via SemVer
                versionName = cleanVer,
                title = obj.optStr("name").ifBlank { "发现新版本 v$cleanVer" },
                releaseNotes = body,
                apkUrl = apkDownloadUrl,
                fileSizeBytes = apkSize,
                publishedAt = published,
                forceUpdate = false,
                sourceLabel = if (isGitee) "Gitee Releases" else "GitHub Releases",
                preferredMirrorPrefix = preferredMirrorPrefix
            )
        }

        return null
    }

    fun isNewerVersion(
        remote: AppUpdateInfo,
        localVersionCode: Int,
        localVersionName: String
    ): Boolean {
        if (remote.versionCode > 0 && localVersionCode > 0) {
            if (remote.versionCode != localVersionCode) {
                return remote.versionCode > localVersionCode
            }
        }
        return compareSemVer(remote.versionName, localVersionName) > 0
    }

    fun compareSemVer(a: String, b: String): Int {
        val pa = parseSemVerParts(a)
        val pb = parseSemVerParts(b)
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    private fun parseSemVerParts(ver: String): List<Int> {
        return ver.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .split(".")
            .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    }

    fun resolveUrl(baseUrl: String, target: String): String {
        val trimmed = target.trim()
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            return trimmed
        }
        return try {
            URI(baseUrl).resolve(trimmed).toString()
        } catch (_: Exception) {
            trimmed
        }
    }

    fun normalizeFeedUrl(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("github:", ignoreCase = true) -> {
                val repo = trimmed.substringAfter(":").trim().trim('/')
                "https://api.github.com/repos/$repo/releases/latest"
            }
            trimmed.startsWith("gitee:", ignoreCase = true) -> {
                val repo = trimmed.substringAfter(":").trim().trim('/')
                "https://gitee.com/api/v5/repos/$repo/releases/latest"
            }
            trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> "http://$trimmed"
        }
    }

    private fun JsonObject.optStr(vararg keys: String): String {
        for (k in keys) {
            val el = get(k) ?: continue
            if (!el.isJsonNull) {
                val v = try { el.asString } catch (_: Exception) { el.toString() }
                if (v.isNotBlank() && v != "null") return v.trim()
            }
        }
        return ""
    }

    private fun JsonObject.optInt(key: String, default: Int): Int {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else try { el.asInt } catch (_: Exception) {
            el.asString.toIntOrNull() ?: default
        }
    }

    private fun JsonObject.optLong(key: String, default: Long): Long {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else try { el.asLong } catch (_: Exception) {
            el.asString.toLongOrNull() ?: default
        }
    }

    private fun JsonObject.optBool(key: String, default: Boolean): Boolean {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else try { el.asBoolean } catch (_: Exception) { default }
    }
}

object AppUpdateManager {

    suspend fun checkForUpdate(
        rawFeedUrl: String,
        localVersionCode: Int,
        localVersionName: String
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val candidates = UpdateFeedParser.buildCandidateFeedUrls(rawFeedUrl)
        if (candidates.isEmpty()) {
            return@withContext UpdateCheckResult.Error("尚未配置更新源地址，请先填写 GitHub 仓库或 update.json 地址。")
        }

        var lastError = "网络连接异常"
        for ((candidateUrl, mirrorPrefix) in candidates) {
            coroutineContext.ensureActive()
            var conn: HttpURLConnection? = null
            try {
                val url = URL(candidateUrl)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 8000
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "SzaiSchedule/$localVersionName")
                    setRequestProperty("Cache-Control", "no-cache")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    lastError = "服务器返回 HTTP $code"
                    continue
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val info = UpdateFeedParser.parseFeedJson(body, candidateUrl, mirrorPrefix)
                if (info == null) {
                    lastError = "更新数据格式无效"
                    continue
                }
                return@withContext if (UpdateFeedParser.isNewerVersion(info, localVersionCode, localVersionName)) {
                    UpdateCheckResult.Available(info)
                } else {
                    UpdateCheckResult.UpToDate(info.versionName.ifBlank { localVersionName })
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e.message ?: "连接超时"
            } finally {
                conn?.disconnect()
            }
        }

        val hint = if (rawFeedUrl.contains("192.168.") || rawFeedUrl.contains("10.")) {
            "无法连接电脑局域网更新服务（$lastError）。请确认同 Wi-Fi 且电脑已运行发布脚本。"
        } else {
            "检查云端更新失败（$lastError），请检查网络连接后重试。"
        }
        UpdateCheckResult.Error(hint)
    }

    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { old -> if (old.isFile) old.delete() }

        val safeVer = info.versionName.replace(Regex("[^0-9A-Za-z._-]"), "_")
        val partFile = File(updatesDir, "szai-update-$safeVer.apk.part")
        val finalFile = File(updatesDir, "szai-update-$safeVer.apk")

        val downloadCandidates = UpdateFeedParser.buildCandidateDownloadUrls(
            apkUrl = info.apkUrl,
            preferredMirrorPrefix = info.preferredMirrorPrefix
        )
        if (downloadCandidates.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("安装包下载地址为空"))
        }

        var lastError: Throwable = IllegalStateException("下载失败")
        for (candidateUrl in downloadCandidates) {
            coroutineContext.ensureActive()
            var conn: HttpURLConnection? = null
            try {
                if (partFile.exists()) partFile.delete()
                val url = URL(candidateUrl)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 20000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "SzaiSchedule-Updater")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    lastError = IllegalStateException("下载节点返回 HTTP $code")
                    continue
                }

                val contentLength = conn.contentLengthLong.takeIf { it > 0 } ?: info.fileSizeBytes
                val digest = if (info.sha256.isNotBlank()) MessageDigest.getInstance("SHA-256") else null

                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastEmit = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            digest?.update(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || (contentLength > 0 && downloaded >= contentLength)) {
                                lastEmit = now
                                onProgress(downloaded, contentLength)
                            }
                        }
                        output.flush()
                        onProgress(downloaded, contentLength.coerceAtLeast(downloaded))
                    }
                }

                // Cryptographic SHA-256 verification protects against corrupted or tampered mirrors
                if (digest != null) {
                    val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actualHash.equals(info.sha256.trim(), ignoreCase = true)) {
                        partFile.delete()
                        lastError = IllegalStateException("安装包 SHA-256 校验失败，已自动切换线路重试")
                        continue
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                return@withContext Result.success(finalFile)
            } catch (ce: CancellationException) {
                partFile.delete()
                throw ce
            } catch (e: Exception) {
                partFile.delete()
                lastError = e
            } finally {
                conn?.disconnect()
            }
        }

        Result.failure(lastError)
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createInstallPermissionIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
