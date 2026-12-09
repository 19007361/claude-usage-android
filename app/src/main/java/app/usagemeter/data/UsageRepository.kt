package app.usagemeter.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import app.usagemeter.widget.UsageWidget
import androidx.glance.appwidget.updateAll
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/**
 * Single source of truth: credentials (encrypted), cached usage, settings.
 * The app UI, the widget and the background worker all go through here.
 */
class UsageRepository private constructor(context: Context) {

    private val app = context.applicationContext
    private val prefs: SharedPreferences = app.getSharedPreferences("usage", Context.MODE_PRIVATE)
    private val secure: SharedPreferences by lazy { createSecurePrefs() }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build()
    private val api = UsageApi(client)
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    // ---------------------------------------------------------------- credentials

    /** Returns an error message, or null on success. */
    fun saveCredentials(raw: String, userAgent: String?): String? {
        val parsed = UsageParser.normalizeCookie(raw)
        val cookie = parsed.cookie ?: return parsed.error ?: "Invalid cookie"
        secure.edit {
            putString(K_COOKIE, cookie)
            putString(K_UA, userAgent ?: DEFAULT_USER_AGENT)
            remove(K_ORG)
        }
        prefs.edit {
            putString(K_STATUS, Status.NONE.name)
            remove(K_MESSAGE)
        }
        _state.value = readState()
        return null
    }

    fun signOut() {
        secure.edit { clear() }
        // Keep user settings; drop cached usage and alert bookkeeping.
        prefs.edit {
            for (k in listOf(
                K_FETCHED, K_STATUS, K_MESSAGE,
                "five_pct", "five_reset", "week_pct", "week_reset",
                "alert_five_key", "alert_five_level", "alert_week_key", "alert_week_level",
                "alert_expiry_sent",
            )) remove(k)
        }
        Alerts.cancelExpiry(app)
        _state.value = readState()
        WearSync.push(app, _state.value)
        scope.launch { UsageWidget().updateAll(app) }
    }

    // ---------------------------------------------------------------- settings

    fun updateSettings(transform: (Settings) -> Settings) {
        val old = _state.value.settings
        val new = transform(old)
        prefs.edit {
            putBoolean(K_SHOW_REMAINING, new.showRemaining)
            putInt(K_INTERVAL, new.intervalMinutes)
            putBoolean(K_ALERTS, new.alerts)
            putInt("alert_threshold", new.alertThreshold)
            putBoolean("alert_five_on", new.alertFive)
            putBoolean("alert_week_on", new.alertWeek)
            putBoolean("expiry_on", new.expiryReminder)
            putInt("expiry_lead_h", new.expiryLeadHours)
            putInt("quiet_start", new.quietStart)
            putInt("quiet_end", new.quietEnd)
            putBoolean("setup_seen", new.setupSeen)
        }
        _state.update { it.copy(settings = new) }
        WearSync.push(app, _state.value)
        val alertFieldsChanged = new.copy(showRemaining = old.showRemaining, intervalMinutes = old.intervalMinutes, setupSeen = old.setupSeen) != old
        if (alertFieldsChanged) recheckAlerts()
        if (new.intervalMinutes != old.intervalMinutes) {
            Scheduler.schedule(app, new.intervalMinutes, replace = true)
        }
        scope.launch { UsageWidget().updateAll(app) }
    }

    /** Re-runs the alert rules on the cached numbers (also schedules or cancels the reminder alarm). */
    fun recheckAlerts() {
        val s = _state.value
        s.snapshot?.let { Alerts.check(app, prefs, it, s.settings) }
    }

    // ---------------------------------------------------------------- refresh

    /**
     * Fetches fresh usage. With [force] = false it is skipped if the cached data is under a minute old.
     * Safe to call from any thread/coroutine.
     */
    suspend fun refresh(force: Boolean = true): Status {
        val current = _state.value
        if (!force) {
            val snap = current.snapshot
            if (current.status == Status.OK && snap != null &&
                System.currentTimeMillis() - snap.fetchedAt < 60_000
            ) {
                return Status.OK
            }
        }

        val status = mutex.withLock {
            val creds = withContext(Dispatchers.IO) { credentials() }
            if (creds == null) {
                _state.value = readState()
                return@withLock Status.AUTH_EXPIRED
            }
            _state.update { it.copy(loading = true) }

            val outcome = withContext(Dispatchers.IO) {
                api.fetch(creds, secure.getString(K_ORG, null))
            }

            when (outcome) {
                is UsageApi.Outcome.Ok -> {
                    val now = System.currentTimeMillis()
                    secure.edit { putString(K_ORG, outcome.orgId) }
                    prefs.edit {
                        putFloat("five_pct", outcome.fiveHour.percent.toFloat())
                        putLong("five_reset", outcome.fiveHour.resetsAt ?: 0L)
                        putFloat("week_pct", outcome.sevenDay.percent.toFloat())
                        putLong("week_reset", outcome.sevenDay.resetsAt ?: 0L)
                        putLong(K_FETCHED, now)
                        putString(K_STATUS, Status.OK.name)
                        remove(K_MESSAGE)
                    }
                    val s = readState()
                    _state.value = s
                    s.snapshot?.let { Alerts.check(app, prefs, it, s.settings) }
                    Status.OK
                }
                is UsageApi.Outcome.Fail -> {
                    prefs.edit {
                        putString(K_STATUS, outcome.status.name)
                        putString(K_MESSAGE, outcome.message)
                    }
                    _state.value = readState()
                    outcome.status
                }
            }
        }

        runCatching { UsageWidget().updateAll(app) }
        WearSync.push(app, _state.value)
        return status
    }

    // ---------------------------------------------------------------- internals

    private fun credentials(): Credentials? {
        val cookie = secure.getString(K_COOKIE, null) ?: return null
        val ua = secure.getString(K_UA, null) ?: DEFAULT_USER_AGENT
        return Credentials(cookie, ua)
    }

    private fun readSettings() = Settings(
        showRemaining = prefs.getBoolean(K_SHOW_REMAINING, false),
        intervalMinutes = prefs.getInt(K_INTERVAL, 15),
        alerts = prefs.getBoolean(K_ALERTS, true),
        alertThreshold = prefs.getInt("alert_threshold", 90),
        alertFive = prefs.getBoolean("alert_five_on", true),
        alertWeek = prefs.getBoolean("alert_week_on", true),
        expiryReminder = prefs.getBoolean("expiry_on", true),
        expiryLeadHours = prefs.getInt("expiry_lead_h", 3),
        quietStart = prefs.getInt("quiet_start", 22),
        quietEnd = prefs.getInt("quiet_end", 7),
        setupSeen = prefs.getBoolean("setup_seen", false),
    )

    private fun readState(): UiState {
        val signedIn = secure.getString(K_COOKIE, null) != null
        val snapshot = if (prefs.contains(K_FETCHED)) {
            UsageSnapshot(
                fiveHour = UsageWindow(
                    prefs.getFloat("five_pct", 0f).toDouble(),
                    prefs.getLong("five_reset", 0L).takeIf { it > 0 },
                ),
                sevenDay = UsageWindow(
                    prefs.getFloat("week_pct", 0f).toDouble(),
                    prefs.getLong("week_reset", 0L).takeIf { it > 0 },
                ),
                fetchedAt = prefs.getLong(K_FETCHED, 0L),
            )
        } else {
            null
        }
        val status = runCatching { Status.valueOf(prefs.getString(K_STATUS, null) ?: "NONE") }
            .getOrDefault(Status.NONE)
        return UiState(
            signedIn = signedIn,
            snapshot = snapshot,
            status = status,
            message = prefs.getString(K_MESSAGE, null),
            loading = false,
            settings = readSettings(),
        )
    }

    private fun createSecurePrefs(): SharedPreferences {
        fun build(): SharedPreferences {
            val key = MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            return EncryptedSharedPreferences.create(
                app,
                "secure",
                key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
        return try {
            build()
        } catch (e: Exception) {
            // Keystore got reset (e.g. restored device): stored cookie is unreadable, start clean.
            app.deleteSharedPreferences("secure")
            build()
        }
    }

    companion object {
        private const val K_COOKIE = "cookie"
        private const val K_UA = "ua"
        private const val K_ORG = "org"
        private const val K_FETCHED = "fetched_at"
        private const val K_STATUS = "status"
        private const val K_MESSAGE = "message"
        private const val K_SHOW_REMAINING = "show_remaining"
        private const val K_INTERVAL = "interval_min"
        private const val K_ALERTS = "alerts_v2"

        @Volatile
        private var instance: UsageRepository? = null

        fun get(context: Context): UsageRepository =
            instance ?: synchronized(this) {
                instance ?: UsageRepository(context).also { instance = it }
            }
    }
}
