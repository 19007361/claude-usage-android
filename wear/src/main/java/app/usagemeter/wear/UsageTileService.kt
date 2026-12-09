package app.usagemeter.wear

import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import kotlin.math.roundToInt

private const val RES_VERSION = "1"
private const val CLICK_REFRESH = "refresh"

// Ring geometry: a GAP-degree opening at 12 o'clock, the ring runs clockwise from START for SPAN.
private const val GAP = 12f
private const val START = GAP / 2
private const val SPAN = 360f - GAP

private const val FIVE_HOURS_MS = 5 * 60 * 60_000L
private const val WEEK_MS = 7 * 24 * 60 * 60_000L

private const val TEXT = 0xFFF2F0EA.toInt()
private const val MUTED = 0xFFA8A599.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
private const val TRACK = 0xFF3A3936.toInt()
private const val FIVE = 0xFF6CBF8A.toInt()   // 5-hour window: green
private const val WEEK = 0xFFF29C4A.toInt()   // weekly window: orange
private const val DANGER = 0xFFE5604D.toInt()

/** Each window keeps its own colour; it turns red once 90% or more is used. */
private fun windowColor(used: Double, base: Int) = if (used >= 90) DANGER else base

/**
 * Tile: outer green ring = 5-hour window, inner orange ring = weekly window, numbers in the middle.
 * Tap asks the phone to refresh; the phone pushes new data, which redraws the tile.
 */
class UsageTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val tapped = requestParams.currentState.lastClickableId == CLICK_REFRESH
        val u = WatchStore.load(this)
        if (tapped || !u.received || !u.hasData) WatchStore.requestRefresh(this)

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RES_VERSION)
            // Re-render now and then so "resets in" and the time dots keep moving between phone pushes.
            .setFreshnessIntervalMillis(5 * 60_000L)
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout(u, tapped)))
            .build()
        return CallbackToFutureAdapter.getFuture { it.set(tile); "tile" }
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> {
        val res = ResourceBuilders.Resources.Builder().setVersion(RES_VERSION).build()
        return CallbackToFutureAdapter.getFuture { it.set(res); "res" }
    }

    // ------------------------------------------------------------------ layout

    private fun layout(u: WatchUsage, refreshing: Boolean): LayoutElement {
        val now = System.currentTimeMillis()
        val clickable = ModifiersBuilders.Clickable.Builder()
            .setId(CLICK_REFRESH)
            .setOnClick(ActionBuilders.LoadAction.Builder().build())
            .build()

        val root = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(clickable).build())

        val message = when {
            !u.received -> "Open Claude Usage\non your phone"
            !u.signedIn -> "Sign in on\nyour phone"
            u.status == "AUTH_EXPIRED" -> "Session expired\nSign in on phone"
            !u.hasData -> "Waiting for\nphone…"
            else -> null
        }
        if (message != null) {
            return root.addContent(
                LayoutElementBuilders.Column.Builder()
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(text("Claude usage", 14f, MUTED))
                    .addContent(spacer(6f))
                    .addContent(text(message, 16f, TEXT, maxLines = 2))
                    .addContent(spacer(6f))
                    .addContent(text(if (refreshing) "Asking phone…" else "Tap to retry", 12f, MUTED))
                    .build(),
            ).build()
        }

        // Rings (always show *used*, coloured by level).
        val fiveColor = windowColor(u.fivePct, FIVE)
        val weekColor = windowColor(u.weekPct, WEEK)
        root.addContent(ring(u.fivePct, fiveColor, inset = 0f, u.fiveReset, FIVE_HOURS_MS, now))
        root.addContent(ring(u.weekPct, weekColor, inset = 12f, u.weekReset, WEEK_MS, now))

        fun shown(used: Double) = (if (u.showRemaining) 100 - used else used).coerceIn(0.0, 100.0).roundToInt()
        val use24h = android.text.format.DateFormat.is24HourFormat(this)
        fun resets(at: Long): LayoutElement = resetLine(at, now, use24h)
        val suffix = if (u.showRemaining) "% left" else "%"

        val footer = when {
            refreshing -> "Refreshing…"
            u.status != "OK" -> "Updated ${Fmt.ago(now - u.fetchedAt)}"
            now - u.fetchedAt > 30 * 60_000L -> "Updated ${Fmt.ago(now - u.fetchedAt)}"
            else -> null
        }

        val col = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(text("5-HOUR", 11f, fiveColor))
            .addContent(text("${shown(u.fivePct)}$suffix", 30f, fiveColor, bold = true))
            .addContent(resets(u.fiveReset))
            .addContent(spacer(8f))
            .addContent(text("WEEK  ${shown(u.weekPct)}$suffix", 16f, weekColor, bold = true))
            .addContent(resets(u.weekReset))
        if (footer != null) {
            col.addContent(spacer(4f)).addContent(text(footer, 11f, MUTED))
        }
        return root.addContent(col.build()).build()
    }

    /**
     * Grey track with a coloured "used" arc, both leaving a small gap at 12 o'clock so the start
     * and end are obvious. The white dot marks how much of the window's *time* has passed:
     * used arc ahead of the dot = burning faster than an even pace.
     */
    private fun ring(used: Double, color: Int, inset: Float, resetsAt: Long, windowMs: Long, now: Long): LayoutElement {
        val sweep = (used.coerceIn(0.0, 100.0) / 100.0 * SPAN).toFloat()
        val box = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setPadding(ModifiersBuilders.Padding.Builder().setAll(dp(3f + inset)).build())
                    .build(),
            )
            .addContent(arc(START, SPAN, TRACK))
        if (sweep > 0.5f) box.addContent(arc(START, sweep, color))
        if (resetsAt > 0) {
            val elapsed = (1.0 - (resetsAt - now).toDouble() / windowMs).coerceIn(0.0, 1.0)
            // Near-zero length + round caps draws a dot as wide as the ring.
            box.addContent(arc(START + (elapsed * SPAN).toFloat(), 0.1f, WHITE, LayoutElementBuilders.ARC_ANCHOR_CENTER))
        }
        return box.build()
    }

    private fun arc(
        from: Float,
        sweep: Float,
        color: Int,
        anchorType: Int = LayoutElementBuilders.ARC_ANCHOR_START,
    ): LayoutElement =
        LayoutElementBuilders.Arc.Builder()
            .setAnchorAngle(degrees(from))
            .setAnchorType(anchorType)
            .addContent(
                LayoutElementBuilders.ArcLine.Builder()
                    .setLength(degrees(sweep))
                    .setThickness(dp(7f))
                    .setColor(argb(color))
                    .build(),
            )
            .build()

    private fun text(
        s: String,
        size: Float,
        color: Int,
        bold: Boolean = false,
        italic: Boolean = false,
        maxLines: Int = 1,
    ): LayoutElement =
        LayoutElementBuilders.Text.Builder()
            .setText(s)
            .setMaxLines(maxLines)
            .setMultilineAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(size))
                    .setColor(argb(color))
                    .setItalic(italic)
                    .setWeight(
                        if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL,
                    )
                    .build(),
            )
            .build()

    /** "resets in 1h 47m (at 17:50)": duration and time in white, the time part in italics. */
    private fun resetLine(at: Long, now: Long, use24h: Boolean): LayoutElement {
        if (at <= 0) return text("resets in –", 11f, MUTED)
        fun span(s: String, color: Int, italic: Boolean = false) =
            LayoutElementBuilders.SpanText.Builder()
                .setText(s)
                .setFontStyle(fontStyle(11f, color, bold = false, italic = italic))
                .build()
        return LayoutElementBuilders.Spannable.Builder()
            .setMaxLines(1)
            .setMultilineAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
            .addSpan(span("resets in ", MUTED))
            .addSpan(span(Fmt.duration(at - now), WHITE))
            .addSpan(span(" (${Fmt.at(at, now, use24h)})", WHITE, italic = true))
            .build()
    }

    private fun fontStyle(size: Float, color: Int, bold: Boolean, italic: Boolean) =
        LayoutElementBuilders.FontStyle.Builder()
            .setSize(sp(size))
            .setColor(argb(color))
            .setItalic(italic)
            .setWeight(if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL)
            .build()

    private fun spacer(h: Float): LayoutElement =
        LayoutElementBuilders.Spacer.Builder().setHeight(dp(h)).build()
}
