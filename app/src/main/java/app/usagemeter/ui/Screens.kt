package app.usagemeter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.usagemeter.data.Fmt
import app.usagemeter.data.Settings
import app.usagemeter.data.Status
import app.usagemeter.data.UiState
import app.usagemeter.data.UsageRepository
import app.usagemeter.data.UsageWindow
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Things only an Activity can do. */
class AppActions(
    val signIn: () -> Unit,
    val setAlerts: (Boolean) -> Unit,
    val addWidget: () -> Unit,
    val canPinWidget: Boolean,
    val signOut: () -> Unit,
    /** Called when the first-launch setup guide closes (asks for notification permission). */
    val onSetupClosed: () -> Unit,
)

@Composable
fun UsageApp(repo: UsageRepository, actions: AppActions) {
    val ui by repo.state.collectAsState()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showGuide by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (showGuide || !ui.settings.setupSeen) {
        SetupGuideDialog(onDismiss = {
            showGuide = false
            if (!ui.settings.setupSeen) {
                repo.updateSettings { it.copy(setupSeen = true) }
                actions.onSetupClosed()
            }
        })
    }

    when {
        !ui.signedIn -> SignInScreen(
            onSignIn = actions.signIn,
            onGuide = { showGuide = true },
            onSaveCookie = { raw ->
                val error = repo.saveCredentials(raw, null)
                if (error == null) scope.launch { repo.refresh() }
                error
            },
        )
        showSettings -> {
            BackHandler { showSettings = false }
            SettingsScreen(
                ui = ui,
                actions = actions,
                onBack = { showSettings = false },
                onShowRemaining = { v -> repo.updateSettings { it.copy(showRemaining = v) } },
                onInterval = { m -> repo.updateSettings { it.copy(intervalMinutes = m) } },
                onAlertSettings = { change -> repo.updateSettings(change) },
            )
        }
        else -> HomeScreen(
            ui = ui,
            onRefresh = { scope.launch { repo.refresh() } },
            onSignIn = actions.signIn,
            onSettings = { showSettings = true },
            onGuide = { showGuide = true },
        )
    }
}

// ------------------------------------------------------------------ home

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    ui: UiState,
    onRefresh: () -> Unit,
    onSignIn: () -> Unit,
    onSettings: () -> Unit,
    onGuide: () -> Unit,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            now = System.currentTimeMillis()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Claude usage") },
                actions = {
                    IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Refresh") }
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = ui.loading,
            onRefresh = onRefresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = spacedBy(16.dp),
            ) {
                StatusBanner(ui, onSignIn)
                val snap = ui.snapshot
                if (snap == null) {
                    Text(
                        if (ui.loading) "Loading…" else "No data yet. Pull down to refresh.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    UsageCard("5-hour limit", snap.fiveHour, ui.settings.showRemaining, now)
                    UsageCard("Weekly limit", snap.sevenDay, ui.settings.showRemaining, now)
                    Text(
                        "Updated ${Fmt.ago(now - snap.fetchedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = onGuide, modifier = Modifier.fillMaxWidth()) { Text("How to set up") }
            }
        }
    }
}

@Composable
private fun StatusBanner(ui: UiState, onSignIn: () -> Unit) {
    val text = when (ui.status) {
        Status.AUTH_EXPIRED -> "Your claude.ai session has expired. Sign in again to keep the numbers updating."
        Status.BLOCKED -> "claude.ai blocked the request (bot protection). Signing in again through the in-app login usually fixes this."
        Status.OFFLINE -> "Offline. Showing the last known values."
        Status.RATE_LIMITED -> "claude.ai asked us to slow down. Will retry on the next refresh."
        Status.ERROR -> ui.message ?: "Something went wrong."
        Status.OK, Status.NONE -> return
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = spacedBy(8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (ui.status == Status.AUTH_EXPIRED || ui.status == Status.BLOCKED) {
                TextButton(onClick = onSignIn) { Text("Sign in again") }
            }
        }
    }
}

@Composable
private fun UsageCard(title: String, w: UsageWindow, showRemaining: Boolean, now: Long) {
    val value = if (showRemaining) 100.0 - w.percent else w.percent
    val animated by animateFloatAsState((value / 100.0).toFloat().coerceIn(0f, 1f), label = "gauge")
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(20.dp),
        ) {
            Gauge(
                fraction = animated,
                color = levelColor(w.percent),
                track = MaterialTheme.colorScheme.surfaceVariant,
                label = "${value.roundToInt()}%",
            )
            Column(verticalArrangement = spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    if (showRemaining) "remaining" else "used",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                val reset = w.resetsAt
                if (reset != null) {
                    Text(Fmt.resetsIn(reset - now), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        Fmt.clock(reset, now),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        "No active window",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Gauge(fraction: Float, color: Color, track: Color, label: String) {
    Box(modifier = Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2
            val arc = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
            if (fraction > 0f) {
                drawArc(color, -90f, 360f * fraction, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        Text(label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}

// ------------------------------------------------------------------ sign in

@Composable
private fun SignInScreen(onSignIn: () -> Unit, onGuide: () -> Unit, onSaveCookie: (String) -> String?) {
    var cookie by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Scaffold { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = spacedBy(16.dp),
        ) {
            Text("Claude usage", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "See your 5-hour and weekly usage at a glance, in the app and on a home-screen widget. " +
                    "Your claude.ai login stays on this phone, stored encrypted, and is only sent to claude.ai.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) { Text("Sign in with claude.ai") }
            OutlinedButton(onClick = onGuide, modifier = Modifier.fillMaxWidth()) { Text("How to set up") }
            Text(
                "Google sign-in doesn't work inside the in-app browser. Use the email option, or paste your session cookie below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(8.dp))
            Text("Or paste your session cookie", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = cookie,
                onValueChange = { cookie = it; error = null },
                label = { Text("sessionKey value") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                isError = error != null,
                supportingText = { error?.let { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(
                onClick = { error = onSaveCookie(cookie) },
                enabled = cookie.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Use this cookie") }
            TokenHelp()
        }
    }
}

/** Step-by-step guide to finding the sessionKey cookie in a desktop browser. */
@Composable
private fun TokenHelp() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = spacedBy(8.dp)) {
            Text("How to get your session token", style = MaterialTheme.typography.titleSmall)
            TokenSteps()
            Text(
                TOKEN_WARNING,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ------------------------------------------------------------------ settings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    ui: UiState,
    actions: AppActions,
    onBack: () -> Unit,
    onShowRemaining: (Boolean) -> Unit,
    onInterval: (Int) -> Unit,
    onAlertSettings: ((Settings) -> Settings) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = spacedBy(20.dp),
        ) {
            SettingRow(
                title = "Show remaining instead of used",
                subtitle = "Applies to the app and the widget.",
                checked = ui.settings.showRemaining,
                onChecked = onShowRemaining,
            )

            Column(verticalArrangement = spacedBy(8.dp)) {
                Text("Refresh interval", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = spacedBy(8.dp)) {
                    for (m in listOf(15, 30, 60)) {
                        FilterChip(
                            selected = ui.settings.intervalMinutes == m,
                            onClick = { onInterval(m) },
                            label = { Text("$m min") },
                        )
                    }
                }
                Text(
                    "Android doesn't allow background refresh more often than every 15 minutes. " +
                        "The app refreshes when you open it. Tapping the widget opens the app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AlertSettings(ui.settings, actions.setAlerts, onAlertSettings)

            if (actions.canPinWidget) {
                OutlinedButton(onClick = actions.addWidget, modifier = Modifier.fillMaxWidth()) {
                    Text("Add widget to home screen")
                }
                Text(
                    "The widget is 2x1 by default. Long-press it and drag the edges to shrink it to 1x1.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedButton(onClick = actions.signOut, modifier = Modifier.fillMaxWidth()) { Text("Sign out") }

            Text(
                "This app is unofficial. It reads the same numbers as claude.ai's Settings > Usage page " +
                    "using your own session, through an undocumented interface that Anthropic can change at any time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

// ------------------------------------------------------------------ alert settings

private fun hh(h: Int) = "%02d:00".format(h)

@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = spacedBy(8.dp)) {
        for (o in options) FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) })
    }
}

@Composable
private fun Caption(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun AlertSettings(s: Settings, setAlerts: (Boolean) -> Unit, change: ((Settings) -> Settings) -> Unit) {
    Column(verticalArrangement = spacedBy(12.dp)) {
        SettingRow(
            title = "Usage alerts",
            subtitle = "Notifications about your limits. Turn off to silence all of them.",
            checked = s.alerts,
            onChecked = setAlerts,
        )
        if (!s.alerts) return@Column

        Column(Modifier.padding(start = 12.dp), verticalArrangement = spacedBy(12.dp)) {
            Text("Alert when usage reaches", style = MaterialTheme.typography.titleSmall)
            ChipRow(listOf(50, 75, 80, 90, 95), s.alertThreshold, { "$it%" }) { v -> change { it.copy(alertThreshold = v) } }
            SettingRow("5-hour limit", "Alert for the 5-hour window.", s.alertFive) { v -> change { it.copy(alertFive = v) } }
            SettingRow("Weekly limit", "Alert for the weekly window.", s.alertWeek) { v -> change { it.copy(alertWeek = v) } }

            SettingRow(
                title = "Unused weekly usage reminder",
                subtitle = "Before the week resets, if you still have some of it left.",
                checked = s.expiryReminder,
            ) { v -> change { it.copy(expiryReminder = v) } }
            if (s.expiryReminder) {
                Text("How long before the reset", style = MaterialTheme.typography.titleSmall)
                ChipRow(listOf(1, 2, 3, 6, 12, 24), s.expiryLeadHours, { "${it}h" }) { v ->
                    change { it.copy(expiryLeadHours = v) }
                }
                Text("Quiet hours start", style = MaterialTheme.typography.titleSmall)
                ChipRow(listOf(20, 21, 22, 23, 0), s.quietStart, ::hh) { v -> change { it.copy(quietStart = v) } }
                Text("Quiet hours end", style = MaterialTheme.typography.titleSmall)
                ChipRow(listOf(5, 6, 7, 8, 9, 10), s.quietEnd, ::hh) { v -> change { it.copy(quietEnd = v) } }
                Caption(
                    "A reminder that would fall between ${hh(s.quietStart)} and ${hh(s.quietEnd)} comes at " +
                        "${hh(Math.floorMod(s.quietStart - 2, 24))} the evening before instead.",
                )
            }
        }
    }
}
