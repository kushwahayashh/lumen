package com.lumen.tv.ui.screens

import android.net.Uri
import android.util.Log
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.lumen.tv.R
import com.lumen.tv.api.LibraryApi
import com.lumen.tv.api.LibraryItem
import com.lumen.tv.data.WatchProgressStore
import com.lumen.tv.player.ChunkedRangeDataSource
import com.lumen.tv.ui.components.LumenSpinner
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenDimens
import com.lumen.tv.ui.theme.LumenType
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val SINGLE_SKIP_MS = 10_000L
private const val HOLD_SEEK_INTERVAL_MS = 110L
private const val SEEK_HOLD_SAFETY_COMMIT_MS = 750L
private const val SEEK_HOLD_RELEASE_COMMIT_MS = 180L
private const val SEEK_TAP_COMMIT_DEBOUNCE_MS = 350L
private const val BUFFER_SHOW_DEBOUNCE_MS = 160L
private const val MENU_REPEAT_INTERVAL_MS = 110L
private const val STREAK_WINDOW_MS = 650L
private const val TOAST_HIDE_MS = 850L
private const val OSD_HIDE_MS = 3_500L
private const val MAX_CONSECUTIVE_RETRIES = 5

private val EaseTv = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val PlayerOsdScrim = Brush.verticalGradient(
    0f to Color(0xC7000000),
    0.25f to Color.Transparent,
    0.66f to Color.Transparent,
    1f to Color(0xE0000000),
)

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

            val langName = fmt.language
                ?.takeIf { code ->
                    code.isNotBlank() &&
                        !code.equals("und", ignoreCase = true) &&
                        !code.equals("unknown", ignoreCase = true)
                }
                ?.let { code ->
                    Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
                        .takeIf { display ->
                            display.isNotBlank() &&
                                !display.equals("und", ignoreCase = true) &&
                                !display.equals("unknown language", ignoreCase = true)
                        }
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

private val playerOkHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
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
    var consecutiveErrors by remember(file.path) { mutableIntStateOf(0) }
    var retryJob by remember { mutableStateOf<Job?>(null) }

    val exoPlayer = remember(context) {
        val dataSourceFactory = ChunkedRangeDataSource.Factory(
            OkHttpDataSource.Factory(playerOkHttpClient),
        )
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 30_000,
                /* maxBufferMs = */ 90_000,
                /* bufferForPlaybackMs = */ 2_000,
                /* bufferForPlaybackAfterRebufferMs = */ 4_000,
            )
            .build()
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .build()
            .apply {
                playWhenReady = true
            }
    }

    var isBuffering by remember { mutableStateOf(true) }
    var playbackFailed by remember(file.path) { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var lastKnownPosMs by remember(file.path) { mutableLongStateOf(0L) }
    var durationMs by remember {
        mutableLongStateOf(((file.duration ?: 0) * 1000L).coerceAtLeast(0L))
    }
    var isInForeground by remember { mutableStateOf(true) }
    var shouldResumeAfterRetry by remember(file.path) { mutableStateOf(true) }

    var subtitleTracks by remember {
        mutableStateOf(listOf(TrackOption(id = "off", label = "Off", isSelected = true)))
    }
    var audioTracks by remember {
        mutableStateOf(listOf(TrackOption(id = "off", label = "Off", isSelected = false)))
    }
    var audioMuted by remember(file.path) { mutableStateOf(false) }
    var subtitleLines by remember(file.path) { mutableStateOf<List<String>>(emptyList()) }
    var hasBitmapSubtitles by remember(file.path) { mutableStateOf(false) }

    var osdVisible by remember { mutableStateOf(true) }
    var focused by remember { mutableStateOf(PlayerFocus.SEEK) }
    var openMenu by remember { mutableStateOf<TrackMenuKind?>(null) }
    var menuIndex by remember { mutableIntStateOf(0) }

    var toastLabel by remember { mutableStateOf("") }
    var toastVisible by remember { mutableStateOf(false) }

    // Mutable refs for crisp D-pad handling without stale closures.
    var osdJob by remember { mutableStateOf<Job?>(null) }
    var toastJob by remember { mutableStateOf<Job?>(null) }
    var bufferShowJob by remember { mutableStateOf<Job?>(null) }
    var seekCommitJob by remember { mutableStateOf<Job?>(null) }
    var hasRenderedFirstReady by remember(file.path) { mutableStateOf(false) }
    val seekState = remember {
        object {
            var dir = 0
            var holdCount = 0
            var totalMs = 0L
            var lastAt = 0L
            var lastHoldAt = 0L
            var holding = false
            var pendingSeekMs: Long? = null
        }
    }
    var lastMenuKeyAt by remember { mutableLongStateOf(0L) }

    fun flushPendingSeek() {
        seekCommitJob?.cancel()
        seekCommitJob = null
        seekState.holding = false
        val target = seekState.pendingSeekMs ?: return
        seekState.pendingSeekMs = null
        exoPlayer.seekTo(target)
    }

    fun scheduleSeekCommit(delayMs: Long) {
        seekCommitJob?.cancel()
        seekCommitJob = scope.launch {
            delay(delayMs)
            val target = seekState.pendingSeekMs ?: return@launch
            seekState.pendingSeekMs = null
            seekState.holding = false
            exoPlayer.seekTo(target)
        }
    }

    fun persistProgressIfReady() {
        // Never overwrite/delete saved resume progress before playback has
        // actually loaded its first ready frame.
        if (!hasRenderedFirstReady) return
        val dur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
        if (dur <= 0L) return
        val pos = if (exoPlayer.playbackState == Player.STATE_IDLE) {
            lastKnownPosMs
        } else {
            exoPlayer.currentPosition.coerceAtLeast(0L)
        }
        WatchProgressStore.save(context, file.path, pos, dur)
    }

    fun saveProgressNow() {
        flushPendingSeek()
        persistProgressIfReady()
    }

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
        flushPendingSeek()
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
        if (!hasRenderedFirstReady && exoPlayer.duration <= 0L) return
        val now = System.currentTimeMillis()
        seekState.holding = true
        if (isRepeat && now - seekState.lastHoldAt < HOLD_SEEK_INTERVAL_MS) {
            if (seekState.pendingSeekMs != null) {
                scheduleSeekCommit(SEEK_HOLD_SAFETY_COMMIT_MS)
            }
            return
        }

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
        val prevPos = (seekState.pendingSeekMs ?: exoPlayer.currentPosition).coerceAtLeast(0L)
        val rawNext = prevPos + dir * step
        val nextPos = if (totalDur > 0L) rawNext.coerceIn(0L, totalDur) else rawNext.coerceAtLeast(0L)
        val actualDelta = nextPos - prevPos

        if (actualDelta != 0L) {
            currentPosMs = nextPos
            lastKnownPosMs = nextPos
            seekState.totalMs += actualDelta
            // Defer ExoPlayer seek until key release (or multi-tap pause) so
            // starting a scrub or tapping rapidly never triggers a mid-scrub skip.
            seekState.pendingSeekMs = nextPos
            scheduleSeekCommit(SEEK_HOLD_SAFETY_COMMIT_MS)
        } else if (seekState.pendingSeekMs != null) {
            scheduleSeekCommit(SEEK_HOLD_SAFETY_COMMIT_MS)
        }

        if (seekState.totalMs != 0L) {
            showToast(formatSkipLabel(seekState.totalMs))
        } else {
            showToast(if (dir > 0) "End" else "Start")
        }

        if (keepOsdOpen) revealOsd()
    }

    fun effectiveAudioTracks(): List<TrackOption> = if (audioMuted) {
        audioTracks.map { it.copy(isSelected = it.id == "off") }
    } else {
        audioTracks
    }

    fun openTrackMenu(kind: TrackMenuKind) {
        osdJob?.cancel()
        osdVisible = true
        focused = if (kind == TrackMenuKind.SUBTITLES) PlayerFocus.SUBTITLES else PlayerFocus.AUDIO
        val list = if (kind == TrackMenuKind.SUBTITLES) subtitleTracks else effectiveAudioTracks()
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
            exoPlayer.trackSelectionParameters = builder.build()
            showToast("Subtitles: ${option.label}")
        } else {
            if (option.id == "off" || option.group == null) {
                audioMuted = true
                exoPlayer.volume = 0f
                showToast("Audio: Off")
            } else {
                audioMuted = false
                exoPlayer.volume = 1f
                builder.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                builder.setOverrideForType(
                    TrackSelectionOverride(option.group.mediaTrackGroup, option.trackIndex),
                )
                exoPlayer.trackSelectionParameters = builder.build()
                showToast("Audio: ${option.label}")
            }
        }
        openMenu = null
        revealOsd()
    }

    // Build MediaItem with video stream URL + any sidecar subtitle tracks in the same folder.
    suspend fun buildMediaItem(forceRefresh: Boolean = false): MediaItem = coroutineScope {
        val videoUrlDeferred = async {
            LibraryApi.resolveStreamUrl(file.path, forceRefresh = forceRefresh)
        }
        val sidecarsDeferred = async {
            LibraryApi.fetchSidecarSubtitles(file.path)
        }
        val videoUrl = videoUrlDeferred.await()
        val sidecars = sidecarsDeferred.await()

        val subtitleConfigs = sidecars.mapIndexedNotNull { idx, sub ->
            if (sub.path.isBlank()) return@mapIndexedNotNull null
            val subUrl = LibraryApi.resolveStreamUrl(sub.path)
            val builder = MediaItem.SubtitleConfiguration.Builder(Uri.parse(subUrl))
                .setMimeType(sub.mimeType)
                .setLabel(sub.label.ifBlank { sub.name })
            if (!sub.language.isNullOrBlank()) {
                builder.setLanguage(sub.language)
            }
            if (idx == 0) {
                builder.setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            }
            builder.build()
        }

        MediaItem.Builder()
            .setUri(videoUrl)
            .setSubtitleConfigurations(subtitleConfigs)
            .build()
    }

    fun retryPlayback(manual: Boolean = false) {
        val resumeAt = (seekState.pendingSeekMs
            ?: exoPlayer.currentPosition.takeIf { it > 0L }
            ?: lastKnownPosMs.takeIf { it > 0L }
            ?: currentPosMs)
            .coerceAtLeast(0L)
        seekState.pendingSeekMs = null
        seekCommitJob?.cancel()
        retryJob?.cancel()
        if (manual) {
            consecutiveErrors = 0
            playbackFailed = false
            shouldResumeAfterRetry = true
            showToast("Reconnecting…")
        }
        isBuffering = true
        val backoffMs = if (manual) 0L else (consecutiveErrors * 1_000L).coerceAtMost(4_000L)
        retryJob = scope.launch {
            if (backoffMs > 0L) delay(backoffMs)
            try {
                LibraryApi.invalidateTunnelCache()
                val freshItem = buildMediaItem(forceRefresh = true)
                exoPlayer.setMediaItem(freshItem)
                if (resumeAt > 0L) exoPlayer.seekTo(resumeAt)
                exoPlayer.volume = if (audioMuted) 0f else 1f
                exoPlayer.prepare()
                exoPlayer.playWhenReady = shouldResumeAfterRetry && isInForeground
            } catch (e: Exception) {
                Log.e("PlayerScreen", "Retry failed for ${file.path}", e)
                isBuffering = false
                playbackFailed = true
                showToast("Playback error")
            }
        }
    }

    // Grab D-pad focus immediately on mount so remote input works while stream URL resolves.
    LaunchedEffect(Unit) {
        runCatching { rootFocusRequester.requestFocus() }
    }

    // Resolve Modal fast tunnel stream URL + sidecar subtitles, resume from saved position, & play.
    LaunchedEffect(file.path) {
        isBuffering = true
        playbackFailed = false
        try {
            val mediaItem = buildMediaItem(forceRefresh = false)
            val resumeMs = WatchProgressStore.getPositionMs(context, file.path)
            exoPlayer.setMediaItem(mediaItem)
            if (resumeMs > 0L) {
                exoPlayer.seekTo(resumeMs)
                currentPosMs = resumeMs
                lastKnownPosMs = resumeMs
            }
            exoPlayer.volume = if (audioMuted) 0f else 1f
            exoPlayer.prepare()
            exoPlayer.playWhenReady = isInForeground
            revealOsd()
            runCatching { rootFocusRequester.requestFocus() }
        } catch (e: Exception) {
            Log.e("PlayerScreen", "Failed to start playback for ${file.path}", e)
            isBuffering = false
            playbackFailed = true
            showToast("Playback error")
        }
    }

    // Pause playback & flush progress when the app goes to background (TV Home button).
    DisposableEffect(lifecycleOwner, exoPlayer, file.path) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    isInForeground = true
                }
                Lifecycle.Event.ON_STOP -> {
                    isInForeground = false
                    flushPendingSeek()
                    exoPlayer.pause()
                    persistProgressIfReady()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Listen to ExoPlayer state, track updates, and auto-retry on stale tunnel error.
    DisposableEffect(exoPlayer, file.path) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
                when (playbackState) {
                    Player.STATE_READY -> {
                        hasRenderedFirstReady = true
                        consecutiveErrors = 0
                        playbackFailed = false
                        bufferShowJob?.cancel()
                        isBuffering = false
                    }
                    Player.STATE_BUFFERING -> {
                        if (!hasRenderedFirstReady) {
                            isBuffering = true
                        } else {
                            // Debounce brief mid-stream buffer dips so the spinner
                            // never flashes or pops halfway through a fade.
                            bufferShowJob?.cancel()
                            bufferShowJob = scope.launch {
                                delay(BUFFER_SHOW_DEBOUNCE_MS)
                                isBuffering = true
                            }
                        }
                    }
                    Player.STATE_IDLE -> {
                        bufferShowJob?.cancel()
                        isBuffering = !playbackFailed
                    }
                    Player.STATE_ENDED -> {
                        bufferShowJob?.cancel()
                        isBuffering = false
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                subtitleTracks = extractTrackOptions(tracks, C.TRACK_TYPE_TEXT, includeOff = true)
                audioTracks = extractTrackOptions(tracks, C.TRACK_TYPE_AUDIO, includeOff = true)
            }

            override fun onCues(cueGroup: CueGroup) {
                subtitleLines = cueGroup.cues
                    .mapNotNull { it.text?.toString() }
                    .flatMap { it.lines() }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                hasBitmapSubtitles = cueGroup.cues.any { it.bitmap != null }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(
                    "PlayerScreen",
                    "ExoPlayer error on ${file.path} (attempt ${consecutiveErrors + 1})",
                    error,
                )
                shouldResumeAfterRetry = exoPlayer.playWhenReady
                if (consecutiveErrors < MAX_CONSECUTIVE_RETRIES) {
                    consecutiveErrors += 1
                    showToast("Reconnecting…")
                    retryPlayback(manual = false)
                } else {
                    isBuffering = false
                    playbackFailed = true
                    showToast("Playback error")
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            flushPendingSeek()
            retryJob?.cancel()
            bufferShowJob?.cancel()
            persistProgressIfReady()
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Poll playback position at 4Hz ONLY while OSD is visible; save watch progress
    // silently every 5s so fullscreen playback triggers zero UI recompositions.
    LaunchedEffect(exoPlayer, file.path, osdVisible, openMenu) {
        if (osdVisible || openMenu != null) {
            while (true) {
                val dur = exoPlayer.duration
                if (dur > 0L) durationMs = dur
                if (seekState.pendingSeekMs == null && exoPlayer.playbackState != Player.STATE_IDLE) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    currentPosMs = pos
                    if (hasRenderedFirstReady) lastKnownPosMs = pos
                }
                delay(250L)
            }
        }
    }

    LaunchedEffect(exoPlayer, file.path) {
        while (true) {
            delay(5_000L)
            if (hasRenderedFirstReady && exoPlayer.playbackState != Player.STATE_IDLE) {
                val dur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                lastKnownPosMs = pos
                if (dur > 0L) {
                    WatchProgressStore.save(context, file.path, pos, dur)
                }
            }
        }
    }

    // TV Back button hierarchy: close track menu → hide controls → exit player.
    BackHandler {
        when {
            playbackFailed -> {
                saveProgressNow()
                onClose()
            }
            openMenu != null -> {
                openMenu = null
                revealOsd()
            }
            osdVisible -> {
                hideOsdNow()
            }
            else -> {
                saveProgressNow()
                onClose()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                val keyCode = native.keyCode

                if (keyEvent.type == KeyEventType.KeyUp) {
                    val isSeekKey = keyCode == AndroidKeyEvent.KEYCODE_DPAD_LEFT ||
                        keyCode == AndroidKeyEvent.KEYCODE_DPAD_RIGHT ||
                        keyCode == AndroidKeyEvent.KEYCODE_MEDIA_REWIND ||
                        keyCode == AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD
                    if (isSeekKey && seekState.holding) {
                        seekState.holding = false
                        if (seekState.pendingSeekMs != null) {
                            val commitDelay = if (seekState.holdCount > 0) {
                                SEEK_HOLD_RELEASE_COMMIT_MS
                            } else {
                                SEEK_TAP_COMMIT_DEBOUNCE_MS
                            }
                            scheduleSeekCommit(commitDelay)
                        }
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }

                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val isRepeat = native.repeatCount > 0

                if (playbackFailed) {
                    return@onPreviewKeyEvent when (keyCode) {
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                        AndroidKeyEvent.KEYCODE_ENTER,
                        AndroidKeyEvent.KEYCODE_MEDIA_PLAY,
                        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            if (!isRepeat) retryPlayback(manual = true)
                            true
                        }
                        else -> false
                    }
                }

                val activeMenu = openMenu
                if (activeMenu != null) {
                    val list = if (activeMenu == TrackMenuKind.SUBTITLES) subtitleTracks else effectiveAudioTracks()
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
                        AndroidKeyEvent.KEYCODE_DPAD_LEFT,
                        AndroidKeyEvent.KEYCODE_DPAD_RIGHT,
                        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        AndroidKeyEvent.KEYCODE_MEDIA_PLAY,
                        AndroidKeyEvent.KEYCODE_MEDIA_PAUSE,
                        AndroidKeyEvent.KEYCODE_MEDIA_REWIND,
                        AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> true
                        else -> false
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
                    // Text cues are rendered by PlayerSubtitleOverlay with proper
                    // padding & rounded corners; keep SubtitleView only for bitmap cues.
                    subtitleView?.visibility = View.GONE
                }
            },
            update = { pv ->
                pv.subtitleView?.visibility = if (hasBitmapSubtitles) View.VISIBLE else View.GONE
            },
            modifier = Modifier.fillMaxSize(),
        )

        PlayerSubtitleOverlay(
            lines = subtitleLines,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // Isolated overlays so fade/clock/spinner animations never recompose PlayerView.
        PlayerSpinnerOverlay(
            visible = isBuffering,
            modifier = Modifier.align(Alignment.Center),
        )

        if (playbackFailed) {
            PlayerErrorOverlay(
                modifier = Modifier.align(Alignment.Center),
            )
        }

        val toastBottomPadding = (LocalConfiguration.current.screenHeightDp * 0.20f).dp
        PlayerToastOverlay(
            label = toastLabel,
            visible = toastVisible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = toastBottomPadding),
        )

        PlayerOsdOverlay(
            visible = osdVisible || openMenu != null,
            title = remember(file.name) { prettyTitle(file.name) },
            focused = focused,
            openMenu = openMenu,
            currentPosMsProvider = { currentPosMs },
            durationMsProvider = { durationMs },
        )

        // Scrollable Subtitles / Audio track modal
        val activeMenu = openMenu
        if (activeMenu != null) {
            val tracks = if (activeMenu == TrackMenuKind.SUBTITLES) subtitleTracks else effectiveAudioTracks()
            TrackMenuModal(
                title = if (activeMenu == TrackMenuKind.SUBTITLES) "Subtitles" else "Audio",
                tracks = tracks,
                focusedIndex = menuIndex,
            )
        }
    }
}

@Composable
private fun PlayerSubtitleOverlay(
    lines: List<String>,
    modifier: Modifier = Modifier,
) {
    if (lines.isEmpty()) return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .padding(start = 64.dp, end = 64.dp, bottom = 36.dp),
    ) {
        for (line in lines) {
            Box(
                modifier = Modifier
                    .background(Color(0x73000000), RoundedCornerShape(5.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = line,
                    color = Color.White,
                    fontFamily = LumenType.SfProRounded,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun PlayerErrorOverlay(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(LumenColors.PillBackground)
            .padding(horizontal = 28.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Playback failed",
            color = LumenColors.Text,
            fontFamily = LumenType.SfProRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
        )
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(LumenColors.Focus)
                .padding(horizontal = 22.dp, vertical = 9.dp),
        ) {
            Text(
                text = "Retry",
                color = LumenColors.Background,
                fontFamily = LumenType.SfProRounded,
                fontWeight = FontWeight.Bold,
                fontSize = LumenType.PillSize,
            )
        }
    }
}

@Composable
private fun PlayerSpinnerOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val alphaState = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = EaseTv),
        label = "loaderAlpha",
    )
    val currentVisible by rememberUpdatedState(visible)
    val show by remember { derivedStateOf { currentVisible || alphaState.value > 0.01f } }
    if (show) {
        Box(
            modifier = modifier.graphicsLayer { alpha = alphaState.value },
        ) {
            LumenSpinner(size = 40.dp, strokeWidth = 3.2.dp)
        }
    }
}

@Composable
private fun PlayerToastOverlay(
    label: String,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val alphaState = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = EaseTv),
        label = "toastAlpha",
    )
    val currentVisible by rememberUpdatedState(visible)
    val show by remember { derivedStateOf { currentVisible || alphaState.value > 0.01f } }
    if (show && label.isNotEmpty()) {
        Box(
            modifier = modifier
                .graphicsLayer {
                    val a = alphaState.value
                    val s = 0.92f + 0.08f * a
                    alpha = a
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(LumenColors.PillBackground)
                .padding(horizontal = 20.dp, vertical = 9.dp),
        ) {
            Text(
                text = label,
                color = LumenColors.Text,
                fontFamily = LumenType.SfProRounded,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
            )
        }
    }
}

@Composable
private fun PlayerOsdOverlay(
    visible: Boolean,
    title: String,
    focused: PlayerFocus,
    openMenu: TrackMenuKind?,
    currentPosMsProvider: () -> Long,
    durationMsProvider: () -> Long,
) {
    val osdAlphaState = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = EaseTv),
        label = "osdAlpha",
    )
    val currentVisible by rememberUpdatedState(visible)
    val show by remember { derivedStateOf { currentVisible || osdAlphaState.value > 0.01f } }

    if (show) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = osdAlphaState.value }
                .background(PlayerOsdScrim)
                .padding(
                    start = LumenDimens.SafeX,
                    end = LumenDimens.SafeX,
                    top = 20.dp,
                    bottom = 24.dp,
                ),
        ) {
            // Top-left filename in bold SF Pro Rounded
            Text(
                text = title,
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

                PlayerSeekBar(
                    currentPosMsProvider = currentPosMsProvider,
                    durationMsProvider = durationMsProvider,
                    isFocused = focused == PlayerFocus.SEEK && openMenu == null,
                )
            }
        }
    }
}

@Composable
private fun PlayerSeekBar(
    currentPosMsProvider: () -> Long,
    durationMsProvider: () -> Long,
    isFocused: Boolean,
) {
    val currentPosMs = currentPosMsProvider()
    val durationMs = durationMsProvider()
    val rawFraction = if (durationMs > 0L) {
        (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val smoothFractionState = animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(durationMillis = 240, easing = EaseTv),
        label = "seekProgress",
    )
    val trackHeightState = animateDpAsState(
        targetValue = if (isFocused) 7.dp else 4.dp,
        animationSpec = tween(durationMillis = 180, easing = EaseTv),
        label = "seekTrackHeight",
    )
    val trackBgColor = if (isFocused) {
        Color.White.copy(alpha = 0.30f)
    } else {
        Color.White.copy(alpha = 0.20f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Pure draw-phase rounded seekbar (zero relayout/recomposition while progress or height animates)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
        ) {
            val h = trackHeightState.value.toPx().coerceAtMost(size.height)
            val top = (size.height - h) / 2f
            val r = h / 2f
            val corner = CornerRadius(r, r)
            drawRoundRect(
                color = trackBgColor,
                topLeft = Offset(0f, top),
                size = Size(size.width, h),
                cornerRadius = corner,
            )
            val fillW = (size.width * smoothFractionState.value).coerceIn(0f, size.width)
            if (fillW > 0f) {
                drawRoundRect(
                    color = LumenColors.Text,
                    topLeft = Offset(0f, top),
                    size = Size(fillW, h),
                    cornerRadius = corner,
                )
            }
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

@Composable
private fun PlayerCircleButton(
    iconRes: Int,
    focused: Boolean,
) {
    val bgState = animateColorAsState(
        targetValue = if (focused) LumenColors.Focus else LumenColors.PillBackground,
        animationSpec = tween(180, easing = EaseTv),
        label = "playerCircleBg",
    )
    val fg = if (focused) LumenColors.Background else LumenColors.PillText
    val scaleState = animateFloatAsState(
        targetValue = if (focused) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 650f),
        label = "playerCircleScale",
    )
    val iconScaleState = animateFloatAsState(
        targetValue = if (focused) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 650f),
        label = "playerCircleIconScale",
    )

    Box(
        modifier = Modifier
            .size(46.dp)
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .drawBehind { drawRect(bgState.value) },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(fg),
            modifier = Modifier
                .size(27.dp)
                .graphicsLayer {
                    val s = iconScaleState.value
                    scaleX = s
                    scaleY = s
                },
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
        val info = listState.layoutInfo
        if (info.visibleItemsInfo.none { it.index == target }) {
            listState.animateScrollToItem(index = (target - 2).coerceAtLeast(0))
        }
        val afterInfo = listState.layoutInfo
        val item = afterInfo.visibleItemsInfo.firstOrNull { it.index == target }
        if (item != null) {
            val viewportCenter = (afterInfo.viewportStartOffset + afterInfo.viewportEndOffset) / 2
            val itemCenter = item.offset + item.size / 2
            val delta = (itemCenter - viewportCenter).toFloat()
            if (abs(delta) > 4f) {
                listState.animateScrollBy(delta)
            }
        }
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
                fontFamily = LumenType.SfProRounded,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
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
                        val itemScaleState = animateFloatAsState(
                            targetValue = if (isFocused) 1.02f else 1f,
                            animationSpec = spring(dampingRatio = 0.68f, stiffness = 700f),
                            label = "trackItemScale",
                        )
                        val itemAlphaState = animateFloatAsState(
                            targetValue = when {
                                isFocused -> 1f
                                track.isSelected -> 0.96f
                                else -> 0.88f
                            },
                            animationSpec = tween(160, easing = EaseTv),
                            label = "trackItemAlpha",
                        )
                        val targetBg = when {
                            isFocused -> LumenColors.Focus
                            track.isSelected -> Color.White.copy(alpha = 0.15f)
                            else -> Color.White.copy(alpha = 0.08f)
                        }
                        val rowBgState = animateColorAsState(
                            targetValue = targetBg,
                            animationSpec = tween(140, easing = EaseTv),
                            label = "trackItemBg",
                        )
                        val rowFg = if (isFocused) LumenColors.Background else LumenColors.Text
                        val metaFg = if (isFocused) Color(0x9E090909) else LumenColors.Text.copy(alpha = 0.6f)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val s = itemScaleState.value
                                    scaleX = s
                                    scaleY = s
                                    alpha = itemAlphaState.value
                                }
                                .clip(RoundedCornerShape(10.dp))
                                .drawBehind { drawRect(rowBgState.value) }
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
