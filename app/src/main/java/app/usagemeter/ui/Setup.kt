package app.usagemeter.ui

import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val TOKEN_STEPS = listOf(
    "On a computer, open claude.ai in Chrome, Edge, Brave or Firefox and log in.",
    "Press F12 (Mac: Cmd + Option + I) to open the developer tools.",
    "Chrome, Edge, Brave: open the Application tab. Firefox: open the Storage tab.",
    "In the left list, open Cookies and click https://claude.ai.",
    "Find the row named sessionKey and copy its Value. It starts with sk-ant-sid.",
    "Send it to your phone in a private way (for example a note only you can see), paste it into " +
        "this app and tap Use this cookie. Then delete the copy.",
)

const val TOKEN_WARNING =
    "Treat the token like a password: anyone holding it can use your Claude account. " +
        "It is stored encrypted on this phone, sent only to claude.ai, and never to the watch. " +
        "It stops working when you log out of claude.ai or after some weeks; then repeat these steps. " +
        "Sign out in Settings deletes it."

@Composable
fun NumberedSteps(steps: List<String>) {
    Column(verticalArrangement = spacedBy(6.dp)) {
        steps.forEachIndexed { i, step ->
            Row {
                Text("${i + 1}.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(20.dp))
                Text(step, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun TokenSteps() = NumberedSteps(TOKEN_STEPS)

@Composable
private fun Section(title: String, body: @Composable () -> Unit) {
    Column(verticalArrangement = spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        body()
    }
}

@Composable
private fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodySmall)

/** "How to set up" guide. Shown once on first launch and from the button on the home screen. */
@Composable
fun SetupGuideDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
        title = { Text("How to set up") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = spacedBy(16.dp)) {
                Section("1. Sign in") {
                    Body(
                        "The easiest way: tap Sign in with claude.ai and log in with the email code. " +
                            "Google sign-in doesn't work inside the app.",
                    )
                    Body("Or paste your session token. To get it:")
                    TokenSteps()
                    Text(
                        TOKEN_WARNING,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Section("2. Notifications") {
                    Body(
                        "Allow notifications when asked. By default you get one when a limit reaches 90%, and one " +
                            "3 hours before the week resets if you still have weekly usage left. Change this in " +
                            "Settings > Usage alerts.",
                    )
                }
                Section("3. Home-screen widget") {
                    Body(
                        "Long-press the home screen > Widgets > Claude Usage (or Settings > Add widget). It is 2x1; " +
                            "drag the edges to shrink it to 1x1. Green is the 5-hour limit, orange the week, red " +
                            "means 90% or more is used. The white tick shows the expected pace. Tap it to open the app.",
                    )
                }
                Section("4. Wear OS watch (optional)") {
                    Body(
                        "Install the watch APK from the same release as this app (instructions are in the project's " +
                            "README on GitHub), then add the Claude usage tile on the watch. The phone sends only the " +
                            "numbers; your token stays on the phone.",
                    )
                }
            }
        },
    )
}
