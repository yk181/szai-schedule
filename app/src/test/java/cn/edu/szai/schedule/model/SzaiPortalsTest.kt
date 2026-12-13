package cn.edu.szai.schedule.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SzaiPortalsTest {
    private val home = "https://ehall.szai.edu.cn/new/indexszai.html"
    private val alternate = "https://ehall.szai.edu.cn/new/index.html"

    @Test
    fun recommendedButtonAndFirstRowOpenTheSameSchoolHomepage() {
        assertEquals(home, SzaiPortals.primary.url)
        assertEquals(SzaiPortals.primary, DefaultSzaiData.szaiPortals.first())
        assertTrue(DefaultSzaiData.szaiPortals.any { it.url == alternate })
        assertTrue(DefaultSzaiData.szaiPortals.none { "/jwapp/sys/wdkb/" in it.url })
        DefaultSzaiData.szaiPortals.forEach { assertEquals(it.url, SzaiPortals.normalizeUrl(it.url)) }
    }

    @Test
    fun authenticationAndUnrelatedPagesDoNotTriggerHomePageHints() {
        assertTrue(SzaiPortals.isHome("$home?service=1#timetable"))
        assertTrue(SzaiPortals.isHome(alternate))
        assertFalse(SzaiPortals.isHome("https://ehall.szai.edu.cn/login?service=$home"))
        assertFalse(SzaiPortals.isHome("https://authserver.szai.edu.cn/authserver/login?service=$home"))
        assertFalse(SzaiPortals.isHome("https://ehall.szai.edu.cn.example.com/new/indexszai.html"))
        assertFalse(SzaiPortals.isHome("https://ehall.szai.edu.cn:4430/new/indexszai.html"))
    }

    @Test
    fun httpErrorMayPrecedePageStartAndIsConsumedOnlyByTheMatchingDocument() {
        val errors = SzaiPortals.MainFrameErrors()
        val recovery = SzaiPortals.Recovery()
        errors.received(home, 404, mainFrame = true)
        errors.received("https://ehall.szai.edu.cn/favicon.ico", 403, mainFrame = false)
        val status = requireNotNull(errors.finished("$home#timetable"))
        assertEquals(alternate, recovery.fallbackFor(home, status, mainFrame = true))
        assertNull(errors.finished(home))
        errors.received(home, 404, mainFrame = true)
        assertNull(errors.finished(alternate))
        assertNull(errors.finished(home))
    }

    @Test
    fun onlyMissingMainPageRetriesOnceEvenIfAlternateRedirectsBack() {
        val recovery = SzaiPortals.Recovery()
        assertNull(recovery.fallbackFor(home, 404, mainFrame = false))
        assertNull(recovery.fallbackFor(home, 403, mainFrame = true))
        assertNull(recovery.fallbackFor("https://example.com/?service=$home", 404, mainFrame = true))
        assertEquals(alternate, recovery.fallbackFor("$home?from=login", 404, mainFrame = true))
        assertNull(recovery.fallbackFor(alternate, 404, mainFrame = true))
        assertNull(recovery.fallbackFor(home, 404, mainFrame = true))
        assertEquals(alternate, SzaiPortals.Recovery().fallbackFor(home, 410, mainFrame = true))
    }

    @Test
    fun recognizesNotFoundTitlesEvenWhenTheServerReturnsOk() {
        assertTrue(SzaiPortals.isMissingPageTitle("404 Not Found"))
        assertTrue(SzaiPortals.isMissingPageTitle("HTTP Status 404 – Not Found"))
        assertTrue(SzaiPortals.isMissingPageTitle(" 404页面不存在 "))
        assertFalse(SzaiPortals.isMissingPageTitle("2026 课表 - 教室 404"))
        assertFalse(SzaiPortals.isMissingPageTitle("4040"))
    }

    @Test
    fun brokenSavedTimetableLinksReturnToTheOfficialPortal() {
        val path = "/jwapp/sys/wdkb/*default/index.do"
        for (host in listOf("ehall.szai.edu.cn", "ehallapp.szai.edu.cn")) {
            val recovery = SzaiPortals.Recovery()
            assertNull(recovery.fallbackFor("https://example.com$path", 404, mainFrame = true))
            assertEquals(home, recovery.fallbackFor("https://$host$path", 404, mainFrame = true))
            assertNull(recovery.fallbackFor(home, 404, mainFrame = true))
        }
    }

    @Test
    fun customAddressesAllowWebUrlsAndPortsOnly() {
        assertEquals(home, SzaiPortals.normalizeUrl("  ehall.szai.edu.cn/new/indexszai.html  "))
        assertEquals("https://example.com:8443/", SzaiPortals.normalizeUrl("example.com:8443/"))
        assertEquals("http://example.com/", SzaiPortals.normalizeUrl("http://example.com/"))
        assertEquals("https://example.com/?service=$home", SzaiPortals.normalizeUrl("example.com/?service=$home"))
        listOf("", "https://", "foo bar", "file:///x", "javascript:alert(1)", "https://u@host", "localhost:99999")
            .forEach { assertNull(it, SzaiPortals.normalizeUrl(it)) }
    }
}
