package com.lumen.tv.ui.screens

import android.view.KeyEvent as AndroidKeyEvent
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.lumen.tv.R
import com.lumen.tv.api.LibraryApi
import com.lumen.tv.api.LibraryItem
import com.lumen.tv.data.WatchProgressStore
import com.lumen.tv.ui.components.LumenSpinner
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val SINGLE_SKIP_MS = 10_000L
private const val HOLD_SEEK_INTERVAL_MS = 110L
private const val MENU_REPEAT_INTERVAL_MS = 110L
private const val STREAK_WINDOW_MS = 650L
private const val TOAST_HIDE_MS = 850L
private const val OSD_HIDE_MS = 3_500L

private val EaseTv = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private enum class PlayerFocus { SEEK, SUBTITLES, AUDIO }
private enum class TrackMenuKind { SUBTITLES, AUDIO }

private data class TrackOption(
    val id: String,
    val label: String,
    val meta: String? = null,
    val group: Tracks.Group? = null,
    val trackIndex: Int = -1,
    val isSelected: Boolean = false,
)

private fun prettyTitle(name: String): String =
    name.replace(Regex("\\.[^.]+$"), "")

private fun formatClock(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

private fun holdStepMs(holdCount: Int): Long = when {
    holdCount >= 12 -> 60_000L
    holdCount >= 7 -> 30_000L
    holdCount >= 3 -> 20_000L
    else -> SINGLE_SKIP_MS
}

private fun formatSkipLabel(totalDeltaMs: Long): String {
    val sign = if (totalDeltaMs >= 0L) "+" else "-"
    val sec = abs(totalDeltaMs / 1000L)
    return when {
        sec >= 60L && sec % 60L == 0L -> "$sign${sec / 60L}m"
        sec >= 60L -> "$sign${sec / 60L}m ${sec % 60L}s"
        else -> "$sign${sec}s"
    }
}

private fun extractTrackOptions(
    tracks: Tracks,
    trackType: Int,
    includeOff: Boolean,
): List<TrackOption> {
    val list = mutableListOf<TrackOption>()
    var anySelected = false

    for ((gIdx, group) in tracks.groups.withIndex()) {
        if (group.type != trackType) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val fmt = group.getTrackFormat(i)
            val selected = group.isTrackSelected(i)
            if (selected) anySelected = true

            val langName = fmt.language?.let { code ->
                Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
                    .takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
            }
            val label = fmt.label?.takeIf { it.isNotBlank() }
                ?: langName
                ?: "Track ${list.size + 1}"

            val metaParts = buildList {
                if (trackType == C.TRACK_TYPE_AUDIO) {
                    fmt.sampleMimeType?.substringAfter("/")?.uppercase(Locale.US)?.let { add(it) }
                    if (fmt.channelCount > 0) {
                        val ch = when (fmt.channelCount) {
                            1 -> "1.0"
                            2 -> "2.0"
                            6 -> "5.1"
                            8 -> "7.1"
                            else -> "${fmt.channelCount}ch"
                        }
                        add(ch)
                    }
                } else {
                    fmt.sampleMimeType?.substringAfter("/")?.uppercase(Locale.US)?.let { add(it) }
                }
            }

            list.add(
                TrackOption(
                    id = "$gIdx-$i",
                    label = label,
                    meta = metaParts.joinToString(" · ").ifBlank { null },
                    group = group,
                    trackIndex = i,
                    isSelected = selected,
                ),
            )
        }
    }

    if (includeOff) {
        list.add(
            0,
            TrackOption(
                id = "off",
                label = "Off",
                isSelected = !anySelected,
            ),
        )
    }

    return list
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    file: LibraryItem,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val rootFocusRequester = remember { FocusRequester() }
    var retriedAfterError by remember(file.path) { mutableStateOf(false) }

    val okHttpClient = remember {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    val exoPlayer = remember(context) {
        val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                playWhenReady = true
            }
    }

    var isBuffering by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember {
        mutableLongStateOf(((file.duration ?: 0) * 1000L).coerceAtLeast(0L))
    }

    var subtitleTracks by remember {
        mutableStateOf(listOf(TrackOption(id = "off", label = "Off", isSelected = true)))
    }
    var audioTracks by remember { mutableStateOf<List<TrackOption>>(emptyList()) }

    var osdVisible by remember { mutableStateOf(true) }
    var focused by remember { mutableStateOf(PlayerFocus.SEEK) }
    var openMenu by remember { mutableStateOf<TrackMenuKind?>(null) }
    var menuIndex by remember { mutableIntStateOf(0) }

    var toastLabel by remember { mutableStateOf("") }
    var toastVisible by remember { mutableStateOf(false) }

    // Mutable refs for crisp D-pad handling without stale closures.
    var osdJob by remember { mutableStateOf<Job?>(null) }
    var toastJob by remember { mutableStateOf<Job?>(null) }
    val seekState = remember {
        object {
            var dir = 0
            var holdCount = 0
            var totalMs = 0L
            var lastAt = 0L
            var lastHoldAt = 0L
        }
    }
    var lastMenuKeyAt by remember { mutableLongStateOf(0L) }

    fun showToast(label: String) {
        toastLabel = label
        toastVisible = true
        toastJob?.cancel()
        toastJob = scope.launch {
            delay(TOAST_HIDE_MS)
            toastVisible = false
        }
    }

    fun revealOsd() {
        osdVisible = true
        osdJob?.cancel()
        if (openMenu != null) return
        osdJob = scope.launch {
            delay(OSD_HIDE_MS)
            if (openMenu == null) osdVisible = false
        }
    }

    fun hideOsdNow() {
        osdJob?.cancel()
        osdVisible = false
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
            showToast("Paused")
        } else {
            exoPlayer.play()
            showToast("Play")
        }
        revealOsd()
    }

    fun seekStep(dir: Int, isRepeat: Boolean, keepOsdOpen: Boolean) {
        val now = System.currentTimeMillis()
        if (isRepeat && now - seekState.lastHoldAt < HOLD_SEEK_INTERVAL_MS) return

        val continuing = seekState.dir == dir && now - seekState.lastAt <= STREAK_WINDOW_MS
        if (!continuing) {
            seekState.dir = dir
            seekState.holdCount = 0
            seekState.totalMs = 0L
        }

        val step = if (isRepeat) {
            seekState.holdCount += 1
            seekState.lastHoldAt = now
            holdStepMs(seekState.holdCount)
        } else {
            seekState.holdCount = 0
            SINGLE_SKIP_MS
        }
        seekState.lastAt = now

        val totalDur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
        val prevPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val rawNext = prevPos + dir * step
        val nextPos = if (totalDur > 0L) rawNext.coerceIn(0L, totalDur) else rawNext.coerceAtLeast(0L)
        val actualDelta = nextPos - prevPos

        if (actualDelta != 0L) {
            exoPlayer.seekTo(nextPos)
            currentPosMs = nextPos
            seekState.totalMs += actualDelta
        }

        if (seekState.totalMs != 0L) {
            showToast(formatSkipLabel(seekState.totalMs))
        } else {
            showToast(if (dir > 0) "End" else "Start")
        }

        if (keepOsdOpen) revealOsd()
    }

    fun openTrackMenu(kind: TrackMenuKind) {
        osdJob?.cancel()
        osdVisible = true
        focused = if (kind == TrackMenuKind.SUBTITLES) PlayerFocus.SUBTITLES else PlayerFocus.AUDIO
        val list = if (kind == TrackMenuKind.SUBTITLES) subtitleTracks else audioTracks
        menuIndex = list.indexOfFirst { it.isSelected }.coerceAtLeast(0)
        openMenu = kind
    }

    fun applyTrackSelection(kind: TrackMenuKind, option: TrackOption) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        if (kind == TrackMenuKind.SUBTITLES) {
            if (option.id == "off" || option.group == null) {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
            } else {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                builder.setOverrideForType(
                    TrackSelectionOverride(option.group.mediaTrackGroup, option.trackIndex),
                )
            }
            showToast("Subtitles: ${option.label}")
        } else if (option.group != null) {
            builder.setOverrideForType(
                TrackSelectionOverride(option.group.mediaTrackGroup, option.trackIndex),
            )
            showToast("Audio: ${option.label}")
        }
        exoPlayer.trackSelectionParameters = builder.build()
        openMenu = null
        revealOsd()
    }

    // Grab D-pad focus immediately on mount so remote input works while stream URL resolves.
    LaunchedEffect(Unit) {
        runCatching { rootFocusRequester.requestFocus() }
    }

    // Resolve Modal fast tunnel stream URL, resume from saved position, & play.
    LaunchedEffect(file.path) {
        isBuffering = true
        val url = LibraryApi.resolveStreamUrl(file.path)
        val resumeMs = WatchProgressStore.getPositionMs(context, file.path)
        exoPlayer.setMediaItem(MediaItem.fromUri(url))
        if (resumeMs > 0L) {
            exoPlayer.seekTo(resumeMs)
            currentPosMs = resumeMs
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        revealOsd()
        runCatching { rootFocusRequester.requestFocus() }
    }

    // Pause playback & flush progress when the app goes to background (TV Home button).
    DisposableEffect(lifecycleOwner, exoPlayer, file.path) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
                val dur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
                WatchProgressStore.save(context, file.path, exoPlayer.currentPosition, dur)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Listen to ExoPlayer state, track updates, and auto-retry once on stale tunnel error.
    DisposableEffect(exoPlayer, file.path) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
                if (exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                subtitleTracks = extractTrackOptions(tracks, C.TRACK_TYPE_TEXT, includeOff = true)
                audioTracks = extractTrackOptions(tracks, C.TRACK_TYPE_AUDIO, includeOff = false)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!retriedAfterError) {
                    retriedAfterError = true
                    val resumeAt = exoPlayer.currentPosition.coerceAtLeast(currentPosMs)
                    isBuffering = true
                    showToast("Reconnecting…")
                    scope.launch {
                        LibraryApi.invalidateTunnelCache()
                        val freshUrl = LibraryApi.resolveStreamUrl(file.path, forceRefresh = true)
                        exoPlayer.setMediaItem(MediaItem.fromUri(freshUrl))
                        if (resumeAt > 0L) exoPlayer.seekTo(resumeAt)
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = true
                    }
                } else {
                    isBuffering = false
                    showToast("Playback error")
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
            WatchProgressStore.save(context, file.path, exoPlayer.currentPosition, dur)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Poll playback position smoothly for the seekbar and checkpoint every 5s.
    LaunchedEffect(exoPlayer, file.path) {
        var ticks = 0
        while (true) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (dur > 0L) durationMs = dur
            currentPosMs = pos
            ticks += 1
            if (ticks % 20 == 0 && durationMs > 0L) {
                WatchProgressStore.save(context, file.path, pos, durationMs)
            }
            delay(250L)
        }
    }

    BackHandler {
        if (openMenu != null) {
            openMenu = null
            revealOsd()
        } else {
            onClose()
        }
    }

    val osdAlpha by animateFloatAsState(
        targetValue = if (osdVisible || openMenu != null) 1f else 0f,
        animationSpec = tween(durationMillis = 350, easing = EaseTv),
        label = "osdAlpha",
    )
    val loaderAlpha by animateFloatAsState(
        targetValue = if (isBuffering) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = EaseTv),
        label = "loaderAlpha",
    )
    val toastAlpha by animateFloatAsState(
        targetValue = if (toastVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = EaseTv),
        label = "toastAlpha",
    )

    val rawFraction = if (durationMs > 0L) {
        (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val smoothFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(durationMillis = 260, easing = EaseTv),
        label = "seekProgress",
    )

    val trackHeight by animateDpAsState(
        targetValue = if (focused == PlayerFocus.SEEK && openMenu == null) 7.dp else 4.dp,
        animationSpec = tween(durationMillis = 180, easing = EaseTv),
        label = "seekTrackHeight",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val native = keyEvent.nativeKeyEvent
                val keyCode = native.keyCode
                val isRepeat = native.repeatCount > 0

                val activeMenu = openMenu
                if (activeMenu != null) {
                    val list = if (activeMenu == TrackMenuKind.SUBTITLES) subtitleTracks else audioTracks
                    return@onPreviewKeyEvent when (keyCode) {
                        AndroidKeyEvent.KEYCODE_DPAD_DOWN,
                        AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                            val now = System.currentTimeMillis()
                            if (isRepeat && now - lastMenuKeyAt < MENU_REPEAT_INTERVAL_MS) {
                                true
                            } else {
                                lastMenuKeyAt = now
                                if (list.isNotEmpty()) {
                                    menuIndex = if (keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN) {
                                        (menuIndex + 1).coerceAtMost(list.lastIndex)
                                    } else {
                                        (menuIndex - 1).coerceAtLeast(0)
                                    }
                                }
                                true
                            }
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                        AndroidKeyEvent.KEYCODE_ENTER -> {
                            if (!isRepeat) {
                                list.getOrNull(menuIndex)?.let { applyTrackSelection(activeMenu, it) }
                            }
                            true
                        }
                        AndroidKeyEvent.KEYCODE_BACK -> {
                            openMenu = null
                            revealOsd()
                            true
                        }
                        else -> true
                    }
                }

                // Controls hidden: TV-native remote logic.
                if (!osdVisible) {
                    return@onPreviewKeyEvent when (keyCode) {
                        AndroidKeyEvent.KEYCODE_DPAD_LEFT,
                        AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
                            seekStep(-1, isRepeat, keepOsdOpen = false)
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_RIGHT,
                        AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                            seekStep(1, isRepeat, keepOsdOpen = false)
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                        AndroidKeyEvent.KEYCODE_ENTER,
                        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            if (!isRepeat) {
                                focused = PlayerFocus.SEEK
                                togglePlayPause()
                            }
                            true
                        }
                        AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                            if (!isRepeat && !exoPlayer.isPlaying) {
                                exoPlayer.play()
                                showToast("Play")
                                revealOsd()
                            }
                            true
                        }
                        AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                            if (!isRepeat && exoPlayer.isPlaying) {
                                exoPlayer.pause()
                                showToast("Paused")
                                revealOsd()
                            }
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                            focused = PlayerFocus.SUBTITLES
                            revealOsd()
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                            focused = PlayerFocus.SEEK
                            revealOsd()
                            true
                        }
                        else -> false
                    }
                }

                // Controls visible: navigate between seekbar, Subtitles, and Audio.
                when (keyCode) {
                    AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                        if (focused == PlayerFocus.SEEK) focused = PlayerFocus.SUBTITLES
                        revealOsd()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (focused == PlayerFocus.SUBTITLES || focused == PlayerFocus.AUDIO) {
                            focused = PlayerFocus.SEEK
                            revealOsd()
                        } else {
                            hideOsdNow()
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (focused == PlayerFocus.SEEK) {
                            seekStep(-1, isRepeat, keepOsdOpen = true)
                        } else {
                            focused = PlayerFocus.SUBTITLES
                            revealOsd()
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (focused == PlayerFocus.SEEK) {
                            seekStep(1, isRepeat, keepOsdOpen = true)
                        } else {
                            focused = PlayerFocus.AUDIO
                            revealOsd()
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                    AndroidKeyEvent.KEYCODE_ENTER -> {
                        if (!isRepeat) {
                            when (focused) {
                                PlayerFocus.SUBTITLES -> openTrackMenu(TrackMenuKind.SUBTITLES)
                                PlayerFocus.AUDIO -> openTrackMenu(TrackMenuKind.AUDIO)
                                PlayerFocus.SEEK -> togglePlayPause()
                            }
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (!isRepeat) togglePlayPause()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                        if (!isRepeat && !exoPlayer.isPlaying) {
                            exoPlayer.play()
                            showToast("Play")
                            revealOsd()
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        if (!isRepeat && exoPlayer.isPlaying) {
                            exoPlayer.pause()
                            showToast("Paused")
                            revealOsd()
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
                        seekStep(-1, isRepeat, keepOsdOpen = true)
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        seekStep(1, isRepeat, keepOsdOpen = true)
                        true
                    }
                    else -> false
                }
            },
    ) {
        // Native Media3 video surface (non-focusable so it never steals D-pad focus)
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Bare centered buffering spinner (no background container)
        if (loaderAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .alpha(loaderAlpha),
            ) {
                LumenSpinner(size = 40.dp, strokeWidth = 3.2.dp)
            }
        }

        // Bottom-center frosted feedback pill (above the seekbar)
        if (toastAlpha > 0.01f && toastLabel.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 96.dp)
                    .alpha(toastAlpha)
                    .clip(CircleShape)
                    .background(LumenColors.PillBackground)
                    .padding(horizontal = 20.dp, vertical = 9.dp),
            ) {
                Text(
                    text = toastLabel,
                    color = LumenColors.Text,
                    fontFamily = LumenType.SfProRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
            }
        }

        // Auto-hiding OSD overlay
        if (osdAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(osdAlpha)
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xC7000000),
                            0.25f to Color.Transparent,
                            0.66f to Color.Transparent,
                            1f to Color(0xE0000000),
                        ),
                    )
                    .padding(
                        start = LumenDimens.SafeX,
                        end = LumenDimens.SafeX,
                        top = 20.dp,
                        bottom = 24.dp,
                    ),
            ) {
                // Top-left filename in normal bold SF Pro Rounded
                Text(
                    text = prettyTitle(file.name),
                    color = LumenColors.Text,
                    fontFamily = LumenType.SfProRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth(0.75f),
                )

                // Bottom controls: Subtitles + Audio buttons above clean seekbar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayerCircleButton(
                            iconRes = R.drawable.ic_solar_subtitles,
                            focused = focused == PlayerFocus.SUBTITLES || openMenu == TrackMenuKind.SUBTITLES,
                        )
                        PlayerCircleButton(
                            iconRes = R.drawable.ic_solar_audio,
                            focused = focused == PlayerFocus.AUDIO || openMenu == TrackMenuKind.AUDIO,
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Clean rounded seekbar with no thumb dot
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(trackHeight)
                                .clip(CircleShape)
                                .background(
                                    if (focused == PlayerFocus.SEEK && openMenu == null) {
                                        Color.White.copy(alpha = 0.30f)
                                    } else {
                                        Color.White.copy(alpha = 0.20f)
                                    },
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(smoothFraction)
                                    .clip(CircleShape)
                                    .background(LumenColors.Text),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatClock(currentPosMs),
                                color = LumenColors.Text.copy(alpha = 0.85f),
                                fontFamily = LumenType.SfProRounded,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                            )
                            val remaining = (durationMs - currentPosMs).coerceAtLeast(0L)
                            Text(
                                text = "-${formatClock(remaining)}",
                                color = LumenColors.Text.copy(alpha = 0.85f),
                                fontFamily = LumenType.SfProRounded,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }

        // Scrollable Subtitles / Audio track modal
        val activeMenu = openMenu
        if (activeMenu != null) {
            val tracks = if (activeMenu == TrackMenuKind.SUBTITLES) subtitleTracks else audioTracks
            TrackMenuModal(
                title = if (activeMenu == TrackMenuKind.SUBTITLES) "Subtitles" else "Audio",
                tracks = tracks,
                focusedIndex = menuIndex,
            )
        }
    }
}

@Composable
private fun PlayerCircleButton(
    iconRes: Int,
    focused: Boolean,
) {
    val bg by animateColorAsState(
        targetValue = if (focused) LumenColors.Focus else LumenColors.PillBackground,
        animationSpec = tween(180, easing = EaseTv),
        label = "playerCircleBg",
    )
    val fg by animateColorAsState(
        targetValue = if (focused) LumenColors.Background else LumenColors.PillText,
        animationSpec = tween(180, easing = EaseTv),
        label = "playerCircleFg",
    )
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.06f else 1f,
        animationSpec = tween(180, easing = EaseTv),
        label = "playerCircleScale",
    )

    Box(
        modifier = Modifier
            .size(46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(fg),
            modifier = Modifier.size(27.dp),
        )
    }
}

@Composable
private fun TrackMenuModal(
    title: String,
    tracks: List<TrackOption>,
    focusedIndex: Int,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(focusedIndex, tracks.size) {
        if (tracks.isEmpty()) return@LaunchedEffect
        val target = focusedIndex.coerceIn(0, tracks.lastIndex)
        listState.animateScrollToItem(index = target)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x8F000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(440.dp)
                .heightIn(max = 360.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(LumenColors.PillBackground)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                color = LumenColors.Text,
                fontFamily = LumenType.InstrumentSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                modifier = Modifier.padding(start = 4.dp),
            )

            if (tracks.isEmpty()) {
                Text(
                    text = "No tracks available.",
                    color = LumenColors.Muted,
                    fontFamily = LumenType.SfProRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(
                        items = tracks,
                        key = { _, t -> t.id },
                    ) { idx, track ->
                        val isFocused = idx == focusedIndex
                        val rowBg = when {
                            isFocused -> LumenColors.Focus
                            track.isSelected -> Color.White.copy(alpha = 0.15f)
                            else -> Color.White.copy(alpha = 0.08f)
                        }
                        val rowFg = if (isFocused) LumenColors.Background else LumenColors.Text
                        val metaFg = if (isFocused) Color(0x9E090909) else LumenColors.Text.copy(alpha = 0.6f)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(rowBg)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = if (track.isSelected) "✓" else "",
                                    color = rowFg,
                                    fontFamily = LumenType.SfProRounded,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    modifier = Modifier.width(16.dp),
                                )
                                Text(
                                    text = track.label,
                                    color = rowFg,
                                    fontFamily = LumenType.SfProRounded,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (!track.meta.isNullOrBlank()) {
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = track.meta,
                                    color = metaFg,
                                    fontFamily = LumenType.SfProRounded,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
