package cn.edu.szai.schedule.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateFeedParserTest {

    @Test
    fun testStandardUpdateJsonAndRelativeUrlResolution() {
        val json = """
            {
              "versionCode": 4,
              "versionName": "1.0.3",
              "title": "发现新版本 v1.0.3",
              "releaseNotes": "1. 支持在线自动升级\n2. 优化教务课表抓取速度",
              "apkUrl": "szai-schedule-v1.0.3.apk",
              "sha256": "abcdef123456",
              "fileSizeBytes": 16500000,
              "publishedAt": "2026-12-08",
              "forceUpdate": false
            }
        """.trimIndent()

        val feedUrl = "http://192.168.1.157:8765/update.json"
        val info = UpdateFeedParser.parseFeedJson(json, feedUrl)
        assertNotNull(info)
        info!!
        assertEquals(4, info.versionCode)
        assertEquals("1.0.3", info.versionName)
        assertEquals("http://192.168.1.157:8765/szai-schedule-v1.0.3.apk", info.apkUrl)
        assertEquals("局域网同步源", info.sourceLabel)
        assertTrue(UpdateFeedParser.isNewerVersion(info, localVersionCode = 3, localVersionName = "1.0.2"))
        assertFalse(UpdateFeedParser.isNewerVersion(info, localVersionCode = 4, localVersionName = "1.0.3"))
    }

    @Test
    fun testGitHubReleasesJsonParsing() {
        val ghJson = """
            {
              "tag_name": "v1.1.0",
              "name": "苏农课表 v1.1.0",
              "body": "新增桌面小组件深色模式支持",
              "published_at": "2026-12-10T10:00:00Z",
              "assets": [
                {
                  "name": "checksums.txt",
                  "size": 120,
                  "browser_download_url": "https://github.com/yk181/szai-schedule/releases/download/v1.1.0/checksums.txt"
                },
                {
                  "name": "szai-schedule-v1.1.0.apk",
                  "size": 16777216,
                  "browser_download_url": "https://github.com/yk181/szai-schedule/releases/download/v1.1.0/szai-schedule-v1.1.0.apk"
                }
              ]
            }
        """.trimIndent()

        val feedUrl = UpdateFeedParser.normalizeFeedUrl("github:yk181/szai-schedule")
        assertEquals("https://api.github.com/repos/yk181/szai-schedule/releases/latest", feedUrl)

        val info = UpdateFeedParser.parseFeedJson(ghJson, feedUrl)
        assertNotNull(info)
        info!!
        assertEquals("1.1.0", info.versionName)
        assertEquals("GitHub Releases", info.sourceLabel)
        assertEquals(
            "https://github.com/yk181/szai-schedule/releases/download/v1.1.0/szai-schedule-v1.1.0.apk",
            info.apkUrl
        )
        assertTrue(UpdateFeedParser.isNewerVersion(info, localVersionCode = 3, localVersionName = "1.0.2"))
        assertFalse(UpdateFeedParser.isNewerVersion(info, localVersionCode = 10, localVersionName = "1.1.0"))
    }

    @Test
    fun testGiteeShortcutAndSemVerComparison() {
        assertEquals(
            "https://gitee.com/api/v5/repos/yk181/szai-schedule/releases/latest",
            UpdateFeedParser.normalizeFeedUrl("gitee:yk181/szai-schedule")
        )
        assertTrue(UpdateFeedParser.compareSemVer("1.0.2", "1.0.1") > 0)
        assertTrue(UpdateFeedParser.compareSemVer("1.1.0", "1.0.9") > 0)
        assertTrue(UpdateFeedParser.compareSemVer("2.0.0", "1.9.9") > 0)
        assertEquals(0, UpdateFeedParser.compareSemVer("v1.0.2", "1.0.2"))
    }

    @Test
    fun testGitHubCloudMirrorFailoverCandidates() {
        val feedCandidates = UpdateFeedParser.buildCandidateFeedUrls("github:yk181/szai-schedule")
        assertTrue(feedCandidates.any { it.first == "https://github.com/yk181/szai-schedule/releases/latest/download/update.json" })
        assertTrue(feedCandidates.any { it.first.startsWith("https://gh-proxy.com/https://github.com/yk181/szai-schedule/") })
        assertTrue(feedCandidates.any { it.first == "https://cdn.jsdelivr.net/gh/yk181/szai-schedule@main/release/update.json" })
        assertTrue(feedCandidates.any { it.first == "https://api.github.com/repos/yk181/szai-schedule/releases/latest" })

        val apkCandidates = UpdateFeedParser.buildCandidateDownloadUrls(
            apkUrl = "https://github.com/yk181/szai-schedule/releases/download/v1.0.3/szai-schedule-v1.0.3.apk",
            preferredMirrorPrefix = "https://gh-proxy.com/"
        )
        assertEquals(
            "https://gh-proxy.com/https://github.com/yk181/szai-schedule/releases/download/v1.0.3/szai-schedule-v1.0.3.apk",
            apkCandidates.first()
        )
        assertTrue(apkCandidates.contains("https://github.com/yk181/szai-schedule/releases/download/v1.0.3/szai-schedule-v1.0.3.apk"))
    }
}
