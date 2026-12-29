package com.lumen.tv.ui.screens

import android.util.Log
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.lumen.tv.R
import com.lumen.tv.api.LibraryApi
import com.lumen.tv.api.LibraryItem
import com.lumen.tv.api.LibraryListing
import com.lumen.tv.data.WatchProgressStore
import com.lumen.tv.ui.components.NavTab
import com.lumen.tv.ui.components.TopNav
import com.lumen.tv.ui.components.rememberSkeletonColor
import com.lumen.tv.ui.components.rememberTvNearestSpec
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType

private val EaseTv = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val RowShape = RoundedCornerShape(8.dp)
private const val EAGER_LIST_THRESHOLD = 120

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    path: String,
    progressRefreshKey: Int,
    restoreFocusPath: String? = null,
    onSelectTab: (NavTab) -> Unit,
    onOpenFolder: (String) -> Unit,
    onPlayFile: (LibraryItem) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val initialCached = remember(path) { LibraryApi.getCached(path) }
    var listing by remember { mutableStateOf(initialCached) }
    var status by remember { mutableStateOf(if (initialCached != null) "ready" else "loading") }
    var retryKey by remember { mutableIntStateOf(0) }

    val scrollState = rememberScrollState()
    val listState = rememberLazyListState()
    val activeNavFocusRequester = remember { FocusRequester() }
    val crumbFocusRequester = remember { FocusRequester() }
    val restoreFocusRequester = remember { FocusRequester() }
    val retryFocusRequester = remember { FocusRequester() }

    val topMarginPx = with(density) { 24.dp.toPx() }
    val bottomMarginPx = with(density) { 28.dp.toPx() }
    val nearestSpec = rememberTvNearestSpec(
        topMarginPx = topMarginPx,
        bottomMarginPx = bottomMarginPx,
        stiffness = 460f,
    )

    val items = listing?.items.orEmpty()
    val useEagerColumn = items.size <= EAGER_LIST_THRESHOLD

    LaunchedEffect(Unit) {
        if (restoreFocusPath == null) {
            runCatching { crumbFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(path, retryKey) {
        val cached = if (retryKey == 0) LibraryApi.getCached(path) else null
        if (cached != null) {
            listing = cached
            status = "ready"
        } else {
            listing = null
            status = "loading"
        }
        if (restoreFocusPath == null) {
            scrollState.scrollTo(0)
            listState.scrollToItem(0)
        }
        try {
            val fresh = LibraryApi.fetchLibrary(path)
            if (fresh != listing) listing = fresh
            status = "ready"
        } catch (e: Exception) {
            Log.e("LibraryScreen", "Failed to load library path=$path", e)
            if (listing == null) status = "error"
        }
    }

    LaunchedEffect(path, status) {
        if (status == "ready") {
            val loadedItems = listing?.items.orEmpty()
            val restoreIdx = if (restoreFocusPath != null) {
                loadedItems.indexOfFirst { it.path == restoreFocusPath }
            } else {
                -1
            }
            if (restoreIdx >= 0) {
                if (loadedItems.size > EAGER_LIST_THRESHOLD) {
                    listState.scrollToItem(restoreIdx + 2)
                }
                withFrameNanos { }
                runCatching { restoreFocusRequester.requestFocus() }
            } else {
                runCatching { crumbFocusRequester.requestFocus() }
            }
        } else if (status == "error") {
            withFrameNanos { }
            runCatching { retryFocusRequester.requestFocus() }
        }
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides nearestSpec) {
        if (status == "ready" && items.size > EAGER_LIST_THRESHOLD) {
            // Very large folders stay lazy with contentType recycling.
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(LumenColors.Background),
                contentPadding = PaddingValues(bottom = 52.dp),
            ) {
                item(key = "library-topnav", contentType = "topnav") {
                    TopNav(
                        current = NavTab.LIBRARY,
                        solid = true,
                        activePillFocusRequester = activeNavFocusRequester,
                        downFocusRequester = crumbFocusRequester,
                        onSelectTab = onSelectTab,
                    )
                }

                item(key = "library-breadcrumb", contentType = "breadcrumb") {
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
                            modifier = Modifier
                                .focusRequester(crumbFocusRequester)
                                .focusProperties { up = activeNavFocusRequester },
                        )
                    }
                }

                items(
                    items = items,
                    key = { it.path },
                    contentType = { if (it.isFolder) "folder" else "file" },
                ) { item ->
                    LibraryItemRowSlot(
                        context = context,
                        item = item,
                        progressRefreshKey = progressRefreshKey,
                        restoreFocusPath = restoreFocusPath,
                        restoreFocusRequester = restoreFocusRequester,
                        onOpenFolder = onOpenFolder,
                        onPlayFile = onPlayFile,
                    )
                }
            }
        } else {
            // Pre-compose typical folders once (matches HomeScreen/Rail) so rapid
            // D-pad holds glide smoothly at 60fps with zero subcomposition jerks.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LumenColors.Background)
                    .verticalScroll(scrollState)
                    .padding(bottom = 52.dp),
            ) {
                TopNav(
                    current = NavTab.LIBRARY,
                    solid = true,
                    activePillFocusRequester = activeNavFocusRequester,
                    downFocusRequester = crumbFocusRequester,
                    onSelectTab = onSelectTab,
                )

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
                        modifier = Modifier
                            .focusRequester(crumbFocusRequester)
                            .focusProperties { up = activeNavFocusRequester },
                    )
                }

                when (status) {
                    "loading" -> {
                        val skelColorState = rememberSkeletonColor()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LumenDimens.SafeX),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            repeat(8) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(38.dp)
                                        .clip(RowShape)
                                        .drawBehind { drawRect(skelColorState.value) },
                                )
                            }
                        }
                    }
                    "error" -> {
                        var retryFocused by remember { mutableStateOf(false) }
                        val retryScaleState = animateFloatAsState(
                            targetValue = if (retryFocused) 1.07f else 1f,
                            animationSpec = spring(dampingRatio = 0.68f, stiffness = 650f),
                            label = "libRetryScale",
                        )
                        val retryBgState = animateColorAsState(
                            targetValue = if (retryFocused) LumenColors.Focus else LumenColors.PillBackground,
                            animationSpec = tween(180, easing = EaseTv),
                            label = "libRetryBg",
                        )
                        val retryFg = if (retryFocused) LumenColors.Background else LumenColors.PillText

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Text(
                                    text = "Failed to load the library.",
                                    color = LumenColors.Muted,
                                    fontFamily = LumenType.SfProRounded,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                )
                                Box(
                                    modifier = Modifier
                                        .focusRequester(retryFocusRequester)
                                        .focusProperties { up = crumbFocusRequester }
                                        .onFocusChanged { retryFocused = it.isFocused }
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = { retryKey += 1 },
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
                    }
                    "ready" -> {
                        if (items.isEmpty()) {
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
                        } else if (useEagerColumn) {
                            items.forEach { item ->
                                key(item.path) {
                                    LibraryItemRowSlot(
                                        context = context,
                                        item = item,
                                        progressRefreshKey = progressRefreshKey,
                                        restoreFocusPath = restoreFocusPath,
                                        restoreFocusRequester = restoreFocusRequester,
                                        onOpenFolder = onOpenFolder,
                                        onPlayFile = onPlayFile,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryItemRowSlot(
    context: android.content.Context,
    item: LibraryItem,
    progressRefreshKey: Int,
    restoreFocusPath: String?,
    restoreFocusRequester: FocusRequester,
    onOpenFolder: (String) -> Unit,
    onPlayFile: (LibraryItem) -> Unit,
) {
    val progress = remember(item.path, progressRefreshKey) {
        if (item.isFolder) 0f
        else WatchProgressStore.getFraction(context, item.path)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = LumenDimens.SafeX,
                end = LumenDimens.SafeX,
                bottom = 5.dp,
            ),
    ) {
        LibraryRow(
            item = item,
            progress = progress,
            onClick = {
                if (item.isFolder) onOpenFolder(item.path)
                else onPlayFile(item)
            },
            modifier = if (item.path == restoreFocusPath) {
                Modifier.focusRequester(restoreFocusRequester)
            } else {
                Modifier
            },
        )
    }
}

@Composable
private fun BreadcrumbBar(
    path: String,
    onGoUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    // Keep State objects un-delegated so focus animations only execute in
    // GPU layer/draw phases with zero recompositions during rapid D-pad holds.
    val scaleState = animateFloatAsState(
        targetValue = if (focused) 1.01f else 1f,
        animationSpec = tween(160, easing = EaseTv),
        label = "crumbScale",
    )
    val bgState = animateColorAsState(
        targetValue = if (focused) LumenColors.RowFocus else LumenColors.Surface,
        animationSpec = tween(140, easing = EaseTv),
        label = "crumbBg",
    )
    val primaryFg = if (focused) Color.White else LumenColors.Text
    val mutedFg = if (focused) Color.White.copy(alpha = 0.65f) else LumenColors.Muted
    val sepFg = if (focused) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.28f)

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
                .drawBehind { drawRect(bgState.value) }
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
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (parts.size > 1) {
                    val prefixText = buildAnnotatedString {
                        parts.dropLast(1).forEachIndexed { idx, label ->
                            if (idx > 0) {
                                withStyle(SpanStyle(color = sepFg)) { append(" / ") }
                            }
                            withStyle(SpanStyle(color = mutedFg)) { append(label) }
                        }
                    }
                    Text(
                        text = prefixText,
                        fontFamily = LumenType.SfProRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = "/",
                        color = sepFg,
                        fontFamily = LumenType.SfProRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                }
                Text(
                    text = parts.last(),
                    color = primaryFg,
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

@Composable
private fun LibraryRow(
    item: LibraryItem,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    // Keep State objects un-delegated so focus animations only execute in
    // GPU layer/draw phases with zero recompositions during rapid D-pad holds.
    val scaleState = animateFloatAsState(
        targetValue = if (focused) 1.01f else 1f,
        animationSpec = tween(160, easing = EaseTv),
        label = "rowScale",
    )
    val bgState = animateColorAsState(
        targetValue = if (focused) LumenColors.RowFocus else LumenColors.Surface,
        animationSpec = tween(140, easing = EaseTv),
        label = "rowBg",
    )

    val primaryFg = if (focused) Color.White else LumenColors.Text
    val metaFg = if (focused) Color.White.copy(alpha = 0.72f) else LumenColors.Muted
    val durationLabel = remember(item.isFolder, item.durationFormatted, item.duration) {
        if (!item.isFolder) {
            item.durationFormatted ?: item.duration?.let { LibraryApi.formatDuration(it) }
        } else null
    }

    Box(
        modifier = modifier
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
                .drawBehind { drawRect(bgState.value) },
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
                            if (focused) Color.White.copy(alpha = 0.16f)
                            else Color.White.copy(alpha = 0.08f),
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.coerceIn(0.02f, 1f))
                            .clip(CircleShape)
                            .background(if (focused) Color.White else LumenColors.Text),
                    )
                }
            }
        }
    }
}
