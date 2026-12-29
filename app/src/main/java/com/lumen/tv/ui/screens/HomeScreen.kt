package com.lumen.tv.ui.screens

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil.imageLoader
import coil.request.ImageRequest
import com.lumen.tv.api.Media
import com.lumen.tv.api.RailData
import com.lumen.tv.api.TmdbApi
import com.lumen.tv.ui.components.Hero
import com.lumen.tv.ui.components.NavTab
import com.lumen.tv.ui.components.Rail
import com.lumen.tv.ui.components.TopNav
import com.lumen.tv.ui.components.rememberSkeletonColor
import com.lumen.tv.ui.components.rememberTvPivotSpec
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType
import kotlinx.coroutines.delay

private const val HERO_ROTATE_MS = 10_000L

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    visible: Boolean,
    rails: List<RailData>,
    featured: List<Media>,
    heroIndex: Int,
    onHeroIndexChanged: (Int) -> Unit,
    status: String,
    scrollState: ScrollState,
    railScrollStates: MutableMap<String, ScrollState>,
    restoreFocusKey: String?,
    onFocusKeyChanged: (String) -> Unit,
    onSelectMedia: (Media) -> Unit,
    onSelectTab: (NavTab) -> Unit,
    onRetry: () -> Unit,
) {
    // Matches web UI's `scroll-padding-top: 360px` (~46% of viewport): focused
    // rails settle comfortably in the lower half instead of jumping to the top/center.
    val verticalPivot = rememberTvPivotSpec(parentFraction = 0.46f, childFraction = 0f, stiffness = 320f)
    val heroFocusRequester = remember { FocusRequester() }
    val topNavFocusRequester = remember { FocusRequester() }
    val firstRailCardFocusRequester = remember { FocusRequester() }
    val restoreCardFocusRequester = remember { FocusRequester() }
    val hasFirstCard = rails.firstOrNull()?.items?.isNotEmpty() == true
    val hasRestorableCard = remember(rails, restoreFocusKey) {
        restoreFocusKey != null && restoreFocusKey != "hero" &&
            rails.any { r -> r.items.any { "${r.title}:${it.mediaType}-${it.id}" == restoreFocusKey } }
    }

    if (status == "loading") {
        val skelColorState = rememberSkeletonColor()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(LumenColors.Background),
            verticalArrangement = Arrangement.spacedBy(LumenDimens.RailSpacing),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(LumenDimens.HeroHeight)
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xFF121212),
                            0.96f to LumenColors.Background,
                        ),
                    ),
            ) {
                TopNav(
                    current = NavTab.HOME,
                    onSelectTab = onSelectTab,
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = LumenDimens.SafeX, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(260.dp)
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .drawBehind { drawRect(skelColorState.value) },
                    )
                    Box(
                        modifier = Modifier
                            .width(380.dp)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .drawBehind { drawRect(skelColorState.value) },
                    )
                }
            }

            repeat(2) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = LumenDimens.SafeX),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(150.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .drawBehind { drawRect(skelColorState.value) },
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(LumenDimens.RailGap),
                    ) {
                        repeat(8) {
                            Box(
                                modifier = Modifier
                                    .width(LumenDimens.PosterWidth)
                                    .height(LumenDimens.PosterHeight)
                                    .clip(RoundedCornerShape(LumenDimens.CardRadius))
                                    .drawBehind { drawRect(skelColorState.value) },
                            )
                        }
                    }
                }
            }
        }
        return
    }

    if (status == "error") {
        val retryFocusRequester = remember { FocusRequester() }
        val errorNavFocusRequester = remember { FocusRequester() }
        var retryFocused by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            runCatching { retryFocusRequester.requestFocus() }
        }

        val retryScaleState = animateFloatAsState(
            targetValue = if (retryFocused) 1.07f else 1f,
            animationSpec = spring(dampingRatio = 0.68f, stiffness = 650f),
            label = "retryScale",
        )
        val retryBgState = animateColorAsState(
            targetValue = if (retryFocused) LumenColors.Focus else LumenColors.PillBackground,
            animationSpec = tween(180, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
            label = "retryBg",
        )
        val retryFg = if (retryFocused) LumenColors.Background else LumenColors.PillText

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LumenColors.Background),
        ) {
            TopNav(
                current = NavTab.HOME,
                solid = true,
                activePillFocusRequester = errorNavFocusRequester,
                downFocusRequester = retryFocusRequester,
                onSelectTab = onSelectTab,
            )

            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Failed to load. Check network connection.",
                    color = LumenColors.Muted,
                    fontFamily = LumenType.SfProRounded,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .focusRequester(retryFocusRequester)
                        .focusProperties { up = errorNavFocusRequester }
                        .onFocusChanged { retryFocused = it.isFocused }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onRetry,
                        )
                        .graphicsLayer {
                            val s = retryScaleState.value
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .drawBehind { drawRect(retryBgState.value) }
                        .padding(horizontal = 22.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = "Retry",
                        color = retryFg,
                        fontFamily = LumenType.SfProRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = LumenType.PillSize,
                    )
                }
            }
        }
        return
    }

    // Restore focus onto the last focused poster when returning from Details,
    // or seed onto Hero on initial launch / when returning from top-level tabs.
    LaunchedEffect(status) {
        if (status == "ready") {
            runCatching {
                if (hasRestorableCard) {
                    restoreCardFocusRequester.requestFocus()
                } else {
                    heroFocusRequester.requestFocus()
                }
            }
        }
    }

    // Use a regular scrollable Column instead of LazyColumn: there are only 4
    // rails, so pre-composing all 4 once eliminates mid-scroll subcomposition
    // spikes and keeps rail-to-rail vertical gliding locked at 60fps.
    CompositionLocalProvider(LocalBringIntoViewSpec provides verticalPivot) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(LumenColors.Background)
                .verticalScroll(scrollState)
                .padding(bottom = 64.dp),
            verticalArrangement = Arrangement.spacedBy(LumenDimens.RailSpacing),
        ) {
            HeroHeader(
                visible = visible,
                featured = featured,
                heroIndex = heroIndex,
                onHeroIndexChanged = onHeroIndexChanged,
                heroFocusRequester = heroFocusRequester,
                topNavFocusRequester = topNavFocusRequester,
                downFocusRequester = if (hasFirstCard) firstRailCardFocusRequester else null,
                onHeroFocused = { onFocusKeyChanged("hero") },
                onSelectMedia = onSelectMedia,
                onSelectTab = onSelectTab,
            )

            rails.forEachIndexed { index, rail ->
                val railScrollState = railScrollStates.getOrPut(rail.title) { ScrollState(0) }
                key(rail.title) {
                    Rail(
                        rail = rail,
                        onSelect = onSelectMedia,
                        scrollState = railScrollState,
                        firstCardFocusRequester = if (index == 0) firstRailCardFocusRequester else null,
                        restoreFocusKey = restoreFocusKey,
                        restoreFocusRequester = restoreCardFocusRequester,
                        upFocusRequester = if (index == 0) heroFocusRequester else null,
                        onCardFocused = onFocusKeyChanged,
                    )
                }
            }
        }
    }
}

/**
 * Isolated Hero + TopNav header so hero auto-rotation and manual Left/Right
 * cycling never trigger recomposition on any of the poster rails below.
 */
@Composable
private fun HeroHeader(
    visible: Boolean,
    featured: List<Media>,
    heroIndex: Int,
    onHeroIndexChanged: (Int) -> Unit,
    heroFocusRequester: FocusRequester,
    topNavFocusRequester: FocusRequester,
    downFocusRequester: FocusRequester?,
    onHeroFocused: () -> Unit,
    onSelectMedia: (Media) -> Unit,
    onSelectTab: (NavTab) -> Unit,
) {
    val safeHeroIndex = if (featured.isEmpty()) 0 else heroIndex.coerceIn(0, featured.lastIndex)
    val context = LocalContext.current

    // Auto-rotate Hero every 10s while Home is visible (resets on manual cycle).
    LaunchedEffect(visible, featured, safeHeroIndex) {
        if (!visible || featured.size < 2) return@LaunchedEffect
        delay(HERO_ROTATE_MS)
        onHeroIndexChanged((safeHeroIndex + 1) % featured.size)
    }

    // Prefetch adjacent hero backdrops so manual Left/Right and auto-rotate
    // crossfade immediately without blank frames.
    LaunchedEffect(visible, featured, safeHeroIndex) {
        if (!visible || featured.size < 2) return@LaunchedEffect
        val loader = context.imageLoader
        val nextIdx = (safeHeroIndex + 1) % featured.size
        val prevIdx = (safeHeroIndex - 1 + featured.size) % featured.size
        listOf(nextIdx, prevIdx).forEach { idx ->
            val url = TmdbApi.backdropUrl(featured[idx].backdropPath) ?: return@forEach
            loader.enqueue(
                ImageRequest.Builder(context)
                    .data(url)
                    .build(),
            )
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Hero(media = featured.getOrNull(safeHeroIndex))

        // Unpinned TopNav scrolls away naturally with the Hero.
        TopNav(
            current = NavTab.HOME,
            onSelectTab = onSelectTab,
            firstPillFocusRequester = topNavFocusRequester,
            downFocusRequester = heroFocusRequester,
        )

        // Invisible Hero focus target anchored at y = 248..420dp (exact match for
        // verticalPivot = 0.46f on 540dp TV) so pressing Up from the first rail
        // glides smoothly to scroll = 0 without slamming the top edge, and
        // Left/Right cycles featured Hero slides 1:1 with the web UI.
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(172.dp)
                .focusRequester(heroFocusRequester)
                .focusProperties {
                    up = topNavFocusRequester
                    if (downFocusRequester != null) down = downFocusRequester
                }
                .onFocusChanged { if (it.isFocused) onHeroFocused() }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val isRepeat = event.nativeKeyEvent.repeatCount > 0
                    when (event.nativeKeyEvent.keyCode) {
                        AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                            if (!isRepeat && featured.size >= 2) {
                                onHeroIndexChanged((safeHeroIndex - 1 + featured.size) % featured.size)
                            }
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (!isRepeat && featured.size >= 2) {
                                onHeroIndexChanged((safeHeroIndex + 1) % featured.size)
                            }
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                        AndroidKeyEvent.KEYCODE_ENTER -> {
                            if (!isRepeat) {
                                featured.getOrNull(safeHeroIndex)?.let(onSelectMedia)
                            }
                            true
                        }
                        else -> false
                    }
                }
                .focusable(),
        )
    }
}
