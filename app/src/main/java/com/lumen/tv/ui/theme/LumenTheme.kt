package com.lumen.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import com.lumen.tv.R

/**
 * Visual tokens tuned for comfortable 10-foot viewing on 1080p Android TV
 * (`960dp × 540dp`).
 */
object LumenColors {
    val Background = Color(0xFF090909)
    val Surface = Color(0xFF171717)
    val Text = Color(0xFFF4F4F5)
    val TextOverview = Color(0xFFD7DEE5)
    val Muted = Color(0xFF8B8B8B)
    val Focus = Color(0xFFFFFFFF)
    val PillBackground = Color(0xB818181A) // rgba(24, 24, 26, 0.72)
    val PillActiveBackground = Color(0xD9303034) // rgba(48, 48, 52, 0.85)
    val PillText = Color(0xFFF5F5F7)
}

object LumenDimens {
    val SafeX = 42.dp
    val TopNavPadY = 20.dp
    val CardRadius = 10.dp
    val PosterWidth = 136.dp
    val PosterHeight = 204.dp
    val RailGap = 14.dp
    val RailSpacing = 18.dp
    val HeroHeight = 420.dp
}

object LumenType {
    val SfProRounded = FontFamily(
        Font(R.font.sf_pro_rounded_regular, FontWeight.Normal),
        Font(R.font.sf_pro_rounded_medium, FontWeight.Medium),
        Font(R.font.sf_pro_rounded_semibold, FontWeight.SemiBold),
        Font(R.font.sf_pro_rounded_bold, FontWeight.Bold),
    )

    val InstrumentSerif = FontFamily(
        Font(R.font.instrument_serif_regular, FontWeight.Normal),
        Font(R.font.instrument_serif_regular, FontWeight.Bold),
    )

    val WordmarkSize = 30.sp
    val HeroTitleSize = 50.sp
    val HeroTitleLine = 52.sp
    val RailTitleSize = 28.sp
    val FactsSize = 14.5.sp
    val OverviewSize = 14.sp
    val OverviewLine = 21.sp
    val PillSize = 13.5.sp
}

private val LumenColorScheme = darkColorScheme(
    primary = LumenColors.Focus,
    onPrimary = LumenColors.Background,
    background = LumenColors.Background,
    onBackground = LumenColors.Text,
    surface = LumenColors.Surface,
    onSurface = LumenColors.Text,
)

@Composable
fun LumenTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LumenColorScheme,
        content = content,
    )
}
