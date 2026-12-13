const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const { test } = require('node:test')
const { runInNewContext } = require('node:vm')

// Exercise the actual WebView script with an offline DOM, transport and Android bridge.
const file = resolve(__dirname, '../../main/java/cn/edu/szai/schedule/parser/WebViewExtractorJs.kt')
const source = readFileSync(file, 'utf8')
const code = source.split('val ASYNC_EXTRACTOR_JS: String = """')[1].split('""".trimIndent()')[0]
const portal = 'https://ehall.szai.edu.cn'

async function extract({ origin = portal, failWeek16 = false } = {}) {
  const calls = new Map()
  let inFlight = 0
  let peak = 0
  const fetch = async (path, options) => {
    const url = new URL(path, origin)
    const week = JSON.parse(url.searchParams.get('data'))?.ZC
    const key = week ?? 'term'
    calls.set(key, (calls.get(key) ?? 0) + 1)
    if (url.origin !== portal || options.credentials !== 'same-origin') return { ok: false }
    if (url.pathname.endsWith('/getXnxqzc.do')) {
      return { ok: true, json: async () => ({ data: { XN: '2026', XQ: '1', ZZC: 20, DQZC: 16 } }) }
    }
    if (!url.pathname.endsWith('/getWdkbxx.do')) return { ok: false }
    peak = Math.max(peak, ++inFlight)
    await new Promise(resolve => setTimeout(resolve, 1 + week % 5))
    inFlight--
    if (week === 16 && (failWeek16 || calls.get(week) === 1)) return { ok: false }
    const data = week === 16 ? [{ day: 1, kcxx: [{ KCMC: '园林设计', KSJC: 1, JSJC: 4 }] }] : []
    return { ok: true, json: async () => ({ data }) }
  }

  const payload = await new Promise(resolve => runInNewContext(code, {
    window: { SzaiBridge: { onExtractedPayload: raw => resolve(JSON.parse(raw)) } },
    document: { querySelectorAll: () => [], documentElement: { outerHTML: '<html></html>' } },
    location: { origin, href: origin + '/' },
    fetch, AbortController, setTimeout, clearTimeout
  }))
  return { calls, peak, payload }
}

test('collects all weeks in order, including holidays, retrying just the failed week', async () => {
  const { calls, peak, payload } = await extract()
  assert.equal(peak, 4)
  assert.equal(calls.get(16), 2)
  assert.equal([...calls.values()].reduce((a, b) => a + b), 22)
  assert.deepEqual(payload.szaiWeeks.map(w => w.zc), Array.from({ length: 20 }, (_, i) => i + 1))
  assert.equal(payload.szaiWeeks[15].data[0].kcxx[0].KCMC, '园林设计')
})

test('missing weeks remain detectable instead of being reported as holidays', async () => {
  const { calls, payload } = await extract({ failWeek16: true })
  assert.equal(calls.get(16), 2)
  assert.equal(payload.szaiExpectedWeeks, 20)
  assert.equal(payload.szaiWeeks.length, 19)
  assert.ok(!payload.szaiWeeks.some(w => w.zc === 16))
})

test('custom sites never receive automatic school API requests', async () => {
  const { calls } = await extract({ origin: 'https://other.example.org' })
  assert.equal(calls.size, 0)
})
