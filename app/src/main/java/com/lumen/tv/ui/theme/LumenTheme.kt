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
 * Exact 1:1 visual tokens ported from `/home/eren/lumen/web/src/styles.css`,
 * calibrated for 140% browser zoom on a 1080p TV (`960dp × 540dp` → `0.70` CSS-px ratio).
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
    val SafeX = 34.dp           // 48px * 0.70
    val TopNavPadY = 16.dp      // 22px * 0.70
    val CardRadius = 8.dp       // 10px * 0.70
    val PosterWidth = 110.dp    // 158px * 0.70
    val PosterHeight = 166.dp   // 237px * 0.70
    val RailGap = 11.dp         // 16px * 0.70
    val RailSpacing = 24.dp     // 34px * 0.70
    val HeroHeight = 490.dp     // ~91% of 540dp viewport
    val HeroOverlap = 56.dp     // 80px * 0.70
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

    val WordmarkSize = 23.sp      // 2rem (32px) * 0.70
    val HeroTitleSize = 40.sp     // 3.6rem (57.6px) * 0.70
    val HeroTitleLine = 42.sp
    val RailTitleSize = 22.sp     // 1.9rem (30.4px) * 0.70
    val FactsSize = 11.5.sp       // 1rem (16px) * 0.70
    val OverviewSize = 11.5.sp    // 1.02rem * 0.70
    val OverviewLine = 17.sp
    val PillSize = 11.sp          // 0.92rem * 0.70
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
