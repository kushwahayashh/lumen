package com.lumen.tv.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.lumen.tv.api.Media
import com.lumen.tv.api.TmdbApi
import com.lumen.tv.ui.theme.LumenBrushes
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens

private val EaseTv = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val PosterShape = RoundedCornerShape(LumenDimens.CardRadius)

@Composable
fun PosterCard(
    media: Media,
    onSelect: (Media) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    restoreFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }

    // Keep State objects un-delegated so animation frames only run in GPU
    // layer/draw phases with zero recompositions during focus transitions.
    val scaleState = animateFloatAsState(
        targetValue = if (focused) 1.10f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 620f),
        label = "posterScale",
    )
    val bezelAlphaState = animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = EaseTv),
        label = "posterBezelAlpha",
    )
    val dimAlphaState = animateFloatAsState(
        targetValue = if (focused) 0f else 0.12f,
        animationSpec = tween(durationMillis = 220, easing = EaseTv),
        label = "posterDim",
    )

    val context = LocalContext.current
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val posterUrl = remember(media.posterPath) { TmdbApi.posterUrl(media.posterPath) }
    val imageRequest = remember(posterUrl) {
        posterUrl?.let { url ->
            val wPx = with(density) { LumenDimens.PosterWidth.roundToPx() }
            val hPx = with(density) { LumenDimens.PosterHeight.roundToPx() }
            ImageRequest.Builder(context)
                .data(url)
                .size(wPx, hPx)
                .precision(Precision.INEXACT)
                .build()
        }
    }

    // Keep focus/layout bounds fixed on the outer Box so visual scale and lift
    // never shift the focused node's BringIntoView rect and bump the parent scroll.
    Box(
        modifier = modifier
            .zIndex(if (focused) 5f else 0f)
            .width(LumenDimens.PosterWidth)
            .height(LumenDimens.PosterHeight)
            .then(
                if (focusRequester != null) {
                    Modifier.focusRequester(focusRequester)
                } else {
                    Modifier
                },
            )
            .then(
                if (restoreFocusRequester != null) {
                    Modifier.focusRequester(restoreFocusRequester)
                } else {
                    Modifier
                },
            )
            .then(
                if (upFocusRequester != null) {
                    Modifier.focusProperties { up = upFocusRequester }
                } else {
                    Modifier
                },
            )
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onSelect(media) },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = scaleState.value
                    val progress = ((s - 1f) / 0.10f).coerceIn(0f, 1f)
                    scaleX = s
                    scaleY = s
                    translationY = -4f * progress
                    shape = PosterShape
                    clip = true
                }
                .background(LumenColors.Surface)
                .drawWithContent {
                    drawContent()
                    val dim = dimAlphaState.value
                    if (dim > 0.001f) {
                        drawRect(Color.Black.copy(alpha = dim))
                    }
                    val bezelAlpha = bezelAlphaState.value
                    if (bezelAlpha > 0.01f) {
                        val strokePx = 2.5.dp.toPx()
                        val half = strokePx / 2f
                        val radiusPx = (LumenDimens.CardRadius.toPx() - half).coerceAtLeast(0f)
                        drawRoundRect(
                            brush = LumenBrushes.PosterMetallicBezel,
                            topLeft = Offset(half, half),
                            size = Size(size.width - strokePx, size.height - strokePx),
                            cornerRadius = CornerRadius(radiusPx, radiusPx),
                            alpha = bezelAlpha,
                            style = Stroke(width = strokePx),
                        )
                    }
                },
        ) {
            if (imageRequest != null) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
