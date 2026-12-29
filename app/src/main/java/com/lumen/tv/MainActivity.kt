package com.lumen.tv

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lumen.tv.api.LibraryApi
import com.lumen.tv.api.LibraryItem
import com.lumen.tv.api.Media
import com.lumen.tv.api.RailData
import com.lumen.tv.api.TmdbApi
import com.lumen.tv.ui.components.NavTab
import com.lumen.tv.ui.screens.DetailsScreen
import com.lumen.tv.ui.screens.HomeScreen
import com.lumen.tv.ui.screens.LibraryScreen
import com.lumen.tv.ui.screens.PlayerScreen
import com.lumen.tv.ui.screens.SettingsScreen
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenTheme

private val EaseTv = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private sealed interface ScreenRoute {
    data object Home : ScreenRoute
    data object Library : ScreenRoute
    data object Settings : ScreenRoute
    data class Details(val media: Media) : ScreenRoute
    data class Player(val file: LibraryItem) : ScreenRoute
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LumenTheme {
                LumenApp()
            }
        }
    }
}

@Composable
private fun LumenApp() {
    var activeTab by remember { mutableStateOf(NavTab.HOME) }
    var selectedMedia by remember { mutableStateOf<Media?>(null) }
    var libraryPath by remember { mutableStateOf("/") }
    var playingFile by remember { mutableStateOf<LibraryItem?>(null) }
    var progressRefreshKey by remember { mutableIntStateOf(0) }
    var homeRetryKey by remember { mutableIntStateOf(0) }

    // Cache TMDB Home data + vertical/horizontal scroll + last focused card across round-trips.
    // Store last focus keys in plain arrays (not Compose State) so updating them on
    // D-pad moves causes zero recompositions while still restoring focus on Back.
    var homeRails by remember { mutableStateOf<List<RailData>>(emptyList()) }
    var homeFeatured by remember { mutableStateOf<List<Media>>(emptyList()) }
    var homeHeroIndex by remember { mutableIntStateOf(0) }
    var homeStatus by remember { mutableStateOf("loading") }
    var isAppForeground by remember { mutableStateOf(true) }
    val homeScrollState = rememberScrollState()
    val homeRailScrollStates = remember { mutableMapOf<String, ScrollState>() }
    val lastHomeFocusKey = remember { arrayOf<String?>(null) }
    val lastLibraryFocusPath = remember { arrayOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isAppForeground = true
                Lifecycle.Event.ON_STOP -> isAppForeground = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(homeRetryKey) {
        homeStatus = "loading"
        try {
            val data = TmdbApi.fetchHomeRails()
            homeRails = data
            homeFeatured = data.firstOrNull()?.items
                ?.filter { !it.backdropPath.isNullOrBlank() }
                ?.take(10)
                ?: emptyList()
            homeHeroIndex = 0
            homeStatus = "ready"
        } catch (e: Exception) {
            Log.e("MainActivity", "Failed to load TMDB home rails", e)
            homeStatus = "error"
        }
    }

    val handleSelectMedia = remember {
        { media: Media -> selectedMedia = media }
    }

    val handleHomeFocusKey = remember {
        { key: String -> lastHomeFocusKey[0] = key }
    }

    val handleTabSelect = remember {
        { tab: NavTab ->
            selectedMedia = null
            playingFile = null
            if (tab == NavTab.HOME) {
                lastHomeFocusKey[0] = null
            }
            if (tab == NavTab.LIBRARY) {
                libraryPath = "/"
                lastLibraryFocusPath[0] = null
            }
            activeTab = tab
        }
    }

    BackHandler(
        enabled = playingFile != null || selectedMedia != null || activeTab != NavTab.HOME,
    ) {
        when {
            playingFile != null -> {
                playingFile = null
                progressRefreshKey += 1
            }
            selectedMedia != null -> selectedMedia = null
            activeTab == NavTab.LIBRARY && libraryPath != "/" -> {
                lastLibraryFocusPath[0] = null
                libraryPath = LibraryApi.parentOf(libraryPath)
            }
            else -> activeTab = NavTab.HOME
        }
    }

    val currentRoute: ScreenRoute = when {
        playingFile != null -> ScreenRoute.Player(playingFile!!)
        selectedMedia != null -> ScreenRoute.Details(selectedMedia!!)
        activeTab == NavTab.LIBRARY -> ScreenRoute.Library
        activeTab == NavTab.SETTINGS -> ScreenRoute.Settings
        else -> ScreenRoute.Home
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LumenColors.Background),
    ) {
        AnimatedContent(
            targetState = currentRoute,
            contentKey = { route ->
                when (route) {
                    ScreenRoute.Home -> "home"
                    ScreenRoute.Library -> "library"
                    ScreenRoute.Settings -> "settings"
                    is ScreenRoute.Details -> "details-${route.media.mediaType}-${route.media.id}"
                    is ScreenRoute.Player -> "player-${route.file.path}"
                }
            },
            transitionSpec = {
                fadeIn(tween(durationMillis = 200, easing = EaseTv))
                    .togetherWith(fadeOut(tween(durationMillis = 150, easing = EaseTv)))
            },
            label = "screenTransition",
        ) { route ->
            when (route) {
                is ScreenRoute.Player -> {
                    PlayerScreen(
                        file = route.file,
                        onClose = {
                            playingFile = null
                            progressRefreshKey += 1
                        },
                    )
                }
                is ScreenRoute.Details -> {
                    DetailsScreen(
                        media = route.media,
                        onPlay = {},
                        onWatchLater = {},
                    )
                }
                ScreenRoute.Home -> {
                    HomeScreen(
                        visible = isAppForeground,
                        rails = homeRails,
                        featured = homeFeatured,
                        heroIndex = homeHeroIndex,
                        onHeroIndexChanged = { homeHeroIndex = it },
                        status = homeStatus,
                        scrollState = homeScrollState,
                        railScrollStates = homeRailScrollStates,
                        restoreFocusKey = lastHomeFocusKey[0],
                        onFocusKeyChanged = handleHomeFocusKey,
                        onSelectMedia = handleSelectMedia,
                        onSelectTab = handleTabSelect,
                        onRetry = { homeRetryKey += 1 },
                    )
                }
                ScreenRoute.Library -> {
                    LibraryScreen(
                        path = libraryPath,
                        progressRefreshKey = progressRefreshKey,
                        restoreFocusPath = lastLibraryFocusPath[0],
                        onSelectTab = handleTabSelect,
                        onOpenFolder = {
                            lastLibraryFocusPath[0] = null
                            libraryPath = it
                        },
                        onPlayFile = {
                            lastLibraryFocusPath[0] = it.path
                            playingFile = it
                        },
                    )
                }
                ScreenRoute.Settings -> {
                    SettingsScreen(
                        onSelectTab = handleTabSelect,
                        onProgressCleared = { progressRefreshKey += 1 },
                    )
                }
            }
        }
    }
}
