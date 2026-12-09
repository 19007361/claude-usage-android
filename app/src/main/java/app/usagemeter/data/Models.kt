package app.usagemeter.data

enum class Status { NONE, OK, AUTH_EXPIRED, BLOCKED, RATE_LIMITED, OFFLINE, ERROR }

/** [percent] is 0..100 (used). [resetsAt] is epoch millis, or null when claude.ai gave none. */
data class UsageWindow(val percent: Double, val resetsAt: Long?)

data class UsageSnapshot(
    val fiveHour: UsageWindow,
    val sevenDay: UsageWindow,
    val fetchedAt: Long,
)

data class Settings(
    val showRemaining: Boolean = false,
    val intervalMinutes: Int = 15,
    /** Master switch for all notifications. */
    val alerts: Boolean = true,
    /** Notify when a window reaches this percentage used. */
    val alertThreshold: Int = 90,
    val alertFive: Boolean = true,
    val alertWeek: Boolean = true,
    /** Remind before the weekly window resets while some of it is unused. */
    val expiryReminder: Boolean = true,
    val expiryLeadHours: Int = 3,
    /** Quiet hours (local clock hours). A reminder that would fall inside them comes the evening before. */
    val quietStart: Int = 22,
    val quietEnd: Int = 7,
    /** The setup guide was shown once already. */
    val setupSeen: Boolean = false,
)

data class UiState(
    val signedIn: Boolean,
    val snapshot: UsageSnapshot?,
    val status: Status,
    val message: String?,
    val loading: Boolean,
    val settings: Settings,
)

data class Credentials(val cookie: String, val userAgent: String)

const val DEFAULT_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/131.0.0.0 Mobile Safari/537.36"
