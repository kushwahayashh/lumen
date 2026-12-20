package com.lumen.tv.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.lumen.tv.api.Media
import com.lumen.tv.api.TmdbApi
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens

private val EaseTv = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun PosterCard(
    media: Media,
    onSelect: (Media) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (focused) 1.10f else 1f,
        animationSpec = tween(durationMillis = 240, easing = EaseTv),
        label = "posterScale",
    )
    val dimAlpha by animateFloatAsState(
        targetValue = if (focused) 0f else 0.12f,
        animationSpec = tween(durationMillis = 240, easing = EaseTv),
        label = "posterDim",
    )

    val shape = RoundedCornerShape(LumenDimens.CardRadius)

    Box(
        modifier = modifier
            .zIndex(if (focused) 5f else 0f)
            .width(LumenDimens.PosterWidth)
            .height(LumenDimens.PosterHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = if (focused) -4f else 0f
            }
            .shadow(
                elevation = if (focused) 20.dp else 0.dp,
                shape = shape,
                ambientColor = Color.Black,
                spotColor = Color.Black,
            )
            .clip(shape)
            .background(LumenColors.Surface)
            .then(
                if (focused) {
                    Modifier.border(1.2.dp, Color.White.copy(alpha = 0.28f), shape)
                } else {
                    Modifier
                },
            )
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)
                ) {
                    onSelect(media)
                    true
                } else {
                    false
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onSelect(media) },
            )
            .focusable(),
    ) {
        val posterUrl = TmdbApi.posterUrl(media.posterPath)
        if (posterUrl != null) {
            AsyncImage(
                model = posterUrl,
                contentDescription = media.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (dimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha)),
            )
        }
    }
}
