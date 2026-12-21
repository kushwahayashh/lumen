package com.lumen.tv.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lumen.tv.api.Media
import com.lumen.tv.api.RailData
import com.lumen.tv.ui.components.Hero
import com.lumen.tv.ui.components.LumenSpinner
import com.lumen.tv.ui.components.NavTab
import com.lumen.tv.ui.components.Rail
import com.lumen.tv.ui.components.TopNav
import com.lumen.tv.ui.components.rememberTvPivotSpec
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HERO_ROTATE_MS = 10_000L

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    visible: Boolean,
    rails: List<RailData>,
    featured: List<Media>,
    status: String,
    listState: LazyListState,
    onSelectMedia: (Media) -> Unit,
    onSelectTab: (NavTab) -> Unit,
) {
    var heroIndex by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val verticalPivot = rememberTvPivotSpec(parentFraction = 0.24f, childFraction = 0f)

    // Auto-rotate Hero every 10s while Home is visible.
    LaunchedEffect(visible, featured, heroIndex) {
        if (!visible || featured.size < 2) return@LaunchedEffect
        delay(HERO_ROTATE_MS)
        heroIndex = (heroIndex + 1) % featured.size
    }

    if (status == "loading") {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LumenColors.Background),
            contentAlignment = Alignment.Center,
        ) {
            LumenSpinner(size = 38.dp)
        }
        return
    }

    if (status == "error") {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LumenColors.Background),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Failed to load. Check network connection.",
                color = LumenColors.Muted,
                fontFamily = LumenType.SfProRounded,
                fontWeight = FontWeight.SemiBold,
            )
        }
        return
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides verticalPivot) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(LumenColors.Background),
            contentPadding = PaddingValues(bottom = 64.dp),
            verticalArrangement = Arrangement.spacedBy(LumenDimens.RailSpacing),
        ) {
            item(key = "hero-header") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Hero(media = featured.getOrNull(heroIndex))
                    // Unpinned TopNav scrolls away naturally with the Hero.
                    TopNav(
                        current = NavTab.HOME,
                        onSelectTab = onSelectTab,
                        onNavFocusChanged = { focused ->
                            if (focused) {
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                        },
                    )
                }
            }

            items(
                items = rails,
                key = { it.title },
            ) { rail ->
                Rail(
                    rail = rail,
                    onSelect = onSelectMedia,
                )
            }
        }
    }
}
