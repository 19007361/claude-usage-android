package app.usagemeter.data

import java.time.OffsetDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * Pure parsing helpers (no Android dependencies, so they are unit-testable on the JVM).
 *
 * The claude.ai endpoints are undocumented. If Anthropic changes the shape of the
 * responses, this is the only file that should need to change.
 */
object UsageParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    class CookieCheck(val cookie: String?, val error: String?)

    /** `GET /api/organizations` -> id of the organization to query usage for. */
    fun parseOrgId(body: String): String? {
        val arr = runCatching { json.parseToJsonElement(body) as? JsonArray }.getOrNull() ?: return null
        val orgs = arr.mapNotNull { it as? JsonObject }

        fun capabilities(o: JsonObject): List<String> =
            (o["capabilities"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                ?: emptyList()

        val pick = orgs.firstOrNull { "chat" in capabilities(it) } ?: orgs.firstOrNull()
        return (pick?.get("uuid") as? JsonPrimitive)?.contentOrNull
    }

    /**
     * `GET /api/organizations/{id}/usage` -> (5-hour window, 7-day window).
     * A window that is null/missing is treated as 0% used with no reset time.
     * Returns null when the response does not look like a usage response at all.
     */
    fun parseUsage(body: String): Pair<UsageWindow, UsageWindow>? {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        if (!root.containsKey("five_hour") && !root.containsKey("seven_day")) return null

        fun window(key: String): UsageWindow {
            val o = root[key] as? JsonObject
            val used = (o?.get("utilization") as? JsonPrimitive)?.doubleOrNull ?: 0.0
            val reset = parseTime((o?.get("resets_at") as? JsonPrimitive)?.contentOrNull)
            return UsageWindow(used.coerceIn(0.0, 100.0), reset)
        }
        return window("five_hour") to window("seven_day")
    }

    /** ISO-8601 with offset, e.g. `2025-11-04T04:59:59.943648+00:00` or `...Z`. */
    fun parseTime(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        return runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()
    }

    fun looksLikeHtml(body: String): Boolean {
        val t = body.trimStart()
        return t.startsWith("<") || t.contains("Just a moment", ignoreCase = true)
    }

    /**
     * Accepts a bare sessionKey value, `sessionKey=...`, or a whole `Cookie:` header
     * (several cookies), and returns a single-line Cookie header value.
     */
    fun normalizeCookie(raw: String): CookieCheck {
        var s = raw.trim().trim('"', '\'').trim()
        if (s.startsWith("cookie:", ignoreCase = true)) s = s.substring(7).trim()
        s = s.replace(Regex("\\s*[\\r\\n]+\\s*"), "; ")
        if (s.isEmpty()) return CookieCheck(null, "Paste the cookie value first.")
        if (s.startsWith("sk-ant-") || !s.contains('=')) s = "sessionKey=$s"
        if (s.any { it.code !in 32..126 }) {
            return CookieCheck(null, "The cookie contains unsupported characters. Copy only the value.")
        }
        if (!Regex("(^|;\\s*)sessionKey=[^;\\s]+").containsMatchIn(s)) {
            return CookieCheck(null, "No sessionKey cookie found in what you pasted.")
        }
        return CookieCheck(s, null)
    }
}
