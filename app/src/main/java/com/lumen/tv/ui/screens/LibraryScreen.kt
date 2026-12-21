package com.lumen.tv.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.lumen.tv.R
import com.lumen.tv.api.LibraryApi
import com.lumen.tv.api.LibraryItem
import com.lumen.tv.api.LibraryListing
import com.lumen.tv.data.WatchProgressStore
import com.lumen.tv.ui.components.LumenSpinner
import com.lumen.tv.ui.components.NavTab
import com.lumen.tv.ui.components.TopNav
import com.lumen.tv.ui.components.rememberTvPivotSpec
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType

private val EaseTv = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val RowShape = RoundedCornerShape(8.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    path: String,
    progressRefreshKey: Int,
    onSelectTab: (NavTab) -> Unit,
    onOpenFolder: (String) -> Unit,
    onPlayFile: (LibraryItem) -> Unit,
) {
    val context = LocalContext.current
    var listing by remember { mutableStateOf<LibraryListing?>(null) }
    var status by remember { mutableStateOf("loading") }

    val listState = rememberLazyListState()
    val crumbFocusRequester = remember { FocusRequester() }
    val verticalPivot = rememberTvPivotSpec(parentFraction = 0.32f, childFraction = 0f)

    LaunchedEffect(Unit) {
        runCatching { crumbFocusRequester.requestFocus() }
    }

    LaunchedEffect(path) {
        status = "loading"
        try {
            listing = LibraryApi.fetchLibrary(path)
            status = "ready"
        } catch (e: Exception) {
            status = "error"
        }
    }

    LaunchedEffect(path, status) {
        if (status == "ready" || status == "error") {
            runCatching { crumbFocusRequester.requestFocus() }
        }
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides verticalPivot) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(LumenColors.Background),
        contentPadding = PaddingValues(bottom = 52.dp),
    ) {
        item(key = "library-topnav") {
            TopNav(
                current = NavTab.LIBRARY,
                solid = true,
                onSelectTab = onSelectTab,
            )
        }

        item(key = "library-breadcrumb") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = LumenDimens.SafeX,
                        end = LumenDimens.SafeX,
                        top = 4.dp,
                        bottom = 10.dp,
                    ),
            ) {
                BreadcrumbBar(
                    path = path,
                    onGoUp = { onOpenFolder(LibraryApi.parentOf(path)) },
                    modifier = Modifier.focusRequester(crumbFocusRequester),
                )
            }
        }

        when (status) {
            "loading" -> {
                item(key = "library-loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LumenSpinner(size = 30.dp)
                    }
                }
            }
            "error" -> {
                item(key = "library-error") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Failed to load the library.",
                            color = LumenColors.Muted,
                            fontFamily = LumenType.SfProRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            "ready" -> {
                val items = listing?.items.orEmpty()
                if (items.isEmpty()) {
                    item(key = "library-empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "This folder is empty.",
                                color = LumenColors.Muted,
                                fontFamily = LumenType.SfProRounded,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                        }
                    }
                } else {
                    items(
                        items = items,
                        key = { it.path },
                    ) { item ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = LumenDimens.SafeX,
                                    end = LumenDimens.SafeX,
                                    bottom = 5.dp,
                                ),
                        ) {
                            val progress = remember(item.path, progressRefreshKey) {
                                if (item.isFolder) 0f
                                else WatchProgressStore.getFraction(context, item.path)
                            }
                            LibraryRow(
                                item = item,
                                progress = progress,
                                onClick = {
                                    if (item.isFolder) onOpenFolder(item.path)
                                    else onPlayFile(item)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun BreadcrumbBar(
    path: String,
    onGoUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    val scaleState = animateFloatAsState(
        targetValue = if (focused) 1.01f else 1f,
        animationSpec = tween(200, easing = EaseTv),
        label = "crumbScale",
    )
    val bg by animateColorAsState(
        targetValue = if (focused) LumenColors.Focus else LumenColors.Surface,
        animationSpec = tween(180, easing = EaseTv),
        label = "crumbBg",
    )
    val primaryFg = if (focused) LumenColors.Background else LumenColors.Text
    val mutedFg = if (focused) LumenColors.Background else LumenColors.Muted
    val sepFg = if (focused) LumenColors.Background.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.28f)

    val parts = remember(path) {
        listOf("Home") + path.split('/').filter { it.isNotBlank() }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onGoUp,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }
                .clip(RowShape)
                .background(bg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_solar_back_folder),
                contentDescription = null,
                colorFilter = ColorFilter.tint(primaryFg),
                modifier = Modifier.size(18.dp),
            )

            Spacer(modifier = Modifier.width(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                parts.forEachIndexed { idx, label ->
                    val isLast = idx == parts.lastIndex
                    if (idx > 0) {
                        Text(
                            text = "/",
                            color = sepFg,
                            fontFamily = LumenType.SfProRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                    }
                    Text(
                        text = label,
                        color = if (isLast) primaryFg else mutedFg,
                        fontFamily = LumenType.SfProRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(
    item: LibraryItem,
    progress: Float,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }

    val scaleState = animateFloatAsState(
        targetValue = if (focused) 1.01f else 1f,
        animationSpec = tween(200, easing = EaseTv),
        label = "rowScale",
    )
    val bg by animateColorAsState(
        targetValue = if (focused) LumenColors.Focus else LumenColors.Surface,
        animationSpec = tween(180, easing = EaseTv),
        label = "rowBg",
    )

    val primaryFg = if (focused) LumenColors.Background else LumenColors.Text
    val metaFg = if (focused) Color(0x9E000000) else LumenColors.Muted
    val durationLabel = if (!item.isFolder) {
        item.durationFormatted ?: item.duration?.let { LibraryApi.formatDuration(it) }
    } else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }
                .clip(RowShape)
                .background(bg),
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(
                    if (item.isFolder) R.drawable.ic_solar_folder else R.drawable.ic_solar_video,
                ),
                contentDescription = null,
                colorFilter = ColorFilter.tint(primaryFg),
                modifier = Modifier.size(18.dp),
            )

            Text(
                text = item.name,
                color = primaryFg,
                fontFamily = LumenType.SfProRounded,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            if (!item.isFolder && (durationLabel != null || item.sizeFormatted != null)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = durationLabel ?: "",
                        color = metaFg,
                        fontFamily = LumenType.SfProRounded,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.width(68.dp),
                    )
                    Text(
                        text = item.sizeFormatted ?: "",
                        color = metaFg,
                        fontFamily = LumenType.SfProRounded,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.width(76.dp),
                    )
                }
            }
        }

            if (progress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 6.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(
                            if (focused) Color.Black.copy(alpha = 0.12f)
                            else Color.White.copy(alpha = 0.08f),
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.coerceIn(0.02f, 1f))
                            .clip(CircleShape)
                            .background(if (focused) LumenColors.Background else LumenColors.Text),
                    )
                }
            }
        }
    }
}
