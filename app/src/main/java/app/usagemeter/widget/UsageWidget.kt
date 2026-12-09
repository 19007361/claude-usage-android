package app.usagemeter.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.compose.ui.unit.Dp
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.usagemeter.MainActivity
import app.usagemeter.data.Fmt
import app.usagemeter.data.Status
import app.usagemeter.data.UiState
import app.usagemeter.data.UsageRepository
import app.usagemeter.data.UsageWindow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Wide layout from 120dp. 1 cell is roughly 57-73dp, 2 cells roughly 130-146dp.
private val WIDE = DpSize(120.dp, 48.dp)
private const val FIVE_HOURS_MS = 5 * 3_600_000L
private const val WEEK_MS = 7 * 24 * 3_600_000L
private val H_PAD = 10.dp
private val GAP = 10.dp

private val BG = Color(0xFF262624)
private val TEXT = Color(0xFFF2F0EA)
private val MUTED = Color(0xFFA8A599)
private val TRACK = Color(0xFF4A4844)

// Same scheme as the watch tile: green = 5-hour, orange = week, red once 90% or more is used.
private val FIVE = Color(0xFF6CBF8A)
private val WEEK = Color(0xFFF29C4A)
private val DANGER = Color(0xFFE5604D)
private fun windowColor(usedPercent: Double, base: Color) = if (usedPercent >= 90) DANGER else base

class UsageWidget : GlanceAppWidget() {
    // Exact: LocalSize is the real size, so the pace tick can be placed in dp.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ui = withContext(Dispatchers.IO) { UsageRepository.get(context).state.value }
        provideContent { WidgetBody(ui) }
    }
}

@Composable
private fun WidgetBody(ui: UiState) {
    val wide = LocalSize.current.width >= WIDE.width
    // Tapping opens the app, which refreshes when it comes to the front.
    val onClick = actionStartActivity<MainActivity>()
    val snap = ui.snapshot
    val dim = ui.status != Status.OK

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ColorProvider(BG))
            .cornerRadius(18.dp)
            .clickable(onClick)
            .padding(horizontal = if (wide) H_PAD else 6.dp, vertical = if (wide) 5.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            !ui.signedIn -> Message("Tap to\nsign in")
            ui.status == Status.AUTH_EXPIRED -> Message("Session expired\nTap to sign in")
            snap == null -> Message("Loading…")
            wide -> Column(modifier = GlanceModifier.fillMaxSize()) {
                Text(
                    text = "Claude usage",
                    style = TextStyle(color = ColorProvider(MUTED), fontSize = 9.sp),
                    maxLines = 1,
                )
                Row(
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Each metric gets half the width left after padding and the gap.
                    val barWidth = (LocalSize.current.width - H_PAD * 2 - GAP) / 2
                    WideMetric("5h", FIVE, snap.fiveHour, FIVE_HOURS_MS, barWidth, ui, dim, GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(GAP))
                    WideMetric("Week", WEEK, snap.sevenDay, WEEK_MS, barWidth, ui, dim, GlanceModifier.defaultWeight())
                }
            }
            else -> Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactMetric("5h", FIVE, snap.fiveHour, ui, dim)
                Spacer(GlanceModifier.height(5.dp))
                CompactMetric("Wk", WEEK, snap.sevenDay, ui, dim)
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text = text,
        style = TextStyle(
            color = ColorProvider(TEXT),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        ),
    )
}

private fun shown(w: UsageWindow, showRemaining: Boolean): Double =
    if (showRemaining) 100.0 - w.percent else w.percent

/** Label, percentage, time-to-reset and bar on separate rows. */
@Composable
private fun WideMetric(
    label: String,
    base: Color,
    w: UsageWindow,
    windowMs: Long,
    barWidth: Dp,
    ui: UiState,
    dim: Boolean,
    modifier: GlanceModifier,
) {
    val value = shown(w, ui.settings.showRemaining)
    val color = windowColor(w.percent, base)
    val reset = w.resetsAt?.let { Fmt.duration(it - System.currentTimeMillis()) }
    Column(modifier = modifier) {
        Text(
            text = label,
            style = TextStyle(color = ColorProvider(if (dim) MUTED else color), fontSize = 10.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Text(
            text = "${value.roundToInt()}%",
            style = TextStyle(
                color = ColorProvider(if (dim) MUTED else color),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
        Text(
            text = reset ?: "–",
            style = TextStyle(color = ColorProvider(TEXT), fontSize = 10.sp),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(2.dp))
        // Share of the window that has passed, i.e. where the bar would be if usage were perfectly even.
        val elapsed = w.resetsAt?.let { 1.0 - (it - System.currentTimeMillis()).toDouble() / windowMs }
        PaceBar(
            fraction = (value / 100.0).toFloat().coerceIn(0f, 1f),
            pace = elapsed?.let { (if (ui.settings.showRemaining) 1.0 - it else it).toFloat().coerceIn(0f, 1f) },
            width = barWidth,
            color = color,
        )
    }
}

/** Progress bar with a white tick at the expected-pace position. Built from boxes so the tick can sit on top. */
@Composable
private fun PaceBar(fraction: Float, pace: Float?, width: Dp, color: Color) {
    val barHeight = 4.dp
    val tickHeight = 9.dp
    Box(modifier = GlanceModifier.width(width).height(tickHeight)) {
        Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            Box(
                modifier = GlanceModifier.fillMaxWidth().height(barHeight)
                    .background(ColorProvider(TRACK)).cornerRadius(2.dp),
            ) {}
        }
        if (fraction > 0f) {
            Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                Box(
                    modifier = GlanceModifier.width((width.value * fraction).dp.coerceAtLeast(3.dp)).height(barHeight)
                        .background(ColorProvider(color)).cornerRadius(2.dp),
                ) {}
            }
        }
        if (pace != null) {
            val tickWidth = 2.dp
            val x = ((width.value - tickWidth.value) * pace).dp
            Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(GlanceModifier.width(x))
                Box(
                    modifier = GlanceModifier.width(tickWidth).height(tickHeight)
                        .background(ColorProvider(Color.White)).cornerRadius(1.dp),
                ) {}
            }
        }
    }
}

@Composable
private fun CompactMetric(label: String, base: Color, w: UsageWindow, ui: UiState, dim: Boolean) {
    val value = shown(w, ui.settings.showRemaining)
    val color = windowColor(w.percent, base)
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = ColorProvider(if (dim) MUTED else color), fontSize = 10.sp),
                maxLines = 1,
            )
            Text(
                text = "${value.roundToInt()}%",
                style = TextStyle(
                    color = ColorProvider(if (dim) MUTED else color),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
        LinearProgressIndicator(
            progress = (value / 100.0).toFloat().coerceIn(0f, 1f),
            modifier = GlanceModifier.fillMaxWidth().height(5.dp),
            color = ColorProvider(color),
            backgroundColor = ColorProvider(TRACK),
        )
    }
}
