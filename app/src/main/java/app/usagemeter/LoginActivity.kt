package app.usagemeter

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import app.usagemeter.data.Status
import app.usagemeter.data.UsageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lets the user log in to claude.ai in a WebView. As soon as the sessionKey cookie
 * appears, it is handed to the repository (which stores it encrypted) and the page closes.
 * The same user-agent is reused for API calls so Cloudflare's cookie stays valid.
 */
class LoginActivity : ComponentActivity() {

    private var handled = false
    private lateinit var banner: TextView
    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()

        banner = TextView(this).apply {
            text = "Log in to claude.ai. Use the email option; Google sign-in may be blocked here."
            textSize = 13f
            setPadding(pad, pad, pad, pad)
        }
        web = WebView(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(banner)
            addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(web, true)

        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        // Look like regular mobile Chrome rather than an embedded WebView.
        val userAgent = web.settings.userAgentString.replace("; wv", "").replace("Version/4.0 ", "")
        web.settings.userAgentString = userAgent

        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) = checkForSession(userAgent)
            override fun onPageFinished(view: WebView, url: String) = checkForSession(userAgent)
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) =
                checkForSession(userAgent)
        }
        web.loadUrl("https://claude.ai/login")
    }

    private fun checkForSession(userAgent: String) {
        if (handled) return
        val cookieHeader = CookieManager.getInstance().getCookie("https://claude.ai") ?: return
        if (!cookieHeader.contains("sessionKey=")) return
        handled = true
        banner.text = "Signed in. Checking your usage…"

        lifecycleScope.launch {
            val repo = UsageRepository.get(this@LoginActivity)
            val error = withContext(Dispatchers.IO) { repo.saveCredentials(cookieHeader, userAgent) }
            if (error != null) {
                Toast.makeText(this@LoginActivity, error, Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            val result = repo.refresh(force = true)
            if (result != Status.OK) {
                Toast.makeText(
                    this@LoginActivity,
                    "Signed in, but couldn't read usage yet ($result). Details are on the main screen.",
                    Toast.LENGTH_LONG,
                ).show()
            }
            setResult(RESULT_OK)
            finish()
        }
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
