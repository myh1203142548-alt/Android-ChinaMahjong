package com.chinamahjong.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object MahjongColors {
    val FeltEmeraldDark = Color(0xFF05241C)
    val FeltEmeraldCenter = Color(0xFF0F5642)
    val FeltEmeraldEdge = Color(0xFF073126)
    val WoodMahogany = Color(0xFF3E2216)
    val WoodMahoganyDark = Color(0xFF26140D)
    val WoodGoldTrim = Color(0xFFC99E4E)

    val TileIvoryTop = Color(0xFFFDFBF5)
    val TileIvoryBottom = Color(0xFFF1E8D6)
    val TileJadeBack = Color(0xFF1A7A58)
    val TileJadeBackDeep = Color(0xFF0E4A35)

    val ImperialGold = Color(0xFFE6B85C)
    val ImperialGoldSoft = Color(0x33E6B85C)
    val CinnabarRed = Color(0xFFC9342B)
    val CrimsonButton = Color(0xFFB52B24)
    val JadeGreen = Color(0xFF167853)
    val TealAccent = Color(0xFF1C8A8A)
    val CobaltBlue = Color(0xFF173F6E)
    val AmberAccent = Color(0xFFD9821E)
    val PurpleTing = Color(0xFF6B42B0)

    val PanelDark = Color(0xDE09261E)
    val CardDark = Color(0xFF0F352A)
    val CardBorder = Color(0xFF275C4B)
    val TextPrimary = Color(0xFFF8F4EC)
    val TextMuted = Color(0xFFB6CDC3)
    val PositiveDelta = Color(0xFF6CE5A6)
    val NegativeDelta = Color(0xFFFF7A70)
}

private val DarkScheme = darkColorScheme(
    primary = MahjongColors.ImperialGold,
    onPrimary = Color(0xFF231604),
    secondary = MahjongColors.JadeGreen,
    onSecondary = Color.White,
    background = MahjongColors.FeltEmeraldDark,
    onBackground = MahjongColors.TextPrimary,
    surface = MahjongColors.CardDark,
    onSurface = MahjongColors.TextPrimary,
    surfaceVariant = MahjongColors.FeltEmeraldEdge,
    onSurfaceVariant = MahjongColors.TextMuted,
    error = MahjongColors.CinnabarRed
)

@Composable
fun ChinaMahjongTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        content = content
    )
}
