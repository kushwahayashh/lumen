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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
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

@Composable
fun Hero(
    media: Media?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(LumenDimens.HeroHeight)
            .background(LumenColors.Background),
    ) {
        if (media != null) {
            // Smooth crossfade between backdrops (matches Hero.tsx 0.9s crossfade).
            Crossfade(
                targetState = media,
                animationSpec = tween(durationMillis = 850, easing = EaseTv),
                label = "heroCrossfade",
            ) { current ->
                Box(modifier = Modifier.fillMaxSize()) {
                    val backdropUrl = TmdbApi.backdropUrl(current.backdropPath)
                    if (backdropUrl != null) {
                        AsyncImage(
                            model = backdropUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Horizontal scrim (left dark → transparent)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0f to Color(0xF20D0D0D),
                                    0.55f to Color(0x660D0D0D),
                                    1f to Color.Transparent,
                                ),
                            ),
                    )

                    // Vertical scrim (bottom #090909 → transparent)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.52f to Color.Transparent,
                                    0.98f to LumenColors.Background,
                                ),
                            ),
                    )

                    // Left-aligned hero text
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(0.48f)
                            .padding(start = LumenDimens.SafeX, bottom = 78.dp),
                    ) {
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
                                    blurRadius = 18f,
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
                                fontWeight = FontWeight.Medium,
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
}
