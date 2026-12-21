package com.lumen.tv.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
    upFocusRequester: FocusRequester? = null,
) {
    val rowPivot = rememberTvPivotSpec(parentFraction = 0.06f, childFraction = 0f)

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = rail.title,
            color = LumenColors.Text,
            fontFamily = LumenType.InstrumentSerif,
            fontWeight = FontWeight.Bold,
            fontSize = LumenType.RailTitleSize,
            modifier = Modifier.padding(start = LumenDimens.SafeX, bottom = 2.dp),
        )

        CompositionLocalProvider(LocalBringIntoViewSpec provides rowPivot) {
            LazyRow(
                contentPadding = PaddingValues(
                    horizontal = LumenDimens.SafeX,
                    vertical = 20.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(LumenDimens.RailGap),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(
                    items = rail.items,
                    key = { "${it.mediaType}-${it.id}" },
                ) { media ->
                    PosterCard(
                        media = media,
                        onSelect = onSelect,
                        upFocusRequester = upFocusRequester,
                    )
                }
            }
        }
    }
}
