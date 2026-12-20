package com.lumen.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.lumen.tv.api.TmdbApi
import com.lumen.tv.ui.components.Hero
import com.lumen.tv.ui.components.LumenSpinner
import com.lumen.tv.ui.components.NavTab
import com.lumen.tv.ui.components.Rail
import com.lumen.tv.ui.components.TopNav
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HERO_ROTATE_MS = 10_000L

@Composable
fun HomeScreen(
    visible: Boolean,
    onSelectMedia: (Media) -> Unit,
    onSelectTab: (NavTab) -> Unit,
) {
    var rails by remember { mutableStateOf<List<RailData>>(emptyList()) }
    var featured by remember { mutableStateOf<List<Media>>(emptyList()) }
    var heroIndex by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("loading") }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        try {
            val data = TmdbApi.fetchHomeRails()
            rails = data
            featured = data.firstOrNull()?.items
                ?.filter { !it.backdropPath.isNullOrBlank() }
                ?.take(10)
                ?: emptyList()
            status = "ready"
        } catch (e: Exception) {
            status = "error"
        }
    }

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
            LumenSpinner(size = 32.dp)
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

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(LumenColors.Background),
        contentPadding = PaddingValues(bottom = 48.dp),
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
                modifier = Modifier.offset(y = -LumenDimens.HeroOverlap),
            )
        }
    }
}
