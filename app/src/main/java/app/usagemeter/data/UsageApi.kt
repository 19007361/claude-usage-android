package app.usagemeter.data

import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Talks to claude.ai using the user's own logged-in session cookie, the same data
 * the Settings > Usage page shows. Unofficial and undocumented: it can change.
 */
class UsageApi(private val client: OkHttpClient) {

    sealed interface Outcome {
        data class Ok(val fiveHour: UsageWindow, val sevenDay: UsageWindow, val orgId: String) : Outcome
        data class Fail(val status: Status, val message: String, val httpCode: Int = 0) : Outcome
    }

    private class Raw(val code: Int, val body: String)

    fun fetch(creds: Credentials, cachedOrg: String?): Outcome =
        try {
            fetchInner(creds, cachedOrg)
        } catch (e: IOException) {
            Outcome.Fail(Status.OFFLINE, e.message ?: "Network error")
        } catch (e: Exception) {
            Outcome.Fail(Status.ERROR, e.message ?: e.javaClass.simpleName)
        }

    private fun fetchInner(creds: Credentials, cachedOrg: String?): Outcome {
        var org = cachedOrg
        if (org == null) {
            val (id, fail) = discoverOrg(creds)
            if (fail != null) return fail
            org = id!!
        }
        var result = usage(creds, org)
        if (result is Outcome.Fail && result.httpCode == 404 && cachedOrg != null) {
            // Cached organization went stale; look it up again once.
            val (id, fail) = discoverOrg(creds)
            if (fail != null) return fail
            result = usage(creds, id!!)
        }
        return result
    }

    private fun discoverOrg(creds: Credentials): Pair<String?, Outcome.Fail?> {
        val raw = get("$BASE/api/organizations", creds)
        failFor(raw)?.let { return null to it }
        val id = UsageParser.parseOrgId(raw.body)
        if (id == null || !ORG_ID.matches(id)) {
            return null to Outcome.Fail(Status.ERROR, "Couldn't find your organization in the claude.ai response")
        }
        return id to null
    }

    private fun usage(creds: Credentials, orgId: String): Outcome {
        val raw = get("$BASE/api/organizations/$orgId/usage", creds)
        failFor(raw)?.let { return it }
        val parsed = UsageParser.parseUsage(raw.body)
            ?: return Outcome.Fail(Status.ERROR, "Unexpected response from claude.ai (the format may have changed)")
        return Outcome.Ok(parsed.first, parsed.second, orgId)
    }

    private fun failFor(raw: Raw): Outcome.Fail? = when {
        raw.code in 200..299 ->
            if (UsageParser.looksLikeHtml(raw.body)) {
                Outcome.Fail(Status.BLOCKED, "claude.ai returned a web page instead of data", raw.code)
            } else {
                null
            }
        raw.code == 401 || raw.code == 403 ->
            if (UsageParser.looksLikeHtml(raw.body)) {
                Outcome.Fail(Status.BLOCKED, "Blocked by claude.ai's bot protection (HTTP ${raw.code})", raw.code)
            } else {
                Outcome.Fail(Status.AUTH_EXPIRED, "Session expired (HTTP ${raw.code})", raw.code)
            }
        raw.code == 429 -> Outcome.Fail(Status.RATE_LIMITED, "Too many requests (HTTP 429)", raw.code)
        else -> Outcome.Fail(Status.ERROR, "claude.ai answered HTTP ${raw.code}", raw.code)
    }

    private fun get(url: String, creds: Credentials): Raw {
        val request = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookie)
            .header("User-Agent", creds.userAgent)
            .header("Accept", "application/json")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", "$BASE/settings/usage")
            .header("anthropic-client-platform", "web_claude_ai")
            .build()
        client.newCall(request).execute().use { response ->
            return Raw(response.code, response.body?.string().orEmpty())
        }
    }

    private companion object {
        const val BASE = "https://claude.ai"
        val ORG_ID = Regex("[0-9a-fA-F-]{8,64}")
    }
}
