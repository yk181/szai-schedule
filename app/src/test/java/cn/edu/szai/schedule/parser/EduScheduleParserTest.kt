package cn.edu.szai.schedule.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EduScheduleParserTest {

    @Test
    fun testWeekParserFormats() {
        assertEquals((1..16).toList(), WeekParser.parseWeeks("1-16周"))
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15), WeekParser.parseWeeks("1-15周(单)"))
        assertEquals(listOf(2, 4, 6, 8, 10, 12, 14, 16), WeekParser.parseWeeks("2-16双周"))
        assertEquals(listOf(1, 2, 3, 5, 8, 9, 10), WeekParser.parseWeeks("1-3,5,8-10周"))
        // Ehall binary SKZC bitstring
        assertEquals((1..16).toList(), WeekParser.parseWeeks("11111111111111110000"))

        assertEquals("1-16周", WeekParser.formatWeeks((1..16).toList()))
        assertEquals("1-15周(单)", WeekParser.formatWeeks((1..15 step 2).toList()))
        assertEquals("2-16周(双)", WeekParser.formatWeeks((2..16 step 2).toList()))
        assertEquals("1-3,5,8-10周", WeekParser.formatWeeks(listOf(1, 2, 3, 5, 8, 9, 10)))
    }

    @Test
    fun testEhallWdkbJsonParsing() {
        val ehallJson = """
            {
              "code": "0",
              "datas": {
                "xskcb": {
                  "rows": [
                    {
                      "KCM": "现代园艺设施与环境调控",
                      "SKJS": "陈明远",
                      "JASMC": "西园教学楼A302",
                      "SKXQ": "1",
                      "KSJC": "1",
                      "JSJC": "2",
                      "SKZC": "11111111111111110000",
                      "ZCMC": "1-16周",
                      "XF": "3.0"
                    },
                    {
                      "KCM": "智慧农业物联网导论",
                      "SKJS": "赵子轩",
                      "JASMC": "信息实训楼305",
                      "SKXQ": "2",
                      "KSJC": "7",
                      "JSJC": "8",
                      "SKZC": "10101010101010100000",
                      "ZCMC": "1-15周(单)"
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val result = EduScheduleParser.parseAny(ehallJson)
        assertEquals(2, result.courses.size)
        val first = result.courses[0]
        assertEquals("现代园艺设施与环境调控", first.name)
        assertEquals("陈明远", first.teacher)
        assertEquals("西园教学楼A302", first.location)
        assertEquals(1, first.dayOfWeek)
        assertEquals(1, first.startSection)
        assertEquals(2, first.endSection)
        assertEquals((1..16).toList(), first.weeks)

        val second = result.courses[1]
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15), second.weeks)
    }

    @Test
    fun testZhengfangKbListJsonParsing() {
        val zfJson = """
            {
              "xsxx": { "XNM": "2026-2027", "XQMMC": "1" },
              "kbList": [
                {
                  "kcmc": "园林规划与CAD制图实训",
                  "xm": "林建国",
                  "cdmc": "园林实训中心401",
                  "xqj": "3",
                  "jcs": "5-6",
                  "zcd": "1-16周",
                  "xf": "4.0"
                }
              ]
            }
        """.trimIndent()

        val result = EduScheduleParser.parseAny(zfJson)
        assertEquals(1, result.courses.size)
        assertEquals("2026-2027学年 第1学期", result.detectedTermName)
        val c = result.courses.first()
        assertEquals("园林规划与CAD制图实训", c.name)
        assertEquals(3, c.dayOfWeek)
        assertEquals(5, c.startSection)
        assertEquals(6, c.endSection)
        assertEquals("园林实训中心401", c.location)
    }

    @Test
    fun testGenericHtmlTimetableParsing() {
        val html = """
            <html><body>
            <table id="kbtable">
              <tr>
                <th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th><th>星期四</th><th>星期五</th>
              </tr>
              <tr>
                <td>第一大节(1-2)</td>
                <td>高等应用数学<br/>陆志强<br/>1-16周<br/>西园教学楼B104</td>
                <td></td>
                <td>植物生理学<br/>苏静娴<br/>1-15周(单)<br/>农科实验楼208<hr/>农产品电商<br/>沈嘉怡<br/>2-16周(双)<br/>经管实训楼503</td>
                <td></td>
                <td></td>
              </tr>
              <tr>
                <td>第二大节(3-4)</td>
                <td></td>
                <td>大学英语<br/>周婉清<br/>1-16周<br/>博雅楼B205</td>
                <td></td>
                <td></td>
                <td></td>
              </tr>
            </table>
            </body></html>
        """.trimIndent()

        val result = EduScheduleParser.parseHtml(html)
        assertEquals(4, result.courses.size)
        val math = result.courses.first { it.name == "高等应用数学" }
        assertEquals(1, math.dayOfWeek)
        assertEquals(1, math.startSection)
        assertEquals(2, math.endSection)
        assertEquals("陆志强", math.teacher)
        assertEquals("西园教学楼B104", math.location)

        val wedCourses = result.courses.filter { it.dayOfWeek == 3 }
        assertEquals(2, wedCourses.size)
        assertTrue(wedCourses.any { it.name == "植物生理学" && it.weeks == (1..15 step 2).toList() })
        assertTrue(wedCourses.any { it.name == "农产品电商" && it.weeks == (2..16 step 2).toList() })
    }

    @Test
    fun testWebViewPayloadWithSniffedApiAndLoginDiagnostic() {
        val loginPayload = """
            {
              "title": "统一身份认证登录",
              "url": "https://authserver.szai.edu.cn/authserver/login",
              "tableCount": 0,
              "frameCount": 0,
              "captured": [],
              "domCourses": [],
              "frames": [{"url": "https://authserver.szai.edu.cn/authserver/login", "html": "<html><body>登录</body></html>"}]
            }
        """.trimIndent()
        val loginRes = EduScheduleParser.parseFromWebPayload(loginPayload)
        assertTrue(loginRes.courses.isEmpty())
        assertTrue(loginRes.diagnostic.contains("登录"))
    }

    @Test
    fun testCsvImport() {
        val csv = """
            课程名称,星期,开始节数,结束节数,老师,地点,周数
            江南园林美学赏析,周三,9,10,顾晓梅,综合楼102,2-16周
        """.trimIndent()
        val result = EduScheduleParser.parseAny(csv)
        assertEquals(1, result.courses.size)
        val c = result.courses.first()
        assertEquals("江南园林美学赏析", c.name)
        assertEquals(3, c.dayOfWeek)
        assertEquals(9, c.startSection)
        assertEquals(10, c.endSection)
        assertEquals((2..16).toList(), c.weeks)
    }

    @Test
    fun testNewZhengfangDomParsing() {
        val html = """
            <html><body>
            <table id="kbgrid_table_0">
              <tr>
                <td id="2-3" rowspan="2">
                  <div class="timetable_con">
                    <span class="title">现代园艺技术</span>
                    <p>1-16周</p>
                    <p>西园教学楼A302</p>
                    <p>陈明远</p>
                  </div>
                </td>
              </tr>
            </table>
            </body></html>
        """.trimIndent()
        val res = EduScheduleParser.parseHtml(html)
        assertEquals(1, res.courses.size)
        val c = res.courses.first()
        assertEquals("现代园艺技术", c.name)
        assertEquals(2, c.dayOfWeek)
        assertEquals(3, c.startSection)
        assertEquals(4, c.endSection)
        assertEquals("西园教学楼A302", c.location)
        assertEquals("陈明远", c.teacher)
    }

    @Test
    fun testSzaiFusionPortalGetWdkbxxMultiWeekParsing() {
        val payload = """
            {
              "title": "苏州农业职业技术学院",
              "url": "https://ehall.szai.edu.cn/new/indexszai.html",
              "tableCount": 0,
              "frameCount": 0,
              "captured": [],
              "domCourses": [],
              "frames": [],
              "szaiTerm": {
                "XN": "2026",
                "XQ": "1",
                "DQZC": 15,
                "ZZC": 20,
                "XQKSRQ": "2026-08-31"
              },
              "szaiWeeks": [
                {
                  "zc": 1,
                  "data": [
                    {
                      "day": 1,
                      "kcxx": [
                        {"KCMC": "现代园艺技术", "KSJC": 1, "JSJC": 2, "JSDM": "西园教学楼A302@001", "SKJS": "陈明远"}
                      ]
                    }
                  ]
                },
                {
                  "zc": 2,
                  "data": [
                    {
                      "day": 1,
                      "kcxx": [
                        {"KCMC": "现代园艺技术", "KSJC": 1, "JSJC": 2, "JSDM": "西园教学楼A302@001", "SKJS": "陈明远"}
                      ]
                    }
                  ]
                },
                {
                  "zc": 3,
                  "data": [
                    {
                      "day": 1,
                      "kcxx": [
                        {"KCMC": "现代园艺技术", "KSJC": 1, "JSJC": 2, "JSDM": "西园教学楼A302@001", "SKJS": "陈明远"}
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val res = EduScheduleParser.parseFromWebPayload(payload)
        assertEquals(1, res.courses.size)
        assertEquals("2026-2027学年 第一学期", res.detectedTermName)
        assertEquals("2026-08-31", res.detectedStartDate)
        val c = res.courses.first()
        assertEquals("现代园艺技术", c.name)
        assertEquals("西园教学楼A302", c.location)
        assertEquals("陈明远", c.teacher)
        assertEquals(1, c.dayOfWeek)
        assertEquals(1, c.startSection)
        assertEquals(2, c.endSection)
        assertEquals(listOf(1, 2, 3), c.weeks)
    }
}
