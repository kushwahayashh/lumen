package com.lumen.tv.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.lumen.tv.R
import com.lumen.tv.api.Media
import com.lumen.tv.api.TmdbApi
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType

@Composable
fun DetailsScreen(
    media: Media,
    onPlay: () -> Unit = {},
    onWatchLater: () -> Unit = {},
) {
    val playFocusRequester = remember { FocusRequester() }

    LaunchedEffect(media.id) {
        runCatching { playFocusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LumenColors.Background),
    ) {
        val backdropUrl = TmdbApi.backdropUrl(media.backdropPath)
        if (backdropUrl != null) {
            AsyncImage(
                model = backdropUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Horizontal scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color(0xF2090909),
                        0.55f to Color(0x66090909),
                        1f to Color.Transparent,
                    ),
                ),
        )

        // Vertical scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.45f to Color.Transparent,
                        0.72f to Color(0x59090909),
                        0.88f to Color(0xD9090909),
                        1f to LumenColors.Background,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.54f)
                .padding(start = LumenDimens.SafeX, bottom = 52.dp),
        ) {
            Text(
                text = media.title,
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
                    text = if (media.mediaType == "tv") "Series" else "Movie",
                    color = LumenColors.Text,
                    fontFamily = LumenType.SfProRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = LumenType.FactsSize,
                )
                if (media.year.isNotEmpty()) {
                    Text(
                        text = media.year,
                        color = LumenColors.Text,
                        fontFamily = LumenType.SfProRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = LumenType.FactsSize,
                    )
                }
                Text(
                    text = "Rating ${if (media.rating > 0) media.rating else "—"}",
                    color = LumenColors.Text,
                    fontFamily = LumenType.SfProRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = LumenType.FactsSize,
                )
            }

            if (media.overview.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = media.overview,
                    color = LumenColors.TextOverview,
                    fontFamily = LumenType.SfProRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = LumenType.OverviewSize,
                    lineHeight = LumenType.OverviewLine,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ActionPill(
                    label = "Play",
                    iconRes = R.drawable.ic_solar_play,
                    onClick = onPlay,
                    modifier = Modifier.focusRequester(playFocusRequester),
                )
                ActionPill(
                    label = "Watch Later",
                    iconRes = R.drawable.ic_solar_bookmark,
                    onClick = onWatchLater,
                )
            }
        }
    }
}

private val EaseTv = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
private fun ActionPill(
    label: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    val scaleState = animateFloatAsState(
        targetValue = if (focused) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 650f),
        label = "actionPillScale",
    )
    val iconScaleState = animateFloatAsState(
        targetValue = if (focused) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 650f),
        label = "actionPillIconScale",
    )
    val focusAlphaState = animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = EaseTv),
        label = "actionPillFocusAlpha",
    )
    val bg by animateColorAsState(
        targetValue = if (focused) LumenColors.Focus else LumenColors.PillBackground,
        animationSpec = tween(durationMillis = 220, easing = EaseTv),
        label = "actionPillBg",
    )
    val fg by animateColorAsState(
        targetValue = if (focused) LumenColors.Background else LumenColors.PillText,
        animationSpec = tween(durationMillis = 220, easing = EaseTv),
        label = "actionPillFg",
    )

    Box(
        modifier = modifier
            .zIndex(if (focused) 2f else 0f)
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                    shadowElevation = 10.dp.toPx() * focusAlphaState.value
                    shape = CircleShape
                    clip = true
                    ambientShadowColor = Color.Black
                    spotShadowColor = Color.Black
                }
                .background(bg, CircleShape)
                .padding(start = 14.dp, end = 18.dp, top = 9.dp, bottom = 9.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(fg),
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer {
                            val s = iconScaleState.value
                            scaleX = s
                            scaleY = s
                        },
                )
                Text(
                    text = label,
                    color = fg,
                    fontFamily = LumenType.SfProRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = LumenType.PillSize,
                )
            }
        }
    }
}
