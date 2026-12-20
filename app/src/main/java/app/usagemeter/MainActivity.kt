package app.usagemeter

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import app.usagemeter.data.UsageRepository
import app.usagemeter.ui.AppActions
import app.usagemeter.ui.UsageApp
import app.usagemeter.ui.UsageTheme
import app.usagemeter.widget.UsageWidgetReceiver
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val repo by lazy { UsageRepository.get(this) }

    private val loginLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { /* state flows update the UI */ }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) repo.updateSettings { it.copy(alerts = true) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val widgetManager = AppWidgetManager.getInstance(this)
        val actions = AppActions(
            signIn = { loginLauncher.launch(Intent(this, LoginActivity::class.java)) },
            setAlerts = ::setAlerts,
            addWidget = {
                widgetManager.requestPinAppWidget(ComponentName(this, UsageWidgetReceiver::class.java), null, null)
            },
            canPinWidget = widgetManager.isRequestPinAppWidgetSupported,
            onSetupClosed = {
                if (repo.state.value.settings.alerts && !hasNotificationPermission()) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            signOut = {
                repo.signOut()
                CookieManager.getInstance().removeAllCookies(null)
            },
        )

        setContent {
            UsageTheme { UsageApp(repo, actions) }
        }

        // Alerts are on by default. On first launch the permission is asked after the setup guide closes.
        val s = repo.state.value.settings
        if (s.setupSeen && s.alerts && !hasNotificationPermission()) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun hasNotificationPermission() =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    override fun onResume() {
        super.onResume()
        app.usagemeter.data.Fmt.is24h = android.text.format.DateFormat.is24HourFormat(this)
        lifecycleScope.launch {
            if (repo.state.value.signedIn) repo.refresh(force = false)
        }
    }

    private fun setAlerts(enabled: Boolean) {
        if (enabled && !hasNotificationPermission()) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            repo.updateSettings { it.copy(alerts = enabled) }
        }
    }
}
