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
                            // Active imports already deliver their own payload. Recording these
                            // individual weeks again can displace a complete semester response.
                            if (arguments[1] && arguments[1].__szaiImport) return origFetch.apply(this, arguments);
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

            // Bound the whole sync and each request. Slow weeks can be retried once without
            // leaving the import sheet waiting forever on a stalled response.
            var deadline = Date.now() + 28000;
            async function requestJson(path, method) {
                var remaining = deadline - Date.now();
                if (remaining <= 0) return null;
                var controller = typeof AbortController === 'function' ? new AbortController() : null;
                var options = { credentials: 'same-origin', method: method || 'GET', __szaiImport: true };
                if (controller) options.signal = controller.signal;
                var timer;
                try {
                    var timeout = new Promise(function(resolve) {
                        timer = setTimeout(function() {
                            if (controller) controller.abort();
                            resolve(null);
                        }, Math.min(5000, remaining));
                    });
                    var request = fetch(path, options).then(function(r) { return r.ok ? r.json() : null; });
                    return await Promise.race([request, timeout]);
                } catch (e) {
                    return null;
                } finally {
                    clearTimeout(timer);
                }
            }

            async function fetchTermWeeks(payload, term) {
                var total = parseInt(term.ZZC, 10);
                if (!(total >= 1 && total <= 25)) total = 20;
                var current = parseInt(term.DQZC, 10);
                if (current > total && current <= 25) total = current;
                payload.szaiTerm = term;
                payload.szaiExpectedWeeks = total;

                var nextWeek = 1;
                async function worker() {
                    while (nextWeek <= total && Date.now() < deadline) {
                        var week = nextWeek++;
                        var param = encodeURIComponent(JSON.stringify({
                            XN: String(term.XN), XQ: String(term.XQ), ZC: week, SJBZ: '3'
                        }));
                        for (var attempt = 0; attempt < 2; attempt++) {
                            var result = await requestJson('/psfw/sys/pswdkbapp/wdkbcx/getWdkbxx.do?data=' + param);
                            if (result && result.success !== false && Array.isArray(result.data)) {
                                // Empty arrays are valid holidays. Missing arrays are failed weeks.
                                payload.szaiWeeks.push({ zc: week, data: result.data });
                                break;
                            }
                        }
                    }
                }
                await Promise.all([worker(), worker(), worker(), worker()]);
                payload.szaiWeeks.sort(function(a, b) { return a.zc - b.zc; });
            }

            async function tryFetchSzaiOfficialApis(payload) {
                if (location.origin !== 'https://ehall.szai.edu.cn' &&
                    location.origin !== 'https://ehallapp.szai.edu.cn') return;

                var response = await requestJson('/psfw/sys/pswdkbapp/wdkbcx/getXnxqzc.do');
                var term = response && response.data;
                if (term && term.XN && term.XQ) {
                    await fetchTermWeeks(payload, term);
                    if (payload.szaiWeeks.length > 0) return;
                }

                // Standard Ehall uses one independent semester response.
                var xq = await requestJson('/jwapp/sys/wdkb/modules/jshkcb/dqxnxq.do', 'POST');
                var rows = xq && xq.datas && xq.datas.dqxnxq && xq.datas.dqxnxq.rows;
                var termCode = rows && rows[0] && rows[0].DM;
                if (termCode) {
                    var kb = await requestJson('/jwapp/sys/wdkb/modules/xskcb/xskcb.do?XNXQDM=' +
                        encodeURIComponent(termCode), 'POST');
                    var classes = kb && kb.datas && kb.datas.xskcb && kb.datas.xskcb.rows;
                    if (Array.isArray(classes) && classes.length > 0) {
                        payload.szaiExpectedWeeks = 0;
                        payload.captured.push({ url: 'wdkb/xskcb.do', body: JSON.stringify(kb), ts: Date.now() });
                    }
                }
            }

            (async function() {
                var payload = collectDomSnapshot();
                try {
                    await tryFetchSzaiOfficialApis(payload);
                } finally {
                    finish(payload);
                }
            })();
        })();
    """.trimIndent()
}
