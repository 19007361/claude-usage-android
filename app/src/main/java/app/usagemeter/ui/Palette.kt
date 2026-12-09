package app.usagemeter.ui

import androidx.compose.ui.graphics.Color

object Palette {
    val Good = Color(0xFF6CBF8A)
    val Warn = Color(0xFFE5A93B)
    val Danger = Color(0xFFE5604D)
}

/** Colour by how much is *used*, regardless of whether the UI shows used or remaining. */
fun levelColor(usedPercent: Double): Color = when {
    usedPercent >= 90 -> Palette.Danger
    usedPercent >= 70 -> Palette.Warn
    else -> Palette.Good
}
