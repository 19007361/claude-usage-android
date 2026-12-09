package app.usagemeter.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {

    @Test
    fun parsesUsageResponse() {
        val body = """
            {"five_hour":{"utilization":37.0,"resets_at":"2025-11-04T04:59:59.943648+00:00"},
             "seven_day":{"utilization":12,"resets_at":"2025-11-08T03:59:59+00:00"},
             "seven_day_opus":null,"extra":{"x":1}}
        """.trimIndent()
        val (five, week) = UsageParser.parseUsage(body)!!
        assertEquals(37.0, five.percent, 0.0001)
        assertEquals(12.0, week.percent, 0.0001)
        assertEquals(1762232399943L, five.resetsAt)
        assertEquals(1762574399000L, week.resetsAt)
    }

    @Test
    fun nullWindowMeansZeroPercent() {
        val (five, week) = UsageParser.parseUsage("""{"five_hour":null,"seven_day":{"utilization":5.5,"resets_at":null}}""")!!
        assertEquals(0.0, five.percent, 0.0)
        assertNull(five.resetsAt)
        assertEquals(5.5, week.percent, 0.0)
        assertNull(week.resetsAt)
    }

    @Test
    fun clampsOutOfRange() {
        val (five, _) = UsageParser.parseUsage("""{"five_hour":{"utilization":140},"seven_day":null}""")!!
        assertEquals(100.0, five.percent, 0.0)
    }

    @Test
    fun rejectsUnrelatedJsonAndHtml() {
        assertNull(UsageParser.parseUsage("""{"error":"nope"}"""))
        assertNull(UsageParser.parseUsage("<html>Just a moment...</html>"))
        assertNull(UsageParser.parseUsage("[]"))
        assertTrue(UsageParser.looksLikeHtml("  <!DOCTYPE html><html>"))
        assertTrue(UsageParser.looksLikeHtml("Just a moment..."))
    }

    @Test
    fun picksChatOrganization() {
        val body = """
            [{"uuid":"aaaaaaaa-0000","capabilities":["api"]},
             {"uuid":"bbbbbbbb-1111","capabilities":["chat","claude_pro"]}]
        """.trimIndent()
        assertEquals("bbbbbbbb-1111", UsageParser.parseOrgId(body))
        assertEquals("aaaaaaaa-0000", UsageParser.parseOrgId("""[{"uuid":"aaaaaaaa-0000"}]"""))
        assertNull(UsageParser.parseOrgId("[]"))
        assertNull(UsageParser.parseOrgId("""{"not":"a list"}"""))
    }

    @Test
    fun normalizesCookies() {
        assertEquals("sessionKey=sk-ant-sid01-abc", UsageParser.normalizeCookie("sk-ant-sid01-abc").cookie)
        assertEquals("sessionKey=abc", UsageParser.normalizeCookie("  \"sessionKey=abc\"  ").cookie)
        assertEquals(
            "a=1; sessionKey=abc",
            UsageParser.normalizeCookie("Cookie: a=1; sessionKey=abc").cookie,
        )
        assertEquals("a=1; sessionKey=abc", UsageParser.normalizeCookie("a=1\nsessionKey=abc").cookie)

        assertNotNull(UsageParser.normalizeCookie("").error)
        assertNotNull(UsageParser.normalizeCookie("foo=bar").error)
        assertNotNull(UsageParser.normalizeCookie("sessionKey=abcé").error)
    }
}
