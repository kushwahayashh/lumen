package com.lumen.tv.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lumen.tv.api.Media
import com.lumen.tv.api.RailData
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Rail(
    rail: RailData,
    onSelect: (Media) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    firstCardFocusRequester: FocusRequester? = null,
    restoreFocusKey: String? = null,
    restoreFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    onCardFocused: ((String) -> Unit)? = null,
) {
    // 0.044f aligns focused cards cleanly with SafeX (42dp / 960dp) so scrolling
    // back to the first card decelerates smoothly right at scroll = 0.
    val rowPivot = rememberTvPivotSpec(parentFraction = 0.044f, childFraction = 0f, stiffness = 380f)

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = rail.title,
            color = LumenColors.Text,
            fontFamily = LumenType.InstrumentSerif,
            fontWeight = FontWeight.Bold,
            fontSize = LumenType.RailTitleSize,
            modifier = Modifier.padding(start = LumenDimens.SafeX, bottom = 2.dp),
        )

        // Pre-compose the 20 TMDB cards in a scrollable Row instead of LazyRow.
        // With a left-aligned pivot, LazyRow disposes cards as soon as they leave
        // the left edge, forcing synchronous BeyondBounds subcomposition + image
        // rebinding on every Left key-repeat while Right stayed smooth because
        // 5+ cards were already composed on screen.
        CompositionLocalProvider(LocalBringIntoViewSpec provides rowPivot) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(LumenDimens.RailGap),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .padding(
                        horizontal = LumenDimens.SafeX,
                        vertical = 20.dp,
                    ),
            ) {
                rail.items.forEachIndexed { idx, media ->
                    val cardKey = "${rail.title}:${media.mediaType}-${media.id}"
                    key("${media.mediaType}-${media.id}") {
                        PosterCard(
                            media = media,
                            onSelect = onSelect,
                            focusRequester = if (idx == 0) firstCardFocusRequester else null,
                            restoreFocusRequester = if (cardKey == restoreFocusKey) restoreFocusRequester else null,
                            upFocusRequester = upFocusRequester,
                            onFocused = { onCardFocused?.invoke(cardKey) },
                        )
                    }
                }
            }
        }
    }
}
