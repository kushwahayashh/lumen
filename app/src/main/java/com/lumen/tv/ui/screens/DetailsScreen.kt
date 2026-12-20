package com.lumen.tv.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
        playFocusRequester.requestFocus()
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
                .fillMaxWidth(0.50f)
                .padding(start = LumenDimens.SafeX, bottom = 46.dp),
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
                    fontWeight = FontWeight.Medium,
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

@Composable
private fun ActionPill(
    label: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    val bg by animateColorAsState(
        targetValue = if (focused) LumenColors.Focus else LumenColors.PillBackground,
        animationSpec = tween(180),
        label = "actionPillBg",
    )
    val fg by animateColorAsState(
        targetValue = if (focused) LumenColors.Background else LumenColors.PillText,
        animationSpec = tween(180),
        label = "actionPillFg",
    )

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .focusable()
            .padding(start = 11.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                colorFilter = ColorFilter.tint(fg),
                modifier = Modifier.size(13.dp),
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
