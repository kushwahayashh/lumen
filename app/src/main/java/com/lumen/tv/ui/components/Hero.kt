package com.lumen.tv.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.lumen.tv.api.Media
import com.lumen.tv.api.TmdbApi
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType

private val EaseTv = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private val HeroHorizontalScrim = Brush.horizontalGradient(
    0f to Color(0xF20D0D0D),
    0.55f to Color(0x660D0D0D),
    1f to Color.Transparent,
)

private val HeroVerticalScrim = Brush.verticalGradient(
    0.52f to Color.Transparent,
    0.98f to LumenColors.Background,
)

@Composable
fun Hero(
    media: Media?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(LumenDimens.HeroHeight)
            .graphicsLayer {}
            .background(LumenColors.Background),
    ) {
        if (media != null) {
            // Crossfade only the backdrop image; keep scrims static outside Crossfade
            // to cut GPU overdraw in half and prevent darkness dips mid-transition.
            Crossfade(
                targetState = TmdbApi.backdropUrl(media.backdropPath),
                animationSpec = tween(durationMillis = 850, easing = EaseTv),
                label = "heroBackdropCrossfade",
            ) { backdropUrl ->
                if (backdropUrl != null) {
                    AsyncImage(
                        model = backdropUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Combined horizontal + vertical scrims in one draw node.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(HeroHorizontalScrim)
                        drawRect(HeroVerticalScrim)
                    },
            )

            // Left-aligned hero text
            Crossfade(
                targetState = media,
                animationSpec = tween(durationMillis = 480, easing = EaseTv),
                label = "heroTextCrossfade",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(0.52f)
                    .padding(start = LumenDimens.SafeX, bottom = 36.dp)
                    .graphicsLayer {},
            ) { current ->
                Column {
                    Text(
                        text = current.title,
                        color = LumenColors.Text,
                        style = TextStyle(
                            fontFamily = LumenType.InstrumentSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = LumenType.HeroTitleSize,
                            lineHeight = LumenType.HeroTitleLine,
                            shadow = Shadow(
                                color = Color(0x99000000),
                                offset = Offset(0f, 2f),
                                blurRadius = 8f,
                            ),
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (current.mediaType == "tv") "Series" else "Movie",
                            color = LumenColors.Text,
                            fontFamily = LumenType.SfProRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = LumenType.FactsSize,
                        )
                        if (current.year.isNotEmpty()) {
                            Text(
                                text = current.year,
                                color = LumenColors.Text,
                                fontFamily = LumenType.SfProRounded,
                                fontWeight = FontWeight.Bold,
                                fontSize = LumenType.FactsSize,
                            )
                        }
                        Text(
                            text = "Rating ${if (current.rating > 0) current.rating else "—"}",
                            color = LumenColors.Text,
                            fontFamily = LumenType.SfProRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = LumenType.FactsSize,
                        )
                    }

                    if (current.overview.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = current.overview,
                            color = LumenColors.TextOverview,
                            fontFamily = LumenType.SfProRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = LumenType.OverviewSize,
                            lineHeight = LumenType.OverviewLine,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
