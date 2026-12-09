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
)

@Composable
fun UsageApp(repo: UsageRepository, actions: AppActions) {
    val ui by repo.state.collectAsState()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    when {
        !ui.signedIn -> SignInScreen(
            onSignIn = actions.signIn,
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
            )
        }
        else -> HomeScreen(
            ui = ui,
            onRefresh = { scope.launch { repo.refresh() } },
            onSignIn = actions.signIn,
            onSettings = { showSettings = true },
        )
    }
}

// ------------------------------------------------------------------ home

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(ui: UiState, onRefresh: () -> Unit, onSignIn: () -> Unit, onSettings: () -> Unit) {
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
private fun SignInScreen(onSignIn: () -> Unit, onSaveCookie: (String) -> String?) {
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
            val steps = listOf(
                "On a computer, open claude.ai in Chrome, Edge, Brave or Firefox and log in.",
                "Press F12 (Mac: Cmd + Option + I) to open the developer tools.",
                "Chrome, Edge, Brave: open the Application tab. Firefox: open the Storage tab.",
                "In the left list, open Cookies and click https://claude.ai.",
                "Find the row named sessionKey and copy its Value. It starts with sk-ant-sid.",
                "Send it to your phone in a private way (for example a note only you can see), paste it above " +
                    "and tap Use this cookie. Then delete the copy.",
            )
            steps.forEachIndexed { i, step ->
                Row {
                    Text("${i + 1}.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(20.dp))
                    Text(step, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                "Treat the token like a password: anyone holding it can use your Claude account. " +
                    "It is stored encrypted on this phone, sent only to claude.ai, and never to the watch. " +
                    "It stops working when you log out of claude.ai or after some weeks; then repeat these steps. " +
                    "Sign out in Settings deletes it.",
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

            SettingRow(
                title = "Usage alerts",
                subtitle = "Notify at 90% used, and 3 hours before the week resets if you still have usage left (the evening before when that would be before 7am).",
                checked = ui.settings.alerts,
                onChecked = actions.setAlerts,
            )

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
