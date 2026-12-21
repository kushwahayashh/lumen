package com.lumen.tv.ui.screens

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.lumen.tv.data.WatchProgressStore
import com.lumen.tv.ui.components.NavTab
import com.lumen.tv.ui.components.TopNav
import com.lumen.tv.ui.components.rememberTvPivotSpec
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType
import com.lumen.tv.update.AppUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val EaseTv = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val RowShape = RoundedCornerShape(8.dp)

@OptIn(ExperimentalFoundationApi::class, ExperimentalCoilApi::class)
@Composable
fun SettingsScreen(
    onSelectTab: (NavTab) -> Unit,
    onProgressCleared: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val activeNavFocusRequester = remember { FocusRequester() }
    val firstRowFocusRequester = remember { FocusRequester() }
    val verticalPivot = rememberTvPivotSpec(parentFraction = 0.32f, childFraction = 0f)

    // App Update state
    var updating by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableIntStateOf(0) }
    var updateStatus by remember { mutableStateOf("Update") }

    // Clear Watch Progress state (two-step inline confirmation)
    var progressCleared by remember { mutableStateOf(!WatchProgressStore.hasAny(context)) }
    var confirmClearProgress by remember { mutableStateOf(false) }
    var confirmJob by remember { mutableStateOf<Job?>(null) }

    // Clear Cache state
    var cacheCleared by remember { mutableStateOf(false) }
    var cacheBytes by remember { mutableLongStateOf(-1L) }

    LaunchedEffect(Unit) {
        runCatching { firstRowFocusRequester.requestFocus() }
    }

    LaunchedEffect(Unit) {
        cacheBytes = withContext(Dispatchers.IO) { dirSizeBytes(context.cacheDir) }
    }

    val handleUpdate = {
        if (!updating) {
            updating = true
            updateProgress = 0
            updateStatus = "Updating…"
            scope.launch {
                try {
                    AppUpdater.downloadAndInstall(context) { pct ->
                        if (pct != null) {
                            updateProgress = pct
                            updateStatus = "$pct%"
                        }
                    }
                    updateProgress = 0
                    updateStatus = "Update"
                } catch (_: Exception) {
                    updateProgress = 0
                    updateStatus = "Failed"
                    delay(2000)
                    updateStatus = "Update"
                } finally {
                    updating = false
                }
            }
        }
    }

    val handleClearProgress = {
        if (!progressCleared) {
            if (!confirmClearProgress) {
                confirmClearProgress = true
                confirmJob?.cancel()
                confirmJob = scope.launch {
                    delay(4000)
                    confirmClearProgress = false
                }
            } else {
                confirmJob?.cancel()
                confirmJob = null
                confirmClearProgress = false
                WatchProgressStore.clearAll(context)
                progressCleared = true
                onProgressCleared()
            }
        }
    }

    val handleClearCache = {
        if (!cacheCleared && cacheBytes > 0L) {
            scope.launch {
                clearAppCache(context)
                cacheCleared = true
                cacheBytes = 0L
            }
        }
    }

    val clearProgressStatus = when {
        progressCleared -> "Cleared"
        confirmClearProgress -> "Confirm"
        else -> "Clear"
    }

    val clearCacheStatus = when {
        cacheCleared -> "Cleared"
        cacheBytes < 0L -> "..."
        else -> formatBytes(cacheBytes)
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides verticalPivot) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(LumenColors.Background),
            contentPadding = PaddingValues(bottom = 52.dp),
        ) {
            item(key = "settings-topnav") {
                TopNav(
                    current = NavTab.SETTINGS,
                    solid = true,
                    activePillFocusRequester = activeNavFocusRequester,
                    downFocusRequester = firstRowFocusRequester,
                    onSelectTab = onSelectTab,
                )
            }

            item(key = "settings-update") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = LumenDimens.SafeX,
                            end = LumenDimens.SafeX,
                            top = 4.dp,
                            bottom = 5.dp,
                        ),
                ) {
                    SettingsRow(
                        title = "App Update",
                        description = "Download and install the latest Lumen build",
                        status = updateStatus,
                        progress = if (updating) (updateProgress / 100f).coerceAtLeast(0.04f) else null,
                        onClick = handleUpdate,
                        modifier = Modifier
                            .focusRequester(firstRowFocusRequester)
                            .focusProperties { up = activeNavFocusRequester },
                    )
                }
            }

            item(key = "settings-clear-progress") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = LumenDimens.SafeX,
                            end = LumenDimens.SafeX,
                            bottom = 5.dp,
                        ),
                ) {
                    SettingsRow(
                        title = "Clear Watch Progress",
                        description = if (confirmClearProgress) {
                            "Press again to remove all saved playback positions"
                        } else {
                            "Remove saved playback positions from your library"
                        },
                        status = clearProgressStatus,
                        onClick = handleClearProgress,
                    )
                }
            }

            item(key = "settings-clear-cache") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = LumenDimens.SafeX,
                            end = LumenDimens.SafeX,
                            bottom = 5.dp,
                        ),
                ) {
                    SettingsRow(
                        title = "Clear Cache",
                        description = "Free up cached posters and artwork",
                        status = clearCacheStatus,
                        onClick = handleClearCache,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    description: String,
    status: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
) {
    var focused by remember { mutableStateOf(false) }

    val scaleState = animateFloatAsState(
        targetValue = if (focused) 1.01f else 1f,
        animationSpec = tween(200, easing = EaseTv),
        label = "settingsRowScale",
    )
    val bg by animateColorAsState(
        targetValue = if (focused) LumenColors.RowFocus else LumenColors.Surface,
        animationSpec = tween(180, easing = EaseTv),
        label = "settingsRowBg",
    )

    val primaryFg = if (focused) Color.White else LumenColors.Text
    val descFg = if (focused) Color.White.copy(alpha = 0.72f) else LumenColors.Muted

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
                .background(bg),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = title,
                        color = primaryFg,
                        fontFamily = LumenType.SfProRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                    )
                    Text(
                        text = description,
                        color = descFg,
                        fontFamily = LumenType.SfProRounded,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                    )
                }

                Text(
                    text = status,
                    color = primaryFg,
                    fontFamily = LumenType.SfProRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                )
            }

            if (progress != null) {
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
                            .fillMaxWidth(progress.coerceIn(0.04f, 1f))
                            .clip(CircleShape)
                            .background(if (focused) Color.White else LumenColors.Text),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalCoilApi::class)
private suspend fun clearAppCache(context: Context) {
    context.imageLoader.memoryCache?.clear()
    withContext(Dispatchers.IO) {
        runCatching { context.imageLoader.diskCache?.clear() }
        runCatching {
            context.cacheDir.listFiles()?.forEach { child ->
                child.deleteRecursively()
            }
        }
    }
}

private fun dirSizeBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var total = 0L
    val children = dir.listFiles() ?: return 0L
    for (file in children) {
        total += if (file.isDirectory) dirSizeBytes(file) else file.length()
    }
    return total
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}
