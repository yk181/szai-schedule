package cn.edu.szai.schedule.parser

/**
 * Safe read-only JavaScript scripts injected into the in-app academic portal WebView:
 *  1. [SNIFFER_JS]: Passively observes XHR (including synchronous jQuery AJAX used by SZAI portal!)
 *     & fetch responses for standard timetable JSON APIs and SZAI's custom fusion portal APIs.
 *  2. [MOBILE_LAYOUT_FIX_JS]: Makes SZAI's 1200px PC fusion portal (indexszai.html) scrollable &
 *     usable on mobile screens without breaking desktop layout.
 *  3. [ASYNC_EXTRACTOR_JS]: First queries SZAI's official authenticated fusion portal APIs
 *     (getXnxqzc.do + getWdkbxx.do across all semester weeks) when logged into ehall.szai.edu.cn,
 *     and also collects sniffed XHR payloads + main DOM + same-origin iframes, then returns
 *     everything via window.SzaiBridge.onExtractedPayload(json).
 */
object WebViewExtractorJs {

    val MOBILE_LAYOUT_FIX_JS: String = """
        (function() {
            try {
                if (location.href.indexOf('indexszai.html') >= 0 && !document.getElementById('__szai_mobile_fix')) {
                    var style = document.createElement('style');
                    style.id = '__szai_mobile_fix';
                    style.textContent = 'html, body, .szai_wrap { overflow: auto !important; height: auto !important; min-height: 100vh !important; }';
                    (document.head || document.documentElement).appendChild(style);
                }
            } catch (e) {}
        })();
    """.trimIndent()

    val SNIFFER_JS: String = """
        (function() {
            function installSniffer(win) {
                try {
                    if (!win || win.__szaiSnifferInstalled) return;
                    win.__szaiSnifferInstalled = true;
                    win.__szaiCaptured = win.__szaiCaptured || [];

                    function looksLikeTimetableJson(url, text) {
                        if (!text || text.length < 20 || text.length > 600000) return false;
                        var trimmed = text.trim();
                        if (trimmed[0] !== '{' && trimmed[0] !== '[') return false;
                        var u = (url || '').toLowerCase();
                        var urlHint = u.indexOf('kcb') >= 0 || u.indexOf('xskb') >= 0 || u.indexOf('wdkb') >= 0 ||
                            u.indexOf('getwdkbxx') >= 0 || u.indexOf('getxnxqzc') >= 0 ||
                            u.indexOf('schedule') >= 0 || u.indexOf('timetable') >= 0;
                        var bodyHint = (text.indexOf('"kbList"') >= 0) ||
                            (text.indexOf('"KCM"') >= 0 && text.indexOf('"SKXQ"') >= 0) ||
                            (text.indexOf('"KCMC"') >= 0 && text.indexOf('"SKXQ"') >= 0) ||
                            (text.indexOf('"KCMC"') >= 0 && text.indexOf('"KSJC"') >= 0) ||
                            (text.indexOf('"kcmc"') >= 0 && text.indexOf('"xqj"') >= 0) ||
                            (text.indexOf('"xskcb"') >= 0 && text.indexOf('"rows"') >= 0) ||
                            (text.indexOf('"cxxszhxqkb"') >= 0 && text.indexOf('"rows"') >= 0);
                        return bodyHint || (urlHint && (text.indexOf('"rows"') >= 0 || text.indexOf('"kcxx"') >= 0 || text.indexOf('"KCMC"') >= 0 || text.indexOf('"KCM"') >= 0));
                    }

                    function recordPayload(url, text) {
                        if (!looksLikeTimetableJson(url, text)) return;
                        try {
                            var topWin = window.top || win;
                            topWin.__szaiCaptured = topWin.__szaiCaptured || [];
                            topWin.__szaiCaptured.push({ url: String(url || ''), body: text, ts: Date.now() });
                            if (topWin.__szaiCaptured.length > 10) {
                                topWin.__szaiCaptured.shift();
                            }
                            if (window.SzaiBridge && window.SzaiBridge.onTimetableSniffed) {
                                window.SzaiBridge.onTimetableSniffed(String(url || ''), text.length);
                            }
                        } catch (e) {}
                    }

                    // Passive XHR hook safe for BOTH async and synchronous (async: false) requests
                    var origOpen = win.XMLHttpRequest.prototype.open;
                    var origSend = win.XMLHttpRequest.prototype.send;
                    win.XMLHttpRequest.prototype.open = function(method, url) {
                        try { this.__szaiUrl = url; } catch (e) {}
                        return origOpen.apply(this, arguments);
                    };
                    win.XMLHttpRequest.prototype.send = function() {
                        try {
                            var self = this;
                            self.addEventListener('readystatechange', function() {
                                try {
                                    if (self.readyState === 4 && (self.responseType === '' || self.responseType === 'text')) {
                                        recordPayload(self.__szaiUrl, self.responseText);
                                    }
                                } catch (e) {}
                            });
                        } catch (e) {}
                        return origSend.apply(this, arguments);
                    };

                    // Passive fetch hook
                    if (win.fetch) {
                        var origFetch = win.fetch;
                        win.fetch = function(input) {
                            var reqUrl = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                            return origFetch.apply(this, arguments).then(function(resp) {
                                try {
                                    var clone = resp.clone();
                                    clone.text().then(function(txt) {
                                        recordPayload(reqUrl, txt);
                                    }).catch(function() {});
                                } catch (e) {}
                                return resp;
                            });
                        };
                    }
                } catch (e) {}
            }

            installSniffer(window);
            try {
                var frames = document.querySelectorAll('iframe, frame');
                for (var i = 0; i < frames.length; i++) {
                    try {
                        if (frames[i].contentWindow) installSniffer(frames[i].contentWindow);
                    } catch (e) {}
                }
            } catch (e) {}
        })();
    """.trimIndent()

    /**
     * Asynchronous deep extractor invoked when user taps "抓取当前页课表".
     * Calls back into Android via `window.SzaiBridge.onExtractedPayload(jsonString)`.
     */
    val ASYNC_EXTRACTOR_JS: String = """
        (function() {
            function finish(payload) {
                try {
                    if (window.SzaiBridge && window.SzaiBridge.onExtractedPayload) {
                        window.SzaiBridge.onExtractedPayload(JSON.stringify(payload));
                    }
                } catch (e) {
                    try {
                        window.SzaiBridge.onExtractedPayload(JSON.stringify({
                            title: document.title || '',
                            url: location.href || '',
                            tableCount: 0,
                            frameCount: 0,
                            captured: [],
                            domCourses: [],
                            frames: []
                        }));
                    } catch (e2) {}
                }
            }

            function collectDomSnapshot() {
                var captured = [];
                try {
                    if (window.__szaiCaptured && window.__szaiCaptured.length) {
                        captured = window.__szaiCaptured.slice();
                    }
                } catch (e) {}

                var framesData = [];
                var totalTables = 0;
                var frameCount = 0;
                var totalChars = 0;
                var MAX_CHARS = 360000;

                function collectDoc(doc, url, depth) {
                    if (!doc || depth > 3) return;
                    try {
                        var tables = doc.querySelectorAll('table');
                        totalTables += tables.length;

                        var html = doc.documentElement ? (doc.documentElement.outerHTML || '') : '';
                        if (html.length > 0 && (tables.length > 0 || depth === 0)) {
                            if (totalChars + html.length <= MAX_CHARS) {
                                framesData.push({ url: String(url || ''), html: html });
                                totalChars += html.length;
                            } else if (tables.length > 0) {
                                var joined = '';
                                for (var t = 0; t < tables.length; t++) {
                                    joined += tables[t].outerHTML + '\n';
                                }
                                if (totalChars + joined.length <= MAX_CHARS) {
                                    framesData.push({ url: String(url || ''), html: joined });
                                    totalChars += joined.length;
                                }
                            }
                        }

                        var subFrames = doc.querySelectorAll('iframe, frame');
                        for (var i = 0; i < subFrames.length; i++) {
                            frameCount++;
                            try {
                                var fWin = subFrames[i].contentWindow;
                                if (fWin && fWin.__szaiCaptured && fWin.__szaiCaptured.length) {
                                    for (var k = 0; k < fWin.__szaiCaptured.length; k++) {
                                        captured.push(fWin.__szaiCaptured[k]);
                                    }
                                }
                                var fDoc = subFrames[i].contentDocument || (fWin && fWin.document);
                                if (fDoc) collectDoc(fDoc, subFrames[i].src || '', depth + 1);
                            } catch (e) {}
                        }
                    } catch (e) {}
                }

                collectDoc(document, location.href, 0);

                return {
                    title: document.title || '',
                    url: location.href || '',
                    tableCount: totalTables,
                    frameCount: frameCount,
                    captured: captured,
                    domCourses: [],
                    frames: framesData,
                    szaiTerm: null,
                    szaiWeeks: []
                };
            }

            async function tryFetchSzaiOfficialApis(payload) {
                var host = (location.hostname || '').toLowerCase();
                if (host.indexOf('szai.edu.cn') < 0 && host.indexOf('szai.com') < 0) return;
                if (host.indexOf('authserver') >= 0) return;

                // 1. Try SZAI Fusion Portal exclusive API (getXnxqzc.do + getWdkbxx.do across all weeks)
                try {
                    var termResp = await fetch('/psfw/sys/pswdkbapp/wdkbcx/getXnxqzc.do', { credentials: 'include' });
                    if (termResp.ok) {
                        var termJson = await termResp.json();
                        var td = termJson && termJson.data ? termJson.data : null;
                        if (td && td.XN && td.XQ) {
                            payload.szaiTerm = td;
                            var maxW = Math.min(Math.max(parseInt(td.ZZC, 10) || 20, 16), 24);
                            var tasks = [];
                            for (var w = 1; w <= maxW; w++) {
                                (function(weekNum) {
                                    var param = encodeURIComponent(JSON.stringify({
                                        XN: String(td.XN),
                                        XQ: String(td.XQ),
                                        ZC: weekNum,
                                        SJBZ: '3'
                                    }));
                                    tasks.push(
                                        fetch('/psfw/sys/pswdkbapp/wdkbcx/getWdkbxx.do?data=' + param, { credentials: 'include' })
                                            .then(function(r) { return r.ok ? r.json() : null; })
                                            .then(function(j) {
                                                if (j && Array.isArray(j.data) && j.data.length > 0) {
                                                    return { zc: weekNum, data: j.data };
                                                }
                                                return null;
                                            })
                                            .catch(function() { return null; })
                                    );
                                })(w);
                            }
                            var results = await Promise.all(tasks);
                            for (var idx = 0; idx < results.length; idx++) {
                                if (results[idx]) payload.szaiWeeks.push(results[idx]);
                            }
                        }
                    }
                } catch (e) {}

                // 2. Also try standard Wisedu Ehall wdkb endpoint if on ehall/ehallapp
                if (payload.szaiWeeks.length === 0) {
                    try {
                        var xqResp = await fetch('/jwapp/sys/wdkb/modules/jshkcb/dqxnxq.do', {
                            method: 'POST',
                            credentials: 'include'
                        });
                        if (xqResp.ok) {
                            var xqJson = await xqResp.json();
                            var rows = xqJson && xqJson.datas && xqJson.datas.dqxnxq && xqJson.datas.dqxnxq.rows;
                            var xnxqdm = rows && rows[0] ? rows[0].DM : '';
                            if (xnxqdm) {
                                var kbResp = await fetch('/jwapp/sys/wdkb/modules/xskcb/xskcb.do?XNXQDM=' + encodeURIComponent(xnxqdm), {
                                    method: 'POST',
                                    credentials: 'include'
                                });
                                if (kbResp.ok) {
                                    var kbText = await kbResp.text();
                                    if (kbText && kbText.indexOf('"rows"') >= 0) {
                                        payload.captured.push({ url: 'wdkb/xskcb.do', body: kbText, ts: Date.now() });
                                    }
                                }
                            }
                        }
                    } catch (e) {}
                }
            }

            (async function() {
                var payload = collectDomSnapshot();
                await tryFetchSzaiOfficialApis(payload);
                finish(payload);
            })();
        })();
    """.trimIndent()
}
