package cn.edu.szai.schedule.parser

/**
 * Safe read-only JavaScript scripts injected into the in-app academic portal WebView:
 *  1. [SNIFFER_JS]: Passively observes XHR & fetch responses for standard timetable JSON payloads
 *     (Ehall WDKB, Zhengfang JWGLXT, Qiangzhi, etc.) and notifies the Android bridge when found.
 *  2. [EXTRACTOR_JS]: Collects sniffed payloads + walks the main DOM and accessible same-origin
 *     iframes to return a compact JSON snapshot for [EduScheduleParser.parseFromWebPayload].
 */
object WebViewExtractorJs {

    val SNIFFER_JS: String = """
        (function() {
            function installSniffer(win) {
                try {
                    if (!win || win.__szaiSnifferInstalled) return;
                    win.__szaiSnifferInstalled = true;
                    win.__szaiCaptured = win.__szaiCaptured || [];

                    function looksLikeTimetableJson(url, text) {
                        if (!text || text.length < 30 || text.length > 600000) return false;
                        var trimmed = text.trim();
                        if (trimmed[0] !== '{' && trimmed[0] !== '[') return false;
                        var u = (url || '').toLowerCase();
                        var urlHint = u.indexOf('kcb') >= 0 || u.indexOf('xskb') >= 0 || u.indexOf('wdkb') >= 0 ||
                            u.indexOf('kb') >= 0 || u.indexOf('schedule') >= 0 || u.indexOf('timetable') >= 0 ||
                            u.indexOf('course') >= 0;
                        var bodyHint = (text.indexOf('"kbList"') >= 0) ||
                            (text.indexOf('"KCM"') >= 0 && text.indexOf('"SKXQ"') >= 0) ||
                            (text.indexOf('"KCMC"') >= 0 && text.indexOf('"SKXQ"') >= 0) ||
                            (text.indexOf('"kcmc"') >= 0 && text.indexOf('"xqj"') >= 0) ||
                            (text.indexOf('"xskcb"') >= 0 && text.indexOf('"rows"') >= 0) ||
                            (text.indexOf('"cxxszhxqkb"') >= 0 && text.indexOf('"rows"') >= 0);
                        return bodyHint || (urlHint && (text.indexOf('"rows"') >= 0 || text.indexOf('"kcmc"') >= 0 || text.indexOf('"KCM"') >= 0));
                    }

                    function recordPayload(url, text) {
                        if (!looksLikeTimetableJson(url, text)) return;
                        try {
                            var topWin = window.top || win;
                            topWin.__szaiCaptured = topWin.__szaiCaptured || [];
                            topWin.__szaiCaptured.push({ url: String(url || ''), body: text, ts: Date.now() });
                            if (topWin.__szaiCaptured.length > 8) {
                                topWin.__szaiCaptured.shift();
                            }
                            if (window.SzaiBridge && window.SzaiBridge.onTimetableSniffed) {
                                window.SzaiBridge.onTimetableSniffed(String(url || ''), text.length);
                            }
                        } catch (e) {}
                    }

                    // Passive XHR hook
                    var origOpen = win.XMLHttpRequest.prototype.open;
                    var origSend = win.XMLHttpRequest.prototype.send;
                    win.XMLHttpRequest.prototype.open = function(method, url) {
                        this.__szaiUrl = url;
                        return origOpen.apply(this, arguments);
                    };
                    win.XMLHttpRequest.prototype.send = function() {
                        this.addEventListener('load', function() {
                            try {
                                if (this.responseType === '' || this.responseType === 'text') {
                                    recordPayload(this.__szaiUrl, this.responseText);
                                }
                            } catch (e) {}
                        });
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

    val EXTRACTOR_JS: String = """
        (function() {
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
            var MAX_CHARS = 380000;

            function collectDoc(doc, url, depth) {
                if (!doc || depth > 3) return;
                try {
                    var tables = doc.querySelectorAll('table');
                    totalTables += tables.length;

                    // Prefer timetable containers or full body HTML if within budget
                    var html = '';
                    var prioritySelectors = ['#kbgrid_table_0', '#kcb_container', '.wdkb', '#timetable', '#kbtable', 'table'];
                    var hasTimetableTable = false;
                    for (var s = 0; s < prioritySelectors.length; s++) {
                        if (doc.querySelector(prioritySelectors[s])) {
                            hasTimetableTable = true;
                            break;
                        }
                    }

                    if (doc.documentElement) {
                        html = doc.documentElement.outerHTML || '';
                    }
                    if (html.length > 0 && (hasTimetableTable || depth === 0)) {
                        if (totalChars + html.length <= MAX_CHARS) {
                            framesData.push({ url: String(url || ''), html: html });
                            totalChars += html.length;
                        } else if (tables.length > 0) {
                            // Fallback to just tables HTML if whole page is massive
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

                    // Also inspect nested same-origin iframes (Ehall & Zhengfang frequently embed timetable in iframe)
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
                            if (fDoc) {
                                collectDoc(fDoc, subFrames[i].src || '', depth + 1);
                            }
                        } catch (e) {}
                    }
                } catch (e) {}
            }

            collectDoc(document, location.href, 0);

            var payload = {
                title: document.title || '',
                url: location.href || '',
                tableCount: totalTables,
                frameCount: frameCount,
                captured: captured,
                domCourses: [],
                frames: framesData
            };
            return JSON.stringify(payload);
        })();
    """.trimIndent()
}
