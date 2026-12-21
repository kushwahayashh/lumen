package com.lumen.tv.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.Image
import androidx.tv.material3.Text
import com.lumen.tv.R
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType
import com.lumen.tv.update.AppUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class NavTab { HOME, LIBRARY, SETTINGS }

private val EaseTv = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun TopNav(
    current: NavTab,
    onSelectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
    solid: Boolean = false,
    firstPillFocusRequester: FocusRequester? = null,
    activePillFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onNavFocusChanged: ((Boolean) -> Unit)? = null,
) {
    val bgBrush = if (solid) {
        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
    } else {
        Brush.verticalGradient(
            0f to LumenColors.Background.copy(alpha = 0.78f),
            0.6f to LumenColors.Background.copy(alpha = 0.34f),
            1f to Color.Transparent,
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(bgBrush)
            .padding(horizontal = LumenDimens.SafeX, vertical = LumenDimens.TopNavPadY),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Plain non-focusable Instrument Serif bold wordmark (matches web UI 1:1).
        Text(
            text = "Lumen",
            color = LumenColors.Text,
            fontFamily = LumenType.InstrumentSerif,
            fontWeight = FontWeight.Bold,
            fontSize = LumenType.WordmarkSize,
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavPill(
                label = "Home",
                iconRes = R.drawable.ic_solar_home,
                active = current == NavTab.HOME,
                onClick = { onSelectTab(NavTab.HOME) },
                modifier = Modifier
                    .then(
                        if (firstPillFocusRequester != null) {
                            Modifier.focusRequester(firstPillFocusRequester)
                        } else {
                            Modifier
                        },
                    )
                    .then(
                        if (current == NavTab.HOME && activePillFocusRequester != null) {
                            Modifier.focusRequester(activePillFocusRequester)
                        } else {
                            Modifier
                        },
                    ),
                downFocusRequester = downFocusRequester,
                onFocusChanged = onNavFocusChanged,
            )
            NavPill(
                label = "Library",
                iconRes = R.drawable.ic_solar_library,
                active = current == NavTab.LIBRARY,
                onClick = { onSelectTab(NavTab.LIBRARY) },
                modifier = if (current == NavTab.LIBRARY && activePillFocusRequester != null) {
                    Modifier.focusRequester(activePillFocusRequester)
                } else {
                    Modifier
                },
                downFocusRequester = downFocusRequester,
                onFocusChanged = onNavFocusChanged,
            )
            NavPill(
                label = "Settings",
                iconRes = R.drawable.ic_solar_settings,
                active = current == NavTab.SETTINGS,
                onClick = { onSelectTab(NavTab.SETTINGS) },
                modifier = if (current == NavTab.SETTINGS && activePillFocusRequester != null) {
                    Modifier.focusRequester(activePillFocusRequester)
                } else {
                    Modifier
                },
                downFocusRequester = downFocusRequester,
                onFocusChanged = onNavFocusChanged,
            )
            UpdateNavPill(
                downFocusRequester = downFocusRequester,
                onFocusChanged = onNavFocusChanged,
            )
        }
    }
}

@Composable
private fun UpdateNavPill(
    downFocusRequester: FocusRequester? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var label by remember { mutableStateOf("Update") }
    var busy by remember { mutableStateOf(false) }

    NavPill(
        label = label,
        iconRes = R.drawable.ic_solar_update,
        active = false,
        onClick = {
            if (busy) return@NavPill
            busy = true
            label = "Updating…"
            scope.launch {
                try {
                    AppUpdater.downloadAndInstall(context) { pct ->
                        if (pct != null) label = "$pct%"
                    }
                    label = "Update"
                } catch (_: Exception) {
                    label = "Failed"
                    delay(2000)
                    label = "Update"
                } finally {
                    busy = false
                }
            }
        },
        downFocusRequester = downFocusRequester,
        onFocusChanged = onFocusChanged,
    )
}

@Composable
private fun NavPill(
    label: String,
    @DrawableRes iconRes: Int,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    downFocusRequester: FocusRequester? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }

    val scaleState = animateFloatAsState(
        targetValue = if (focused) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 650f),
        label = "pillScale",
    )
    val iconScaleState = animateFloatAsState(
        targetValue = if (focused) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 650f),
        label = "pillIconScale",
    )
    val focusAlphaState = animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = EaseTv),
        label = "pillFocusAlpha",
    )
    val targetBg = when {
        focused -> LumenColors.Focus
        active -> LumenColors.PillActiveBackground
        else -> LumenColors.PillBackground
    }
    val targetFg = if (focused) LumenColors.Background else LumenColors.PillText

    val bg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 220, easing = EaseTv),
        label = "pillBg",
    )
    val fg by animateColorAsState(
        targetValue = targetFg,
        animationSpec = tween(durationMillis = 220, easing = EaseTv),
        label = "pillFg",
    )

    Box(
        modifier = modifier
            .zIndex(if (focused) 2f else 0f)
            .then(
                if (downFocusRequester != null) {
                    Modifier.focusProperties { down = downFocusRequester }
                } else {
                    Modifier
                },
            )
            .onFocusChanged {
                focused = it.isFocused
                onFocusChanged?.invoke(it.isFocused)
            }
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
                .padding(start = 13.dp, end = 17.dp, top = 8.dp, bottom = 8.dp),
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
